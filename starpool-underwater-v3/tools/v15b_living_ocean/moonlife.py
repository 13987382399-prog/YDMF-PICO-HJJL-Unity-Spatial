"""Bake the Blender atelier surfaces into two one-pass PICO skinned meshes.
Run: python moonlife.py <output models directory>. Requires NumPy.
Coordinates: +X forward, +Y dorsal, +Z lateral. Atlas UVs are mirrored on
the two sides. Fin veins and wing constellations replace geometry.
"""
import json, struct, sys, zlib
from pathlib import Path
from math import pi, sin, cos, asin, acos, sqrt, tau
import numpy as np


def png(rgb):
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag+data))
    h, w, _ = rgb.shape
    header = struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)
    rows = b''.join(b'\0'+row.tobytes() for row in rgb)
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR', header)+chunk(b'IDAT', zlib.compress(rows, 9))+chunk(b'IEND', b'')


def mix(a,b,t):
    t = np.clip(t,0,1)[...,None]
    return (1-t)*np.asarray(a)+t*np.asarray(b)


def atlas(ray):
    y,x = np.mgrid[0:256,0:512]+.5
    u = np.clip((x-6)/500,0,1)
    v = np.clip((y-6)/168,0,1)
    if ray:
        t = pi*v
        q = np.cos(t)
        c = mix([14,46,114],[24,178,209],.42+.34*np.cos(11*u+3*q)+.26*q)
        c = mix(c,[159,251,255],abs(q)**16*.93)
        c = mix(c,[107,224,255],.46*np.exp(-((t-1.54)/.56)**2)*np.exp(-(u/.16)**2))
        for j in range(3):
            line=.12+.11*j+.15*np.sin(7*u)
            c=mix(c,[210,255,255],np.exp(-((t-line)/.036)**2))
        # Pearl tracks, with fewer dots on the narrower trailing edge.
        for j in range(4):
            a=.06+.013*j
            i=np.clip(np.round((u-a)/.046),0,19-2*j)
            center=a+.046*i
            theta=.59+.48*j+.24*np.sin(10*center+j*.71)
            radius=np.where((i+j)%4==0,.015,.0075)*(1-.42*u)
            d=((u-center)/radius)**2+((t-theta)*(.36-.29*u)/radius)**2
            c=mix(c,[255,248,198] if j==1 else [230,255,255],
                  np.exp(-d*.36)*.48+np.clip(1.7-d,0,1))
        stripe=np.cos(tau*(u-.09*np.sin(2.4*(t-1.55)/1.54)-.16)/.052)
        c=mix(c,[138,242,255],np.maximum(stripe,0)**7*np.clip((t-1.45)*3,0,.72))
    else:
        h=np.cos(pi*v)
        c=mix([255,231,172],[246,130,29],h*.82+.24)
        c=mix(c,[135,47,29],(h-.65)*2.3)
        c=mix(c,[31,138,149],np.exp(-((h-.12-.08*np.cos(9*u))/.155)**2)*.86)
        # Overlapping scallop scales, fading towards the head and belly.
        row=(v-.14)/.059
        scallop=(u-.285)/.036-.5*(np.floor(row)%2)-.35*np.sin((row%1)*pi)
        scale=np.maximum(0,np.cos(tau*scallop))**4
        c=mix(c,[255,223,111],scale*np.clip((u-.23)*16,0,.74)*np.clip((.46-v)*13,0,1)*np.clip((.84-u)*15,0,1))
        i=np.clip(np.round((u-.29)/.038),0,16)
        d=((u-.29-i*.038)*500)**2+((v-.45)*225)**2
        r=np.where(i%4==0,6.6,4.1)
        c=mix(c,[255,255,225],np.exp(-d/(r*r*2))*.55+np.clip(1.7-d/(r*r),0,1))
    # Three strips in the lower atlas share one draw with the body.
    for k,lines in enumerate((9,13,5)):
        a=(x-5-144*k)/134
        b=(y-186)/64
        f=a if k==1 else b
        root=b if k==1 else a
        m=mix([23,111,172] if ray else [242,110,22],[170,252,255] if ray else [255,231,166],.17+root*.82)
        m=mix(m,[255,255,226],.84*np.maximum(0,np.cos(tau*f*lines))**3)
        c=np.where(((y>=180)&(x>=144*k)&(x<144*(k+1)))[...,None],m,c)
    radius=np.hypot(x-472,y-218)
    iris=mix([4,13,35],[85,242,255] if ray else [255,188,50],np.clip((radius-22)/3,0,1))
    iris=mix(iris,[255,255,242],np.exp(-((x-462)**2+(y-208)**2)/24)*3)
    c=np.where(((y>=180)&(x>=432))[...,None],iris,c)
    return png(np.rint(c).clip(0,255).astype('uint8'))


