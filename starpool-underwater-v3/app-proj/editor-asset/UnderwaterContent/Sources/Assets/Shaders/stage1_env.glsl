#include "underwater_common.glsl"

// 1. Seamless 360 Underwater Sky Dome
void skyUnderwaterFrag(vec3 worldPos, vec3 camPos, out vec3 outColor) {
    vec3 rd = normalize(worldPos - camPos);
    outColor = uwWaterScatterColor(rd);
}

// 2. Ocean Surface Vertex (3-layer Gerstner displacement)
void oceanSurfaceVert(vec3 worldPos, float time, out vec3 outOffset) {
    vec3 disp;
    vec3 nrm;
    uwEvalGerstner(worldPos.xz, time, disp, nrm);
    // Fade displacement gently at far rim so perimeter stays calm
    float r = length(worldPos.xz);
    float fade = 1.0 - smoothstep(12.0, 21.0, r);
    outOffset = disp * fade;
}

// 3. Ocean Surface Fragment (Snell's Window, Total Internal Reflection, Liquid Gloss)
void oceanSurfaceFrag(vec3 worldPos, vec3 camPos, float time, out vec3 outColor) {
    vec3 disp;
    vec3 upN;
    uwEvalGerstner(worldPos.xz, time, disp, upN);

    // Add 4th-scale fine capillary ripple normal perturbation
    vec2 p = worldPos.xz;
    float nA = uwFbm2D(p * 1.25 + vec2(time * 0.24, -time * 0.18));
    float nB = uwFbm2D(p * 2.60 + vec2(-time * 0.31, time * 0.22) + 11.7);
    float nX = (uwFbm2D((p + vec2(0.07, 0.0)) * 1.8 + vec2(time * 0.2, 0.0)) - nA);
    float nZ = (uwFbm2D((p + vec2(0.0, 0.07)) * 1.8 + vec2(0.0, time * 0.2)) - nA);

    // Downward-pointing normal (viewer is underwater looking UP)
    vec3 N = normalize(-upN + vec3(nX * 1.45, 0.0, nZ * 1.45));
    vec3 V = normalize(camPos - worldPos); // from surface to underwater eye
    vec3 sunD = uwSunDir();

    // Cosine of incidence angle from underside
    float cosTheta = clamp(dot(N, V), 0.0, 1.0);

    // Snell's window critical angle softened for liquid VR beauty
    float snellWindow = smoothstep(0.24, 0.68, cosTheta);

    // Inside Snell's window: bright sunlit aqua-sky transmission (#429EAD -> #9EE4E5)
    vec3 skyTransDeep = vec3(0.055, 0.36, 0.44);
    vec3 skyTransBright = vec3(0.46, 0.88, 0.90);
    vec3 refractedSky = mix(skyTransDeep, skyTransBright, smoothstep(0.28, 0.86, cosTheta + (nA - 0.5) * 0.52));

    // Crisp liquid-glass wave-crest specular rings (matches reference water surface!)
    float waveMask = clamp(0.5 + disp.y * 4.0 + (nA - 0.5) * 1.2, 0.0, 1.0);
    float liquidRim = smoothstep(0.58, 0.86, waveMask) * (1.0 - smoothstep(0.86, 0.98, waveMask) * 0.35);
    float causticGlint = uwVoronoiCaustic(p * 0.95 + vec2(time * 0.12, -time * 0.09), time * 1.1);
    vec3 crestGlow = vec3(0.68, 0.98, 0.96) * (pow(liquidRim, 1.8) * 0.65 + causticGlint * 0.42 * snellWindow);

    // Outside Snell's window: glossy dark emerald-teal Total Internal Reflection (#062D38 -> #176E80)
    vec3 tirDark = vec3(0.010, 0.072, 0.105);
    vec3 tirMid  = vec3(0.036, 0.225, 0.275);
    float slopeShade = clamp(0.5 + 0.5 * dot(upN, normalize(vec3(-0.6, 0.7, -0.35))), 0.0, 1.0);
    vec3 tirColor = mix(tirDark, tirMid, slopeShade * 0.78 + nB * 0.22);

    // Sun glint refracting through wave slopes from upper-left
    vec3 H = normalize(sunD + V);
    float spec = pow(max(dot(-N, H), 0.0), 56.0) * 1.45 + pow(max(dot(-N, H), 0.0), 12.0) * 0.32;
    vec3 sunSpec = vec3(0.95, 0.99, 0.92) * spec;

    vec3 surfColor = mix(tirColor, refractedSky, snellWindow) + crestGlow + sunSpec;

    // Unified water medium dissolves far water edges seamlessly into sky dome
    outColor = uwApplyWaterMedium(surfColor, worldPos, camPos);
}

