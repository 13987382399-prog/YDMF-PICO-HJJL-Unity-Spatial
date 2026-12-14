// =============================================================================
// TASK 05 (V3.3) — Hero Translucent Wet-Gel Moon Jellyfish Shader
// Fixes from Round-3 Visual QA Test 7 (keeping PASS clover, canals, roots & pulse!):
//   - Rich saturated chromatic wet-gel palette (pre-tonemap saturation so ACES + cyan
//     medium never washes bell/oral arms into cold milky grey-white!):
//       * Iridescent lavender-periwinkle upper dome (#9EA8F5 -> #C4A2F0)
//       * Warm backlit rose-peach / sunlit coral lower margin & lobes (#FF8A7A)
//       * Luminous coral-rose 4-leaf clover gonad flower + soft lilac-peach radial canals
//       * Warm translucent rose-peach gossamer ruffled oral-arm silk
//   - Razor-crisp wet-gel clearcoat dome specular gleam (roughness ~0.06)
//   - Solid 3D triangular-tube marginal tentacles with smooth alpha tip fade (ZERO dotted aliasing!)
// =============================================================================
#include "v3_common.glsl"

void v3JellyVert(vec2 uv0, vec2 uv1, vec3 localPos, vec3 worldPos, float time, float phase, out vec3 outOffset) {
    float v = clamp(1.0 - uv0.y, 0.0, 1.0);
    float part = uv1.x;
    float tentSeed = 1.0 - uv1.y;

    float cycle = time * 1.65 + phase;

    float rimWave = sin(cycle - 1.85) + 0.25 * sin(2.0 * (cycle - 1.85) - 0.5);
    float rimContract = -0.17 * rimWave;
    float rimVert = 0.042 * sin(cycle - 1.05);

    float isBellOrInner = 1.0 - smoothstep(0.55, 0.72, part);
    float bellT = clamp(v / 0.38, 0.0, 1.0);
    float innerT = clamp((v - 0.40) / 0.14, 0.0, 1.0);
    float effBellT = mix(bellT, innerT * 0.65, smoothstep(0.35, 0.50, part));
    float rimWeight = smoothstep(0.06, 1.0, effBellT);
    float bellWave = sin(cycle - rimWeight * 1.85) + 0.25 * sin(2.0 * (cycle - rimWeight * 1.85) - 0.5);
    float bellRad = -0.17 * bellWave * pow(rimWeight, 1.20) * isBellOrInner;
    float bellVert = 0.042 * sin(cycle - rimWeight * 1.05) * isBellOrInner;

    float isTrailing = smoothstep(0.70, 0.82, part);
    float tentT = clamp((v - 0.56) / 0.44, 0.0, 1.0);
    float anchorW = (1.0 - smoothstep(0.0, 0.35, tentT)) * isTrailing;
    float freeW   = pow(tentT, 1.25) * isTrailing;

    vec3 flow = uwSampleFlowField(worldPos, time - tentT * 1.05);
    float whipPhase = cycle - 1.55 - tentT * 5.6 + tentSeed * 6.283;
    float whipAmp = mix(0.075, 0.115, smoothstep(0.88, 0.98, part));
    float swayX = (flow.x * 0.22 + whipAmp * sin(whipPhase)) * freeW;
    float swayZ = (flow.z * 0.18 + whipAmp * 0.82 * cos(whipPhase * 0.90 + 0.9)) * freeW;
    float pullY = 0.038 * sin(cycle - 0.85 - tentT * 3.0) * freeW;

    float totalRad = bellRad + rimContract * anchorW;
    float totalVert = bellVert + rimVert * anchorW + pullY;

    outOffset = vec3(
        localPos.x * totalRad + swayX,
        totalVert,
        localPos.z * totalRad + swayZ
    );
}

