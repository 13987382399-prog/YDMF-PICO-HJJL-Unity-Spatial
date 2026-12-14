from pathlib import Path
from math import sin,cos,pi
import random,json,struct
import numpy as np
from PIL import Image

root=Path('starpool-s4/app/src/main/assets/models')
r=random.Random(42)
def palette(name):
    a=np.asarray(Image.open('starpool-render-assets-v1/elements/T_'+name+'_Abyss.png'))
    p=a[a[:,:,3]>180,:3]/255.
    return p[p[:,2].argsort()]
leaf,grass,large,small=map(palette,['BigLeaf','GrassTuft','Crystal','CrystalSmall'])
verts=[]; faces=[]
lights=[]
emission=[]
walls=[]
roots=[]
def tri(a,b,c,color):
    i=len(verts)
    for v in (a,b,c): verts.append([*v,*np.clip(color,0,1)**2.2])
    faces.append((i,i+1,i+2))
def strip(a,b,col):
    for j in range(len(a)-1):
        tri(a[j],b[j],b[j+1],col)
        tri(a[j],b[j+1],a[j+1],col*.95)
def plant(o,h,hero):
    lights.append([*o[:1],o[1]+h*.36,o[2],h*.94])
    pal=leaf if hero else grass
    for k in range(7):
        ang=k*2.4+o[2]; d=np.array([cos(ang),0,sin(ang)])
        side=np.array([-sin(ang),0,cos(ang)])
        col=pal[int(len(pal)*r.uniform(.55,.98))]
        if k%3==1: col=np.array([.48,.42,.98])
        for j in range(13):
            t=j/12
            p=o+h*(d*t*(.74-.08*k)+np.array([0,.09*k+t*(.78-.48*t+.016*k),0]))
            w=h*(.094 if hero else .054)*sin(pi*t)**.78
            row=[p-side*w,p+[0,w*.31,0]-side*w*.035,p+[0,w*.31,0]+side*w*.035,p+side*w]
            if j:
                for m,f in enumerate([.86,1.48,1.02]):
                    hue=np.array([.23,.74,.93]) if k%3!=1 else np.array([.54,.38,.98])
                    pigment=.47*col+.53*hue
                    strip(prev[m:m+2],row[m:m+2],pigment*f*(.52+.31*sin(t*pi)))
                    for vi,vertex in enumerate(verts[-6:]):
                        rel=np.array(vertex[:3])-o
                        along=np.dot(rel,d)/(.001+h*(.74-.08*k))
                        vein=np.exp(-abs(np.dot(rel,side))/(.009*h))
                        glow=(.055+.39*vein+.12*along**3)*(.24+.76*sin(pi*.78*along)**2)
                        emission.append((len(verts)-6+vi,hue**2*glow))
            prev=row
def crystal(o,h,count):
    lights.append([o[0],o[1]+h*.35,o[2],-h*2.1])
    pal=small if count==3 else large
    for k in range(count):
        a=k*2.4
        rad=0 if not k else .31
        d=np.array([cos(a),0,sin(a)])*rad
        size=h*(1 if not k else r.uniform(.36,.72))
        roots.append((len(verts),o+h*d*.91))
        for j,(y,w) in enumerate([(0,.19),(.67,.25),(1,0)]):
            row=[o+h*d*(.91+y*.57)+size*np.array([w*cos(i*pi/3),y,w*sin(i*pi/3)]) for i in range(7)]
            if j:
                for i in range(6):
                    c=pal[int(len(pal)*r.uniform(.53,.97))]
                    tint=np.array([.32,.28,.86])+.17*c
                    strip(prev[i:i+2],row[i:i+2],tint*(.73+.16*cos(a+i*1.047)+.09*j))
                    for vi,vertex in enumerate(verts[-6:]):
                        rise=(vertex[1]-o[1])/size
                        band=np.exp(-((rise-.67)/.16)**2)
                        shine=.23+.17*cos(i*1.047+a)+.28*band+.22*rise
                        emission.append((len(verts)-6+vi,np.array([.13,.10,.68])*shine+np.array([.04,.16,.18])*rise**3))
            prev=row
for s in [-1,1]:
    for i in range(72):
        z=6-i*.48
        deep=min(1,max(0,(-z-13)/9))
        x=2.05-.92*deep+.4*sin(z*.86+s)+.15*r.random()
        row=[]
        for j,(dx,y) in enumerate([(0,-2.2),(.38,-1.14),(1.15,-.62),(1.65,.16),(2.2,.36),(2.58,2.6),(3.2,4.8)]):
            row.append(np.array([s*(x+dx+r.uniform(-.21,.21)),y+r.uniform(-.16,.16),z]))
        if i:
            for j in range(6):
                walls.extend([(last[j],row[j],row[j+1]),(last[j],row[j+1],last[j+1])])
                strip(last[j:j+2],row[j:j+2],np.array([.035,.15,.22])*r.uniform(.52,1.14))
        last=row
        if z < -21: continue
        if i%8==2 and z>-18:
            crystal(.55*row[1]+.45*row[2],r.uniform(.31,.56),3)
        elif i%8 in (0,4,5,6):
            plant(row[2]-[0,.07,0],r.uniform(.65,1.12),False)
        if i%8 in (0,5) or (deep>.3 and i%8==7):
            plant(row[4]-[0,.09,0],r.uniform(.94,1.72),True)
        if i==19: plant(row[3],2.35,True)

