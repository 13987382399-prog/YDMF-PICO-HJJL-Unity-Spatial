// =============================================================================
// TASK 03 (V3.4) — Crisp Non-Plastic Multi-Scale Eroded Coastal Rock Shader
// Fixes from Round-4 Visual QA Test 5:
//   - 2.5x higher-frequency crisp triplanar mineral speckles & sharp micro-normal on steep faces
//     (completely eliminates soft/clay front face on right boulder!)
//   - Slightly darker/cooler limestone base (-18% value) so golden caustic ribbons pop crisply
//     across BOTH left and right boulder crowns without washing out!
//   - Sharp crevice detail instead of soft airbrushed dark cavities + smooth sand-burial base skirt!
// =============================================================================
#include "v3_common.glsl"

float v3StoneGrain2D(vec2 p) {
    mat2 r1 = mat2(0.80, 0.60, -0.60, 0.80);
    mat2 r2 = mat2(0.52, -0.85, 0.85, 0.52);
    float a = uwNoise2D(r1 * p * 32.0 + vec2(1.3, 4.7));
    float b = uwNoise2D(r2 * p * 86.0 + vec2(9.1, 2.3));
    float c = uwNoise2D(r1 * p * 185.0 + vec2(17.4, 8.9));
    return smoothstep(0.18, 0.82, a) * 0.36 + b * 0.38 + c * 0.26;
}

float v3RockMicroHeight(vec3 p, vec3 bw) {
    float hx = v3StoneGrain2D(p.yz);
    float hy = v3StoneGrain2D(p.xz);
    float hz = v3StoneGrain2D(p.xy);
    return hx * bw.x + hy * bw.y + hz * bw.z;
}

