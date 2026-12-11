// Shared procedural underwater library for PICO Spatial V2.0
// Zero uniforms, pure GLSL ES 3.0 compatible math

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

// Global sun direction matching reference image (dramatic upper-left shafts)
vec3 uwSunDir() {
    return normalize(vec3(-0.62, 0.72, -0.32));
}

// Unified view-dependent ocean background / in-scattering color (zero seams!)
// Matches palette: Deep #062D38, Mid #073A4A -> #176E80, Shallow #429EAD, Highlight #9EE4E5
vec3 uwWaterScatterColor(vec3 viewDir) {
    vec3 rd = normalize(viewDir);
    vec3 sunD = uwSunDir();

    // Vertical depth gradient: deep abyssal teal below, rich emerald-teal mid, luminous shallow above
    float up = clamp(rd.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 colDeep = vec3(0.012, 0.088, 0.125);      // #062D38 -> #073A4A
    vec3 colMid  = vec3(0.028, 0.185, 0.240);      // #176E80
    vec3 colShal = vec3(0.085, 0.390, 0.455);      // #429EAD

    vec3 baseCol = mix(colDeep, colMid, smoothstep(0.18, 0.54, up));
    baseCol = mix(baseCol, colShal, smoothstep(0.48, 0.90, up));

    // Warm sunlit aqua-emerald forward scatter cone from upper-left sun
    float sunDot = max(dot(rd, sunD), 0.0);
    float sunHalo = pow(sunDot, 2.6) * 0.34 + pow(sunDot, 9.0) * 0.28;
    vec3 sunTint = vec3(0.38, 0.80, 0.78);

    return baseCol + sunTint * sunHalo;
}

// Unified RGB exponential water medium (Section 03):
// T(d) = exp(-sigma * d), red attenuates much faster than green/blue.
// Guarantees smooth 100% convergence into WaterScatterColor before far radius (23.5m) -> ZERO horizon seam!
vec3 uwApplyWaterMedium(vec3 objColor, vec3 worldPos, vec3 camPos) {
    vec3 v = worldPos - camPos;
    float d = length(v);
    vec3 rd = v / max(d, 0.0001);

    // Crystal-clear foreground onset (keeps near sand & golden fish warm!) + Beer-Lambert absorption
    float dEff = max(0.0, d - 2.8);
    vec3 sigma = vec3(0.145, 0.068, 0.054);
    vec3 T = exp(-sigma * dEff);

    // Smooth boundary convergence from 13m -> 22.5m so seabed & ocean edges vanish 100% into sky dome
    float edgeFade = 1.0 - smoothstep(13.0, 22.5, d);
    T *= edgeFade;

    vec3 scatter = uwWaterScatterColor(rd);
    return objColor * T + scatter * (1.0 - T);
}

// Analytical Voronoi edge-ridge cell distance for sharp, organic caustics
float uwVoronoiCaustic(vec2 p, float t) {
    vec2 n = floor(p);
    vec2 f = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = uwHash22(n + g);
            // Smooth orbital cell drift so filaments merge & split organically
            o = 0.5 + 0.42 * sin(t * 0.75 + 6.2831 * o);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < d1) {
                d2 = d1;
                d1 = d;
            } else if (d < d2) {
                d2 = d;
            }
        }
    }
    float edge = sqrt(d2) - sqrt(d1);
    float sharp = exp(-edge * 7.5);
    float halo  = exp(-edge * 2.4) * 0.18;
    return clamp(sharp + halo, 0.0, 1.0);
}