# Intersect every crystal foot with the same triangles used by the renderer.
A,B,C=np.asarray(walls).transpose(1,0,2)
U,V=B-A,C-A
det=U[:,0]*V[:,2]-V[:,0]*U[:,2]
def wall(p):
    x,z=p[0]-A[:,0],p[2]-A[:,2]
    u=(x*V[:,2]-z*V[:,0])/det
    v=(z*U[:,0]-x*U[:,2])/det
    hit=(u>=-1e-7)&(v>=-1e-7)&(u+v<=1.0000001)
    assert hit.any(),p
    return (A[:,1]+u*U[:,1]+v*V[:,1])[hit].max()
floating=0
for start,p in roots:
    block=verts[start:start+72]
    base=[v for v in block if abs(v[1]-p[1])<1e-7]
    floating+=any(v[1]>wall(v) for v in base)
    offset=wall(p)-p[1]
    for v in block: v[1]+=offset
    for v in base: v[1]=min(v[1],wall(v))-.045
    assert len(base)==18 and all(v[1]<wall(v) for v in base)
    assert max(v[1]-wall(v) for v in block)>0
print('crystals',len(roots),'loose before fitting',floating,'after 0')
# Terraced closing wall, with the bases embedded in each ledge.
# Continuous concave wall. Ledges follow the strata, leaving the centre quiet.
def shore(x,y):
    return np.array([x,y,-24.34-.26*(y+1.6)+.091*x*x+.09*sin(3*x+y)])
for j in range(35):
    row=[]
    for i in range(-30,31):
        x=i*.18
        y=-2.4+j*.23+.12*sin(1.6*x+j*.25)+.055*abs(x)
        row.append(shore(x,y))
    if j:
        for i in range(60):
            strip(back[i:i+2],row[i:i+2],np.array([.054,.19,.265])*(.88+.16*sin(j*.95+i*.25)+r.uniform(-.09,.09)))
    back=row
gems=[(-2.45,-.92,.57),(-3.34,1.44,.45),(2.56,.55,.39),(3.56,2.65,.42),(3.15,-1.12,.48)]
beds=[(-3.6,-.45,1.18),(-2.25,.37,1.28),(-1.62,.22,.71),(-3.04,2.22,1.62),(-2.14,1.8,.85),(-4.2,.87,.82),(1.61,-.83,.93),(2.07,-.59,1.13),(3.64,.03,1.31),(2.35,1.43,1.18),(3.26,1.68,1.31),(1.87,1.21,.63),(4.11,2.04,.8)]
for x,y,h in gems+beds:
    p=shore(x,y)
    w=.5*h
    lip=[p+[-w,-.04,.22],p+[0,0,.5],p+[w,.04,.24]]
    strip([shore(v[0],v[1])-[0,0,.15] for v in lip],lip,np.array([.08,.25,.32]))
    strip(lip,[v-[0,.35,.67] for v in lip],np.array([.04,.15,.22]))
    if (x,y,h) in gems: crystal(p+[0,-.12,.26],h,3)
    else: plant(p+[0,-.09,.25],h,True)
buf=bytearray()
doc=dict(asset={'version':'2.0'},scene=0,scenes=[dict(nodes=[0])],nodes=[dict(mesh=0)],
    extensionsUsed=['KHR_materials_unlit'],materials=[dict(doubleSided=True,extensions={'KHR_materials_unlit':{}},
    pbrMetallicRoughness=dict(metallicFactor=0,roughnessFactor=1),emissiveFactor=[0,0,0])],
    meshes=[dict(primitives=[dict(attributes=dict(POSITION=0,COLOR_0=1,NORMAL=2),indices=3,material=0)])],
    bufferViews=[],accessors=[])
