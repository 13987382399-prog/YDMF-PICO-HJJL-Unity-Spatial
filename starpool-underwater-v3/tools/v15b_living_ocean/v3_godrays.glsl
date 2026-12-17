#include "v3_common.glsl"
void v3GodRaysFrag(vec2 uv,vec3 worldPos,vec3 worldNormal,vec3 camPos,float time,out vec3 outColor) {
    if(uv.x>7.5){
        // Flowing Wukong-inspired silky guiding wisp: intermittent incense packets with soft golden-teal core.
        float s=clamp(uv.x-8.,0.,1.);
        float across=abs(uv.y*2.-1.);
        float core=exp(-24.*across*across);
        float sheath=exp(-4.2*across*across)*.36;
        float flow=smoothstep(.16,.88,.5+.5*sin(s*16.5-time*1.95+1.55*uwNoise2D(vec2(s*4.4-time*.42,uv.y*2.))));
        float breath=smoothstep(.18,.80,uwNoise2D(vec2(s*5.6-time*.50,time*.19+.72)));
        float spark=pow(max(0.,sin(s*34.-time*3.35)),14.)*exp(-16.*across*across);
        float ends=smoothstep(0.,.09,s)*(1.-smoothstep(.86,1.,s));
        float camFade=smoothstep(.55,1.85,length(worldPos-camPos));
        float env=ends*camFade*(.16+.84*flow*(.35+.65*breath));
        vec3 silkCol=vec3(2.42,1.80,.90)*core+vec3(.57,1.31,1.27)*sheath+vec3(2.70,2.16,1.18)*spark;
        outColor=silkCol*(env*.29137);
        return;
    }
    vec3 v=normalize(camPos-worldPos);
    vec3 n=normalize(worldNormal);
    float facing=clamp(dot(n,v),0.,1.);
    float radial=sqrt(max(0.,1.-facing*facing));
    if(uv.x>3.5){
        // The shell is three-dimensional: the locus of the rim changes per eye.
        float side=pow(1.-facing,3.);
        float rim=exp(-230.*s3Sq(facing-.21));
        float sheen=pow(max(dot(n,normalize(uwSunDir()+v)),0.),42.);
        float reverse=pow(max(dot(n,normalize(v+vec3(.62,-.77,0.))),0.),22.);
        float fade=smoothstep(.38,1.2,length(worldPos-camPos));
        outColor=(vec3(.21,.36,.46)*(side*.46+rim*.59)+vec3(1.82,1.55,.97)*sheen+vec3(.20,.42,.52)*reverse)*fade*step(.001,facing);
    }else if(uv.x>1.5){
        vec2 p=vec2(uv.x-2.,uv.y)*2.-1.;
        float d=length(p);
        float mask=1.-smoothstep(.89,1.,d);
        float dist=length(worldPos-camPos);
        float nearBokeh=1.-smoothstep(.9,2.8,dist);
        float farBokeh=smoothstep(8.5,16.5,dist);
        float soft=clamp(nearBokeh*.85+farBokeh*.55,0.,1.);
        float pulse=.77+.23*sin(time*1.4+worldPos.x*15.+worldPos.z);
        float disk=exp(-mix(2.8,1.35,soft)*d*d)+nearBokeh*.20*exp(-16.*s3Sq(d-.60));
        outColor=mix(vec3(.24,.54,.58),vec3(.42,.66,.58),nearBokeh*.45)*mask*disk*pulse*.53;
    }else{
        // Solid-angle pearl and soft mantle. The outer geometry is a sphere.
        float d=radial;
        float breath=.91+.09*sin(1.67*time);
        float ring=exp(-1500.*s3Sq(d-.156));
        float flare=(exp(-40.*d*d)*.43+exp(-5.5*d*d)*.19+exp(-13.*d)*2.)*breath;
        outColor=(vec3(1.,.61,.067)*(ring*3.8+flare)+vec3(5.,3.6,.72)*exp(-152.*d*d))*(1.-smoothstep(.84,1.,d))*step(.001,facing);
    }
}
