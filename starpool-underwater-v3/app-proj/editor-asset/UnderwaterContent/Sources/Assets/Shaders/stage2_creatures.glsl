#include "underwater_common.glsl"

// ============================================================
// 1. SEAGRASS SYSTEM (Section 04): FlowField Vertex Sway + SSS Translucent Shading
// ============================================================

void seagrassVert(vec2 uv, vec3 worldPos, float time, out vec3 outOffset) {
    // Root fixed at seabed (uv.y = 0); tip has maximum amplitude: BendWeight = pow(h, 2.2)
    float h = clamp(uv.y, 0.0, 1.0);
    float bendW = pow(h, 2.2);

    // Phase delay along blade height + continuous 3D spatial variation
    vec3 flow = uwSampleFlowField(worldPos, time - h * 0.45);
    float fineWave = sin(time * 2.15 + worldPos.x * 1.9 + worldPos.z * 1.4 - h * 3.6) * 0.06;

    float dx = (flow.x * 0.24 + fineWave) * bendW;
    float dz = (flow.z * 0.18 + fineWave * 0.6) * bendW;
    // Slight arc-length preservation drop so leaning blades never stretch unnaturally
    float dy = -0.24 * (dx * dx + dz * dz);

    outOffset = vec3(dx, dy, dz);
}

void seagrassFrag(vec2 uv, vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, out vec3 outColor) {
    float u = uv.x;
    float h = clamp(uv.y, 0.0, 1.0);
    vec3 sunD = uwSunDir();
    vec3 V = normalize(camPos - worldPos);
    vec3 N = normalize(worldNormal);

    // Double-sided normal orientation + subtle front/back lighting difference
    float frontFace = dot(N, V) >= 0.0 ? 1.0 : -1.0;
    vec3 Nf = N * frontFace;
    float sideDiff = frontFace > 0.0 ? 1.0 : 0.86;

    // Color transition: dark forest root -> #397D42 lush sea-green -> #A8C96D sunlit translucent tip
    float bladeVar = uwNoise2D(floor(worldPos.xz * 6.0) * 0.73);
    vec3 colRoot = vec3(0.035, 0.165, 0.075);
    vec3 colMid  = mix(vec3(0.105, 0.395, 0.135), vec3(0.155, 0.460, 0.155), bladeVar);
    vec3 colTip  = vec3(0.460, 0.720, 0.215); // sunlit olive-lime #A8C96D (natural, not neon)

    vec3 albedo = mix(colRoot, colMid, smoothstep(0.04, 0.42, h));
    albedo = mix(albedo, colTip, smoothstep(0.42, 0.94, h));

    // Fine longitudinal leaf veins + midrib thickness variation
    float vein = 0.92 + 0.08 * sin(u * 3.14159 * 10.0);
    float edgeThin = 1.0 - abs(u * 2.0 - 1.0);
    albedo *= vein;

    // Diffuse lighting (half-Lambert wrap for lush underwater foliage)
    float wrapDiff = clamp((dot(Nf, sunD) + 0.52) / 1.52, 0.0, 1.0);
    vec3 ambCol = vec3(0.14, 0.40, 0.38);
    vec3 sunCol = vec3(1.22, 1.12, 0.84);
    vec3 lit = albedo * (ambCol * (0.50 + 0.50 * h) + sunCol * wrapDiff * 0.95) * sideDiff;

    // Simulated Subsurface Scattering (backlit translucency through thin blades!)
    float backLight = pow(clamp(dot(-V, sunD), 0.0, 1.0), 2.2) * 0.72 + max(dot(sunD, vec3(0.0, 1.0, 0.0)), 0.0) * 0.34;
    float translucency = (0.38 + 0.62 * h) * (1.15 - 0.35 * edgeThin);
    lit += vec3(0.50, 0.78, 0.24) * backLight * translucency * 0.58;

    // Soft wet-leaf rim highlight
    float rim = pow(1.0 - abs(dot(Nf, V)), 3.2);
    lit += vec3(0.28, 0.58, 0.42) * rim * 0.22 * (0.3 + 0.7 * h);

    // Local synchronized world-space caustics on upper blades
    float caust = uwSampleCaustics(worldPos, Nf, time);
    lit += vec3(0.75, 0.92, 0.60) * caust * 0.32 * h;

    // Root contact AO where seagrass emerges from seabed sand
    float rootAO = 0.48 + 0.52 * smoothstep(0.0, 0.24, h);
    lit *= rootAO;

    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}

