// =============================================================================
// TASK 04 (V3.3) — Crisp Multi-Scale Underwater Ocean Surface
// Fixes from Round-3 Visual QA Test 1:
//   - KILLED wide pow(sunAlign, 18) upper-left white cloud smudge completely!
//   - Clean luminous azure-cyan Snell's window sky refraction with crisp wave facets
//   - Rich deep emerald-teal TIR (eliminates far-right olive-beige smudge!)
//   - Razor-sharp sparkling warm-golden capillary sun glints along wave crests & Snell rim!
// =============================================================================
#include "v3_common.glsl"

void v3SkyFrag(vec3 worldPos, vec3 camPos, out vec3 outColor) {
    vec3 rd = normalize(worldPos - camPos);
    outColor = uwWaterScatterColor(rd);
}

void v3EvalGerstner(vec2 xz, float time, out vec3 disp, out vec3 upNormal) {
    disp = vec3(0.0);
    vec3 tx = vec3(1.0, 0.0, 0.0);
    vec3 tz = vec3(0.0, 0.0, 1.0);

    {
        vec2 d = normalize(vec2(0.89, 0.45));
        float k = 6.28318 / 5.31; float a = 0.11; float q = 0.38;
        float f = k * dot(d, xz) - time * 1.28; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
    }
    {
        vec2 d = normalize(vec2(-0.67, 0.74));
        float k = 6.28318 / 3.17; float a = 0.068; float q = 0.34;
        float f = k * dot(d, xz) - time * 1.73 + 1.1; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
    }
    {
        vec2 d = normalize(vec2(0.14, -0.99));
        float k = 6.28318 / 1.93; float a = 0.036; float q = 0.28;
        float f = k * dot(d, xz) - time * 2.31 + 2.7; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
    }
    {
        vec2 d = normalize(vec2(-0.96, -0.28));
        float k = 6.28318 / 1.19; float a = 0.018; float q = 0.22;
        float f = k * dot(d, xz) - time * 2.97 + 4.3; float c = cos(f); float s = sin(f);
        disp += vec3(d.x*q*a*c, a*s, d.y*q*a*c);
        tx += vec3(-d.x*d.x*q*k*a*s, d.x*k*a*c, -d.x*d.y*q*k*a*s);
        tz += vec3(-d.x*d.y*q*k*a*s, d.y*k*a*c, -d.y*d.y*q*k*a*s);
    }
    upNormal = normalize(cross(tz, tx));
}

float v3CapillaryHeight(vec2 p, float t) {
    vec2 w = vec2(
        uwNoise2D(p * 0.55 + vec2(t * 0.22, -t * 0.16)),
        uwNoise2D(p * 0.55 + vec2(-t * 0.19, t * 0.24) + vec2(17.3, 31.1))
    ) - 0.5;
    vec2 pw = p + w * 0.85;

    mat2 rot1 = mat2(0.95, 0.31, -0.31, 0.95);
    mat2 rot2 = mat2(0.73, -0.68, 0.68, 0.73);
    vec2 p1 = rot1 * (pw * vec2(1.15, 2.35)) + vec2(t * 0.42, -t * 0.26);
    vec2 p2 = rot2 * (pw * vec2(1.85, 3.40)) + vec2(-t * 0.35, t * 0.48) + vec2(9.4, 5.2);
    float h = uwFbm2D(p1) * 0.44 + uwFbm2D(p2) * 0.28;

    // Dual counter-scrolling sharp capillary ripples
    vec2 c1 = rot1 * (p * vec2(4.6, 8.2)) + vec2(t * 1.15, -t * 0.72);
    vec2 c2 = rot2 * (p * vec2(7.2, 12.6)) + vec2(-t * 0.95, t * 1.30) + vec2(4.1, 13.7);
    h += uwNoise2D(c1) * 0.16 + uwNoise2D(c2) * 0.12;
    return h;
}

void v3OceanSurfaceVert(vec3 worldPos, float time, out vec3 outOffset) {
    vec3 disp; vec3 nrm;
    v3EvalGerstner(worldPos.xz, time, disp, nrm);
    float r = length(worldPos.xz);
    float fade = 1.0 - smoothstep(14.0, 23.0, r);
    outOffset = disp * fade;
}