// 4. 4-Layer Procedural Seabed Sand (Macro Dunes + Domain-Warped Ripples + Micro Grains + World Caustics)
void seabedSandFrag(vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, out vec3 outColor) {
    vec3 sunD = uwSunDir();
    float dist = length(worldPos - camPos);

    // Layer 2: Directional domain-warped sand ripples (aligned perpendicular to primary sea current)
    vec2 sp = worldPos.xz;
    float warp1 = uwFbm2D(sp * 0.32 + vec2(3.1, 7.4));
    float warp2 = uwNoise2D(sp * 0.85 - vec2(4.2, 1.9));
    float rippleCoord = (sp.y * 0.92 + sp.x * 0.28) * 3.8 + warp1 * 3.2 + warp2 * 0.85;
    float rippleWave = sin(rippleCoord);
    float rippleDeriv = cos(rippleCoord);
    float rippleSub = sin(rippleCoord * 2.1 + warp2 * 2.0) * 0.25;

    // Strong directional ripple normal perturbation (warm sunlit crests vs cool shaded troughs)
    float normalFade = exp(-dist * 0.055);
    vec3 ripplePerturb = vec3(0.28, 0.0, 0.92) * (rippleDeriv * 0.48 + rippleSub * 0.14) * normalFade;
    vec3 N = normalize(worldNormal + ripplePerturb);

    // Layer 3: Distance-attenuated micro sand grains (warm cream, warm grey, sparse dark mineral flecks)
    float microFade = exp(-dist * 0.22);
    float grain1 = uwNoise2D(sp * 28.0);
    float grain2 = uwNoise2D(sp * 64.0 + 17.3);
    float darkFleck = smoothstep(0.75, 0.90, grain2) * 0.22 * microFade;
    float glint = pow(smoothstep(0.84, 0.98, uwNoise2D(sp * 52.0 + vec2(0.0, 5.1))), 4.0) * 0.30 * microFade;

    // Warm sunlit cream-sand #C9C5A5 on crests, cool teal-tinted sand in ripple troughs
    vec3 sandCrest = vec3(1.12, 0.98, 0.64);
    vec3 sandTrough = vec3(0.46, 0.50, 0.39);
    float troughMask = clamp(0.5 + 0.5 * rippleWave, 0.0, 1.0);
    vec3 albedo = mix(sandTrough, sandCrest, troughMask);
    albedo *= (0.91 + 0.18 * (grain1 - 0.5) * microFade);
    albedo -= vec3(darkFleck * 0.40);

    // Layer 4: Directional lighting + underwater bounce + trough AO + warm golden caustics
    float nDotL = max(dot(N, sunD), 0.0);
    vec3 sunLightCol = vec3(1.38, 1.22, 0.88);
    vec3 ambCoolCol  = vec3(0.15, 0.40, 0.44);
    vec3 lit = albedo * (ambCoolCol * (0.64 + 0.36 * troughMask) + sunLightCol * nDotL * 1.02);

    vec3 V = normalize(camPos - worldPos);
    vec3 H = normalize(sunD + V);
    float grainSpec = pow(max(dot(N, H), 0.0), 22.0) * glint;
    lit += vec3(1.05, 0.98, 0.80) * grainSpec;

    // Warm golden-sunlight world-space caustics (matching reference sunlit seabed!)
    float caust = uwSampleCaustics(worldPos, N, time);
    vec3 causticCol = vec3(1.35, 1.18, 0.76) * caust * (0.55 + 0.42 * troughMask);
    lit += causticCol;

    // Gentle highlight ceiling (never flat white, preserves sand grain & ripple tone)
    lit = min(lit, vec3(1.45));
    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}

