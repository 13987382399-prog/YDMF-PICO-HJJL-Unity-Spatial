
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
