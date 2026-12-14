"""Build S4's low-frequency surface, suspended haze and translucent medusa."""
import json,struct
from pathlib import Path
import numpy as np
root=Path('app/src/main/assets/models')
def read(name):
    raw=(root/name).read_bytes()
    end=20+struct.unpack_from('<I',raw,12)[0]
    meta=json.loads(raw[20:end])
    def array(i):
        a=meta['accessors'][i]
        v=meta['bufferViews'][a['bufferView']]
        dtype={5126:'<f4',5125:'<u4',5123:'<u2'}[a['componentType']]
        dim=dict(SCALAR=1,VEC2=2,VEC3=3,VEC4=4)[a['type']]
        return np.frombuffer(raw,dtype,a['count']*dim,end+8+v.get('byteOffset',0)+a.get('byteOffset',0)).reshape(-1,dim)
    return array

def mesh(name,p,n,c,idx,blend=True):
    buf=bytearray()
    mat=dict(doubleSided=True,alphaMode='BLEND' if blend else 'OPAQUE',
        extensions={'KHR_materials_unlit':{}},pbrMetallicRoughness={'metallicFactor':0})
    j=dict(asset={'version':'2.0'},scene=0,scenes=[dict(nodes=[0])],nodes=[dict(mesh=0)],
        extensionsUsed=['KHR_materials_unlit'],materials=[mat],bufferViews=[],accessors=[],
        meshes=[dict(primitives=[dict(attributes={'POSITION':0,'NORMAL':1,'COLOR_0':2},indices=3,material=0)])])
    assert idx.max()<len(p) and len(p)==len(n)==len(c)
    for i,data in enumerate([p,n,np.clip(c,0,1),idx.flatten()]):
        a=np.asarray(data,dtype='<u4' if i==3 else '<f4')
        assert np.isfinite(a).all()
        j['bufferViews'].append(dict(buffer=0,byteLength=a.nbytes,byteOffset=len(buf)))
        j['accessors'].append(dict(bufferView=i,count=len(a),componentType=5125 if i==3 else 5126,
            type=['VEC3','VEC3','VEC4','SCALAR'][i],min=np.atleast_1d(a.min(0)).tolist(),max=np.atleast_1d(a.max(0)).tolist()))
        buf.extend(a.tobytes())
    if name=='standing.glb':
        uv=np.array([[0,1],[1,1],[0,0],[1,0]],dtype='<f4')
        j['bufferViews'].append(dict(buffer=0,byteLength=uv.nbytes,byteOffset=len(buf)))
        j['accessors'].append(dict(bufferView=4,count=4,componentType=5126,type='VEC2'))
        j['meshes'][0]['primitives'][0]['attributes']['TEXCOORD_0']=4
        buf.extend(uv.tobytes())
    j['buffers']=[dict(byteLength=len(buf))]
    js=json.dumps(j).encode()
    js+=b' '*(-len(js)%4)
    (root/name).write_bytes(struct.pack('<4sIIII',b'glTF',2,28+len(js)+len(buf),len(js),0x4e4f534a)+js+struct.pack('<I4s',len(buf),b'BIN\0')+buf)
    print(name,len(p),idx.size//3)

def grid(w,h):
    a=np.arange(w*h).reshape(h,w)[:-1,:-1].flatten()
    return np.stack([a,a+w,a+1,a+1,a+w,a+w+1],1)

# Mild intersecting gravity waves. Underwater critical angle is about 48.6 degrees.
mesh('standing.glb',np.array([[-.5,-.216,0],[.5,-.216,0],[-.5,.784,0],[.5,.784,0]]),np.tile([0,0,1],(4,1)),np.ones((4,4)),np.array([0,1,2,2,1,3]))
def zone(d):
    def curve(x):
        v=np.clip(x,0,1)
        return v*v*(3-2*v)
    return .43-.35*curve((d-3)/5)+.88*curve((d-14)/6)
u=np.linspace(-1,1,245)
x,z=np.meshgrid(u*7+10*u**5,np.linspace(-32,12,361))
height=np.zeros_like(x)
for k,l,amp,phase in [(1.8,.63,.062,0),(-.85,2.9,.029,1.1),(3.9,-1.6,.014,3),(1.1,5.3,.008,2.7)]:
    height+=amp*np.sin(x*k+z*l+phase+.39*np.sin(.9*x+.52*z))
height+=.013*np.sin(x*9+z*4+1.4*np.sin(z*3))+.006*np.cos(z*13-x*7)
dz,dx=np.gradient(height,z[:,0],x[0])
norm=np.sqrt(1+dx*dx+dz*dz)
h=2.85+height
cosine=(h-dx*x-dz*z)/(norm*np.sqrt(x*x+z*z+h*h))
window=.5+.5*np.tanh((cosine-.661)/.088)
sun=np.exp(-((x+.65)**2+(z+.55)**2)/3.4)
rgb=np.array([.004,.046,.09])+window[...,None]*np.array([.018,.24,.34])*(1+1.45*dx[...,None])
rgb+=sun[...,None]*np.array([.13,.34,.39])*(1+1.7*dz[...,None])
glints=np.clip((dx+.55*dz+.105)*3,0,1)**3
rgb=(np.array([.008,.061,.13])+glints[...,None]*[.14,.39,.49]+.32*rgb)*zone(-z)[...,None]
rgb=np.maximum(rgb,[.003,.014,.032])+np.maximum(dx*.4-dz*.3,0)[...,None]*zone(-z)[...,None]*[.19,.4,.46]
mesh('smooth_sea.glb',np.stack([x,4.01+height,z],2).reshape(-1,3),
     (np.stack([dx,-np.ones_like(x),dz],2)/norm[...,None]).reshape(-1,3),
     np.column_stack([rgb.reshape(-1,3),(.94-.64*zone(-z)**.65).flatten()]),grid(x.shape[1],x.shape[0]),blend=True)

# Soft, nonuniform density, zero at all edges.
x,y=np.meshgrid(np.linspace(-1,1,49),np.linspace(-1,1,25))
q=np.sin(7*x+3*y)+.56*np.cos(12*y-4*x)+.24*np.sin(22*x+14*y)
alpha=(1-x*x)**2*(1-y*y)**2*(.18+.072*q)
mesh('drift.glb',np.stack([x*6,y*2.45,.55*q],2).reshape(-1,3),np.tile([0,0,1],(x.size,1)),
     np.column_stack([np.tile([.013,.039,.057],(x.size,1)),alpha.flatten()*1.75]),grid(49,25))

a=read('v3_jellyfish_hero.glb')
p,n,uv,parts,idx=map(a,range(5))
v=1-uv[:,1]
rim=np.exp(-((v-.37)/.049)**2)
light=np.maximum(0,n@[-.36,.86,.34])**6
line=(.5+.5*np.cos(uv[:,0]*32*np.pi))**9
rgba=np.tile([.065,.24,.88,.39],(len(p),1))
rgba+=np.outer(rim,[.06,.52,.17,.35])+np.outer(light,[.41,.49,.24,.18])+np.outer(line,[.1,.1,.09,.09])
inner=(parts[:,0]>.35)&(parts[:,0]<.72)
rgba[inner]=[.38,.24,.96,.48]
arms=parts[:,0]>=.72
rgba[arms]=[.23,.29,.96,.64]
rgba[arms,3]*=np.clip((1.06-v[arms])*3.5,.08,1)
# Radial canals follow the real dome. The internal folds glow more at their crests.
angle=np.arctan2(p[:,2],p[:,0])
radius=np.hypot(p[:,0],p[:,2])
canals=(.5+.5*np.cos(12*angle+radius*2))**16
bell=parts[:,0]<.35
rgba[bell]+=np.outer((canals*.65+np.exp(-((p[:,1]-.045)/.038)**2))[bell],[.07,.28,.19,.15])
fold=.5+.5*np.cos(angle*4+radius*6)
rgba[inner]=np.array([.26,.23,.86,.52])+np.outer(fold[inner],[.24,.37,.14,.27])
faces=idx.reshape(-1,3)
assert np.all(arms[faces]==arms[faces[:,0],None])
for name,mask in [('medusa_blue.glb',~arms),('medusa_trails.glb',arms)]:
    remap=np.cumsum(mask)-1
    mesh(name,p[mask],n[mask],rgba[mask],remap[faces[mask[faces[:,0]]]])

# Tint the same topography as the caustics, with a small vertical separation.
a=read('v3_seabed.glb')
mesh('sand_tint.glb',a(0)+[0,.018,0],a(1),np.column_stack([np.tile([.002,.016,.045],(len(a(0)),1))*zone(-a(0)[:,2,None]),.97-.51*zone(-a(0)[:,2])]),a(3))
