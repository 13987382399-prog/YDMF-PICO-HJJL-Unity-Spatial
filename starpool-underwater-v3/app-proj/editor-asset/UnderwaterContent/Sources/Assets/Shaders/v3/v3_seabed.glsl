#include "v3_common.glsl"
void v3SeabedSandFrag(vec2 uv1,vec3 localPos,vec3 worldPos,vec3 worldNormal,vec3 camPos,float time,float causticsEnabled,out vec3 outColor){
    vec3 p=localPos; vec2 q=p.xz;
    float grain=uwNoise2D(q*215.);
    float grit=uwNoise2D(q*93.);
    float silt=uwNoise2D(q*3.1);
    float meander=uwNoise2D(q*1.77);
    float focusSharp=s3FocusSharp(worldPos,camPos);
    float microFocus=.22+.78*focusSharp;
    float ripple=sin((q.y-.18*q.x)*22.+meander*1.81+uwNoise2D(q*4.)*.37);
    float wave=.98+(.052*ripple+.23*(grit-.5)+.35*(grain-.5))*microFocus+.08*(silt-.5);
    float finger=pow(.5+.5*sin(39.*(q.y-.16*q.x)+1.92*meander+grit*.23),4.)*microFocus;
    wave+=.054*finger;
    float shade=clamp(normalize(worldNormal).y,0.,1.);
    float solar=s3Sun(p,time)*(.44+.85*s3Foam(p,time)*mix(.55,1.,focusSharp));
    float gold=smoothstep(-4.,-2.3,p.z);
    vec3 sand=mix(vec3(.078,.211,.23),vec3(.227,.225,.214),gold);
    sand*=.42+.53*shade;
    sand+=vec3(1.36,.92,.46)*solar*causticsEnabled;
    float fall=1.-.79*smoothstep(.62,4.,p.x);
    float bed=exp(-s3Sq((q.x+.64)*1.83)-s3Sq((q.y+2.4)*4.23));
    sand+=vec3(.29,.245,.18)*bed*(.44+.47*finger);
    float lee=smoothstep(-1.59,-.49,q.x);
    fall*=.52+.48*mix(1.,lee,gold);
    vec2 root=q-vec2(-1.14,-2.53);
    float contact=exp(-s3Sq(root.x*3.23)-s3Sq(root.y*9.0));
    float blades=smoothstep(.48,.72,uwNoise2D(vec2((q.y+q.x*.27)*59.,q.x*1.52)));
    float castMask=exp(-s3Sq((root.x-.24)*2.79)-s3Sq((root.y-.08)*4.98));
    fall*=1.-.43*contact-.17*castMask-.29*castMask*blades;
    fall*=.73+.21*silt;
    sand+=vec3(.25,.196,.128)*pow(.5+.5*ripple,6.)*gold*(.35+.65*meander);
    // Vertex AO comes from the surrounding rock height field. In the trough,
    // cooler indirect light survives even where a ridge blocks the direct key.
    float visible=clamp(uv1.x,0.,1.);
    float openness=clamp(1.-uv1.y,0.,1.);
    float exposure=smoothstep(.14,.93,visible);
    vec3 leeReturn=vec3(.014,.036,.056)*(.42+.58*shade);
    vec3 direct=sand*wave*fall;
    float bright=exposure*(.71+.29*openness);
    float pocket=exp(-s3Sq((q.x+.829)*1.74)-s3Sq((q.y+2.36)*5.83));
    direct+=vec3(.197,.155,.078)*pocket*(.53+.47*finger);
    vec3 lit=mix(leeReturn,direct,.21+.79*bright);
    float ring=s6Shoal(p);
    if(ring>.0001){
        float route=s6Channel(p);
        float filtered=s6Scatter(p);
        float slope=max(dot(normalize(worldNormal),normalize(vec3(-.61,.79,-.23))),0.);
        float turbidity=uwNoise2D(vec2(p.x*.65+p.z*.35,p.z*.85)+.52*silt);
        float pleats=uwNoise2D(vec2(.52*p.z-.29*p.x,3.14*p.x+1.45*p.z)+turbidity*.99);
        float fen=1.-smoothstep(.2,5.4,p.x);
        float bedTone=.81+.15*silt+.09*pleats+.08*turbidity+.10*(grit-.5)+.21*(grain-.5);
        float backward=smoothstep(.10,2.61,p.z);
        vec3 siltTone=mix(vec3(.042,.124,.155),vec3(.213,.239,.209),.81*route+.11*fen);
        siltTone*=bedTone*(.32+.51*slope+.17*shade)*(.21+.79*exposure);
        vec3 pebbles=mix(vec3(.012,.037,.047),siltTone,.39+.61*fen);
        float caustic=s3Foam(p,time)*mix(.55,1.,focusSharp);
        vec3 transmitted=vec3(.397,.427,.258)*(.33+.47*turbidity+.49*caustic);
        float key=filtered*(.08+.92*exposure)*(.5+.5*openness)*(.1+.9*slope);
        pebbles+=transmitted*key*causticsEnabled;
        pebbles+=vec3(.051,.062,.045)*route*backward*exposure*(.44+.77*pleats);
        float wash=exp(-s3Sq((p.x+.09)*1.67)-s3Sq((p.z-.4)*1.10));
        pebbles+=vec3(.102,.092,.062)*wash*(.34+.89*caustic)*exposure;
        float backwater=smoothstep(.32,2.73,p.z);
        float curve=.18+.21*p.z-.65*sin(p.z*.83-1.8);
        float sunPath=exp(-s3Sq((p.x-curve)/(.86+.154*p.z)));
        float cobble=uwNoise2D(q*2.94+vec2(.014*time,.031*time));
        float poolLine=sin(q.y*3.22-q.x*1.76+.85*meander+.80*turbidity+.33*sin(q.x*2.+time*.29));
        float pool=exp(-24.*poolLine*poolLine)*smoothstep(.23,.73,meander*.58+cobble*.42);
        float gloss=.37*caustic+.42*pool+.54*sunPath*pool+.14*pow(max(0.,slope),3.);
        float glen=.32+.68*sunPath;
        vec3 chalk=vec3(.25,.263,.225)*(.69+.31*bedTone);
        vec3 stoneShadow=vec3(.04,.081,.09);
        vec3 directK=chalk*(.09+.64*slope)*(.62+.38*exposure)*(.42+.58*glen)*(.87+.33*(grain-.5));
        vec3 reeds=vec3(.8,.61,.281)*glen*gloss*(.49+.69*turbidity)*(.26+.74*openness)*exposure;
        float shadow=exp(-s3Sq((p.x-1.27)*2.88)-s3Sq((p.z-3.72)*4.01));
        float grassAO=1.-.68*shadow;
        vec3 sheltered=mix(stoneShadow,directK+reeds,.12+.88*exposure)*grassAO;
        pebbles=mix(pebbles,sheltered,backwater);
        lit=mix(lit,pebbles,ring);
    }
    // Module 2: Organic seagrass meadow root detritus & damp olive-sand blending
    float m1=exp(-s3Sq((q.x+1.26)*1.65)-s3Sq((q.y+2.54)*1.35));
    float m2=exp(-s3Sq((q.x+0.52)*0.95)-s3Sq((q.y-3.05)*1.65));
    float meadowBed=clamp((m1+m2)*(0.65+0.35*silt),0.0,1.0)*0.27183;
    lit=mix(lit,lit*vec3(0.42,0.56,0.38)+vec3(0.008,0.018,0.009),meadowBed);
    float trenchDim=clamp(1.0-0.68*smoothstep(0.8,4.4,p.x)-0.42*smoothstep(0.6,-1.4,p.y),0.14,1.0);
    lit*=trenchDim;
    outColor=s3Mist(lit,worldPos,camPos);
}
