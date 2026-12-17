// V3 moon jelly. The GLB separates bell, subumbrella, ribbons and filaments
// with constant UV1.x values of 0, .50, .85 and 1 per triangle respectively.
#include "v3_common.glsl"
#include "v3_waves.glsl"

// One continuous stroke: about a third of the cycle closes the bell, the rest
// refills it. The peak axial velocity follows the squeeze; there is no hard reset.
float jellySqueeze(float a) {
    return 0.5 + 0.5 * sin(a + 0.56 * sin(a));
}

float jellyGlide(float a) {
    float glide = a - 0.52;
    return 0.066 * sin(glide) + 0.015 * sin(2.0 * glide);
}

float jellyBeat(float time, float phase) {
    return time * 1.65 + 0.40 + 0.40 * clamp(phase, 0.0, 1.0);
}

void v3JellyVert(vec2 uv0, vec2 uv1, vec3 localPos, vec3 worldPos, float time, float phase, out vec3 outOffset) {
    // PICO uses the raw glTF V in materialVertex, but the flipped V in fragment.
    float v = clamp(1.0 - uv0.y, 0.0, 1.0);
    float part = uv1.x;
    float cycle = jellyBeat(time, phase);
    float trail = clamp((v - 0.56) / 0.44, 0.0, 1.0);
    float seed = (1.0 - uv1.y) * 6.2831853;
    float filament = step(0.94, part);

    // Oral ribbons follow the hub; thread roots share the last bell ring's
    // exact transform. Only downstream points see the delayed pressure wave.
    float span = clamp(v / 0.38, 0.0, 1.0);
    if (part > 0.25) span = 0.58 * clamp((v - 0.40) / 0.14, 0.0, 1.0);
    if (part > 0.70) span = mix(0.16, 1.0, filament);
    float shoulder = smoothstep(0.06, 1.0, span);
    float lag = trail * (1.44 + 0.43 * filament + 0.19 * sin(seed));
    float wake = cycle - lag;
    float pulse = jellySqueeze(wake - 0.54 * shoulder);
    float radial = (0.054 - 0.234 * pulse) * shoulder;
    float vertical = jellyGlide(wake) + mix(0.025, -0.027, shoulder) * (pulse - 0.5);
    vec2 sweep = vec2(0.0);
    if (part > 0.70) {
        // A broad, coherent current and a much smaller travelling curl. The
        // centre of the ribbon is quiet, while its two free edges flutter.
        float freeWeight = trail * (1.45 - 0.45 * trail);
        float curl = wake - 3.4 * trail + seed;
        vec3 current = uwSampleFlowField(worldPos, time - trail * 1.15);
        sweep = current.xz * vec2(0.16, 0.13);
        sweep += vec2(sin(curl), 0.74 * cos(curl + 0.4)) * mix(0.049, 0.077, filament);
        sweep += vec2(0.038, 0.016) * sin(wake - 1.6 * trail);
        sweep *= freeWeight;
        radial *= 1.0 - smoothstep(0.0, 0.84, trail);
        if (part < 0.94) {
            float edge = abs(2.0 * uv0.x - 1.0);
            vertical += 0.017 * edge * edge * sin(24.0 * trail - 1.6 * wake + seed) * freeWeight;
        }
    }
    outOffset = vec3(localPos.x * radial + sweep.x, vertical, localPos.z * radial + sweep.y);
}