// ============================================================
// 2. FISH SYSTEM (Sections 07 & 08): Traveling Body Wave + Gill Breathing + Pectoral Rowing
// ============================================================

void fishVert(vec2 uv0, vec2 uv1, vec3 worldPos, float time, float swimFreq, float phase, float turnBend, out vec3 outOffset) {
    // uv0.x = 0 at nose -> 1 at tail tip; uv1.x = 0 body, 0.5 gill operculum, 1.0 pectoral fin
    float s = clamp(uv0.x, 0.0, 1.0);
    float region = uv1.x;

    // 1. Traveling sinusoidal body wave: A(x) * sin(k*x - w*t + phase)
    // Head stays steady (s < 0.22), tail peduncle & caudal fin sweep smoothly with phase lag
    float amp = 0.002 + 0.052 * pow(max(0.0, s - 0.10) / 0.90, 2.05);
    float wave = sin(s * 7.8 - time * swimFreq + phase);
    float bodyZ = amp * wave + turnBend * pow(s, 1.8) * 0.045;

    // 2. Independent Gill-Cover Breathing (0.8–1.4 Hz, NEVER whole-body scale!)
    float isGill = smoothstep(0.25, 0.45, region) * (1.0 - smoothstep(0.55, 0.75, region));
    float breathFreq = 5.2 + 0.35 * swimFreq; // ~0.9 - 1.3 Hz in radians
    float gillPulse = (0.5 + 0.5 * sin(time * breathFreq + phase * 1.7));
    float sideSign = (uv0.y > 0.5) ? 1.0 : -1.0; // wait: use local Z sign? Better: push outward from body midline
    // Since gill flare is symmetric on left/right, we store side sign in uv1.y fractional or push along Z using wave/normal;
    // Here we encode slight outward + backward pulse cleanly:
    float gillDisp = isGill * gillPulse * 0.0065;

    // 3. Independent Pectoral Fin Rowing / Hovering Balance
    float isPec = smoothstep(0.75, 0.95, region);
    float pecRow = sin(time * (swimFreq * 0.72 + 2.2) + phase * 2.3) * 0.014;
    float pecPitch = cos(time * (swimFreq * 0.72 + 2.2) + phase * 2.3) * 0.008;

    outOffset = vec3(
        -isPec * pecRow - isGill * gillDisp * 0.5,
        isPec * pecPitch,
        bodyZ + isPec * pecRow * 0.65
    );
}

