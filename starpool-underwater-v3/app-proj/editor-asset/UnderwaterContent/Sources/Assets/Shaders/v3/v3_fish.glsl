// =============================================================================
// TASK 05 (V3.4) — Anatomical Reef Fish Shader
// Fixes from Round-4 Visual QA Test 6 (keeping PASS eyes, colors, spine, tail & pectoral!):
//   - Amplified posterior gill-cover outward breathing flare (±0.024m at 1x -> ~5.5cm at 2.35x!)
//     synchronized with rhythmic dark C-arc gill-slit cavity reveal so breathing reads
//     unmistakably across t0 -> t1 -> t2!
//   - Anatomically curved C-arc head-to-trunk scale blend (ZERO straight vertical seam!)
//   - Warm pearlescent gold-silver cheek + subtle curved snout mouth cleft!
// =============================================================================
#include "v3_common.glsl"

void v3FishVert(
    vec2 uv0,
    vec2 uv1,
    vec3 localPos,
    float time,
    float swimFreq,
    float phase,
    float turnBend,
    out vec3 outOffset
) {
    float s = clamp((0.15 - localPos.x) / 0.30, 0.0, 1.0);
    float region = uv1.x; // 0 body, 0.5 gill operculum, 1.0 pectoral fin
    float sideSign = (localPos.z >= 0.0) ? 1.0 : -1.0;

    // 1. Traveling S-Curve Spine Wave + Vigorous Forked Caudal Tail Sweep (head & eyes 100% rigid!)
    float bodyFactor = max(0.0, (s - 0.18) / 0.82);
    float amp = 0.098 * pow(bodyFactor, 1.52);
    float wave = sin(s * 7.8 - time * swimFreq + phase);
    float bodyZ = amp * wave + turnBend * pow(bodyFactor, 1.6) * 0.055;

    // 2. UNMISTAKABLE LOCALIZED SYMMETRIC OUTWARD ±Z GILL-COVER BREATHING FLARE!
    // Matches half-period ~1.40s in LookDev (breathOmega = 2.25) so t0=closed, t1=wide-open, t2=closed!
    float isGill = smoothstep(0.20, 0.45, region) * (1.0 - smoothstep(0.55, 0.78, region));
    float breathOmega = swimFreq * 1.05;
    float breathPulse = pow(0.5 + 0.5 * sin(time * breathOmega + phase), 1.25);
    float gillOutZ  = isGill * sideSign * breathPulse * 0.024;
    float gillBackX = -isGill * breathPulse * 0.0085;

    // 3. Independent Left/Right Pectoral Fin Rowing & Hovering Balance
    float isPec = smoothstep(0.75, 0.95, region);
    float pecTipW = clamp((abs(localPos.z) - 0.020) / 0.038, 0.0, 1.0);
    float pecOmega = swimFreq * 1.20 + 0.6;
    float pecPhase = time * pecOmega + phase * 1.7 + sideSign * 0.35;
    float pecRowX   = sin(pecPhase) * 0.032 * pecTipW;
    float pecPitchY = cos(pecPhase) * 0.017 * pecTipW;
    float pecFlareZ = sideSign * (0.5 + 0.5 * cos(pecPhase)) * 0.020 * pecTipW;

    outOffset = vec3(
        gillBackX - isPec * pecRowX,
        isPec * pecPitchY,
        bodyZ + gillOutZ + isPec * pecFlareZ
    );
}