// 5. Triplanar Multi-Layer Procedural Ocean Rock (Section 05)
void oceanRockFrag(vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, out vec3 outColor) {
    vec3 N = normalize(worldNormal);
    vec3 sunD = uwSunDir();
    float dist = length(worldPos - camPos);

    vec3 bw = pow(abs(N), vec3(4.0));
    bw /= max(bw.x + bw.y + bw.z, 0.0001);

    float nLow  = uwFbm3D(worldPos * 1.15);
    float nMid  = uwFbm2D(worldPos.yz * 3.8) * bw.x + uwFbm2D(worldPos.xz * 3.8) * bw.y + uwFbm2D(worldPos.xy * 3.8) * bw.z;
    float nHigh = uwNoise2D(worldPos.xz * 18.0) * bw.y + uwNoise2D(worldPos.xy * 18.0) * (1.0 - bw.y);
    float detailFade = exp(-dist * 0.14);

    vec3 nPert = vec3(
        uwNoise3D(worldPos * 7.5 + vec3(0.1, 0.0, 0.0)) - uwNoise3D(worldPos * 7.5),
        uwNoise3D(worldPos * 7.5 + vec3(0.0, 0.1, 0.0)) - uwNoise3D(worldPos * 7.5),
        uwNoise3D(worldPos * 7.5 + vec3(0.0, 0.0, 0.1)) - uwNoise3D(worldPos * 7.5)
    ) * 1.8 * detailFade;
    vec3 Nf = normalize(N + nPert);

    // Blue-grey weathered granite + warm sandstone veins
    vec3 rockDark = vec3(0.10, 0.16, 0.19);
    vec3 rockMid  = vec3(0.25, 0.32, 0.33);
    vec3 rockWarm = vec3(0.42, 0.38, 0.28);
    vec3 baseCol = mix(rockDark, rockMid, smoothstep(0.25, 0.72, nLow));
    baseCol = mix(baseCol, rockWarm, smoothstep(0.52, 0.80, nMid) * 0.48);
    baseCol *= (0.84 + 0.32 * nHigh * detailFade);

    // Top-facing olive-green marine algae / moss
    float mossNoise = uwFbm3D(worldPos * 2.4 + vec3(5.2, 1.3, 8.7));
    float mossMask = smoothstep(0.35, 0.76, Nf.y) * smoothstep(0.40, 0.68, mossNoise);
    vec3 mossCol = vec3(0.14, 0.34, 0.18);
    baseCol = mix(baseCol, mossCol, mossMask * 0.76);

    // Seabed contact sand dusting & soft contact AO
    float hAboveSand = clamp((worldPos.y - (-1.62)) / 0.26, 0.0, 1.0);
    float contactAO = 0.56 + 0.44 * smoothstep(0.0, 0.55, hAboveSand);
    float sandDust = (1.0 - smoothstep(0.0, 0.42, hAboveSand)) * smoothstep(0.25, 0.75, nMid);
    baseCol = mix(baseCol, vec3(0.58, 0.56, 0.42), sandDust * 0.52);

    float creviceAO = 0.64 + 0.36 * smoothstep(0.22, 0.68, nMid);

    float nDotL = max(dot(Nf, sunD), 0.0);
    vec3 lit = baseCol * (vec3(0.14, 0.36, 0.42) * 0.78 + vec3(1.08, 1.02, 0.82) * nDotL * 1.05) * contactAO * creviceAO;

    // Warm golden caustics on top & sun-facing rock surfaces
    float caust = uwSampleCaustics(worldPos, Nf, time);
    lit += vec3(1.05, 0.96, 0.72) * caust * 0.78 * contactAO;

    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}

// 6. Volumetric Diagonal God Rays from Upper-Left (Section 03)
void godRaysFrag(vec2 uv, vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, out vec3 outColor) {
    float u = uv.x;
    float v = uv.y;
    float shift = sin(time * 0.38 + worldPos.z * 0.25) * 0.06;
    float beam1 = pow(0.5 + 0.5 * sin((u + shift) * 18.85 + 0.7), 2.6);
    float beam2 = pow(0.5 + 0.5 * sin((u - shift * 0.7) * 31.4 + 2.1), 3.5);
    float noiseMod = 0.58 + 0.42 * uwNoise2D(vec2((u + shift) * 5.0, v * 1.5 - time * 0.12));
    float rays = (beam1 * 0.65 + beam2 * 0.48) * noiseMod;

    float horizFade = pow(sin(3.14159 * clamp(u, 0.0, 1.0)), 1.5);
    float depthFade = smoothstep(0.06, 0.65, v) * smoothstep(1.0, 0.86, v);

    vec3 V = normalize(camPos - worldPos);
    float viewFade = pow(abs(dot(normalize(worldNormal), V)), 1.4);

    float dist = length(worldPos - camPos);
    float distFade = exp(-dist * 0.05) * smoothstep(1.0, 2.8, dist);

    // Stronger warm-aqua sunbeams on the upper-left side (matching reference image!)
    float leftBoost = 0.65 + 0.75 * smoothstep(1.5, -4.0, worldPos.x);
    vec3 rayTint = vec3(0.42, 0.84, 0.80);
    outColor = rayTint * rays * horizFade * depthFade * viewFade * distFade * leftBoost * 0.44;
}