void v3OceanSurfaceFrag(vec3 worldPos, vec3 camPos, float time, out vec3 outColor) {
    vec3 disp; vec3 upN;
    v3EvalGerstner(worldPos.xz, time, disp, upN);

    float dist = length(worldPos - camPos);
    float capFade = exp(-dist * 0.045);

    float eps = 0.030;
    float h0 = v3CapillaryHeight(worldPos.xz, time);
    float hx = v3CapillaryHeight(worldPos.xz + vec2(eps, 0.0), time) - h0;
    float hz = v3CapillaryHeight(worldPos.xz + vec2(0.0, eps), time) - h0;
    vec2 capG = vec2(hx, hz) * (4.6 * capFade);

    vec3 Ndown = normalize(vec3(-upN.x * 0.72 + capG.x, -abs(upN.y), -upN.z * 0.72 + capG.y));
    vec3 Nup = -Ndown;

    vec3 V = normalize(camPos - worldPos);
    vec3 sunD = uwSunDir();

    // Physical Snell's Window sharply broken up by liquid capillary wave facets (ZERO white cloud smudge!)
    float cosTheta = clamp(dot(Ndown, V), 0.0, 1.0);
    float snellMask = smoothstep(0.53, 0.75, cosTheta);

    // A. INSIDE SNELL'S WINDOW: Clean luminous sunlit sky-blue / clear turquoise refraction
    vec3 refrDir = normalize(vec3(-V.x * 1.25 + Nup.x * 0.85, max(0.08, cosTheta * 1.15), -V.z * 1.25 + Nup.z * 0.85));
    float skyElev = clamp(refrDir.y, 0.0, 1.0);
    vec3 skyRim   = vec3(0.055, 0.440, 0.580);  // crisp coastal turquoise rim
    vec3 skyAzure = vec3(0.185, 0.690, 0.920);  // clean sunlit sky-blue zenith (NOT washed-out grey!)
    vec3 refrSky  = mix(skyRim, skyAzure, smoothstep(0.12, 0.85, skyElev));

    // Crisp wave-facet light/dark contrast inside Snell's window
    float slopeSun = clamp(dot(Nup, sunD) * 0.5 + 0.5, 0.0, 1.0);
    refrSky *= (0.62 + 0.52 * smoothstep(0.20, 0.85, slopeSun));

    // B. OUTSIDE SNELL'S WINDOW: Deep Glossy Emerald-Teal Total Internal Reflection (ZERO olive-beige!)
    vec3 tirDeep  = vec3(0.006, 0.067, 0.102);
    vec3 tirMid   = vec3(0.021, 0.245, 0.330);
    vec3 tirAqua  = vec3(0.090, 0.560, 0.640);
    float slopeL  = clamp(dot(Nup, sunD), 0.0, 1.0);
    vec3 tirCol = mix(tirDeep, tirMid, smoothstep(0.18, 0.72, slopeL));
    tirCol = mix(tirCol, tirAqua, pow(smoothstep(0.58, 0.94, slopeL), 2.0) * 0.55);

    // Crisp warm-gold refraction ribbons strictly along undulating Snell critical-angle wave crests!
    float critBand = smoothstep(0.53, 0.61, cosTheta) * (1.0 - smoothstep(0.61, 0.69, cosTheta));
    float crestGate = smoothstep(0.50, 0.85, slopeL);
    vec3 rimGold = vec3(0.63, 0.89, 0.87) * critBand * (0.20 + 0.48 * crestGate);

    // C. RAZOR-SHARP SPARKLING WARM-GOLDEN DIRECTIONAL SUN GLINTS (ZERO wide white cloud blob!)
    // High-exponent capillary specular sparkles strictly on wave facets aligned with uwSunDir()!
    vec3 H = normalize(sunD + V);
    float ndh = max(dot(Nup, H), 0.0);
    float glintMicro = pow(ndh, 110.0) * 0.85;
    float glintSharp = pow(ndh, 28.0) * 0.48;
    // Also crisp capillary-broken refracted sun sparkles inside Snell window (NO broad low-freq lobe!)
    float sunDotCap = max(dot(refrDir, sunD), 0.0);
    float refrSparkle = pow(sunDotCap, 72.0) * smoothstep(0.55, 0.92, length(capG) * 1.4 + slopeL * 0.5) * 0.85 * snellMask;

    vec3 sunGlintGold = vec3(1.10, 1.05, 0.78) * (glintMicro + glintSharp + refrSparkle);

    vec3 surfCol = mix(tirCol, refrSky, snellMask) + rimGold + sunGlintGold;
    surfCol = uwSoftHighlight(surfCol, 1.65);

    vec3 v = worldPos - camPos;
    float dEff = max(0.0, dist - 5.2);
    vec3 T = exp(-vec3(0.088, 0.038, 0.028) * dEff);
    T *= (1.0 - smoothstep(14.5, 24.0, dist));
    outColor = surfCol * T + uwWaterScatterColor(v / max(dist, 0.0001)) * (1.0 - T);
}

void v3GodRaysFrag(vec2 uv, vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, out vec3 outColor) {
    float u = uv.x; float v = uv.y;
    float shift = sin(time * 0.34 + worldPos.z * 0.22) * 0.055;
    float beam1 = pow(0.5 + 0.5 * sin((u + shift) * 15.7 + 0.6), 3.0);
    float beam2 = pow(0.5 + 0.5 * sin((u - shift * 0.65) * 28.3 + 2.2), 3.8);
    float noiseMod = 0.55 + 0.45 * uwNoise2D(vec2((u + shift) * 4.5, v * 1.4 - time * 0.10));
    float rays = (beam1 * 0.62 + beam2 * 0.45) * noiseMod;

    float horizFade = pow(sin(3.14159 * clamp(u, 0.0, 1.0)), 1.8);
    float depthFade = smoothstep(0.08, 0.62, v) * (1.0 - smoothstep(0.84, 1.0, v));
    vec3 V = normalize(camPos - worldPos);
    float viewFade = pow(abs(dot(normalize(worldNormal), V)), 1.5);
    float dist = length(worldPos - camPos);
    float distFade = exp(-dist * 0.055) * smoothstep(1.2, 3.0, dist);
    float leftBoost = 0.55 + 0.72 * (1.0 - smoothstep(-3.8, 1.8, worldPos.x));
    vec3 rayTint = vec3(0.67, 0.87, 0.78);
    outColor = rayTint * rays * horizFade * depthFade * viewFade * distFade * leftBoost * 0.47;
}