v=np.array(verts,dtype='<f4')
pos=v[:,:3]
d=-pos[:,2]
v[:,3:]*=(.51-.34*np.clip((d-3)/5,0,1)+.61*np.clip((d-14)/6,0,1))[:,None]
ids,energy=zip(*emission)
ix=np.asarray(ids)
v[ix,3:]=np.clip(v[ix,3:]+np.asarray(energy)*(.75+.23*np.clip((d[ix]-14)/6,0,1))[:,None],0,1)
n=np.cross(pos[1::3]-pos[::3],pos[2::3]-pos[::3])
n[np.linalg.norm(n,axis=1)<1e-9]=[0,1,0]
n/=np.linalg.norm(n,axis=1)[:,None]
for i,a in enumerate([pos,v[:,3:],n.repeat(3,axis=0),np.array(faces,dtype='<u4').flatten()]):
    doc['bufferViews'].append(dict(buffer=0,byteOffset=len(buf),byteLength=a.nbytes))
    doc['accessors'].append(dict(bufferView=i,componentType=5125 if i==3 else 5126,count=len(a),
        type='SCALAR' if i==3 else 'VEC3',min=np.atleast_1d(a.min(0)).tolist(),max=np.atleast_1d(a.max(0)).tolist()))
    buf.extend(a.tobytes())
doc['buffers']=[dict(byteLength=len(buf))]
j=json.dumps(doc).encode()
j+=b' '*(-len(j)%4)
(root/'abyss_banks.glb').write_bytes(struct.pack('<4sIIII',b'glTF',2,28+len(j)+len(buf),len(j),0x4e4f534a)+j+struct.pack('<I4s',len(buf),b'BIN\0')+buf)
(root.parent/'banks.csv').write_text('\n'.join(','.join(map(str,line)) for line in lights))
print(len(faces),len(buf))

# Preserve V3 animation UVs while fitting slimmer fish and a fuller bell.
for species in ('fish','jellyfish'):
    file='v3_'+species+'_hero.glb'
    source=Path('starpool-underwater-v3/app-proj/app/src/main/assets/models')/file
    raw=source.read_bytes()
    end=20+struct.unpack_from('<I',raw,12)[0]
    meta=json.loads(raw[20:end])
    binary=bytearray(raw[end+8:])
    attrs=meta['meshes'][0]['primitives'][0]['attributes']
    def array(key):
        ac=meta['accessors'][attrs[key]]
        view=meta['bufferViews'][ac['bufferView']]
        assert ac['componentType']==5126
        return np.ndarray((ac['count'],3),dtype='<f4',buffer=binary,
            offset=view.get('byteOffset',0)+ac.get('byteOffset',0),strides=(view.get('byteStride',12),4))
    xyz=array('POSITION')
    normals=array('NORMAL')
    if species=='fish':
        scale=np.array([1.12,.66,.65])
        xyz*=scale
        normals/=scale
    else:
        y=xyz[:,1].copy()
        xyz[:,1]=np.where(y>0,y*1.32,y*1.08)
        normals[:,1]/=np.where(y>0,1.32,1.08)
    normals/=np.maximum(np.linalg.norm(normals,axis=1)[:,None],1e-8)
    ac=meta['accessors'][attrs['POSITION']]
    ac.update(min=xyz.min(0).tolist(),max=xyz.max(0).tolist())
    if species=='fish':
        # Project the approved left-facing reference onto both flanks of the mesh.
        fish=np.asarray(Image.open('starpool-element-assets/T_Fish_Abyss.png'))
        ys,xs=np.where(fish[:,:,3]>100)
        u=xs.max()-(xyz[:,0]-xyz[:,0].min())/np.ptp(xyz[:,0])*np.ptp(xs)
        v=ys.max()-(xyz[:,1]-xyz[:,1].min())/np.ptp(xyz[:,1])*np.ptp(ys)
        color=[]
        for x,y in zip(u.astype(int),v.astype(int)):
            line=np.flatnonzero(fish[:,x,3]>100)
            color.append(fish[line[np.argmin(abs(line-y))],x,:3] if len(line) else [50,160,206])
        data=((np.asarray(color)/255.)**2.2).astype('<f4')
        attrs['COLOR_0']=len(meta['accessors'])
        meta['accessors'].append(dict(bufferView=len(meta['bufferViews']),componentType=5126,count=len(data),type='VEC3'))
        meta['bufferViews'].append(dict(buffer=0,byteOffset=len(binary),byteLength=data.nbytes))
        binary.extend(data.tobytes())
        meta['buffers'][0]['byteLength']=len(binary)
        meta.setdefault('extensionsUsed',[]).append('KHR_materials_unlit')
        meta['materials']=[dict(doubleSided=True,extensions={'KHR_materials_unlit':{}},pbrMetallicRoughness=dict(metallicFactor=0))]
        meta['meshes'][0]['primitives'][0]['material']=0
    js=json.dumps(meta).encode()
    js+=b' '*(-len(js)%4)
    (root/file).write_bytes(struct.pack('<4sIIII',b'glTF',2,28+len(js)+len(binary),len(js),0x4e4f534a)+js+struct.pack('<I4s',len(binary),b'BIN\0')+binary)
    print(species,len(xyz))