void fishFrag(vec2 uv0, vec2 uv1, vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, out vec3 outColor) {
    float s = clamp(uv0.x, 0.0, 1.0);
    float h = clamp(uv0.y, 0.0, 1.0); // 0 = ventral belly, 1 = dorsal back
    float zone = uv1.y;               // 0 = body scales, 0.5 = translucent fin, 1.0 = eye

    vec3 N = normalize(worldNormal);
    vec3 V = normalize(camPos - worldPos);
    vec3 sunD = uwSunDir();

    float isFin = smoothstep(0.25, 0.45, zone) * (1.0 - smoothstep(0.55, 0.75, zone));
    float isEye = smoothstep(0.75, 0.95, zone);

    // Restrained amber-gold (#E9A047), pearlescent silver-white belly, warm bronze dorsal back
    vec3 colBelly = vec3(0.78, 0.82, 0.80);   // pearlescent silver-white
    vec3 colFlank = vec3(0.84, 0.46, 0.14);   // restrained amber-gold #E9A047
    vec3 colBack  = vec3(0.32, 0.21, 0.09);   // darker olive-bronze dorsal

    vec3 bodyCol = mix(colBelly, colFlank, smoothstep(0.18, 0.56, h));
    bodyCol = mix(bodyCol, colBack, smoothstep(0.62, 0.94, h));

    // Subtle lateral stripe & gill operculum shadow crease
    float lateralBand = exp(-pow((h - 0.52) * 5.0, 2.0));
    bodyCol = mix(bodyCol, vec3(0.95, 0.64, 0.24), lateralBand * 0.35);
    float gillLine = exp(-pow((s - 0.26) * 32.0, 2.0)) * smoothstep(0.18, 0.72, h);
    bodyCol *= (1.0 - gillLine * 0.28);

    // Procedural diamond fish scales (micro-normal shimmer, distance-attenuated)
    float dist = length(worldPos - camPos);
    float scaleFade = exp(-dist * 0.22);
    vec2 sc = vec2(s * 42.0, h * 18.0);
    float scalePat = sin(sc.x * 6.283) * sin(sc.y * 6.283 + (mod(floor(sc.x), 2.0) * 3.14159));
    vec3 Nf = normalize(N + vec3(0.0, scalePat * 0.12 * scaleFade, scalePat * 0.08 * scaleFade));

    // Fin color: warm semi-translucent amber-cream margin
    vec3 finCol = mix(vec3(0.76, 0.48, 0.18), vec3(0.92, 0.78, 0.50), smoothstep(0.2, 0.95, s));
    // Eye color: dark glossy pupil with subtle silver-gold iris rim
    float eyeFres = pow(1.0 - abs(dot(N, V)), 2.0);
    vec3 eyeCol = mix(vec3(0.02, 0.025, 0.03), vec3(0.65, 0.58, 0.38), smoothstep(0.35, 0.75, eyeFres));

    vec3 albedo = mix(bodyCol, finCol, isFin);
    albedo = mix(albedo, eyeCol, isEye);

    // Lighting: directional sun + cool water ambient + view-dependent iridescent scale sheen
    float nDotL = max(dot(Nf, sunD), 0.0);
    vec3 H = normalize(sunD + V);
    float specPow = mix(36.0, 96.0, isEye);
    float specInt = mix(0.45, 1.4, isEye) * (1.0 - isFin * 0.55);
    float spec = pow(max(dot(Nf, H), 0.0), specPow) * specInt;
    float fresnel = pow(1.0 - abs(dot(Nf, V)), 2.8);

    vec3 lit = albedo * (vec3(0.18, 0.44, 0.50) * 0.75 + vec3(1.15, 1.06, 0.86) * nDotL * 1.05);
    // Iridescent silvery-gold reflection on flanks
    lit += vec3(0.95, 0.88, 0.72) * spec + vec3(0.62, 0.82, 0.86) * fresnel * 0.28 * (1.0 - isEye);
    // Fin backlit translucency
    float finTrans = isFin * (0.28 + 0.45 * pow(clamp(dot(-V, sunD), 0.0, 1.0), 2.0));
    lit += vec3(0.88, 0.62, 0.24) * finTrans;

    // Synchronized world-space caustics on fish back
    float caust = uwSampleCaustics(worldPos, Nf, time);
    lit += vec3(0.95, 0.92, 0.72) * caust * 0.35 * smoothstep(0.35, 0.85, h);

    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}

// ============================================================
// 3. JELLYFISH SYSTEM (Section 09): Bell Contraction + Tentacle Inertia + Wet-Gel Fresnel
// ============================================================

void jellyVert(vec2 uv0, vec3 localPos, vec3 worldPos, float time, float phase, out vec3 outOffset) {
    float v = clamp(uv0.y, 0.0, 1.0);
    // Pulse cycle: sharp contraction thrust, slow graceful relaxation
    float cycle = time * 1.75 + phase;
    float rawPulse = sin(cycle) + 0.28 * sin(cycle * 2.0 - 0.6);

    // 1. Outer & inner bell contraction (v <= 0.55): peristaltic wave from apex to scalloped rim
    float isBell = 1.0 - smoothstep(0.48, 0.56, v);
    float rimWeight = smoothstep(0.08, 0.40, min(v, 0.42));
    float bellWave = sin(cycle - rimWeight * 1.85);
    // Radial contraction pulls margin inward & lengthens bell slightly during thrust
    vec2 radialXZ = localPos.xz;
    float radContract = -0.16 * bellWave * rimWeight * isBell;
    float vertPulse = 0.045 * sin(cycle - rimWeight * 1.2) * isBell;

    // 2. Trailing oral arms & tentacles (v > 0.55): inertial phase-lagged wave + sea current
    float isTent = smoothstep(0.54, 0.62, v);
    float tentT = clamp((v - 0.56) / 0.44, 0.0, 1.0);
    vec3 flow = uwSampleFlowField(worldPos, time - tentT * 0.85);
    float tentLag = sin(cycle - 1.2 - tentT * 4.8 + uv0.x * 6.283);
    float tentSwayX = (flow.x * 0.16 + 0.055 * tentLag) * pow(tentT, 1.45) * isTent;
    float tentSwayZ = (flow.z * 0.14 + 0.045 * cos(cycle - 1.5 - tentT * 4.2 + uv0.x * 6.283)) * pow(tentT, 1.45) * isTent;
    float tentPullY = 0.032 * sin(cycle - tentT * 2.2) * isTent;

    outOffset = vec3(
        radialXZ.x * radContract + tentSwayX,
        vertPulse + tentPullY,
        radialXZ.y * radContract + tentSwayZ
    );
}