// Unified World-Space Domain-Warped Dual-Layer Procedural Caustics (Section 03)
float uwSampleCaustics(vec3 worldPos, vec3 normal, float time) {
    vec3 sunD = uwSunDir();
    float waterY = 4.35;
    float depth = max(0.0, waterY - worldPos.y);

    // Project along sun ray direction onto water surface plane
    vec2 proj = worldPos.xz - (worldPos.y - waterY) * (sunD.xz / max(sunD.y, 0.25));

    // Domain warping for natural pinching & dispersion
    vec2 warp = vec2(
        uwNoise2D(proj * 0.42 + vec2(time * 0.14, -time * 0.09)),
        uwNoise2D(proj * 0.42 + vec2(-time * 0.11, time * 0.13) + 19.3)
    ) - 0.5;
    vec2 pWarped = proj + warp * 0.55;

    // Two layers at different scales, speeds & directions
    float c1 = uwVoronoiCaustic(pWarped * 0.88 + vec2(time * 0.10, time * 0.07), time * 0.95);
    float c2 = uwVoronoiCaustic(pWarped * 1.32 + vec2(-time * 0.08, time * 0.11) + 7.4, time * 1.20);

    // Multiplicative + additive interference gives dynamic line thickness & hotspots
    float caustic = c1 * 0.58 + c2 * 0.42 + c1 * c2 * 0.85;
    caustic = pow(clamp(caustic, 0.0, 1.35), 1.35);

    // Normal & depth attenuation
    float nDotS = smoothstep(-0.08, 0.72, dot(normalize(normal), sunD));
    float depthAtten = exp(-depth * 0.11);
    return caustic * nDotS * depthAtten;
}

// Unified 3D Ocean Current Flow Field (used by Seagrass & Jellyfish)
vec3 uwSampleFlowField(vec3 worldPos, float time) {
    // Primary slow current gently pushing right-forward (+X, +0.25Z)
    float w1 = sin(time * 0.95 + worldPos.x * 0.55 + worldPos.z * 0.38);
    float w2 = cos(time * 0.68 - worldPos.x * 0.32 + worldPos.z * 0.62);
    float turb = uwNoise2D(worldPos.xz * 0.35 + vec2(time * 0.22, time * 0.12)) - 0.5;
    float fx = 0.28 + 0.55 * w1 + 0.35 * turb;
    float fz = 0.12 + 0.42 * w2 - 0.25 * turb;
    float fy = 0.06 * sin(time * 1.1 + worldPos.x * 0.7);
    return vec3(fx, fy, fz);
}

// 3-Layer Gerstner Wave Evaluation for Ocean Surface (Section 03)
void uwEvalGerstner(vec2 xz, float time, out vec3 disp, out vec3 surfNormal) {
    disp = vec3(0.0);
    vec3 tangentX = vec3(1.0, 0.0, 0.0);
    vec3 tangentZ = vec3(0.0, 0.0, 1.0);

    // Wave 1: Large slow swell
    {
        vec2 d = normalize(vec2(0.84, 0.54));
        float k = 6.28318 / 6.2;
        float a = 0.14;
        float q = 0.42;
        float f = k * dot(d, xz) - time * 1.25;
        float c = cos(f);
        float s = sin(f);
        disp += vec3(d.x * q * a * c, a * s, d.y * q * a * c);
        tangentX += vec3(-d.x * d.x * q * k * a * s, d.x * k * a * c, -d.x * d.y * q * k * a * s);
        tangentZ += vec3(-d.x * d.y * q * k * a * s, d.y * k * a * c, -d.y * d.y * q * k * a * s);
    }
    // Wave 2: Medium directional wave
    {
        vec2 d = normalize(vec2(-0.45, 0.89));
        float k = 6.28318 / 3.1;
        float a = 0.075;
        float q = 0.38;
        float f = k * dot(d, xz) - time * 1.75 + 1.3;
        float c = cos(f);
        float s = sin(f);
        disp += vec3(d.x * q * a * c, a * s, d.y * q * a * c);
        tangentX += vec3(-d.x * d.x * q * k * a * s, d.x * k * a * c, -d.x * d.y * q * k * a * s);
        tangentZ += vec3(-d.x * d.y * q * k * a * s, d.y * k * a * c, -d.y * d.y * q * k * a * s);
    }
    // Wave 3: Small high-frequency chop
    {
        vec2 d = normalize(vec2(0.32, -0.95));
        float k = 6.28318 / 1.45;
        float a = 0.032;
        float q = 0.30;
        float f = k * dot(d, xz) - time * 2.45 + 2.7;
        float c = cos(f);
        float s = sin(f);
        disp += vec3(d.x * q * a * c, a * s, d.y * q * a * c);
        tangentX += vec3(-d.x * d.x * q * k * a * s, d.x * k * a * c, -d.x * d.y * q * k * a * s);
        tangentZ += vec3(-d.x * d.y * q * k * a * s, d.y * k * a * c, -d.y * d.y * q * k * a * s);
    }

    // Upward normal of water surface (flipped downward when viewed from below)
    surfNormal = normalize(cross(tangentZ, tangentX));
}
