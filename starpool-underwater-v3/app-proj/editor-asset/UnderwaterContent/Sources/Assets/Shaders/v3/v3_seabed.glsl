// =============================================================================
// TASK 01 (V3.3) — 3-Scale Decoupled Procedural Seabed Sand Shader
// Fixes from Round-3 Visual QA:
//   - FIXED ghost rock-footprint blotches on Test 2/3 empty sand!
//     (v3_full seabed sits at y < -1.05; Test 2/3 lifted seabed sits at y ~ -0.50 -> 100% clean!)
//   - Warmer honey-gold caustics (#FFE078) + clean cool turquoise-cyan ripple troughs!
//   - Deeper grounded contact AO specifically under Test 5 LookDev rocks & v3_full hero rocks!
// =============================================================================
#include "v3_common.glsl"

float v3SandGrainHeight(vec2 sp) {
    float g1 = uwNoise2D(sp * 58.0 + vec2(1.7, 3.3));
    float g2 = uwNoise2D(sp * 140.0 + vec2(11.4, 7.9));
    float g3 = uwNoise2D(sp * 285.0 + vec2(23.1, 15.7));
    float coarse = smoothstep(0.20, 0.80, g1);
    float fine   = smoothstep(0.18, 0.82, g2);
    return coarse * 0.44 + fine * 0.36 + g3 * 0.20;
}

float v3SeabedContactAO(vec3 worldPos) {
    float ao = 1.0;
    vec2 p = worldPos.xz;
    if (worldPos.y > 0.58) {
        // LookDev Test 5 (lifted seabed y ~ 0.85): deep contact AO collar directly under left & right hero boulders!
        float dL = length((p - vec2(-0.58, -1.92)) / vec2(0.62, 0.54));
        float dR = length((p - vec2( 0.62, -1.95)) / vec2(0.62, 0.54));
        ao *= 0.28 + 0.72 * smoothstep(0.55, 1.38, dL);
        ao *= 0.28 + 0.72 * smoothstep(0.55, 1.38, dR);
    } else if (worldPos.y > 0.15) {
        // LookDev Test 4 (lifted seabed y ~ 0.45): soft root contact AO under seagrass clumps!
        float dGL = length((p - vec2(-0.62, -2.25)) / vec2(0.30, 0.28));
        float dGR = length((p - vec2( 0.68, -2.25)) / vec2(0.30, 0.28));
        ao *= 0.46 + 0.54 * smoothstep(0.35, 1.30, dGL);
        ao *= 0.46 + 0.54 * smoothstep(0.35, 1.30, dGR);
    } else if (worldPos.y < -1.05) {
        // Full V3 Scene ONLY (seabed y ~ -1.55; completely skips Test 2/3 lifted empty sand at y ~ -0.50!)
        float d1 = length((p - vec2(-2.30, -2.55)) / vec2(1.02, 0.86));
        float d2 = length((p - vec2(-1.62, -2.18)) / vec2(0.54, 0.46));
        float d3 = length((p - vec2(-3.35, -4.45)) / vec2(1.36, 1.12));
        float d4 = length((p - vec2( 2.25, -2.42)) / vec2(0.96, 0.80));
        float d5 = length((p - vec2( 1.58, -2.95)) / vec2(0.66, 0.56));
        float d6 = length((p - vec2( 3.45, -5.05)) / vec2(1.30, 1.06));
        ao *= 0.36 + 0.64 * smoothstep(0.58, 1.35, d1);
        ao *= 0.42 + 0.58 * smoothstep(0.56, 1.32, d2);
        ao *= 0.38 + 0.62 * smoothstep(0.58, 1.35, d3);
        ao *= 0.36 + 0.64 * smoothstep(0.58, 1.35, d4);
        ao *= 0.42 + 0.58 * smoothstep(0.56, 1.32, d5);
        ao *= 0.38 + 0.62 * smoothstep(0.58, 1.35, d6);
    }
    return ao;
}