void v3JellyFrag(
    vec2 uv0,
    vec2 uv1,
    vec3 worldPos,
    vec3 worldNormal,
    vec3 camPos,
    float time,
    float phase,
    out vec3 outColor,
    out float outOpacity
) {
    float u = uv0.x;
    float v = clamp(uv0.y, 0.0, 1.0);
    float part = uv1.x;

    vec3 N = normalize(worldNormal);
    vec3 V = normalize(camPos - worldPos);
    vec3 sunD = uwSunDir();

    float frontFace = dot(N, V) >= 0.0 ? 1.0 : -1.0;
    vec3 Nf = N * frontFace;
    float nDotV = clamp(abs(dot(Nf, V)), 0.0, 1.0);
    float fresnel = pow(1.0 - nDotV, 2.25);

    float isBell  = 1.0 - smoothstep(0.20, 0.35, part);
    float isInner = smoothstep(0.32, 0.48, part) * (1.0 - smoothstep(0.60, 0.75, part));
    float isOral  = smoothstep(0.72, 0.82, part) * (1.0 - smoothstep(0.90, 0.96, part));
    float isTent  = smoothstep(0.92, 0.98, part);

    // 1. SATURATED IRIDESCENT LAVENDER -> WARM ROSE-PEACH WET-GEL BELL (ZERO cold grey-white!)
    float bellT = clamp(v / 0.38, 0.0, 1.0);
    float pleat16 = 0.5 + 0.5 * cos(u * 6.28318 * 16.0);
    float canalMain = pow(0.5 + 0.5 * cos(u * 6.28318 * 16.0), 10.0) * smoothstep(0.10, 0.95, bellT);
    float marginBand = smoothstep(0.56, 1.0, bellT);
    float sparkle = pow(smoothstep(0.74, 0.95, uwNoise2D(vec2(u * 52.0, bellT * 26.0))), 3.0) * smoothstep(0.38, 0.96, bellT);

    vec3 gelPeriwinkle = vec3(0.46, 0.52, 1.02);  // vibrant iridescent lavender-periwinkle upper dome!
    vec3 gelRosePink   = vec3(1.04, 0.48, 0.56);  // warm sunlit rose-pink lower bell!
    vec3 gelPeachMargin= vec3(1.12, 0.62, 0.42);  // glowing sunlit coral-peach scalloped margin!
    vec3 bellCol = mix(gelPeriwinkle, gelRosePink, smoothstep(0.22, 0.74, bellT));
    bellCol = mix(bellCol, gelPeachMargin, marginBand * (0.45 + 0.55 * pleat16));
    // Soft lilac-peach glowing radial canals (NOT stark chalky white!)
    bellCol += vec3(0.96, 0.68, 0.86) * canalMain * 0.52 + vec3(1.15, 0.88, 0.74) * sparkle * 0.85;

    // 2. LUMINOUS WARM CORAL-ROSE 4-LEAF CLOVER GONAD FLOWER
    float innerT = clamp((v - 0.40) / 0.14, 0.0, 1.0);
    float ang = u * 6.28318;
    float lobe = pow(abs(sin(2.0 * ang)), 0.72);
    float rOuter = 0.14 + 0.50 * lobe;
    float rInner = 0.08 + 0.28 * lobe;
    float petalRing = smoothstep(rInner - 0.10, rInner + 0.04, innerT)
                    * (1.0 - smoothstep(rOuter - 0.08, rOuter + 0.10, innerT));
    float petalBorder = exp(-pow((innerT - (rOuter - 0.05)) * 14.0, 2.0)) * smoothstep(0.10, 0.40, lobe);
    float hubGlow = exp(-innerT * innerT * 28.0) * 0.65;
    float innerCanals = pow(0.5 + 0.5 * cos(ang * 16.0), 10.0) * smoothstep(0.32, 0.95, innerT) * (1.0 - smoothstep(0.86, 1.0, innerT));
    float cloverAlpha = clamp(petalRing * 0.62 + petalBorder * 0.76 + hubGlow * 0.44 + innerCanals * 0.34, 0.0, 0.92);

    vec3 cloverCoral = vec3(1.18, 0.34, 0.22);   // rich luminous rose-coral petal outline!
    vec3 cloverPeach = vec3(1.12, 0.66, 0.44);   // warm sunlit peach interior!
    vec3 innerCol = mix(cloverPeach, cloverCoral, clamp(petalBorder * 1.2 + (1.0 - petalRing) * 0.3, 0.0, 1.0));
    innerCol = mix(innerCol, vec3(0.98, 0.70, 0.82), innerCanals * 0.55);

    // 3. WARM ROSE-PEACH GOSSAMER RUFFLED ORAL ARMS & 3D ANTI-ALIASED TENTACLES
    float trailT = clamp((v - 0.56) / 0.44, 0.0, 1.0);
    float uRibbon = abs(u * 2.0 - 1.0);
    float frillWave = 0.5 + 0.5 * sin(trailT * 42.0 + u * 12.0);
    float laceFeather = 1.0 - smoothstep(0.78, 1.0, uRibbon);
    vec3 oralCore = vec3(1.08, 0.46, 0.48); // rich warm backlit coral-rose silk core!
    vec3 oralEdge = vec3(1.15, 0.76, 0.58); // warm peach-gold sunlit frilled lace margin!
    vec3 oralCol  = mix(oralCore, oralEdge, smoothstep(0.22, 0.88, uRibbon) * (0.72 + 0.28 * frillWave));
    vec3 tentCol  = mix(vec3(1.06, 0.62, 0.58), vec3(0.76, 0.68, 1.02), trailT);

    vec3 baseCol = bellCol * isBell + innerCol * isInner + oralCol * isOral + tentCol * isTent;

    // 4. HIGH-GLOSS WET-GEL CLEARCOAT SPECULAR + WARM IRIDESCENT FRESNEL (matching 02-入水初见.png!)
    vec3 H = normalize(sunD + V);
    vec3 H2 = normalize(normalize(vec3(0.15, 0.95, 0.25)) + V); // overhead Snell skylight glint!
    float wetSpecPin   = pow(max(dot(Nf, H), 0.0), 150.0) * 3.20 * isBell;
    float wetSpecSnell = pow(max(dot(Nf, H2), 0.0), 85.0) * 1.45 * isBell;
    float wetSpecSheen = pow(max(dot(Nf, H), 0.0), 22.0) * 0.45 * isBell;
    float backScatter  = pow(clamp(dot(-V, sunD), 0.0, 1.0), 1.7) * 0.62;
    float sunDiff = max(dot(Nf, sunD), 0.0);
    float bioPulse = 0.92 + 0.14 * sin(time * 1.65 + phase);

    // Saturated iridescent lavender-to-warm-peach Fresnel rim (ZERO chalky grey!)
    vec3 rimTint = mix(vec3(0.72, 0.74, 1.12), vec3(1.14, 0.64, 0.52), 0.35 + 0.65 * marginBand);
    vec3 lit = baseCol * (0.64 + 0.48 * sunDiff + backScatter) * bioPulse
             + rimTint * fresnel * (1.05 * isBell + 0.65 * isOral + 0.42 * isTent)
             + vec3(1.00, 0.96, 0.90) * (wetSpecPin + wetSpecSnell + wetSpecSheen);
    // Warm translucent subsurface glow inside 4-leaf clover & peach-rose oral arms
    lit += vec3(1.10, 0.42, 0.28) * isInner * cloverAlpha * 0.62;
    lit += vec3(1.04, 0.52, 0.44) * isOral * 0.32 * (1.0 - trailT * 0.55);

    float caust = uwSampleCaustics(worldPos, Nf, time);
    lit += vec3(1.15, 0.96, 0.64) * caust * 0.22 * isBell;

    // 5. AIRY GLASSY WET-GEL OPACITY + SMOOTH 3D TUBE TENTACLE ALPHA FADE
    float opBell  = 0.06 + 0.64 * fresnel + 0.20 * canalMain + 0.22 * marginBand * pleat16 + 0.24 * sparkle + clamp(wetSpecPin * 0.35, 0.0, 0.45);
    float opInner = cloverAlpha;
    float oralFade = 1.0 - smoothstep(0.68, 1.0, trailT);
    float opOral  = (0.20 + 0.46 * smoothstep(0.18, 0.84, uRibbon) * (0.75 + 0.25 * frillWave) + 0.24 * fresnel) * laceFeather * (0.12 + 0.88 * oralFade);
    // 3D triangular-prism tentacles have constant 360-degree visibility; fade alpha cleanly over final 35%!
    float tentFade = 1.0 - smoothstep(0.55, 0.98, trailT);
    float opTent  = (0.52 + 0.22 * fresnel) * tentFade;

    outOpacity = clamp(opBell * isBell + opInner * isInner + opOral * isOral + opTent * isTent, 0.0, 0.92);
    lit = uwSoftHighlight(lit, 1.62);
    outColor = uwApplyWaterMedium(lit, worldPos, camPos);
}