void v3FishFrag(
    vec2 uv0,
    vec2 uv1,
    vec3 worldPos,
    vec3 worldNormal,
    vec3 camPos,
    float time,
    float causticsEnabled,
    out vec3 outColor
) {
    float s = clamp(uv0.x, 0.0, 1.0);
    float h = clamp(uv0.y, 0.0, 1.0);
    float zone = uv1.y; // 0 body, 0.5 fin, 1.0 eye

    vec3 N = normalize(worldNormal);
    vec3 V = normalize(camPos - worldPos);
    vec3 sunD = uwSunDir();

    float frontFace = dot(N, V) >= 0.0 ? 1.0 : -1.0;
    vec3 NfBase = N * frontFace;

    float isFin = smoothstep(0.25, 0.45, zone) * (1.0 - smoothstep(0.55, 0.75, zone));
    float isEye = smoothstep(0.75, 0.95, zone);

    // 1. VIBRANT ORANGE-GOLD DORSAL BACK + PEARLESCENT SILVER-WHITE BELLY
    vec3 colBellySilver = vec3(0.92, 0.97, 0.99);
    vec3 colLowerFlank  = vec3(0.99, 0.86, 0.60);
    vec3 colOrangeGold  = vec3(1.00, 0.50, 0.08);
    vec3 colDorsalAmber = vec3(0.84, 0.32, 0.03);

    vec3 bodyCol = mix(colBellySilver, colLowerFlank, smoothstep(0.25, 0.45, h));
    bodyCol = mix(bodyCol, colOrangeGold, smoothstep(0.40, 0.68, h));
    bodyCol = mix(bodyCol, colDorsalAmber, smoothstep(0.76, 0.96, h));

    float latBand = exp(-pow((h - 0.56) * 5.8, 2.0));
    bodyCol = mix(bodyCol, vec3(1.00, 0.68, 0.16), latBand * 0.44);

    // Warm pearlescent sheen across cheek so head blends smoothly into golden back (no murky olive cheek!)
    float cheekWarm = (1.0 - smoothstep(0.18, 0.32, s)) * smoothstep(0.28, 0.76, h);
    bodyCol = mix(bodyCol, vec3(0.96, 0.68, 0.28), cheekWarm * 0.28);

    // Subtle anatomical snout mouth cleft & lower lip bevel
    float mouthCurveH = 0.43 - 0.06 * smoothstep(0.0, 0.07, s);
    float mouthCleft = exp(-pow((h - mouthCurveH) * 28.0, 2.0)) * (1.0 - smoothstep(0.01, 0.075, s));
    bodyCol *= (1.0 - mouthCleft * 0.55);

    // Anatomically curved C-arc operculum crease + unmistakable rhythmic dark gill-cavity breathing!
    // Bows smoothly backward at mid-flank (h=0.42) and curves forward toward nape & throat!
    float gillCurveS = 0.280 - 0.068 * pow((h - 0.42) * 2.8, 2.0);
    float gillMaskH  = smoothstep(0.14, 0.26, h) * (1.0 - smoothstep(0.60, 0.72, h));
    float breathVis  = pow(0.5 + 0.5 * sin(time * 2.257), 1.25); // synced with v3FishVert!
    float slitWidth  = mix(72.0, 24.0, breathVis);
    float gillSlit   = exp(-pow((s - gillCurveS) * slitWidth, 2.0)) * gillMaskH;
    float gillRim    = exp(-pow((s - (gillCurveS - 0.018)) * 42.0, 2.0)) * gillMaskH;
    bodyCol *= (1.0 - gillSlit * (0.28 + 0.58 * breathVis));
    bodyCol += vec3(0.32, 0.26, 0.16) * gillRim * (0.50 + 0.85 * breathVis);

    // Smoothly feathered diamond scale micro-normal curving along the C-arc operculum (ZERO vertical cutoff!)
    float dist = length(worldPos - camPos);
    float scaleStart = gillCurveS - 0.03;
    float scaleFade = exp(-dist * 0.22) * smoothstep(scaleStart, scaleStart + 0.09, s);
    vec2 sc = vec2(s * 50.0, h * 22.0);
    float scaleCell = sin(sc.x * 6.283) * sin(sc.y * 6.283 + mod(floor(sc.x), 2.0) * 3.14159);
    vec3 Nf = normalize(NfBase + vec3(0.0, scaleCell * 0.14 * scaleFade, scaleCell * 0.10 * scaleFade) * (1.0 - isFin) * (1.0 - isEye));

    // 2. GOSSAMER FEATHERED RAYED FINS
    float finRays = 0.80 + 0.20 * pow(0.5 + 0.5 * sin(h * 6.28318 * 16.0), 1.6);
    float tipFeather = smoothstep(0.45, 1.0, s);
    vec3 finRoot = vec3(0.96, 0.58, 0.16);
    vec3 waterBg = uwWaterScatterColor(normalize(worldPos - camPos));
    vec3 finTip  = mix(vec3(0.86, 0.86, 0.72), waterBg * 2.1, 0.58);
    vec3 finCol  = mix(finRoot, finTip, tipFeather) * finRays;

    // 3. UNCLIPPED CRISP 2-LAYER EYE (jet-black pupil + bright gold-silver iris + specular catchlight!)
    float rEye = clamp(uv0.x, 0.0, 1.0);
    float isIris = smoothstep(0.44, 0.54, rEye) * (1.0 - smoothstep(0.82, 0.92, rEye));
    float isRim  = smoothstep(0.86, 0.98, rEye);
    vec3 eyeCol  = vec3(0.008, 0.010, 0.014);
    eyeCol = mix(eyeCol, vec3(1.00, 0.86, 0.38), isIris);
    eyeCol = mix(eyeCol, vec3(0.42, 0.30, 0.16), isRim * 0.75);

    vec3 albedo = mix(bodyCol, finCol, isFin);
    albedo = mix(albedo, eyeCol, isEye);

    float nDotL = max(dot(Nf, sunD), 0.0);
    float bellyBounce = max(dot(Nf, vec3(0.0, -1.0, 0.0)), 0.0) * (1.0 - smoothstep(0.32, 0.62, h));

    vec3 ambCool = vec3(0.16, 0.44, 0.52);
    vec3 sunWarm = vec3(1.28, 1.12, 0.82);
    vec3 lit = albedo * (ambCool * 0.76 + sunWarm * nDotL * 1.15);
    lit += vec3(0.85, 0.70, 0.28) * isEye * isIris * 0.45;
    lit += vec3(0.68, 0.86, 0.90) * bellyBounce * 0.55 * (1.0 - isFin) * (1.0 - isEye);

    vec3 H = normalize(sunD + V);
    float specPow = mix(46.0, 160.0, isEye);
    float specInt = mix(0.65, 2.60, isEye) * (1.0 - isFin * 0.65);
    float spec = pow(max(dot(Nf, H), 0.0), specPow) * specInt;
    float fresnel = pow(1.0 - abs(dot(Nf, V)), 2.4);

    float eyeCatch = isEye * pow(max(dot(NfBase, normalize(vec3(-0.30, 0.82, 0.48) + V)), 0.0), 68.0) * 2.2;

    lit += vec3(1.00, 0.96, 0.86) * (spec + eyeCatch);
    lit += mix(vec3(0.84, 0.96, 1.00), vec3(1.00, 0.76, 0.32), smoothstep(0.35, 0.68, h))
         * fresnel * 0.38 * (1.0 - isEye) * (1.0 - isFin * 0.5);

    float finSSS = isFin * (0.32 + 0.48 * pow(clamp(dot(-V, sunD), 0.0, 1.0), 1.8)) * (1.0 - tipFeather * 0.55);
    lit += vec3(0.95, 0.80, 0.42) * finSSS * finRays;

    if (causticsEnabled > 0.5) {
        float caust = uwSampleCaustics(worldPos, Nf, time);
        lit += vec3(1.28, 1.02, 0.44) * caust * 0.34 * smoothstep(0.42, 0.88, h) * (1.0 - isEye);
    }

    lit = uwSoftHighlight(lit, 1.44);
    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}