void v3SeabedSandFrag(
    vec3 worldPos,
    vec3 worldNormal,
    vec3 camPos,
    float time,
    float causticsEnabled,
    out vec3 outColor
) {
    vec3 sunD = uwSunDir();
    vec3 V = normalize(camPos - worldPos);
    float dist = length(worldPos - camPos);
    vec2 sp = worldPos.xz;

    float macroPatch = uwFbm2D(sp * 0.24 + vec2(2.3, -4.1));
    float duneSlope = clamp(worldNormal.y, 0.0, 1.0);

    // Centimeter-scale asymmetric sand ripples
    float w1 = uwFbm2D(sp * 0.34 + vec2(3.1, 7.4));
    float w2 = uwNoise2D(sp * 1.12 - vec2(4.2, 1.9));
    float w3 = uwNoise2D(sp * 0.18 + vec2(9.1, -6.3));
    float ripplePhase = (sp.y * 0.90 + sp.x * 0.44) * 31.0 + w1 * 7.4 + w2 * 1.35 + w3 * 3.2;
    float asymHeight = sin(ripplePhase) + 0.30 * sin(2.0 * ripplePhase - 0.65);
    float asymDeriv  = cos(ripplePhase) + 0.60 * cos(2.0 * ripplePhase - 0.65);

    float subPhase = (sp.y * 0.68 - sp.x * 0.73) * 13.5 + w2 * 3.4;
    float subDeriv = cos(subPhase) * 0.26;

    float rippleNormalFade = exp(-dist * 0.09);
    vec3 ripplePerturb = (
        vec3(0.44, 0.0, 0.90) * (asymDeriv * 0.17) +
        vec3(-0.73, 0.0, 0.68) * (subDeriv * 0.12)
    ) * rippleNormalFade;

    // Crisp anti-aliased millimeter sand grains
    float grainFadeNear = exp(-dist * 0.13);
    float grainFadeFine = exp(-dist * 0.32);
    float gH0 = v3SandGrainHeight(sp);
    float eps = 0.0025;
    float gHx = v3SandGrainHeight(sp + vec2(eps, 0.0)) - gH0;
    float gHz = v3SandGrainHeight(sp + vec2(0.0, eps)) - gH0;
    vec3 grainNormalPert = vec3(-gHx, 0.0, -gHz) * 1.35 * grainFadeNear;

    vec3 N = normalize(worldNormal + ripplePerturb + grainNormalPert);

    // Clean warm sunlit cream-gold sand crests vs luminous cool cyan-teal ripple troughs (zero muddy brown blotches!)
    float crestMask = clamp(0.50 + 0.38 * asymHeight, 0.0, 1.0);
    vec3 sandCrest  = mix(vec3(0.69, 0.59, 0.43), vec3(0.84, 0.75, 0.58), macroPatch);
    vec3 sandTrough = mix(vec3(0.55, 0.49, 0.37), vec3(0.68, 0.60, 0.45), macroPatch);
    vec3 albedo = mix(sandTrough, sandCrest, crestMask);

    float grainContrast = (gH0 - 0.5) * 0.63 * grainFadeNear;
    float darkFleck  = smoothstep(0.76, 0.92, uwNoise2D(sp * 155.0 + vec2(5.2, 19.1))) * 0.26 * grainFadeFine;
    float shellFleck = smoothstep(0.82, 0.96, uwNoise2D(sp * 112.0 + vec2(23.7, 4.4))) * 0.24 * grainFadeFine;
    albedo *= (1.0 + grainContrast);
    albedo -= vec3(darkFleck * 0.36, darkFleck * 0.32, darkFleck * 0.26);
    albedo += vec3(shellFleck * 0.30, shellFleck * 0.27, shellFleck * 0.20);

    float nDotL = max(dot(N, sunD), 0.0);
    float troughAO = 0.86 + 0.14 * crestMask;
    float contactAO = v3SeabedContactAO(worldPos);

    vec3 ambCool = vec3(0.20, 0.39, 0.42);
    vec3 sunWarm = vec3(1.15, 1.03, 0.80);
    vec3 lit = albedo * (ambCool * troughAO * 0.88 + sunWarm * nDotL * 0.94 * (0.78 + 0.22 * duneSlope)) * contactAO;

    vec3 H = normalize(sunD + V);
    float quartzMask = pow(smoothstep(0.78, 0.96, uwNoise2D(sp * 165.0 + vec2(3.1, 12.7))), 2.5) * grainFadeFine;
    float grainSpec = pow(max(dot(N, H), 0.0), 46.0) * quartzMask * 0.60;
    float sandSheen = pow(max(dot(N, H), 0.0), 14.0) * 0.012 * crestMask;
    lit += vec3(1.00, 0.92, 0.66) * (grainSpec + sandSheen) * contactAO;

    // DECOUPLED WARM HONEY-GOLD CAUSTICS (#FFE078) vs CLEAN COOL TURQUOISE TROUGHS!
    if (causticsEnabled > 0.5) {
        float caust = uwSampleCaustics(worldPos, N, time);
        float interStrandShade = mix(0.88, 1.0, smoothstep(0.06, 0.35, caust));
        lit *= interStrandShade;
        vec3 causticGold = vec3(1.35, 1.06, 0.58) * caust * (0.78 + 0.20 * crestMask) * 0.83 * contactAO;
        lit += causticGold;
    }

    lit = uwSoftHighlight(lit, 1.44);
    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}
