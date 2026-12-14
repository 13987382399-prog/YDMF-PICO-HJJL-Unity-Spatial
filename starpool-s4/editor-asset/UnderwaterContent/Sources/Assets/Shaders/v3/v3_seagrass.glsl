// =============================================================================
// TASK 02 (V3.1) — Bézier Ribbon Seagrass / Kelp Shader
// CRITICAL FIX from Visual QA Test 4 + Filament Vertex UV Inspection:
//   - In PICO Filament `materialVertex`, `material.uv0.y` is UNFLIPPED glTF V
//     (1.0 at root, 0.0 at tip!). Using `h = clamp(1.0 - uv0.y, 0.0, 1.0)` locks
//     the root 100% into the sand and drives lush, unmistakable FlowField wave
//     propagation along the ribbon from base to sweeping tip!
//   - Boosted concave cross-section normal shading, backlit golden-lime SSS glow,
//     and deep dark root contact AO where blades emerge from sand!
// =============================================================================
#include "v3_common.glsl"

void v3SeagrassVert(vec2 uv0, vec2 uv1, vec3 worldPos, float time, out vec3 outOffset) {
    // CRITICAL: Filament materialVertex receives raw glTF UV0.y (1.0 at root -> 0.0 at tip)!
    float h = clamp(1.0 - uv0.y, 0.0, 1.0);
    float bladeSeed = uv1.x;
    float lenScale = max(0.45, 1.0 - uv1.y); // uv1.y is also unflipped glTF V

    // Root strictly locked at h == 0; progressive flexible bending toward tip!
    float bendW = pow(h, 1.85);

    // Unified 3D Flow Field with traveling wave phase lag from root -> tip!
    vec3 flow = uwSampleFlowField(worldPos, time - h * 0.85);
    // Individual organic ribbon ripple harmonic coupled to sea current
    float wavePhase = time * 2.25 + worldPos.x * 1.4 + worldPos.z * 1.2 + bladeSeed * 6.283 - h * 3.8;
    float flutterX = sin(wavePhase) * 0.11;
    float flutterZ = cos(wavePhase * 0.85 + 0.7) * 0.085;

    float amp = 0.28 + 0.16 * lenScale;
    float dx = (flow.x * amp + flutterX) * bendW;
    float dz = (flow.z * (amp * 0.82) + flutterZ) * bendW;

    // Arc-length preservation drop so bending ribbons arch organically instead of stretching
    float dy = -0.34 * (dx * dx + dz * dz) / max(0.45, lenScale * 1.3);

    outOffset = vec3(dx, dy, dz);
}

void v3SeagrassFrag(
    vec2 uv0,
    vec2 uv1,
    vec3 worldPos,
    vec3 worldNormal,
    vec3 camPos,
    float time,
    float causticsEnabled,
    out vec3 outColor
) {
    // In fragment shader, getTextureCoordinate0() already flips V -> uv0.y == 0 at root, 1 at tip!
    float u = clamp(uv0.x, 0.0, 1.0);
    float h = clamp(uv0.y, 0.0, 1.0);
    float bladeSeed = uv1.x;

    vec3 sunD = uwSunDir();
    vec3 V = normalize(camPos - worldPos);
    vec3 N = normalize(worldNormal);

    float frontFace = dot(N, V) >= 0.0 ? 1.0 : -1.0;
    vec3 Nf = N * frontFace;

    // Longitudinal vascular leaf veins + concave cross-section normal curvature + central midrib
    float uCenter = abs(u * 2.0 - 1.0);
    float midrib = exp(-pow(uCenter * 6.0, 2.0));
    float veinWave = sin(u * 3.14159 * 14.0);
    float veinDeriv = cos(u * 3.14159 * 14.0);

    vec3 tangentHint = normalize(cross(Nf, vec3(0.0, 1.0, 0.02)));
    vec3 Nrib = normalize(Nf + tangentHint * (veinDeriv * 0.16 + (u - 0.5) * 0.32));

    // Lush translucent sunlit underwater kelp/seagrass palette (matching 02-入水初见.png!)
    vec3 colRoot = vec3(0.045, 0.165, 0.065);
    vec3 colMid  = mix(vec3(0.140, 0.440, 0.125), vec3(0.220, 0.510, 0.145), bladeSeed);
    vec3 colTip  = mix(vec3(0.560, 0.740, 0.175), vec3(0.680, 0.800, 0.225), bladeSeed);

    vec3 albedo = mix(colRoot, colMid, smoothstep(0.06, 0.42, h));
    albedo = mix(albedo, colTip, smoothstep(0.42, 0.92, h));

    albedo *= (0.90 + 0.10 * veinWave);
    albedo = mix(albedo, albedo * vec3(1.20, 1.24, 0.94), midrib * 0.36);

    float wrapDiff = clamp((dot(Nrib, sunD) + 0.48) / 1.48, 0.0, 1.0);
    float sideBalance = frontFace > 0.0 ? 1.0 : 0.88;

    vec3 ambCool = vec3(0.10, 0.36, 0.38);
    vec3 sunWarm = vec3(1.22, 1.12, 0.76);
    vec3 lit = albedo * (ambCool * (0.45 + 0.55 * h) + sunWarm * wrapDiff * 0.98) * sideBalance;

    // Vivid Backlit Subsurface Scattering (sunlit glowing translucent chartreuse-gold edges & upper ribbon!)
    float backDot = pow(clamp(dot(-V, sunD), 0.0, 1.0), 2.0);
    float topTrans = max(dot(sunD, vec3(0.0, 1.0, 0.0)), 0.0) * 0.55;
    float thinness = (0.38 + 0.62 * h) * (0.72 + 0.58 * uCenter) * (1.0 - 0.28 * midrib);
    vec3 sssCol = vec3(0.72, 0.92, 0.20);
    lit += sssCol * (backDot * 1.15 + topTrans) * thinness * 0.76;

    // Crisp wet waxy leaf specular along curved twisted ribbon facets
    vec3 H = normalize(sunD + V);
    float leafSpec = pow(max(dot(Nrib, H), 0.0), 30.0) * 0.26 * (0.35 + 0.65 * h);
    lit += vec3(0.92, 0.98, 0.72) * leafSpec;

    // Soft backlit edge rim glow
    float rim = pow(1.0 - abs(dot(Nrib, V)), 2.6);
    lit += vec3(0.48, 0.78, 0.32) * rim * 0.30 * (0.30 + 0.70 * h);

    if (causticsEnabled > 0.5) {
        float caust = uwSampleCaustics(worldPos, Nrib, time);
        lit += vec3(1.18, 1.12, 0.48) * caust * 0.42 * smoothstep(0.14, 0.86, h);
    }

    // Deep grounded sand-root contact AO so blades emerge organically from sand shadow!
    float rootAO = 0.24 + 0.76 * smoothstep(0.02, 0.28, h);
    lit *= rootAO;

    lit = uwSoftHighlight(lit, 1.32);
    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}
