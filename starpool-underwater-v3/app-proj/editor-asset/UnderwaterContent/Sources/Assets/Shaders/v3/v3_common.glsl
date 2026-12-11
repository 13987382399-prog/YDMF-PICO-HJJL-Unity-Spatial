// =============================================================================
// Underwater World V3.2 — Shared Procedural GLSL Library
// Polish from Round-2 Visual QA:
//   - Tighter, crisper caustic filament nodes (no soft pale ivory node bloom!)
//   - Rich warm honey-gold caustic chroma contrasting cleanly against cool cyan water!
// =============================================================================

float uwHash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 uwHash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float uwHash13(vec3 p3) {
    p3 = fract(p3 * 0.1031);
    p3 += dot(p3, p3.zyx + 31.32);
    return fract((p3.x + p3.y) * p3.z);
}

float uwNoise2D(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = uwHash12(i);
    float b = uwHash12(i + vec2(1.0, 0.0));
    float c = uwHash12(i + vec2(0.0, 1.0));
    float d = uwHash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float uwNoise3D(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float n000 = uwHash13(i + vec3(0.0, 0.0, 0.0));
    float n100 = uwHash13(i + vec3(1.0, 0.0, 0.0));
    float n010 = uwHash13(i + vec3(0.0, 1.0, 0.0));
    float n110 = uwHash13(i + vec3(1.0, 1.0, 0.0));
    float n001 = uwHash13(i + vec3(0.0, 0.0, 1.0));
    float n101 = uwHash13(i + vec3(1.0, 0.0, 1.0));
    float n011 = uwHash13(i + vec3(0.0, 1.0, 1.0));
    float n111 = uwHash13(i + vec3(1.0, 1.0, 1.0));
    float nx00 = mix(n000, n100, u.x);
    float nx10 = mix(n010, n110, u.x);
    float nx01 = mix(n001, n101, u.x);
    float nx11 = mix(n011, n111, u.x);
    float nxy0 = mix(nx00, nx10, u.y);
    float nxy1 = mix(nx01, nx11, u.y);
    return mix(nxy0, nxy1, u.z);
}

float uwFbm2D(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += a * uwNoise2D(p);
        p = rot * p * 2.03 + vec2(17.1, 31.7);
        a *= 0.5;
    }
    return v;
}

float uwFbm3D(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * uwNoise3D(p);
        p = p * 2.05 + vec3(13.3, 27.1, 19.7);
        a *= 0.5;
    }
    return v;
}

float uwRidged3D(vec3 p) {
    float v = 0.0;
    float a = 0.55;
    for (int i = 0; i < 3; i++) {
        float n = 1.0 - abs(uwNoise3D(p) * 2.0 - 1.0);
        v += a * n * n;
        p = p * 2.12 + vec3(9.1, 21.7, 14.3);
        a *= 0.48;
    }
    return v;
}

vec3 uwSunDir() {
    return normalize(vec3(-0.52, 0.80, -0.30));
}

