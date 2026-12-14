import json,struct
from pathlib import Path
import numpy as np
root=Path('app/src/main/assets/models')
def mesh(name,p,n,c,idx,blend=True,uv=None,tex=None):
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
    if uv is not None:
        uv=np.asarray(uv,dtype='<f4').reshape(-1,2)
        assert len(uv)==len(p) and np.isfinite(uv).all()
        assert uv.min()>=0 and uv.max()<=1 and idx.max()<len(uv)
        data=tex.read_bytes()
        j['images']=[dict(bufferView=5,mimeType='image/png')]
        j['textures']=[dict(source=0)]
        mat['pbrMetallicRoughness']['baseColorTexture']=dict(index=0)
        j['bufferViews'].append(dict(buffer=0,byteLength=uv.nbytes,byteOffset=len(buf)))
        j['accessors'].append(dict(bufferView=4,count=len(uv),componentType=5126,type='VEC2'))
        j['meshes'][0]['primitives'][0]['attributes']['TEXCOORD_0']=4
        buf.extend(uv.tobytes())
        j['bufferViews'].append(dict(buffer=0,byteLength=len(data),byteOffset=len(buf)))
        buf.extend(data)
        buf.extend(bytes(-len(buf)%4))
    j['buffers']=[dict(byteLength=len(buf))]
    js=json.dumps(j).encode()
    js+=b' '*(-len(js)%4)
    (root/name).write_bytes(struct.pack('<4sIIII',b'glTF',2,28+len(js)+len(buf),len(js),0x4e4f534a)+js+struct.pack('<I4s',len(buf),b'BIN\0')+buf)
    print(name,len(p),idx.size//3)

def grid(w,h):
    a=np.arange(w*h).reshape(h,w)[:-1,:-1].flatten()
    return np.stack([a,a+w,a+1,a+1,a+w,a+w+1],1)
assets=Path('../starpool-render-assets-v1')
pi=np.pi
def sheet(name,xyz,rgba,uv=None,tex=None,blend=True):
    p=np.stack(xyz,-1)
    h,w=p.shape[:2]
    mesh(name+'.glb',p.reshape(-1,3),np.tile([0,0,1],(h*w,1)),np.broadcast_to(rgba,(h,w,4)).reshape(-1,4),grid(w,h),blend,uv,tex)
u,v=np.meshgrid(np.linspace(0,1,193),np.linspace(0,1,97))
a=(u-.5)*2*pi
b=(.5-v)*pi
sheet('cavern',[16*np.sin(a)*np.cos(b),16*np.sin(b),-16*np.cos(a)*np.cos(b)],[.38,.41,.94,1],np.stack([u,v],-1),assets/'sky/SCENE_SHORE_Sky_Equirect_8192.png',False)
# Project the artwork onto the walls, the two islets and a horizontal pool.
u,v=np.meshgrid(np.linspace(0,1,321),np.linspace(0,1,201))
x=(u-.5)*3.15
y=(.5-v)*1.575
depth=np.minimum(6.6,1.04/np.maximum(.01,-y))
for cx,cy,rx,ry in [(.663,.741,.079,.058),(.278,.722,.065,.034)]:
    depth-=.39*np.exp(-((u-cx)/rx)**4-((v-cy)/ry)**4)
edge=np.clip(np.minimum.reduce([u,1-u,v,1-v])/.085,0,1)
edge=edge*edge*(3-2*edge)
sheet('shore',[x*depth,y*depth,-depth],np.stack([u*0+.42,u*0+.43,u*0+1,edge],-1),np.stack([u,v],-1),assets/'plates/SCENE_SHORE_Plate_4096.png')
x,y=np.meshgrid(np.linspace(-1,1,97),np.linspace(-1,1,33))
a=np.exp(-3*x*x-5*(y+.22*np.sin(5*x)+.1*np.sin(12*x))**2)
a*=np.maximum(0,1-x*x)*(1-y*y)*(.65+.17*np.sin(10*x+5*y)+.12*np.cos(21*x-4*y))
sheet('mist',[x*4,y*.89,.24*np.sin(3*x)],np.stack([x*0+.105,x*0+.33,x*0+.59,a*.62],-1))
x,z=np.meshgrid(np.linspace(-1,1,99),np.linspace(-1,1,137))
f=np.clip(.44+.24*np.sin(z*92+x*2)+.31*np.sin(141*z+np.sin(8*x)*2),0,1)
a=np.exp(-6*x*x-4*z*z)*f
sheet('glimmer',[x*.58,x*0,z*1.02],np.stack([x*0+1,x*0+.6,x*0+.2,a*.73],-1))
x,z=np.meshgrid(np.linspace(-4,4,245),np.linspace(-5.7,-1.64,191))
a=np.maximum(0,np.sin(41*z+np.sin(6*x+z)*2+np.cos(15*z-3*x))*.5+.5)**9
a*=np.clip(np.cos(3*x-2*z)+np.sin(6*x+4*z),0,1)*np.exp(-.38*x*x-1.1*(z+3.2)**2)
sheet('wavelets',[x,.004*np.sin(13*z),z],np.stack([x*0+.16,x*0+.53,x*0+.85,a*.31],-1))
angle,r=np.meshgrid(np.linspace(0,2*pi,81),np.array([.53,.58,.62,.91,.97,1.0]))
opacity=np.broadcast_to(np.array([0,.15,0,0,.37,0])[:,None],r.shape)
sheet('shore_ring',[r*np.cos(angle),0*r,r*np.sin(angle)],np.stack([r*0+.29,r*0+.74,r*0+.93,opacity],-1))
