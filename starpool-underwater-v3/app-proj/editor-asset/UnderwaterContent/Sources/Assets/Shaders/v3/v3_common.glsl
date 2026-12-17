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

// Directional water return approximation, sampled consistently by the far
// dome, surface limit and distance fog. No screen-space stripe or hard band.
vec3 uwLookWaterReturn(vec3 rd, vec3 camPos) {
    vec3 source = uwWaterScatterColor(rd);
    float bank = smoothstep(-0.64, 0.54, rd.x);
    vec3 deep = mix(vec3(0.60, 0.86, 0.80), vec3(0.51, 0.54, 0.51), bank);
    vec3 bed = mix(vec3(0.92, 1.19, 0.94), vec3(0.74, 1.00, 0.87), bank);
    float farY = camPos.y + 23.0 * rd.y;
    float curl = rd.x + 0.22;
    float bedHeight = -1.00 + 0.57 * exp(-5.5 * curl * curl);
    // Integrate three path intervals instead of a single far intersection.
    // This softens the transition from green bed return into open deep water.
    vec3 heights = camPos.y + rd.y * vec3(12.0, 22.0, 34.0);
    vec3 baseBounce = 1.0 - smoothstep(vec3(bedHeight - 1.72),
                                     vec3(bedHeight + 2.20), heights);
    float bottomBounce = dot(baseBounce, vec3(0.25, 0.47, 0.28));
    float upper = smoothstep(4.0, 7.9, farY);
    vec3 gain = mix(deep, bed, bottomBounce);
    return source * mix(gain, vec3(0.96, 0.97, 0.97), upper);
}

