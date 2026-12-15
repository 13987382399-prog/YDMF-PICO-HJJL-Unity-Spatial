// =============================================================================
// Sea03 V15 Living Ocean — Scientifically Grounded Marine Botany Shaders
//   - tagS 5.x: Soft-bottom clonal seagrass meadow (olive-emerald)
//   - tagS 6.x: Tiered staghorn coral guilds (warm muted reef terracotta)
//   - tagS 7.x: Cross-current deep drop-off sea fan (red-attenuated burgundy)
//   - tagS 8.x: Rock-holdfast kelp groves (fucoxanthin deep golden-brown / olive-umber)
// =============================================================================
#include "v3_common.glsl"

void v3SeagrassVert(vec2 uv0, vec2 uv1, vec3 worldPos, float time, out vec3 outOffset) {
    float tagS = uv1.y < -0.5 ? 1.0 - uv1.y : uv1.y;

    // Soft-bottom fine-ribbon seagrass meadow beds (tagS 5.0..5.86)
    if (tagS > 4.95 && tagS < 5.95) {
        float h = clamp((tagS - 5.0) / 0.86, 0.0, 1.0);
        float w = h * h;
        float surge = sin(time * 0.88 - h * 1.85 + worldPos.x * 0.75 + worldPos.z * 0.62);
        float crossWave = cos(time * 0.68 - h * 1.35 + worldPos.z * 0.85);
        outOffset = vec3(0.05413 * (0.45 + 0.55 * surge) * w, -0.014 * w * abs(surge), 0.024 * crossWave * w);
        return;
    }

    // Tiered staghorn coral (tagS 6.0..6.86): rigid calcareous skeleton
    if (tagS >= 5.95 && tagS < 6.95) {
        outOffset = vec3(0.0);
        return;
    }

    // Cross-current drop-off sea fan (tagS 7.0..7.86)
    if (tagS >= 6.95 && tagS < 7.95) {
        float h = clamp((tagS - 7.0) / 0.86, 0.0, 1.0);
        float w = pow(h, 1.65);
        float sw = sin(time * 1.08 + worldPos.x * 0.82 + worldPos.z * 0.64 - h * 1.40);
        outOffset = vec3(0.04819 * sw * w, -0.006 * w, 0.028 * cos(time * 0.89 + worldPos.z) * w);
        return;
    }

    // Rock-holdfast kelp groves (tagS 8.0..8.86)
    if (tagS >= 7.95 && tagS < 8.95) {
        float h = clamp((tagS - 8.0) / 0.86, 0.0, 1.0);
        float w = h * h;
        float ph = time * 0.92 - h * 2.35 + worldPos.x * 0.62 + worldPos.z * 0.45;
        float ph2 = time * 1.42 - h * 3.05 + worldPos.z * 0.92;
        outOffset = vec3(
            0.14517 * sin(ph) * w + 0.030 * cos(ph2) * w,
            -0.024 * w * (0.5 + 0.5 * sin(ph)),
            0.075 * cos(ph * 0.84 + 0.6) * w
        );
        return;
    }

    // Existing refuge/fan/seahorse meshes (2.0..4.95)
    if (uv1.y > 1.5) {
        float a = clamp(fract(uv1.y) * 1.05263, 0.0, 1.0);
        float pulse = sin(1.52 * time + 0.18);
        float sway = sin(time * 1.21 + 0.24 * worldPos.z);
        if (uv1.y < 2.99) {
            outOffset = vec3(0.056 * pulse, -0.007 * pulse, 0.022 * sway) * a * a;
        } else if (uv1.y < 3.99) {
            outOffset = vec3(0.015 * sway, -0.007 * sway, 0.032 * sin(1.04 * time + 0.65 * worldPos.z)) * a * a;
        } else {
            float anchor = 0.52292895;
            outOffset = vec3(0.056 * pulse, -0.007 * pulse, 0.022 * sin(1.21 * time + 0.85198686)) * anchor;
            outOffset += vec3(0.009 * sin(1.54 * time), 0.002 * sin(1.31 * time), 0.005 * sway) * a * a;
        }
        return;
    }

    // Legacy s03_eelgrass.glb
    float t = time * 0.79 - uv0.y * 1.8 + uv1.x * 3.0;
    float w = s3Sq(1.0 - uv0.y);
    outOffset = vec3(0.048 * sin(t), -0.013 * sin(t), 0.025 * cos(t * 0.8)) * w;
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
    vec3 n = normalize(worldNormal);
    float tagS = uv1.y < -0.5 ? 1.0 - uv1.y : uv1.y;
    float gS = uv1.y < -0.5 ? 1.0 - uv0.y : uv0.y;

    if (tagS > 4.95) {
        vec3 V = normalize(camPos - worldPos);
        vec3 l = uwSunDir();
        if (dot(n, V) < 0.0) n = -n;
        float h = clamp(fract(tagS) * 1.16279, 0.0, 1.0);
        float focusSharp = s3FocusSharp(worldPos, camPos);
        float edge = pow(1.0 - clamp(dot(n, V), 0.0, 1.0), 2.2) * mix(0.48, 1.0, focusSharp);
        float key = max(0.0, dot(n, l));
        float sky = 0.5 + 0.5 * n.y;
        float translucency = abs(dot(n, l));
        float crest = s3Foam(worldPos, time) * causticsEnabled * mix(0.48, 1.0, focusSharp);
        vec3 albedo = max(vec3(0.0), vec3(uv0.x, gS, uv1.x));
        vec3 light;

        if (tagS < 5.95) {
            // Fine-ribbon sand-rooted seagrass meadow: deep teal-olive root -> layered sunlit olive-amber tips
            float rootAO = 0.14 + 0.86 * smoothstep(0.06, 0.45, h);
            float clumpDepth = 0.74 + 0.26 * sin(worldPos.x * 4.2 + worldPos.z * 3.7);
            vec3 irr = vec3(0.042, 0.105, 0.092) + vec3(0.11, 0.20, 0.15) * sky + vec3(0.56, 0.54, 0.28) * (0.35 * key + 0.65 * translucency);
            light = albedo * vec3(0.86, 0.90, 0.64) * irr * rootAO * clumpDepth;
            light += vec3(0.16, 0.20, 0.07) * edge * (0.20 + 0.80 * h) * translucency * clumpDepth;
            light += vec3(0.24, 0.21, 0.08) * crest * h * 0.40;
        } else if (tagS < 6.95) {
            // Crevice-Clustered Staghorn Coral: muted underwater mineral terracotta/slate-ochre
            float baseAO = 0.28 + 0.72 * smoothstep(0.06, 0.46, h);
            vec3 irr = vec3(0.09, 0.18, 0.25)
                     + vec3(0.18, 0.27, 0.32) * sky
                     + vec3(0.72, 0.64, 0.50) * key
                     + vec3(0.26, 0.24, 0.13) * crest * (0.28 + 0.72 * h);
            light = albedo * vec3(0.74, 0.72, 0.74) * irr * baseAO;
            light += vec3(0.07, 0.12, 0.16) * edge * (0.35 + 0.65 * sky);
        } else if (tagS < 7.95) {
            // Deep Drop-Off Gorgonian Sea Fan: depth red-attenuated deep burgundy/plum-ochre
            float baseAO = 0.36 + 0.64 * smoothstep(0.05, 0.34, h);
            vec3 irr = vec3(0.08, 0.16, 0.22)
                     + vec3(0.16, 0.26, 0.30) * sky
                     + vec3(0.62, 0.52, 0.42) * (0.45 * key + 0.55 * translucency)
                     + vec3(0.22, 0.19, 0.11) * crest;
            light = albedo * vec3(0.62, 0.46, 0.44) * irr * baseAO;
            light += vec3(0.15, 0.10, 0.08) * edge * (0.30 + 0.70 * h) * key;
        } else {
            // Rock-Holdfast Kelp: authentic fucoxanthin deep golden-brown / olive-umber (NOT bright chartreuse!)
            float rootAO = 0.14 + 0.86 * smoothstep(0.08, 0.45, h);
            vec3 irr = vec3(0.05, 0.11, 0.12)
                     + vec3(0.13, 0.21, 0.18) * sky
                     + vec3(0.68, 0.56, 0.30) * (0.38 * key + 0.62 * translucency);
            light = albedo * vec3(0.56, 0.50, 0.22) * irr * rootAO;
            light += vec3(0.22, 0.19, 0.06) * edge * (0.25 + 0.75 * h) * translucency;
            light += vec3(0.28, 0.22, 0.09) * crest * h * 0.40;
        }

        outColor = s3Mist(light, worldPos, camPos);
        return;
    }

    // Existing refuge/fan/seahorse (2.0..4.95)
    if (uv1.y > 1.5) {
        vec3 V = normalize(camPos - worldPos);
        vec3 l = normalize(vec3(-0.54, 0.74, 0.46));
        if (dot(n, V) < 0.0) n = -n;
        float head = clamp(fract(uv1.y) * 1.05263, 0.0, 1.0);
        float edge = pow(1.0 - max(0.0, dot(n, V)), 2.0);
        float key = max(0.0, dot(n, l));
        float translucency = abs(dot(n, l));
        float crest = s3Foam(worldPos, time);
        vec3 albedo = max(vec3(0.0), vec3(uv0.x, uv0.y, uv1.x));
        vec3 light;
        if (uv1.y < 2.99) {
            float blade = (0.24 + 0.76 * head) * (0.53 + 0.92 * translucency);
            light = albedo * vec3(0.34, 0.44, 0.11) * blade * (0.61 + 0.49 * crest);
            light += vec3(0.22, 0.23, 0.054) * edge * (0.29 + 0.71 * head) * (0.18 + 0.47 * key);
        } else if (uv1.y < 3.99) {
            light = albedo * vec3(1.04, 0.84, 0.22) * (0.33 + 0.97 * head) * (0.53 + 0.52 * translucency + 0.28 * crest);
            light += vec3(0.32, 0.19, 0.04) * head * head * (0.24 + 0.76 * edge);
        } else {
            light = albedo * vec3(1.08, 0.87, 0.49) * (0.48 + 0.85 * key + 0.28 * crest) * (0.79 + 0.29 * head);
            light += vec3(0.27, 0.16, 0.034) * edge;
        }
        outColor = s3Mist(light, worldPos, camPos);
        return;
    }

    // Legacy s03_eelgrass.glb
    float bright = abs(dot(n, uwSunDir()));
    float edge = smoothstep(0.81, 0.99, abs(uv0.x * 2.0 - 1.0));
    float vein = 1.0 - smoothstep(0.02, 0.11, abs(uv0.x - 0.50));
    float stripe = sin(uv0.x * 37.0) * 0.035;
    float sun = (0.18 + 0.82 * pow(bright, 1.73)) * (0.49 + 0.76 * uv1.x);
    vec3 green = vec3(0.022, 0.033, 0.008) + vec3(0.15, 0.164, 0.036) * sun * (0.75 + stripe);
    green += vec3(0.50, 0.34, 0.095) * (edge * 0.86 + vein * 0.24) * sun;
    outColor = s3Mist(green * (0.39 + 0.82 * uv0.y), worldPos, camPos);
}
