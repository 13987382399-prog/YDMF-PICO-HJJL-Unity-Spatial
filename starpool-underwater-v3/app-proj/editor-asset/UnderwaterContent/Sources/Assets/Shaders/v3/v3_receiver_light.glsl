// Single-sample receiver approximation. uwSunDir is the transmitted direction
// for a level surface; invert that *once* to recover the source in air. The
// wave normal refracts it back down. There is no screen-space light texture.
void v3ReceiverLight(vec3 pos, vec3 geometricNormal, float time, float dist,
                     float causticsEnabled, out vec3 incident, out vec3 flux,
                     out float pool, out float focus) {
    vec3 sun = uwSunDir();
    vec2 entry = uwSolarFootprint(pos);
    float footprint = length(fwidth(entry));
    float depth = max(0.0, 4.35 - pos.y);
    float live = (1.0 - smoothstep(4.5, 15.0, dist)) * step(0.5, causticsEnabled);
    incident = sun;
    focus = 0.0;
    float admission = 1.0;
    float dapple = 0.5;
    if (live > 0.0) {
        const float eta = 0.75019;
        vec2 skyXZ = sun.xz / eta;
        vec3 air = vec3(skyXZ.x, sqrt(max(0.0, 1.0 - dot(skyXZ, skyXZ))), skyXZ.y);

        // Use the actual four wave phases, displacement and wind warp shared
        // with the surface. Unresolved capillary glints do not reach the bed.
        vec3 disp, up, hess;
        vec2 drift, warped, fold;
        v3WaveFrame(entry, time, disp, up, hess);
        v3WindFold(entry, disp, time, drift, warped, fold);
        dapple = v3Dapple(drift, fold, hess);
        // The same fine slope as the surface, affecting the coherent fraction
        // of each fold, not its projected position or its animation clock.
        vec2 windPos = warped + fold * 0.28;
        vec2 fine = v3RippleSlope(mat2(0.82, -0.57, 0.57, 0.82) * (windPos * vec2(2.37, 3.66))
                                  + vec2(8.1, 2.3) + vec2(0.23, -0.27) * time);
        vec3 normal = normalize(up + 0.17 * vec3(fold.x, 0.0, fold.y));
        vec3 transmitted = -refract(-air, normal, eta);
        incident = normalize(mix(sun, transmitted, live));
        depth = max(0.0, depth + live * disp.y);
        admission = mix(1.0, smoothstep(0.02, 0.51, dot(air, normal)), live);

        // A two-tap local differential of the wind normals. Treat macro
        // displacement as constant within the small 12 cm stencil.
        vec2 fx, fz;
        v3WindFold(entry + vec2(0.12, 0.0), disp, time, drift, warped, fx);
        v3WindFold(entry + vec2(0.0, 0.12), disp, time, drift, warped, fz);
        vec2 hx = hess.xy - (fx - fold) * (0.17 / 0.12);
        vec2 hz = hess.yz - (fz - fold) * (0.17 / 0.12);

        // First-order derivative of x_hit = entry - depth * L.xz/L.y
        // around the level interface. Small singular values concentrate flux.
        vec2 s = sun.xz / sun.y;
        vec2 grad = -normal.xz / max(normal.y, 0.4);
        float k = depth * (sun.y - eta * air.y) / sun.y;
        vec2 jx = vec2(1.0, 0.0) - s * grad.x + k * (hx + s * dot(s, hx));
        vec2 jz = vec2(0.0, 1.0) - s * grad.y + k * (hz + s * dot(s, hz));
        float inverseStretch = abs(jx.x * jz.y - jx.y * jz.x)
                             * inversesqrt(max(0.12, dot(jx,jx) + dot(jz,jz)));
        // Suppress long single-axis folds, keeping energetic curved crossings.
        // A finite source and varying wind coherence break up equal-width rails.
        float span = dot(jz, jz) / max(0.12, dot(jx, jx) + dot(jz, jz));
        float coherence = smoothstep(0.14, 0.73, 0.50 + 0.84 * fold.x - 0.66 * fold.y
                                     + 0.60 * fine.x - 0.43 * fine.y + 0.22 * hess.y);
        float narrow = smoothstep(0.70, 0.99, span);
        // Finite source: same Jacobian and entry point; normalise the
        // two angular lobes by support so broadening doesn't flood the bed.
        float source=mix(.094,.167,coherence);
        float width=sqrt(source*source + min(.010,.33*footprint*footprint));
        float x=inverseStretch/width;
        float beam=.64*exp2(-1.36*x*x)+.36*exp2(-.43*x*x);
        float poolGate=smoothstep(.19,.83,dapple);
        float incidence=smoothstep(.08,.74,abs(dot(normalize(geometricNormal),incident)));
        float coverage=mix(.115,1.06,poolGate)*mix(.21,1.14,coherence);
        float rangeGate=1.-smoothstep(7.25,14.35,dist);
        float exposure=(.0365/width)*(1.-.48*narrow);
        focus=beam*exposure*coverage*incidence*live*rangeGate*smoothstep(.25,1.4,depth);

        // One bounded correction of the entry point for the aperture only.
        // No per-pixel inverse solve or multi-bounce ray tracing.
        entry += depth * (incident.xz / max(incident.y, 0.25) - s) * 0.42;
    }
    pool = sqrt(uwSolarWindow(entry));
    float path = depth / max(incident.y, 0.25);
    vec3 transmission = exp(-vec3(0.105, 0.056, 0.038) * path);
    float facing = smoothstep(0.0, 0.27, dot(normalize(geometricNormal), incident));
    // Warm source radiance calibrated for the nominal 7 m incident path.
    // The broad lobe redistributes incident light, not ambient water or fog.
    float concentration = mix(1.0, mix(0.19, 1.86, dapple), live);
    // Diffuse return in the transmitted solar window. Relieve only the
    // darkest part of the broad lobe on upward-facing receivers. The curve
    // is monotone for fixed incidence (minimum slope 1.67 - 1.575 > 0).
    float weak = max(0.0, 1.0 - 2.0 * dapple);
    float bedWindow = smoothstep(.61, .875, pool)
                    * smoothstep(.71, .94, normalize(geometricNormal).y);
    float diffuseSupport = 1.0 - smoothstep(.012, .080, focus);
    concentration += .525 * weak * sqrt(weak) * bedWindow * diffuseSupport * live;
    flux = vec3(2.35, 1.48, 1.25) * transmission * admission * facing * concentration;
}

// Low-frequency, world-locked modulation of the same moving wave focus.
// Clusters and gaps are meter-scale; no screen noise or glitter layer.
float v3GroundCausticGather(vec3 pos, float time) {
    vec2 p = uwSolarFootprint(pos);
    float slow = uwNoise2D(p * vec2(0.56, 0.42) + vec2(0.017, -0.012) * time);
    float pepper = uwNoise2D(p * vec2(1.19, 0.87) + vec2(5.3, -2.1)
                            + vec2(-0.034, 0.021) * time);
    return mix(0.36, 1.27, smoothstep(0.23, 0.74, 0.74 * slow + 0.26 * pepper));
}

// Let the red channel reach its shoulder first, without flattening the
// green detail in warm sun pools. The medium is still applied afterwards.
vec3 v3PoolExposure(vec3 radiance) {
    vec3 c = uwSoftHighlight(max(radiance, vec3(0.0)), 1.44);
    vec3 over = max(c - 0.65, vec3(0.0));
    return min(c, vec3(0.65)) + 0.32 * over / (0.32 + over);
}