void v3JellyFrag(
    vec2 uv0,
    vec2 uv1,
    vec3 worldPos,
    vec3 worldNormal,
    vec3 camPos,
    float time,
    float phase,
    float reactionEnabled,
    out vec3 outColor,
    out float outOpacity
) {
    float u = uv0.x;
    float v = clamp(uv0.y, 0.0, 1.0);
    float part = uv1.x;
    float ang = u * 6.2831853;
    // Background uniforms are timing offsets, not perpetual taps.
    float response = clamp(phase, 0.0, 1.0) * clamp(reactionEnabled, 0.0, 1.0);
    float beat = jellyBeat(time, phase);

    vec3 N = normalize(worldNormal);
    vec3 V = normalize(camPos - worldPos);
    vec3 L = uwSunDir();
    vec3 Nf = N * (dot(N, V) < 0.0 ? -1.0 : 1.0);
    float grazing = 1.0 - clamp(dot(Nf, V), 0.0, 1.0);
    float rim = grazing * grazing;
    // Use the outward bell normal for orientation, not the camera-facing
    // normal: a two-sided translucent bell still has a sunlit shoulder.
    float depthFade = smoothstep(3.85, 9.20, length(camPos - worldPos));
    float aperture = sqrt(uwSolarWindow(uwSolarFootprint(worldPos)));
    float facing = smoothstep(-0.27, 0.90, dot(N, L));
    float through = max(dot(-Nf, L), 0.0);
    float shade = 0.38 + 0.75 * aperture;
    float irradiance = shade * (0.22 + 0.78 * facing);
    vec3 cool = vec3(0.22, 0.41, 0.59);
    vec3 warm = vec3(1.10, 0.71, 0.40);
    vec3 color;
    vec3 filamentKey = vec3(0.0);
    float opacity;
    if (part < 0.25) {
        // Subtle forked canals following the sixteen physical folds. Blue
        // grazing light and a warm margin leave the middle clear, not chrome.
        float t = clamp(v / 0.38, 0.0, 1.0);
        float margin = smoothstep(0.76, 1.0, t);
        float pleat = 0.5 + 0.5 * cos(16.0 * ang);
        float branch = smoothstep(0.50, 0.94, t);
        float d = abs(fract(u * 16.0 + 0.5) - 0.5);
        float width = 0.088 - 0.038 * branch;
        float canal = (1.0 - smoothstep(0.0, width, abs(d - 0.16 * branch))) * smoothstep(0.13, 0.62, t);
        float glimmer = jellySqueeze(beat - 1.4 * t);
        float edge = smoothstep(0.932, 1.0, t);
        // Project the shared, slow moving wave patch only onto the bell.
        // The thin cap is a transparent colour, not added white radiance.
        vec2 entry = uwSolarFootprint(worldPos);
        vec3 disp; vec3 upN; vec3 curvature;
        vec2 drift; vec2 q; vec2 fold;
        v3WaveFrame(entry, time, disp, upN, curvature);
        v3WindFold(entry, disp, time, drift, q, fold);
        float focus = v3Dapple(drift, fold, curvature);
        float light = irradiance * (0.69 + 0.54 * focus);
        float pearl = light * (0.81 + 0.19 * pleat);
        vec3 tissue = mix(vec3(0.41, 0.62, 0.89), vec3(0.72, 0.56, 0.74), t);
        vec3 body = tissue * (vec3(0.54, 0.61, 0.69) + vec3(1.40, 1.12, 0.66) * light);
        float back = shade * through * (0.36 + 0.64 * margin);
        vec3 H = L + V;
        H *= inversesqrt(max(dot(H, H), 0.0001));
        float glint = pow(clamp(dot(Nf, H), 0.0, 1.0), 47.0) * light;
        vec3 scatter = mix(cool, warm, clamp(1.18 * pearl + 0.32 * back, 0.0, 1.0));
        // Catch only the approaching shoulder and thin folded lip, not an
        // even outline. This scales with the underwater source and eye range.
        float shoulder = aperture * (0.62 * facing + 0.38 * through)
                       * (0.28 + 0.72 * focus) * (1.0 - 0.70 * depthFade);
        float lipLight = shoulder * (0.45 * rim + 0.72 * edge + 0.22 * margin * pleat);

        // Warm transmission on the upper key side is a material response,
        // while the underside and shadow side keep the cool body tint.
        float frontVeil = (0.42*edge + 0.42*rim + 0.16*canal)
                        * (0.35+0.65*facing) * aperture * (1.0-0.82*depthFade);
        color = body + vec3(1.10,0.61,0.42) * frontVeil
              + scatter * (0.29 + 0.69 * pearl + 0.13 * depthFade) * rim
              + warm * (0.25 * back + (0.12 + 0.67 * pearl) * edge)
              + mix(vec3(0.52, 0.65, 0.79), warm, shade) * canal
                * (0.20 + 0.48 * pearl + 0.12 * glimmer + 0.56 * response)
              + vec3(0.74, 0.79, 0.69) * glint + vec3(1.88, 1.53, 1.18) * lipLight;
        // Keep the upper-left curve luminous instead of clipping the whole
        // translucent shell to the matte tissue's exposure shoulder.
        float wetLip = (rim * 0.60 + edge * 0.70 + glint * 0.47)
                     * (0.24+0.76*facing) * aperture * (1.0-0.89*depthFade);
        // Distinguish a thin sunward pearl edge from clear internal gel.
        // Only the edge can reach the brighter shoulder; depth, wave phase
        // and the actual orientation still determine where it appears.
        float frostedEdge = (0.74 * pow(rim, 1.28) + 0.50 * edge) *
            (0.17 + 0.83 * smoothstep(-0.16, 0.58, dot(N, L))) *
            (0.61 + 0.39 * focus) * aperture * (1.0 - 0.94 * depthFade);
        // Faint warm transmitted light just inside the sunward curve.
        // No opacity increase; the rim stays pearl and the shade stays cool.
        float band = smoothstep(0.18, 0.64, grazing)
                   * (1.0 - smoothstep(0.77, 0.99, grazing));
        float folds = 0.56 + 0.44 * max(canal, 0.4 * pleat);
        float warmThrough = band * folds * aperture
                           * (0.70 * facing + 0.30 * through)
                           * (0.72 + 0.28 * focus) * (1.0 - 0.96 * depthFade);
        filamentKey = wetLip * vec3(1.17, 0.88, 0.72)
                    + frostedEdge * vec3(1.09, 0.82, 0.63)
                    + warmThrough * vec3(1.03, 0.30, 0.45);
        float clearInterior = (1.0 - max(rim, margin)) * (1.0 - 0.58 * canal);
        opacity = 0.064 + 0.16 * pearl + rim * (0.31 + 0.46 * pearl + 0.035 * depthFade)
                + canal * (0.19 + 0.12 * pearl + 0.11 * response)
                + margin * pleat * 0.079 + edge * (0.10 + 0.12 * pearl) + 0.076 * glint + 0.24 * lipLight + 0.21 * frontVeil
                + 0.15 * frostedEdge - 0.038 * clearInterior;
    } else if (part < 0.70) {
        // Four warm internal lobes. Explicit square avoids pow(negative, 2)
        // which has undefined results on GLSL ES GPUs.
        float t = clamp((v - 0.40) / 0.14, 0.0, 1.0);
        float lobe = pow(abs(sin(2.0 * ang)), 0.72);
        float outer = 0.14 + 0.50 * lobe;
        float inner = 0.08 + 0.28 * lobe;
        float petal = smoothstep(inner - 0.10, inner + 0.04, t) * (1.0 - smoothstep(outer - 0.08, outer + 0.10, t));
        float b = (t - outer + 0.05) * 17.0;
        float border = exp(-b * b) * smoothstep(0.10, 0.40, lobe);
        float hub = exp(-t * t * 28.0);
        float canals = pow(0.5 + 0.5 * cos(ang * 16.0), 10.0) * smoothstep(0.32, 0.95, t) * (1.0 - smoothstep(0.86, 1.0, t));
        // Light filters through the canopy before it reaches the lobes.
        float bloom = 0.063 * jellySqueeze(beat - t) + 0.74 * response;
        vec3 organ = mix(vec3(0.62, 0.42, 0.40), vec3(1.07, 0.58, 0.39), border);
        color = organ * (vec3(0.39, 0.58, 0.82) + vec3(0.98, 0.67, 0.36) * irradiance)
              + warm * (bloom + 0.17 * border * shade + 0.12 * hub)
              + cool * canals * 0.65;
        opacity = 0.39 * petal + 0.56 * border + 0.21 * hub + 0.30 * canals + 0.21 * response * petal;
    } else {
        float t = clamp((v - 0.56) / 0.44, 0.0, 1.0);
        float seed = uv1.y * 6.2831853;
        if (part < 0.94) {
            float edge = abs(u * 2.0 - 1.0);
            float fibre = 0.5 + 0.5 * cos(31.4 * u + 1.3 * sin(13.0 * t + seed));
            float veil = smoothstep(0.27, 0.91, edge) * (1.0 - smoothstep(0.87, 1.0, edge));
            float hem = 0.5 + 0.5 * sin(30.0 * t - beat + seed + 4.0 * u);
            float thinLight = shade * (0.31 + 0.69 * through) * (1.0 - 0.67 * t);
            color = mix(vec3(0.32, 0.42, 0.57), vec3(0.95, 0.68, 0.61), thinLight)
                  + cool * (0.35 * rim + 0.11 * fibre)
                  + warm * (0.44 * veil * thinLight + 0.31 * response * (1.0 - t))
                  + vec3(0.34, 0.46, 0.38) * thinLight * (0.39 + 0.61 * veil);
            filamentKey = thinLight * veil * (0.30 + 0.37 * hem)
                        * (1.0-depthFade) * vec3(0.36, 0.24, 0.16);
            opacity = (0.076 + 0.12 * fibre + 0.16 * rim + veil * (0.19 + 0.19 * hem) + 0.11 * thinLight * veil)
                    * (1.0 - smoothstep(0.89, 1.0, edge)) * (1.0 - smoothstep(0.60, 1.0, t));
        } else {
            // Retain the anti-aliasing width of the 3-sided tubes. Stagger
            // translucency instead of collapsing the geometry into dotted lines.
            float variation = 0.5 + 0.5 * cos(seed * 7.0);
            float fibreLight = shade * (0.42 + 0.58 * through) * (1.0 - 0.65 * t);
            color = mix(vec3(0.26, 0.46, 0.63), vec3(0.92, 0.66, 0.48), fibreLight)
                  + cool * (0.36 * rim + 0.11 * variation);
            opacity = (0.29 + 0.16 * variation + 0.14 * rim) * (1.0 - smoothstep(0.49 + 0.13 * variation, 0.99, t));
        }
    }
    // Material is TRANSPARENT, depth-write off, both sides visible.
    // Leave RGB straight: MaterialX applies opacity once at compositing.
    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
    color = mix(color, vec3(luma), 0.46 * depthFade);
    outOpacity = clamp(opacity * (1.0 - 0.23 * depthFade), 0.0, 0.82);
    // Route deep-water jellyfish through Sea03 s3Mist so they integrate into cobalt abyssal water
    outColor = s3Mist(uwReceiverExposure(color) * 0.94 + filamentKey * 0.76, worldPos, camPos);
}
