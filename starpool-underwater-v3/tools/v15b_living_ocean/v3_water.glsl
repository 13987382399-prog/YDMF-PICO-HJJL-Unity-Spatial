#include "v3_common.glsl"
#include "v3_waves.glsl"
void v3SkyFrag(vec3 worldPos, vec3 camPos, out vec3 outColor){
    outColor=s3Water(worldPos-camPos);
}
void v3OceanSurfaceVert(vec3 worldPos,float time,out vec3 outOffset){
    vec3 delta; vec3 up;
    v3EvalGerstner(worldPos.xz,time*.64,delta,up);
    outOffset=vec3(0.,3.88,0.)+.39*delta;
}
void v3OceanSurfaceFrag(vec3 worldPos,vec3 camPos,float time,out vec3 outColor){
    vec3 ray=worldPos-camPos;
    float dist=length(ray);
    vec3 d=normalize(ray);
    vec3 disp; vec3 n;
    vec2 p=worldPos.xz;
    v3EvalGerstner(p,time*.64,disp,n);
    vec2 drift; vec2 q; vec2 fold;
    v3WindFold(p,disp,time*.64,drift,q,fold);
    vec2 capillary=v3RippleSlope(v3WindBasis()*(p*vec2(2.8,5.07))+1.16*fold+vec2(.23,-.16)*time);
    vec2 ripple=v3RippleSlope(mat2(.98,.18,-.18,.98)*(p*vec2(6.1,10.9))+.34*capillary-vec2(.25,.27)*time);
    vec2 slope=.65*n.xz+.26*fold+.16*capillary+.081*ripple;
    vec3 N=normalize(vec3(slope.x,1.,slope.y));
    float c=clamp(dot(d,N),0.,1.);
    float k=pow(max(0.,dot(d,normalize(vec3(-.69,.73,-1.)))),27.)*smoothstep(.367,.54,d.y);
    float scatter=pow(max(dot(d,normalize(vec3(-.58,.66,-1.))),0.),8.);
    vec3 water=s3Water(d);
    float incidence=smoothstep(0.32,0.78,c);
    float softCrest=pow(max(1e-4,smoothstep(0.42,0.86,c)),2.2)*(0.45+0.35*fold.y+0.25*capillary.x);
    float shimmer=pow(max(1e-4,smoothstep(0.50,0.88,c)),3.2)*smoothstep(0.18,0.88,0.48+fold.x+drift.y);
    float glitter=(softCrest*0.41729+shimmer*0.34)*(0.58+0.42*drift.x+0.24*ripple.x);
    float film=0.52+0.48*(incidence-0.50)+0.16*fold.y+0.12*capillary.x;
    vec3 crest=vec3(0.95,1.12,0.78)*glitter;
    float fade=1.-smoothstep(15.,21.,dist);
    float surround=max(smoothstep(-.81,.07,d.z),smoothstep(.56,.98,d.y));
    float nearZenith=smoothstep(.21,.83,d.y);
    float spread=pow(max(0.,dot(d,normalize(vec3(-.47,.96,-.32)))),2.2);
    float pane=smoothstep(.16,.76,drift.y+.5+fold.y*.27);
    float glimmer=smoothstep(.32,.81,.37+.37*fold.x+capillary.y*.52+.26*ripple.x);
    float lens=surround*nearZenith*fade;
    vec3 veil=vec3(.084,.183,.147)*(.19+.91*spread)*(.21+.32*pane+.24*glimmer+.16*fold.y);
    float leeShine=pow(max(0.,dot(d,normalize(vec3(-.46,.66,1.)))),39.);
    veil+=vec3(2.29,2.29,1.08)*leeShine*(.09+.43*glitter+.32*glimmer+.24*pane);
    outColor=water*(1.+(film-.5)*scatter*fade*.33)+crest*k*fade+lens*veil;
}