vec3 uwWaterScatterColor(vec3 viewDir) {
    vec3 rd = normalize(viewDir);
    vec3 sunD = uwSunDir();

    float up = clamp(rd.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 colDeep = vec3(0.010, 0.095, 0.145);
    vec3 colMid  = vec3(0.024, 0.220, 0.292);
    vec3 colShal = vec3(0.068, 0.405, 0.488);

    vec3 baseCol = mix(colDeep, colMid, smoothstep(0.18, 0.54, up));
    baseCol = mix(baseCol, colShal, smoothstep(0.48, 0.92, up));

    float sunDot = max(dot(rd, sunD), 0.0);
    float sunHalo = pow(sunDot, 2.8) * 0.25 + pow(sunDot, 10.0) * 0.22;
    vec3 sunTint = vec3(0.32, 0.78, 0.80);

    return baseCol + sunTint * sunHalo;
}

vec3 uwApplyWaterMedium(vec3 objColor, vec3 worldPos, vec3 camPos) {
    vec3 v = worldPos - camPos;
    float d = length(v);
    vec3 rd = v / max(d, 0.0001);

    float dEff = max(0.0, d - 2.4);
    vec3 sigma = vec3(0.140, 0.060, 0.047);
    vec3 T = exp(-sigma * dEff);

    float edgeFade = 1.0 - smoothstep(13.5, 23.5, d);
    T *= edgeFade;

    vec3 scatter = uwWaterScatterColor(rd);
    return objColor * T + scatter * (1.0 - T);
}

vec3 uwSoftHighlight(vec3 c, float knee) {
    return (c * (knee + c * 0.22)) / (knee + c);
}

// =============================================================================
// TASK 04 (V3.2) — Razor-Crisp Slender Organic Caustic Filaments (Tight Nodes!)
// =============================================================================
float uwCurvedCausticLayer(vec2 p, float t) {
    vec2 w1 = vec2(
        uwFbm2D(p * 0.55 + vec2(t * 0.14, -t * 0.11)),
        uwFbm2D(p * 0.55 + vec2(-t * 0.12, t * 0.15) + vec2(13.7, 29.1))
    ) - 0.5;
    vec2 q = p + w1 * 2.15;

    vec2 w2 = vec2(
        sin(q.y * 1.45 + t * 0.85),
        cos(q.x * 1.35 - t * 0.78)
    ) * 0.36;
    q += w2;

    float dA = abs(sin(q.x) + cos(q.y));
    float dB = abs(sin(q.x * 0.78 - q.y * 0.62 + 1.3 + t * 0.35) + cos(q.x * 0.62 + q.y * 0.78 - t * 0.28));

    // Tight high-exponent exponential ridges -> crisp slender strands, ZERO wide pale node smudges!
    float strandA = exp(-dA * 10.5);
    float strandB = exp(-dB * 11.2);
    float cusp = pow(strandA * strandB, 0.85) * 0.95;
    return clamp(strandA * 0.78 + strandB * 0.60 + cusp, 0.0, 1.55);
}

float uwSampleCaustics(vec3 worldPos, vec3 normal, float time) {
    vec3 sunD = uwSunDir();
    float waterY = 4.35;
    float depth = max(0.0, waterY - worldPos.y);

    vec2 proj = worldPos.xz - (worldPos.y - waterY) * (sunD.xz / max(sunD.y, 0.25));

    mat2 rot1 = mat2(0.88, 0.47, -0.47, 0.88);
    vec2 pPrimary = rot1 * (proj * vec2(2.45, 1.95)) + vec2(time * 0.22, time * 0.14);
    vec2 pDetail  = (proj * vec2(4.00, 3.45)) + vec2(-time * 0.18, time * 0.24) + vec2(7.2, 4.9);

    float c1 = uwCurvedCausticLayer(pPrimary, time * 0.95);
    float c2 = uwCurvedCausticLayer(pDetail, time * 1.25 + 3.1);

    float caustic = c1 * 0.78 + c2 * 0.36 + c1 * c2 * 0.35;
    caustic = pow(clamp(caustic, 0.0, 1.65), 1.42);

    float nDotS = smoothstep(-0.02, 0.62, dot(normalize(normal), sunD));
    float depthAtten = exp(-depth * 0.085);
    return caustic * nDotS * depthAtten;
}

vec3 uwSampleFlowField(vec3 worldPos, float time) {
    float w1 = sin(time * 1.15 + worldPos.x * 0.55 + worldPos.z * 0.38);
    float w2 = cos(time * 0.82 - worldPos.x * 0.32 + worldPos.z * 0.60);
    float turb = uwNoise2D(worldPos.xz * 0.34 + vec2(time * 0.24, time * 0.14)) - 0.5;
    float fx = 0.32 + 0.65 * w1 + 0.34 * turb;
    float fz = 0.12 + 0.48 * w2 - 0.26 * turb;
    float fy = 0.06 * sin(time * 1.25 + worldPos.x * 0.65);
    return vec3(fx, fy, fz);
}