vec3 uwApplyWaterMedium(vec3 objColor, vec3 worldPos, vec3 camPos) {
    vec3 v = worldPos - camPos;
    float d = length(v);
    vec3 rd = v / max(d, 0.0001);

    float dEff = max(0.0, d - 2.4);
    vec3 sigma = vec3(0.140, 0.060, 0.047);
    // Past the near layers, lower local contrast without adding a bright fog wall.
    float remote = smoothstep(5.8, 15.5, d);
    vec3 T = exp(-sigma * dEff) * (1.0 - 0.19 * remote);

    float edgeFade = 1.0 - smoothstep(13.5, 23.5, d);
    T *= edgeFade;

    vec3 scatter = mix(uwWaterScatterColor(rd), uwLookWaterReturn(rd, camPos),
                       smoothstep(3.2, 15.8, d));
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

// Shared world-space solar aperture. The same refracted ray above the sand and
// across a rock crown maps to one surface coordinate; no eye- or object-space UV.
vec2 uwSolarFootprint(vec3 p) {
    vec3 sun = uwSunDir();
    return p.xz + (4.35 - p.y) * sun.xz / sun.y;
}

float uwSolarWindow(vec2 surfaceXZ) {
    vec2 q = (surfaceXZ - vec2(-3.40, -5.45)) * vec2(0.40, 0.245);
    return exp2(-1.35 * dot(q, q));
}

// Reuse the original phase field (including its time scale) for every receiver.
// Reduce low-level haze without changing the location of the fine caustic ridges.
vec3 uwFocusedCaustic(float field, float windowLight) {
    float focus = field * (0.66 + 0.45 * smoothstep(0.04, 0.34, field));
    return vec3(2.00, 1.50, 0.54) * focus * (0.72 + 0.68 * windowLight);
}

// Match the base response through midtones. Roll the highest channel into a
// 0.97 shoulder and scale the other two proportionally to preserve hue.
vec3 uwReceiverExposure(vec3 radiance) {
    vec3 c = uwSoftHighlight(max(radiance, vec3(0.0)), 1.44);
    float peak = max(max(c.r, c.g), c.b);
    float excess = max(peak - 0.70, 0.0);
    return c * ((0.70 + 0.27 * excess / (0.27 + excess)) / max(peak, 0.70));
}

// Give the lower receivers a longer penumbra down the central channel.
// This controls only direct-light amplitude, never the moving interference UV.
float uwReceiverWindow(vec3 worldPos) {
    vec2 lightCoord = uwSolarFootprint(worldPos);
    lightCoord.y += 0.68 * max(0.0, -5.45 - lightCoord.y);
    return uwSolarWindow(lightCoord);
}


// SEA03 | ocean colour is a function of ray direction & distance, not screen UV.
float s3Sq(float x){return x*x;}
// A continuous transition between the lee of the reef and the abyss, in metres.
float s6Shoal(vec3 p){
    return 1.-smoothstep(.20,1.50,-p.z-.69*abs(p.x));
}
float s6Channel(vec3 p){
    float x=p.x+1.55*sin(.48*p.z-.23)-.35;
    return exp(-s3Sq(x/(1.02+.117*max(0.,p.z))));
}
float s6Scatter(vec3 p){
    // Light from the same surface window, broken by the cliffs behind the diver.
    float back=smoothstep(.84,4.8,p.z);
    float left=exp(-s3Sq((p.x+4.78)*.62)-s3Sq((p.z-.92)*.78));
    return clamp(back*(.24+.53*s6Channel(p))+.77*left,0.,1.);
}
vec3 s3Water(vec3 d){
    vec3 r=normalize(d);
    float y=smoothstep(-.55,.58,r.y);
    float abyssDown=smoothstep(.08,-.58,r.y);
    float abyssRight=smoothstep(-.05,.72,r.x);
    vec3 deepAbyss=vec3(.0018,.0145,.03853);
    vec3 c=mix(deepAbyss,vec3(.007,.125,.275),y);
    c=mix(c,deepAbyss,clamp(abyssDown*.68+abyssRight*.38*(1.-smoothstep(.15,.65,r.y)),0.,.84));

    // Radial perspective-fanning underwater god rays radiating from Snell's window
    vec3 sunCone=normalize(vec3(-.56,.72,-.42));
    float a=max(1e-4,dot(r,sunCone));
    float light=pow(a,5.2);
    float key=pow(a,26.);
    float sky=pow(max(1e-4,dot(r,normalize(vec3(-.68,.76,-.32)))),52.);
    vec2 f=r.xy+vec2(r.z*.13,r.z*.03);
    float var=uwNoise2D(f*7.)-.5;
    vec3 uAx=normalize(cross(sunCone,vec3(0.,0.,1.)));
    vec3 vAx=cross(sunCone,uAx);
    vec2 sunPlane=vec2(dot(r,uAx),dot(r,vAx));
    float fanAng=atan(sunPlane.y,sunPlane.x);
    float fanRad=length(sunPlane);
    float fanBase=uwNoise2D(vec2(fanAng*3.4+1.2,fanRad*1.35+var*.18));
    float fanSoft=uwNoise2D(vec2(fanAng*7.8+fanBase*.45,fanRad*2.1));
    float fanDetail=uwNoise2D(vec2(fanAng*16.5-fanSoft*.35,fanRad*3.2));
    float shaftLayer=.56+.26*fanBase+.14*fanSoft+.08*fanDetail;
    float fanFalloff=exp(-fanRad*2.55)*smoothstep(-.28,.42,r.y);
    c*=1.+.10*var+.03*(fanSoft-.5);
    c+=vec3(.022,.105,.072)*light*(.62+.38*fanBase)*(1.-.58*abyssDown);
    c+=vec3(.052,.128,.108)*fanFalloff*shaftLayer;
    c+=(vec3(.092,.148,.076)*key+vec3(.36,.42,.19)*sky)*(.55+.45*shaftLayer);

    float rear=smoothstep(-.35,.76,r.z);
    float lee=smoothstep(.14,.90,-r.x)*smoothstep(-.77,.03,r.z);
    float above=smoothstep(.52,.97,r.y);
    float col=uwNoise2D((r.xz+r.y*.09)*6.5+var);
    float openness=pow(max(1e-4,dot(r,normalize(vec3(-.36,.35,1.)))),5.);
    float wash=pow(max(1e-4,dot(r,normalize(vec3(-.42,.94,-.36)))),2.);
    float fillFade=1.-.75*abyssDown;
    c+=vec3(.004,.112,.078)*(openness*rear+lee*.66)*(.76+.3*col)*fillFade;
    c+=vec3(.075,.167,.109)*above*(.19+.83*wash)*(.64+.48*col);

    float backGlow=smoothstep(.10,.88,r.z);
    float canopy=pow(max(1e-4,dot(r,normalize(vec3(-.42,.58,1.)))),18.);
    float pocket=pow(max(1e-4,dot(r,normalize(vec3(.22,.146,1.)))),12.);
    float band=dot(vec3(.82,.65,.26),r);
    float azure=uwNoise2D(vec2(16.*band+var*.27,r.y*2.7));
    float sheen=uwNoise2D(vec2(48.*band+.38*azure,r.y*4.));
    float opened=(.47+.46*azure+.17*sheen);
    c+=vec3(.002,.118,.082)*pocket*(.75+.38*col)*fillFade*(1.-.55*abyssRight);
    c+=vec3(.124,.20,.093)*canopy*opened;
    c+=vec3(.016,.052,.034)*backGlow*(.26+.65*wash)*fillFade;
    return c;
}
float s3Focus(vec3 w,vec3 eye){
    return smoothstep(3.8,15.8,length(w-eye));
}
float s3FocusSharp(vec3 w,vec3 eye){
    return 1.-s3Focus(w,eye);
}
vec3 s3Mist(vec3 color,vec3 w,vec3 eye){
    vec3 d=w-eye;
    float len=length(d);
    float far=smoothstep(4.,21.,len);
    float dof=s3Focus(w,eye);
    float path=max(0.,len-2.);
    vec3 tr=exp(-path*vec3(.056,.050,.038)*(1.+1.92*far))*(1.-.38*far);
    vec3 ink=s3Water(d);

    float abyssDepth=smoothstep(1.35,-1.65,w.y);
    float abyssDist=smoothstep(8.,21.5,len);
    float abyssRight=smoothstep(1.6,8.5,w.x);
    float abyss=clamp(abyssDist*(.55+.45*abyssRight)+abyssDepth*.52,0.,1.);
    ink=mix(ink,vec3(.0018,.0155,.0395),abyss*.72);

    vec3 rd=normalize(d);
    vec3 sunAxis=normalize(vec3(-.54,.46,-.70));
    float broad=pow(max(1e-4,dot(rd,sunAxis)),5.5);
    float core=pow(max(1e-4,dot(rd,normalize(vec3(-.52,.42,-.74)))),14.);
    vec3 rU=normalize(cross(sunAxis,vec3(0.,0.,1.)));
    vec3 rV=cross(sunAxis,rU);
    float fAng=atan(dot(rd,rV),dot(rd,rU));
    float fanSoftA=uwNoise2D(vec2(fAng*4.2+.8,rd.y*1.5));
    float fanSoftB=uwNoise2D(vec2(fAng*9.5+fanSoftA*.35,rd.y*2.2));
    float nearSlice=smoothstep(2.4,8.2,len)*(1.-.35*smoothstep(13.,22.,len));
    float midSlice=smoothstep(6.,15.,len);
    float rayMask=smoothstep(-.24,.38,rd.y)*(1.-smoothstep(2.4,8.8,w.x))*smoothstep(-2.4,1.4,w.x);
    vec3 veil=(vec3(.14573,.172,.092)*(0.26*core*(.45+.35*fanSoftA+.25*fanSoftB)*nearSlice)
              +vec3(.018,.062,.058)*(0.34*broad*(.50+.30*fanSoftA+.20*fanSoftB)*midSlice))*rayMask;

    // Fade remote terrain into the same water colour before it terminates at 29 m.
    float s6Far=smoothstep(14.,26.,len)*s6Shoal(w);
    tr*=mix(1.0,0.72,smoothstep(8.5,16.5,len)*(smoothstep(-0.8,-3.5,w.x)+0.5*smoothstep(1.4,3.2,w.y)));
    tr*=1.-s6Far;
    vec3 litCol=color*(1.-.36*abyssDepth*smoothstep(4.5,13.5,len));
    vec3 luma=vec3(dot(litCol,vec3(.299,.587,.114)));
    litCol=mix(litCol,mix(luma,ink,.45),dof*.42719);
    vec3 ret=litCol*tr+ink*(1.-tr)+veil+ink*(dof*dof*.14);
    return ret;
}
float s3Sun(vec3 p, float t){
    // The sun corridor falls diagonally across the broken bench in model space.
    vec2 q=vec2(p.x+1.22+(p.y-1.7)*.89,p.z+8.55-.17*(p.y-1.7));
    q.y-=q.x*.31;
    float scatter=uwNoise2D(q*1.8+vec2(.046*t,.021*t))-.5;
    float window=exp(-s3Sq(q.x*.343)-s3Sq(q.y*.86+scatter*.67));
    vec2 q2=vec2(p.x+1.55+(p.y-1.5)*.85,p.z+4.85);
    float forePool=.42*exp(-s3Sq(q2.x*.58)-s3Sq(q2.y*.95));
    float dapple=.58+.42*smoothstep(.18,.84,uwNoise2D(q*.92+vec2(.085*t,-.055*t))*.65+uwNoise2D(q*2.15+vec2(-.06*t,.09*t))*.35);
    float depthGate=1.-smoothstep(2.2,6.2,p.x);
    vec2 n=p.xz+vec2(1.29,2.83);
    float nook=exp(-s3Sq(n.x*1.65)-s3Sq((n.y+n.x*.18)*2.5));
    float gate=smoothstep(.69,1.2,p.y+.159*p.x-.103*(abs(p.z)-8.))*(1.-smoothstep(2.24,2.72,p.y+.161*p.x));
    return ((window*gate+forePool)*dapple*depthGate)+.127*nook;
}
vec2 s3Hash22(vec2 p){
    vec3 p3=fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
    p3+=dot(p3,p3.yzx+33.33);
    return fract((p3.xx+p3.yz)*p3.zy);
}
float s3VoronoiCaustic(vec2 uv, float t){
    vec2 g=floor(uv), f=fract(uv);
    float d1=8., d2=8.;
    for(int j=-1;j<=1;j++){
        for(int i=-1;i<=1;i++){
            vec2 b=vec2(float(i),float(j));
            vec2 h=s3Hash22(g+b);
            vec2 o=.5+.42*sin(t*.72+6.28318*h);
            vec2 r=b+o-f;
            float d=dot(r,r);
            if(d<d1){d2=d1;d1=d;}
            else if(d<d2){d2=d;}
        }
    }
    float edge=sqrt(max(1e-5,d2))-sqrt(max(1e-5,d1));
    return exp(-edge*11.5);
}
float s3Foam(vec3 p, float t){
    vec2 f=p.xz+vec2(.76,-.22)*p.y;
    vec2 warp=vec2(uwNoise2D(f*1.15+vec2(.05*t,-.03*t)),uwNoise2D(f*1.35+vec2(-.04*t,.06*t)))-.5;
    float c1=s3VoronoiCaustic(f*1.55+warp*.45+vec2(.11*t,-.07*t),t*1.05);
    vec2 f2=mat2(.8,.6,-.6,.8)*(f*2.35)-warp*.35+vec2(-.08*t,.09*t);
    float c2=s3VoronoiCaustic(f2,t*.85+2.4);
    float net=.72*c1+.56*c2+.95*(c1*c2);
    float swell=.55+.45*uwNoise2D(f*.65+vec2(.06*t,.04*t));
    return (.06193+1.38*net)*swell;
}