void jellyFrag(vec2 uv0, vec3 worldPos, vec3 worldNormal, vec3 camPos, float time, float phase, out vec3 outColor, out float outOpacity) {
    float u = uv0.x;
    float v = clamp(uv0.y, 0.0, 1.0);
    vec3 N = normalize(worldNormal);
    vec3 V = normalize(camPos - worldPos);
    vec3 sunD = uwSunDir();

    float nDotV = abs(dot(N, V));
    float fresnel = pow(clamp(1.0 - nDotV, 0.0, 1.0), 1.9);

    float isInner = smoothstep(0.40, 0.44, v) * (1.0 - smoothstep(0.54, 0.58, v));
    float isTent  = smoothstep(0.56, 0.62, v);
    float isBell  = 1.0 - max(isInner, isTent);

    // Radial translucent striations inside umbrella bell (16 ribs + subtle 4-petal core)
    float radialRibs = 0.5 + 0.5 * cos(u * 6.28318 * 16.0);
    float marginBand = smoothstep(0.28, 0.40, v) * isBell;

    // Wet-gel translucent palette: #CAD9EC pale blue-white, soft lavender-pink core, delicate aqua-blue rim
    vec3 bellCore = vec3(0.46, 0.58, 0.72);
    vec3 bellLav  = vec3(0.68, 0.56, 0.78);
    vec3 innerOrg = vec3(0.76, 0.58, 0.74);
    vec3 rimGlow  = vec3(0.84, 0.90, 0.98);

    vec3 baseCol = mix(bellCore, bellLav, 0.32 + 0.35 * radialRibs * marginBand);
    baseCol = mix(baseCol, innerOrg, isInner);
    baseCol = mix(baseCol, vec3(0.72, 0.66, 0.84), isTent * 0.65);

    // Subtle sunlit wet-gel specular highlight & backlit scatter
    vec3 H = normalize(sunD + V);
    float wetSpec = pow(max(dot(N, H), 0.0), 42.0) * 0.65 * isBell;
    float backScatter = pow(clamp(dot(-V, sunD), 0.0, 1.0), 2.2) * 0.35;

    // Very subtle internal bioluminescence pulse (restrained, not neon!)
    float bioPulse = 0.88 + 0.14 * sin(time * 1.75 + phase);
    vec3 lit = baseCol * (0.58 + 0.42 * max(dot(N, sunD), 0.0) + backScatter) * bioPulse
             + rimGlow * fresnel * (0.85 * isBell + 0.55 * isTent + 0.45 * isInner)
             + vec3(0.92, 0.96, 1.0) * wetSpec;

    // Synchronized world-space caustics glancing off top of bell
    float caust = uwSampleCaustics(worldPos, N, time);
    lit += vec3(0.75, 0.90, 0.98) * caust * 0.24 * isBell;

    // Opacity: sheer wet-gel center, soft glowing rim, subtle milky inner organ structure
    float tentFade = 1.0 - smoothstep(0.70, 1.0, v);
    float opBell  = 0.20 + 0.66 * fresnel + 0.16 * radialRibs * marginBand;
    float opInner = 0.22 + 0.22 * fresnel;
    float opTent  = (0.28 + 0.38 * fresnel) * (0.25 + 0.75 * tentFade);
    outOpacity = clamp(opBell * isBell + opInner * isInner + opTent * isTent, 0.12, 0.88);

    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}
