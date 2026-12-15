// =============================================================================
// Sea03 V15b Living Ocean — Sculpted 3D Fish Streams & Wildlife Shaders
//   - tag09 <= 1.0       : 32 autonomous 3D Reynolds Boids + SilverRun03 (v3_reef_silver)
//   - tag09 2.0..2.86    : Clownfish pair (unified underwater lighting)
//   - tag09 4.0..4.86    : Sea anemone shelter
//   - tag09 8.0..8.86    : Green sea turtle
//   - tag09 10.0..10.86  : Manta ray
//   - tag09 12.0..12.86  : Blacktip reef shark
//   - tag09 13.0..13.86  : Humpback whale
//   - tag09 14.0..23.86  : 10 dense layered 3D river streams (820 sculpted v2_fish_hero fish)
// =============================================================================
#include "v3_common.glsl"

vec3 s15StreamPos(float s0, float rVal, float pVal, float t, int sid, float part) {
    float bx = 4.10, rx = 3.15, by = 2.55, ry = 0.36, bz = -11.60, rz = 4.10, dir = 1.0, spd = 0.0150;
    if (sid == 1)      { bx = 4.30; rx = 3.25; by = 2.76; ry = 0.38; bz = -11.95; rz = 4.20; dir =  1.0; spd = 0.0155; }
    else if (sid == 2) { bx = 3.95; rx = 3.10; by = 2.36; ry = 0.34; bz = -12.20; rz = 4.05; dir =  1.0; spd = 0.0145; }
    else if (sid == 3) { bx = 4.45; rx = 3.30; by = 2.54; ry = 0.38; bz = -12.60; rz = 4.30; dir =  1.0; spd = 0.0152; }
    else if (sid == 4) { bx = 4.95; rx = 2.40; by = 1.05; ry = 0.24; bz =  -9.20; rz = 3.40; dir = -1.0; spd = 0.0140; }
    else if (sid == 5) { bx = 5.20; rx = 2.50; by = 1.28; ry = 0.26; bz =  -9.65; rz = 3.55; dir = -1.0; spd = 0.0145; }
    else if (sid == 6) { bx = 4.80; rx = 2.35; by = 0.85; ry = 0.22; bz =  -9.90; rz = 3.45; dir = -1.0; spd = 0.0135; }
    else if (sid == 7) { bx = 6.15; rx = 3.30; by = 3.25; ry = 0.45; bz = -17.60; rz = 4.30; dir =  1.0; spd = 0.0115; }
    else if (sid == 8) { bx = 6.35; rx = 3.40; by = 2.95; ry = 0.42; bz = -18.20; rz = 4.40; dir =  1.0; spd = 0.0110; }
    else if (sid == 9) { bx = 5.95; rx = 3.35; by = 2.65; ry = 0.40; bz = -18.80; rz = 4.35; dir =  1.0; spd = 0.0118; }

    float phi = (s0 + dir * spd * t) * 6.2831853;
    float ang = rVal * 6.2831853 + t * (0.18 + 0.09 * sin(pVal * 6.283));
    float rad = 0.08 + 0.28 * sqrt(max(1e-4, pVal));
    float sidF = float(sid);

    float morphOn = smoothstep(0.0, 2.0, t);
    float morphX = morphOn * 0.45 * sin(t * 0.13 + sidF * 1.3 + phi);
    float morphZ = morphOn * 0.38 * cos(t * 0.11 + sidF * 1.9 - phi);
    float morphY = morphOn * 0.16 * sin(t * 0.17 + phi * 1.5);

    float cx = bx + rx * sin(phi) + 0.42 * sin(2.0 * phi - morphOn * t * 0.28) + 0.22 * cos(2.0 * phi + sidF * 0.6) + rad * cos(ang) * 0.65 + morphX;
    float cz = bz - rz * cos(phi) + 0.30 * sin(2.0 * phi - sidF * 0.6) + rad * sin(ang) * 0.55 + morphZ;
    float cy = by + ry * sin(phi + 0.7 + sidF * 0.5) + (pVal - 0.5) * 0.24 + morphY;

    float nearZone = exp(-((cx - 0.5) * (cx - 0.5) * 0.20 + (cz + 7.2) * (cz + 7.2) * 0.16));
    cx += part * nearZone * 0.85;
    cy += part * nearZone * 0.16;
    return vec3(cx, cy, cz);
}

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
    float tag09 = uv1.y < -0.5 ? 1.0 - uv1.y : uv1.y;

    // 10 Flowing Dense 3D Sculpted Ocean Streams (tag09 14.0..23.86)
    if (tag09 > 13.95) {
        int sid = clamp(int(floor(tag09 - 14.0 + 0.05)), 0, 9);
        float tailW = clamp(fract(tag09) / 0.86, 0.0, 1.0);
        float s0 = uv0.x;
        float rVal = uv1.y < -0.5 ? 1.0 - uv0.y : uv0.y;
        float pVal = uv1.x;

        vec3 c0 = s15StreamPos(s0, rVal, pVal, 0.0, sid, 0.0);
        vec3 body = localPos - c0;
        vec3 p0 = s15StreamPos(s0, rVal, pVal, time, sid, turnBend);
        vec3 p1 = s15StreamPos(s0, rVal, pVal, time + 0.07137, sid, turnBend);
        vec3 p2 = s15StreamPos(s0, rVal, pVal, time + 0.14274, sid, turnBend);

        vec3 d0 = p1 - p0;
        float l0 = length(d0);
        vec3 fwd = l0 > 1e-4 ? d0 / l0 : vec3(1.0, 0.0, 0.0);
        vec3 d1 = p2 - p1;
        float l1 = length(d1);
        vec3 fwd2 = l1 > 1e-4 ? d1 / l1 : fwd;
        vec3 refUp = abs(fwd.y) < 0.94 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
        vec3 rightBase = normalize(cross(fwd, refUp));
        vec3 upBase = cross(rightBase, fwd);

        float bankAng = clamp(dot(cross(fwd, fwd2), upBase) * 6.5, -0.45, 0.45);
        float cb = cos(bankAng), sb = sin(bankAng);
        vec3 right = rightBase * cb + upBase * sb;
        vec3 up2 = upBase * cb - rightBase * sb;

        // Soft burst-and-glide S-wave spine deformation
        float bodyFactor = max(0.0, (tailW - 0.16) / 0.84);
        float env = bodyFactor * bodyFactor;
        float maxSwing = sid < 3 ? 0.04219 : (sid < 7 ? 0.03147 : 0.05129);
        float burst = 0.48 + 0.52 * smoothstep(-0.3, 0.85, sin(time * 0.65 + s0 * 25.1 + pVal * 9.0));
        float wag = sin(time * (6.2 + 4.2 * burst) + rVal * 62.831 - tailW * 4.4) * maxSwing * burst * env;
        body.z += wag;

        vec3 dst = p0 + fwd * body.x + up2 * body.y + right * body.z;
        outOffset = dst - localPos;
        return;
    }

    // Clownfish pair (2.0..2.86)
    if (tag09 > 1.7 && tag09 < 3.2) {
        float root = clamp((tag09 - 2.0) / 0.86, 0.0, 1.0);
        float theta = -1.0 - phase - 2.5 * root;
        float stroke = 0.60 + 0.25 * smoothstep(4.0, 13.0, swimFreq);
        float amp = stroke * 0.115 * 0.9807393 * pow(root, 1.65);
        float lateral = -amp * sin(theta);
        float tangent = stroke * 0.115 / 0.7 * pow(root, 0.65) * (1.65 * sin(theta) - 2.5 * root * cos(theta));
        outOffset = vec3(-localPos.z * tangent, 0.0, lateral + 0.080 * root * root * turnBend);
        return;
    }

    // Sea anemone (4.0..4.86)
    if (tag09 > 3.2 && tag09 < 5.4) {
        float tip = clamp((tag09 - 4.0) / 0.86, 0.0, 1.0);
        float swerve = time * 1.36 + localPos.x * 6.45 + localPos.z * 2.82;
        vec3 curl = tip * tip * vec3(0.0122 * sin(swerve), -0.0028 * (1.0 + sin(swerve * 0.79)), 0.0064 * cos(swerve));
        outOffset = curl;
        return;
    }

    // Green sea turtle (8.0..8.86) — asymmetric figure-8 hydrofoil stroke + feathered glide
    if (tag09 > 7.5 && tag09 < 9.5) {
        float w = clamp((tag09 - 8.0) / 0.86, 0.0, 1.0);
        float p0 = -1.0 - phase;
        float pTip = p0 - w * 1.15;
        float powerDown = sin(pTip) - 0.34127 * sin(2.0 * pTip) + 0.11 * sin(3.0 * pTip);
        float sweepFwd = cos(pTip) + 0.26 * cos(2.0 * pTip);
        float twist = localPos.x * 0.24 * cos(pTip) * w;
        float bob = -0.026 * sin(p0 - 0.35) * (1.0 - 0.75 * w);
        float shrinkZ = -sign(localPos.z) * 0.032 * w * w * (powerDown * powerDown);
        outOffset = vec3(0.088 * sweepFwd * w, 0.19147 * powerDown * w + twist + bob, shrinkZ + 0.045 * turnBend * w);
        return;
    }

    // Manta ray (10.0..10.86) — silky symmetrical gliding wing wave + whip tail
    if (tag09 > 9.5 && tag09 < 11.5) {
        float w = clamp((tag09 - 10.0) / 0.86, 0.0, 1.0);
        float p0 = -1.0 - phase;
        float wingWave = p0 - w * 1.18 + localPos.x * 0.72;
        float lift = sin(wingWave) + 0.12 * sin(2.0 * wingWave - 0.35);
        float yWing = 0.24317 * (0.76 * pow(max(1e-4, w), 1.48) * lift);
        float heave = -0.018 * sin(p0 + 0.28) * (1.0 - w);
        float isTail = smoothstep(-0.22, -0.46, localPos.x) * (1.0 - smoothstep(0.04, 0.11, abs(localPos.z)));
        float tailWhip = isTail * 0.048 * sin(p0 - 1.65 - abs(localPos.x) * 2.5);
        float zArc = -sign(localPos.z) * 0.030 * w * w * (lift * lift);
        outOffset = vec3(-0.024 * w * w * cos(wingWave), yWing + heave + tailWhip, zArc + 0.028 * turnBend * w);
        return;
    }

    // Blacktip reef shark (12.0..12.86) — carangiform S-curve + caudal whip
    if (tag09 > 11.5 && tag09 < 12.95) {
        float u = clamp((tag09 - 12.0) / 0.86, 0.0, 1.0);
        float p0 = -1.0 - phase;
        float theta = p0 - 4.15 * u;
        float headRecoil = -0.014 * (1.0 - smoothstep(0.0, 0.25, u)) * sin(p0 + 0.5);
        float whip = 0.048 * smoothstep(0.66, 1.0, u) * sin(theta - 0.82);
        float sw = 0.13619 * pow(max(1e-4, u), 1.82) * sin(theta) + whip + headRecoil + 0.095 * u * u * turnBend;
        float s2 = sin(theta);
        outOffset = vec3(-0.028 * u * u * s2 * s2, 0.012 * u * u * cos(theta) * localPos.y, sw);
        return;
    }

    // Humpback whale (13.0..13.86) — natural cetacean dorsoventral propulsion, articulating fluke pitch & sweeping pectorals
    if (tag09 >= 12.95 && tag09 < 13.95) {
        float u = clamp((tag09 - 13.0) / 0.86, 0.0, 1.0);
        float p0 = -1.0 - phase;
        float theta = p0 - 3.05 * u;
        float headHeave = -0.014 * (1.0 - smoothstep(0.0, 0.45, u)) * sin(p0 + 0.35);
        float env = smoothstep(0.30, 0.96, u);
        float amp = 0.16317 * (0.62 * pow(max(1e-4, env), 1.65));
        float yWave = amp * sin(theta);
        float slope = amp * 3.05 * cos(theta);
        float flukeW = smoothstep(0.74, 1.0, u);
        float dxPitch = -localPos.y * slope * 0.55 - 0.020 * env * env * sin(theta) * sin(theta);
        float dyFluke = -0.028 * flukeW * cos(theta - 0.55);
        float pecW = smoothstep(0.11, 0.42, abs(localPos.z)) * smoothstep(0.08, 0.24, u) * (1.0 - smoothstep(0.42, 0.58, u));
        float pecY = 0.036 * pecW * sin(p0 - 1.05) + 0.025 * pecW * sign(localPos.z) * turnBend;
        float pecX = -0.018 * pecW * cos(p0 - 1.05);
        float bendEnv = smoothstep(0.20, 1.0, u);
        float zBend = 0.14 * bendEnv * bendEnv * turnBend;
        outOffset = vec3(dxPitch + pecX, headHeave + yWave + dyFluke + pecY, zBend);
        return;
    }

    // Legacy silver shoal & juvenile fry
    float s = clamp((0.15 - localPos.x) / 0.30, 0.0, 1.0);
    float region = uv1.x;
    float sideSign = (localPos.z >= 0.0) ? 1.0 : -1.0;

    bool school = phase < 0.0;
    float beat = school ? -1.0 - phase : time * swimFreq - phase;
    float power = school ? smoothstep(2.5, 14.0, swimFreq) : 1.0;
    float bodyFactor = max(0.0, (s - 0.18) / 0.82);
    float envelope = pow(bodyFactor, 1.65);
    float wave = sin(s * 6.4 - beat);
    float yawFlex = (school ? 0.036 : 0.055) * turnBend;
    float swing = school ? mix(0.009, 0.066, power) : 0.098;
    float nod = school ? -0.0035 * power * sin(1.1 - beat) : 0.0;
    float bodyZ = mix(nod, 0.0, smoothstep(0.18, 0.52, s)) + envelope * (swing * wave + yawFlex);
    float shorten = school ? 0.012 * power * envelope * wave * wave : 0.0;

    float isGill = smoothstep(0.20, 0.45, region) * (1.0 - smoothstep(0.55, 0.78, region));
    float breath = school ? time * 2.257 : time * swimFreq * 1.05 + phase;
    float breathPulse = pow(0.5 + 0.5 * sin(breath), 1.25);
    float gillOutZ  = isGill * sideSign * breathPulse * (school ? 0.005 : 0.024);
    float gillBackX = -isGill * breathPulse * (school ? 0.002 : 0.0085);

    float isPec = smoothstep(0.75, 0.95, region);
    float pecTipW = clamp((abs(localPos.z) - 0.020) / 0.038, 0.0, 1.0);
    float pecPhase = (school ? time * 1.7 + beat : time * (swimFreq * 1.20 + 0.6) + phase * 1.7) + sideSign * 0.35;
    float trim = school ? 0.73 - 0.45 * power : 1.0;
    float pecRowX   = sin(pecPhase) * 0.032 * pecTipW * trim;
    float pecPitchY = cos(pecPhase) * 0.017 * pecTipW * trim;
    float pecFlareZ = sideSign * (0.5 + 0.5 * cos(pecPhase)) * 0.020 * pecTipW * trim;

    outOffset = vec3(
        shorten + gillBackX - isPec * pecRowX,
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
    float tag09 = uv1.y < -0.5 ? 1.0 - uv1.y : uv1.y;
    float v09 = uv1.y < -0.5 ? 1.0 - uv0.y : uv0.y;

    // Flowing 3D Sculpted Ocean Streams (14.x..23.x) — cohesive silver-blue countershading
    if (tag09 > 13.95) {
        float nLen = length(worldNormal);
        vec3 N = nLen > 1e-4 ? worldNormal / nLen : vec3(0.0, 1.0, 0.0);
        vec3 toCam = camPos - worldPos;
        float vLen = length(toCam);
        vec3 V = vLen > 1e-4 ? toCam / vLen : vec3(0.0, 0.0, 1.0);
        if (dot(N, V) < 0.0) N = -N;
        vec3 L = uwSunDir();
        vec3 hVec = L + V;
        float hLen = length(hVec);
        vec3 H = hLen > 1e-4 ? hVec / hLen : L;
        float key = max(0.0, dot(N, L));
        float sky = 0.5 + 0.5 * N.y;
        float focusSharp = s3FocusSharp(worldPos, camPos);
        float glint = pow(max(1e-4, dot(N, H)), 15.0) * mix(0.42, 1.0, focusSharp);
        float rim = pow(max(1e-4, 1.0 - clamp(abs(dot(N, V)), 0.0, 1.0)), 2.4) * mix(0.55, 1.0, focusSharp);
        float sun = s3Foam(worldPos, time) * causticsEnabled * mix(0.50, 1.0, focusSharp);
        float up = clamp(0.5 + 0.5 * N.y, 0.0, 1.0);
        float seed = uv0.x;
        float dark = smoothstep(0.45, 0.86, up);
        float flank = exp(-s3Sq((up - 0.52) * 10.0));
        float fBase = max(1e-4, 0.5 + 0.5 * sin(time * 2.10 - seed * 18.85 + uv1.x * 4.0));
        float flash = 0.68 + 0.36 * pow(fBase, 3.0);

        vec3 bellyCol = tag09 < 17.5 ? vec3(0.45, 0.61, 0.64) : (tag09 < 21.0 ? vec3(0.36, 0.54, 0.62) : vec3(0.28, 0.44, 0.56));
        vec3 backCol  = tag09 < 17.5 ? vec3(0.030, 0.085, 0.145) : (tag09 < 21.0 ? vec3(0.025, 0.078, 0.155) : vec3(0.018, 0.056, 0.128));
        vec3 base = mix(bellyCol, backCol, dark);
        vec3 col = base * (0.34 + 0.34 * sky + 0.68 * key + 0.32 * sun * key) * flash;
        col += vec3(0.38, 0.46, 0.42) * flank * (0.25 + 0.75 * key) * flash;
        col += vec3(1.10, 1.05, 0.84) * glint * flash;
        col += vec3(0.14, 0.24, 0.28) * rim * key;
        if (tag09 > 17.95 && tag09 < 20.95) {
            col += vec3(0.22, 0.44, 0.56) * (0.22 + 0.78 * rim) * (0.45 + 0.55 * flash);
        }
        outColor = s3Mist(col, worldPos, camPos);
        return;
    }

    if (tag09 > 1.7) {
        vec3 face = normalize(worldNormal);
        vec3 view09 = normalize(camPos - worldPos);
        if (dot(face, view09) < 0.0) face = -face;
        vec3 source = uwSunDir();
        float key = max(0.0, dot(face, source));
        float sky09 = 0.5 + 0.5 * face.y;
        float focusSharp09 = s3FocusSharp(worldPos, camPos);
        float reflected = pow(max(0.0, dot(face, normalize(source + view09))), 22.0) * mix(0.45, 1.0, focusSharp09);
        float sun09 = s3Foam(worldPos, time) * causticsEnabled * mix(0.50, 1.0, focusSharp09);
        float grazing = pow(1.0 - clamp(dot(face, view09), 0.0, 1.0), 2.2) * mix(0.55, 1.0, focusSharp09);
        vec3 albedo09 = max(vec3(0.0), vec3(uv0.x, v09, uv1.x));
        vec3 value = vec3(0.0);

        if (tag09 < 3.2) {
            vec3 light09 = vec3(0.14, 0.25, 0.31)
                         + vec3(0.22, 0.32, 0.36) * sky09
                         + vec3(0.92, 0.80, 0.58) * key
                         + vec3(0.42, 0.36, 0.20) * sun09 * key;
            value = albedo09 * vec3(1.04, 0.94, 0.88) * light09;
            value += vec3(0.075, 0.145, 0.175) * grazing * (0.28 + 0.72 * sky09);
            value += vec3(0.42, 0.46, 0.44) * reflected;
        } else if (tag09 < 5.4) {
            float tip = clamp((tag09 - 4.0) / 0.86, 0.0, 1.0);
            vec3 tissue = albedo09 * vec3(0.68, 0.58, 0.56);
            float back = max(0.0, dot(-face, source));
            vec3 lightA = vec3(0.10, 0.18, 0.24)
                        + vec3(0.20, 0.28, 0.32) * sky09
                        + vec3(0.62, 0.52, 0.40) * key
                        + vec3(0.28, 0.24, 0.14) * sun09 * key;
            value = tissue * lightA * (0.45 + 0.65 * tip);
            value += vec3(0.24, 0.14, 0.12) * tip * tip * (0.30 * grazing + 0.45 * back + 0.25 * key);
            value += vec3(0.06, 0.09, 0.11) * reflected;
        } else if (tag09 < 9.5) {
            vec3 lightT = vec3(0.12, 0.24, 0.30)
                        + vec3(0.24, 0.36, 0.38) * sky09
                        + vec3(0.95, 0.84, 0.58) * key
                        + vec3(0.46, 0.38, 0.18) * sun09 * key * (0.35 + 0.65 * sky09);
            value = albedo09 * vec3(0.96, 1.02, 0.86) * lightT;
            value += vec3(0.08, 0.18, 0.22) * (1.0 - sky09) * 0.45;
            value += vec3(0.28, 0.34, 0.28) * pow(max(0.0, dot(face, normalize(source + view09))), 26.0);
            value += vec3(0.09, 0.18, 0.19) * grazing * sky09;
        } else if (tag09 < 11.5) {
            vec3 lightM = vec3(0.10, 0.23, 0.31)
                        + vec3(0.26, 0.42, 0.48) * sky09
                        + vec3(0.86, 0.78, 0.60) * key
                        + vec3(0.34, 0.32, 0.18) * sun09 * key * sky09;
            value = albedo09 * lightM;
            value += vec3(0.09, 0.18, 0.24) * (1.0 - sky09) * 0.55;
            value += vec3(0.22, 0.30, 0.34) * reflected * 0.75 + vec3(0.10, 0.22, 0.26) * grazing;
        } else if (tag09 < 12.95) {
            vec3 lightS = vec3(0.09, 0.21, 0.29)
                        + vec3(0.25, 0.39, 0.45) * sky09
                        + vec3(0.82, 0.76, 0.62) * key
                        + vec3(0.26, 0.25, 0.16) * sun09 * key * sky09;
            value = albedo09 * vec3(0.92, 0.96, 1.00) * lightS;
            value += vec3(0.26, 0.32, 0.36) * reflected * 0.65 + vec3(0.08, 0.18, 0.23) * grazing;
        } else {
            // Humpback whale: deep cobalt-slate dorsal + pale pleated ventral bounce + sunlit caustic rim
            vec3 lightW = vec3(0.08, 0.21, 0.31)
                        + vec3(0.26, 0.42, 0.50) * sky09
                        + vec3(0.80, 0.76, 0.66) * key;
            value = albedo09 * vec3(0.86, 0.92, 1.00) * lightW;
            value += vec3(0.24, 0.32, 0.30) * sun09 * key * sky09;
            value += vec3(0.14, 0.28, 0.38) * grazing * (0.35 + 0.65 * sky09);
        }

        outColor = s3Mist(value, worldPos, camPos);
        return;
    }

    // Legacy silver fish & juvenile fry
    vec3 V = normalize(camPos - worldPos);
    vec3 N = normalize(worldNormal);
    if (dot(V, N) < 0.0) N = -N;
    float up = uv0.y;
    float glint = pow(max(0.0, dot(normalize(V + uwSunDir()), N)), 15.0);
    float foil = smoothstep(0.37, 0.56, up) * (1.0 - smoothstep(0.60, 0.72, up));
    float shine = pow(max(0.0, dot(N, uwSunDir())), 2.0);
    float dark = smoothstep(0.48, 0.88, up);
    float side = smoothstep(0.35, 0.75, abs(dot(V, N)));
    float pulse = 0.52 + 0.48 * pow(0.5 + 0.5 * sin(1.17 * time + worldPos.x * 1.78 + worldPos.z * 0.65), 4.0);
    vec3 rgb = mix(vec3(0.32, 0.49, 0.52), vec3(0.021, 0.057, 0.094), dark);
    float lower = 1.0 - smoothstep(0.30, 0.57, up);
    float flank = exp(-s3Sq((up - 0.53) * 13.0));
    float tip = smoothstep(0.66, 0.98, uv0.x);
    float scales = 0.79 + 0.21 * sin(uv0.x * 123.0 + cos(up * 46.0) * 0.84);
    float glancing = pow(1.0 - clamp(abs(dot(N, V)), 0.0, 1.0), 3.0);
    rgb += vec3(0.32, 0.27, 0.14) * shine + vec3(0.78, 0.63, 0.28) * foil * 0.41;
    rgb *= vec3(0.81, 0.85, 0.89) * (0.77 + 0.23 * scales);
    rgb += vec3(0.52, 0.40, 0.19) * flank * scales + vec3(0.09, 0.13, 0.14) * lower;
    rgb *= pulse * (0.70 + 0.58 * side);
    rgb += vec3(2.84, 2.39, 1.11) * glint * pulse;
    rgb += vec3(0.66, 0.54, 0.25) * glancing * (0.1 + shine * 0.82);
    if (uv1.y > 0.26) rgb = mix(vec3(0.053, 0.091, 0.105), vec3(0.26, 0.30, 0.24), 0.55 * tip + 0.31 * lower) + vec3(0.72, 0.58, 0.24) * shine;
    if (uv1.y > 0.78) rgb = vec3(0.013, 0.021, 0.024) + vec3(0.64, 0.48, 0.18) * smoothstep(0.61, 0.81, uv0.x);
    outColor = s3Mist(rgb, worldPos, camPos);
}