void v3OceanRockFrag(
    vec2 uv1,
    vec3 worldPos,
    vec3 worldNormal,
    vec3 camPos,
    float time,
    float causticsEnabled,
    out vec3 outColor
) {
    vec3 N = normalize(worldNormal);
    vec3 V = normalize(camPos - worldPos);
    vec3 sunD = uwSunDir();
    float dist = length(worldPos - camPos);

    float hLocal = clamp(uv1.x, 0.0, 1.0);
    // Lift geometric crevice floor to 0.56 so large soft cavities never read like airbrushed dark smudges
    float geomCreviceAO = clamp(0.28 + 0.72 * uv1.y, 0.56, 1.0);

    vec3 bw = pow(abs(N), vec3(6.0));
    bw /= max(bw.x + bw.y + bw.z, 0.0001);

    // 1. CRISP HIGH-FREQUENCY TRIPLANAR STONE MICRO-NORMAL (matches adjacent granular sand crispness!)
    float detailFade = exp(-dist * 0.14);
    float eps = 0.0038;
    float h0 = v3RockMicroHeight(worldPos, bw);
    float hx = v3RockMicroHeight(worldPos + vec3(eps, 0.0, 0.0), bw) - h0;
    float hy = v3RockMicroHeight(worldPos + vec3(0.0, eps, 0.0), bw) - h0;
    float hz = v3RockMicroHeight(worldPos + vec3(0.0, 0.0, eps), bw) - h0;
    vec3 nPert = vec3(-hx, -hy, -hz) * 2.15 * detailFade;
    vec3 Nf = normalize(N + nPert);

    // 2. BALANCED COASTAL GRANITE / WEATHERED LIMESTONE ALBEDO (leaves headroom for crisp golden caustics!)
    float nMacro = uwFbm3D(worldPos * 2.1);
    float nRidge = uwRidged3D(worldPos * 4.8 + vec3(4.1, 1.7, 8.3));
    float strata = 0.5 + 0.5 * sin(worldPos.y * 16.0 + nMacro * 3.8 + worldPos.x * 2.2);

    vec3 rockDark = vec3(0.140, 0.185, 0.200);
    vec3 rockGrey = vec3(0.320, 0.345, 0.335);
    vec3 rockWarm = vec3(0.490, 0.435, 0.330);  // -18% toned down so caustics read razor-clear on crown!
    vec3 baseCol = mix(rockDark, rockGrey, smoothstep(0.22, 0.72, nMacro));
    baseCol = mix(baseCol, rockWarm, smoothstep(0.38, 0.78, strata * 0.50 + nRidge * 0.50) * 0.62);

    // Crisp salt-and-pepper mineral speckles across ALL faces (steep & top alike!)
    float grainFade = exp(-dist * 0.16);
    mat2 rm = mat2(0.76, 0.65, -0.65, 0.76);
    float mA = uwNoise2D(rm * worldPos.yz * 135.0) * bw.x + uwNoise2D(rm * worldPos.xz * 135.0) * bw.y + uwNoise2D(rm * worldPos.xy * 135.0) * bw.z;
    float mB = uwNoise2D(rm * worldPos.yz * 265.0 + 7.1) * bw.x + uwNoise2D(rm * worldPos.xz * 265.0 + 7.1) * bw.y + uwNoise2D(rm * worldPos.xy * 265.0 + 7.1) * bw.z;
    float darkPit     = smoothstep(0.64, 0.84, mA) * 0.48 * grainFade;
    float whiteQuartz = smoothstep(0.68, 0.88, mB) * 0.44 * grainFade;
    baseCol *= (0.72 + 0.56 * h0 * grainFade);
    baseCol -= vec3(darkPit * 0.28);
    baseCol += vec3(whiteQuartz * 0.28, whiteQuartz * 0.26, whiteQuartz * 0.20);

    // 3. ORGANIC MARINE ALGAE PATCHES ON UPWARD FACES
    float algaeMacro = uwFbm3D(worldPos * 3.4 + vec3(6.4, 2.1, 9.5));
    float algaePatch = smoothstep(0.42, 0.76, N.y) * smoothstep(0.46, 0.66, algaeMacro + (mA - 0.5) * 0.28) * smoothstep(0.30, 0.56, hLocal);
    vec3 algaeDark = vec3(0.09, 0.24, 0.10);
    vec3 algaeSun  = vec3(0.28, 0.44, 0.14);
    vec3 algaeCol  = mix(algaeDark, algaeSun, smoothstep(0.30, 0.78, nRidge));
    baseCol = mix(baseCol, algaeCol, algaePatch * 0.72);

    // 4. SOFT SAND-BURIAL SKIRT & GROUNDED CONTACT AO
    float noiseSkirt = (nMacro - 0.5) * 0.12;
    float sandCollar = 1.0 - smoothstep(0.16, 0.46, hLocal + noiseSkirt);
    vec3 sandGrainCol = vec3(0.66, 0.58, 0.41) * (0.84 + 0.32 * mA);
    baseCol = mix(baseCol, sandGrainCol, sandCollar * 0.85);

    float contactAO = 0.38 + 0.62 * smoothstep(0.08, 0.42, hLocal);
    float crackAO   = 0.66 + 0.34 * smoothstep(0.18, 0.68, nRidge);
    float totalAO   = geomCreviceAO * contactAO * crackAO;

    // 5. ROUGHNESS SEPARATION (wet bare stone highlights vs matte moss & sandy collar)
    float ridgePolish = smoothstep(0.40, 0.82, nRidge) * (1.0 - algaePatch) * (1.0 - sandCollar);
    float roughness = clamp(0.74 - 0.46 * ridgePolish + 0.22 * algaePatch + 0.20 * sandCollar, 0.24, 0.96);
    float specPower = mix(84.0, 8.0, roughness);
    float specStrength = (1.0 - roughness) * 0.50 * (1.0 - algaePatch * 0.90) * (1.0 - sandCollar * 0.88);

    float nDotL = max(dot(Nf, sunD), 0.0);
    vec3 H = normalize(sunD + V);
    float wetSpec = pow(max(dot(Nf, H), 0.0), specPower) * specStrength;

    vec3 ambCool = vec3(0.12, 0.38, 0.46);
    vec3 sunWarm = vec3(1.16, 1.02, 0.74);
    vec3 lit = baseCol * (ambCool * 0.88 + sunWarm * nDotL * 1.04) * totalAO;
    lit += vec3(0.95, 0.97, 0.88) * wetSpec * totalAO;

    // 6. RAZOR-CRISP WARM GOLDEN CAUSTICS DRAPING ACROSS BOTH LEFT & RIGHT BOULDER CROWNS!
    if (causticsEnabled > 0.5) {
        vec3 Ncaust = normalize(mix(N, Nf, 0.12));
        float caust = uwSampleCaustics(worldPos, Ncaust, time);
        float topMask = smoothstep(-0.08, 0.55, N.y);
        lit += vec3(1.95, 1.42, 0.38) * caust * (0.35 + 0.90 * topMask) * 1.25 * (0.60 + 0.40 * contactAO) * (1.0 - algaePatch * 0.22);
    }

    lit = uwSoftHighlight(lit, 1.44);
    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}