def build(ray,out):
    pos,uv,faces=[],[],[]
    def grid(m,n,fn,reverse=False):
        for i in range(m+1):
            for j in range(n+1):
                p,(x,y)=fn(i/m,j/n)
                pos.append(p)
                uv.append((x/512,y/256))
                if i*j:
                    d=len(pos)-1
                    a,b,c=d-n-2,d-n-1,d-1
                    for tri in ((a,b,d),(a,d,c)):
                        faces.append(tri[::-1] if reverse else tri)

    def eye(x,y,z,r,side):
        def point(u,v):
            # Dome projected onto the atlas so the catchlight stays put.
            a=tau*v
            b=1.96*u
            dx,dy=sin(b)*cos(a),sin(b)*sin(a)
            dz=cos(b)
            if ray:
                # On the cephalic ridge the eyes face forward and slightly up.
                dy,dz=.8660254*dy+.5*dz,.8660254*dz-.5*dy
                dx,dz=.6*dx+.8*dz,.6*dz-.8*dx
            return (x+r*dx,y+r*dy,side*(z+r*dz)),(472-31*sin(b)*cos(a),218-31*sin(b)*sin(a))
        grid(5,12,point,side<0)

    def strip(k,u,v):
        return 5+144*k+134*u,186+64*v

    if ray:
        def wing(u,v):
            s=2*u-1
            a=abs(s)
            t=tau*v
            w=.63*(1-a**.84)**.72+.022*(1-a)
            x=w*cos(t)-.45*a**1.8
            y=.34*a**3-.11*sin(4*a)+.08*sin(7*a)*cos(t)*(1-a**5)
            y+=(.175*(1-a)**6+.043*(1-a)**.55)*sin(t)
            return (.79*x,.76*y,s),(6+500*a,6+168*acos(cos(t))/pi)
        grid(60,24,wing,True)
        for side in (-1,1):
            def horn(u,v):
                x=.39+.405*u
                y=-.078*sin(4*u)+.045*sin(tau*v)*(1-u)
                z=.135+.105*sin(pi*u*.82)+.068*cos(tau*v)*(1-u*u)
                return (.79*x,.76*y,side*.78*z),strip(0,u,.115)
            grid(10,8,horn,side<0)
            eye(.363,.051,.135,.037,side)
        def whip(u,v):
            r=.016*(1-u)+.004
            return (-.34-.99*u,.085*sin(4*u)+.12*u+r*sin(tau*v),.17*sin(3.3*u)*u+r*cos(tau*v)),strip(2,u,v)
        grid(22,6,whip,True)
        def pearl(u,v):
            x,y,z=whip(1,0)[0]
            r=.021*sin(pi*u)
            return (x+.022*cos(pi*u),y+r*sin(tau*v),z-.004+r*cos(tau*v)),(462,208)
        grid(5,8,pearl,True)
    else:
        def body(u,v):
            t=tau*v
            r=sin(pi*u)**.68*(1-.72*u)+.065*np.exp(-((u-.93)/.09)**2)
            z=.39*r*sin(t)+.035*sin(tau*u)
            return (.49-.85*u,.60*z,.158*r*cos(t)),(6+500*u,6+168*acos(sin(t))/pi)
        grid(24,16,body,True)
        for side in (-1,1):
            def tail(u,v):
                x=.32+u*(.38+.76*v**1.6)+.08*sin(pi*u)
                z=side*(.014+.46*u*v+.17*sin(pi*u)*v-.065*sin(pi*u))-.014
                return (-.095-.59*x,.60*z,.065*sin(5*u+v*2)*u),strip(0,u,v)
            grid(12,6,tail,side>0)
            def sail(u,v):
                x=-.59+u*.72+v*(.12+.34*u)*sin(pi*u)**.45
                z=side*(.105-.094*u+.059*sin(pi*u)+v*sin(pi*u)**.6*(.39 if side>0 else .225))
                return (-.095-.59*x,.60*z,.03*v*sin(5*u)),strip(1,u,v)
            grid(16,4,sail,side>0)
            def fin(u,v):
                x=-.45+.61*u+.21*v*u
                return (-.095-.59*x,-.60*(.16*u+.15*sin(pi*u)*v),side*.64*(.158+.22*u-.065*v)),strip(2,u,v)
            grid(9,4,fin,side<0)
            eye(.337,.041,.087,.041,side)
    tex=atlas(ray)
    p=np.array(pos)
    faces=np.array(faces)
    a,b,c=faces.T
    area=np.cross(p[b]-p[a],p[c]-p[a])
    faces=faces[np.linalg.norm(area,axis=1)>1e-10]
    norm=np.zeros_like(p)
    a,b,c=faces.T
    normal=np.cross(p[b]-p[a],p[c]-p[a])
    for k in (a,b,c):
        np.add.at(norm,k,normal)
    # Join lighting at the seam without merging the atlas coordinates.
    _,groups=np.unique(np.round(p,6),axis=0,return_inverse=True)
    combined=np.zeros_like(norm)
    np.add.at(combined,groups.ravel(),norm)
    norm=combined[groups.ravel()]
    norm[np.linalg.norm(norm,axis=1)<1e-10]=[0,1,0]
    norm/=np.linalg.norm(norm,axis=1)[:,None]
    # Local joint pivots and travelling waves.
    bones=[(0,0,0)]
    for s in (-1,1):
        bones.extend([(0,0,s*.18),(0,0,s*.52),(0,0,s*.78)])
    bones.extend([(-.42,0,0),(-.89,0,0)] if ray else [(-.18,0,0),(-.44,0,0)])
    joint=np.zeros((len(pos),4),np.uint16); weight=np.zeros((len(pos),4))
    for i,(x,y,z) in enumerate(p):
        if ray and (x>-.34 or abs(z)>.21):
            b=1 if z<0 else 4
            ids=[0,b,b+1,b+2]; value=abs(z); steps=[.11,.42,.72,1.]
        else:
            ids=[0,7,8];value=-x;steps=[.28,.8,1.4] if ray else [.04,.37,.8]
        k=min(len(ids)-2,max(0,np.searchsorted(steps,value)-1))
        t=np.clip((value-steps[k])/(steps[k+1]-steps[k]),0,1)
        joint[i,:2]=ids[k:k+2];weight[i,:2]=1-t,t
    joint[weight==0]=0
    data=bytearray();views=[];access=[]
    def add(a,typ,dtype='<f4',bounds=False):
        arr=np.array(a,dtype=dtype)
        views.append(dict(buffer=0,byteOffset=len(data),byteLength=arr.nbytes))
        data.extend(arr.tobytes());data.extend(bytes(-len(data)%4))
        row=dict(bufferView=len(views)-1,componentType=5126 if dtype=='<f4' else 5123,count=len(a),type=typ)
        if bounds: row.update(min=arr.min(0).reshape(-1).tolist(),max=arr.max(0).reshape(-1).tolist())
        access.append(row)
        return len(access)-1
    attrs=dict(POSITION=add(p,'VEC3',bounds=True),NORMAL=add(norm,'VEC3'),TEXCOORD_0=add(uv,'VEC2'),
               JOINTS_0=add(joint,'VEC4','<u2'),WEIGHTS_0=add(weight,'VEC4'))
    prim=[dict(attributes=attrs,indices=add(faces.ravel(),'SCALAR','<u2'),material=0)]
    for view in views[:5]: view['target']=34962
    views[5]['target']=34963
    views.append(dict(buffer=0,byteOffset=len(data),byteLength=len(tex)))
    image_view=len(views)-1
    data.extend(tex)
    data.extend(bytes(-len(data)%4))
    materials=[dict(name='Moon silk' if ray else 'Sun silk',doubleSided=True,
        emissiveFactor=[.44,.64,.75] if ray else [.75,.65,.5],
        emissiveTexture=dict(index=0),pbrMetallicRoughness=dict(
            baseColorTexture=dict(index=0),baseColorFactor=[.66,.66,.66,1],
            metallicFactor=0,roughnessFactor=.52))]
    nodes=[dict(name='Swimmer',mesh=0,skin=0,children=[1])]
    ibm=[];samplers=[];channels=[]
    times=np.linspace(0,4.2 if ray else 1.3,81)
    ti=add(times,'SCALAR',bounds=True)
    for i,xyz in enumerate(bones):
        node=dict(name='bone'+str(i),translation=list(xyz))
        if not i:node['children']=list(range(2,len(bones)+1))
        nodes.append(node)
        mat=np.eye(4);mat[3,:3]=-np.array(xyz);ibm.append(mat)
        if not i or (not ray and i<7): continue
        q=[]
        for time in times:
            a=2*pi*time/times[-1]
            if i<7:
                k=(i-1)%3
                angle=(1 if i<=3 else -1)*(.40+.21*k)*sin(a-.65*k)
                q.append((sin(angle/2),0,0,cos(angle/2)))
            else:
                angle=(.19 if ray else .37)*sin(a-(i-7)*.84)
                q.append((0,sin(angle/2),0,cos(angle/2)))
        channels.append(dict(sampler=len(samplers),target=dict(node=i+1,path='rotation')))
        samplers.append(dict(input=ti,output=add(q,'VEC4'),interpolation='LINEAR'))
    skin=dict(skeleton=1,joints=list(range(1,len(nodes))),inverseBindMatrices=add(ibm,'MAT4'))
    doc=dict(asset=dict(version='2.0'),scene=0,scenes=[dict(nodes=[0])],nodes=nodes,meshes=[dict(primitives=prim)],
        images=[dict(bufferView=image_view,mimeType='image/png')],
        textures=[dict(source=0)],materials=materials,skins=[skin],animations=[dict(name='Swim',samplers=samplers,channels=channels)],
        buffers=[dict(byteLength=len(data))],bufferViews=views,accessors=access)
    meta=json.dumps(doc,separators=(',',':')).encode()
    meta+=b' '*(-len(meta)%4)
    raw=struct.pack('<4sIII4s',b'glTF',2,len(data)+len(meta)+28,len(meta),b'JSON')+meta+struct.pack('<I4s',len(data),b'BIN\0')+data
    (out/('moon_ray.glb' if ray else 'star_minnow.glb')).write_bytes(raw)
    print('ray' if ray else 'minnow',len(faces),'triangles',len(raw),'bytes')


if __name__ == '__main__':
    directory=Path(sys.argv[1])
    directory.mkdir(parents=True,exist_ok=True)
    build(True,directory)
    build(False,directory)
