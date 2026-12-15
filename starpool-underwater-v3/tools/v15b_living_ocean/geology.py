"""Real scale Sea03 fissure field. No reference image or reprojection at runtime."""
import numpy as np,json,sys,struct,random
from math import sin,cos,tau,sqrt,exp,copysign,hypot
from pathlib import Path
out=Path(sys.argv[1]); r=random.Random(26379); U=r.uniform
class Mesh:
 def __init__(self): self.v=[];self.t=[]
 def add(self,x,y,z,u,v,a=.8,b=.5):
  self.v.append((x,y,z,u,v,a,b));return len(self.v)-1
 def tri(self,i,j,k):self.t.append((i,j,k))
 def quad(self,a,b,c,d):self.t.extend([(a,b,c),(a,c,d)])
 def save(self,name):
  vv=np.array(self.v); f=np.array(self.t,dtype='u4')
  xyz=vv[:,:3]; n=np.zeros_like(xyz); fc=xyz[f]
  fn=np.cross(fc[:,1]-fc[:,0],fc[:,2]-fc[:,0]); L=np.linalg.norm(fn,axis=1)
  assert np.all(L>1e-12),name
  for i in range(3): np.add.at(n,f[:,i],fn/np.sqrt(np.maximum(L[:,None],1e-16)))
  n/=np.maximum(np.linalg.norm(n,axis=1,keepdims=True),.00000001)
  assert np.isfinite(vv).all() and np.min(np.linalg.norm(n,axis=1))>.9
  material={'name':name,'doubleSided':True,'pbrMetallicRoughness':{'metallicFactor':0,'roughnessFactor':.67}}
  g={'asset':{'version':'2.0','generator':'StarPool Sea03'},'scene':0,'scenes':[{'nodes':[0]}],'nodes':[{'mesh':0,'name':name}],'meshes':[{'name':name,'primitives':[{'attributes':{'POSITION':0,'NORMAL':1,'TEXCOORD_0':2,'TEXCOORD_1':3},'indices':4,'material':0}]}],'materials':[material],'accessors':[],'bufferViews':[]}
  b=b''
  for i,arr in enumerate([xyz,n,vv[:,3:5],vv[:,5:7],f.reshape((-1,1))]):
   raw=arr.astype('<f4' if i<4 else '<u4').tobytes()
   g['bufferViews'].append({'buffer':0,'byteOffset':len(b),'byteLength':len(raw),'target':34962 if i<4 else 34963})
   acc={'bufferView':i,'componentType':5126 if i<4 else 5125,'count':len(arr),'type':['SCALAR','VEC2','VEC3'][arr.shape[1]-1]}
   if i==0:acc.update(min=xyz.min(0).tolist(),max=xyz.max(0).tolist())
   g['accessors'].append(acc); b+=raw
  g['buffers']=[{'byteLength':len(b)}]; h=json.dumps(g,separators=(',',':')).encode()
  h+=b' '*((-len(h))%4)
  raw=struct.pack('<4sIII4s',b'glTF',2,28+len(h)+len(b),len(h),b'JSON')+h+struct.pack('<I4s',len(b),b'BIN\x00')+b
  (out/('s03_'+name+'.glb')).write_bytes(raw)
  print(name,len(xyz),'vertices',len(f),'tris',len(raw),'bytes')
rocks=Mesh(); sand=Mesh(); leaves=Mesh(); ember=Mesh()
def s(t):return min(max(t,0),1)
def ease(t):t=s(t);return t*t*(3-2*t)
def north(x,d):
 # sand cradle in the lee of the outcrop; a steep underwater talus slope drops away on the right
 return (.15-.224*x+.057*d+.16*sin(.96*d+x*.49)+.073*sin(x*2.73+d*1.56)+.027*sin(x*5.-d*3.4)
  +.092*exp(-((x+1.24)**2+(d-2.86)**2)*1.8)-2.81*ease((x+.8-.20*d)/3.8)-1.65*ease((d-6)/5)-.23*max(0,d-11)
  -.27*ease((x+1.07)/1.25)*ease((6.-d)/2.4)+.14*exp(-((x+.63)**2*2.1+(d-2.66)**2*3.8)))
exec((Path(__file__).parent/'bathymetry06.py').read_text())
def grid(mesh,xs,ds):
 rows=[]
 for j,d in enumerate(ds):
  row=[]
  for i,x in enumerate(xs):
   h=floorTop(x,d)
   a=mesh.add(x,h,-d,x*.2,d*.2)
   row.append(a)
   if i*j:mesh.quad(rows[-1][i-1],rows[-1][i],a,row[i-1])
  rows.append(row)
grid(sand,xs06,ds06)
def signpow(x,p):return copysign(abs(x)**p,x)
def block(x,d,y,w,l,h,angle=0.,sx=-.13,sd=.075,shape=.53,detail=24,style='ledge'):
 # Siliceous slate with a folded seam, slanted shear and irregular split corners.
 phase=U(0,6.28); side=U(-.37,.40); shear=U(-.23,.19); color=U(.13,.92)
 ring=[]; sx+=U(-.054,.054);sd+=U(-.046,.05)
 n=detail; noise=U(.032,.092)
 for i in range(n):
  a=tau*(i+U(-.21,.21))/n
  amp=1.+noise*(sin(3*a+phase)+.51*sin(7*a+2*phase)+.39*sin(11*a-phase))
  u=(signpow(cos(a),shape)+.104*shear*sin(a))*w*amp;v=signpow(sin(a),shape)*l*amp
  ring.append((u*cos(angle)-v*sin(angle),v*cos(angle)+u*sin(angle),U(-.035,.035)))
 sections=[(.41,-.014,.98),(.79,.006,.99),(.95,-.008,.96),(1.,-.027,.76),(.992,-.08,.64),(.918,-.29,.54),(.976,-.33,.47),(.96,-.94,.41),(.90,-1.08,.31)]
 if style=='shard':sections=[(.71,.0,1.),(1.,-.24,.86),(.87,-.96,.39)]
 if style=='wall':sections=[(.5,0,.92),(.83,-.008,.98),(.94,-.04,.90),(1.,-.075,.77),(.969,-.19,.72),(.912,-.29,.49),(.90,-.38,.40),(.949,-.42,.76),(.96,-.45,.69),(.869,-.74,.48),(.79,-.77,.31),(.86,-.80,.50),(.74,-1.1,.34)]
 latest=[]; peak=rocks.add(x,y,-d,.5,.5,1.,color)
 for k,(radius,base,ao) in enumerate(sections):
  layer=[]
  for i,(u,v,cut) in enumerate(ring):
   a=tau*i/n
   fac=radius*(1+U(-.026,.026)+.026*sin(5*a+phase+k*.84))
   dx=u*fac+base*w*side
   dd=v*fac+base*l*shear
   level=base+(.019*sin(3*a+phase)+.013*sin(7*a+phase)+.026*sin(a+2.*phase))*(.21 if k<3 else 1.)+U(-.009,.009)
   ht=level*h+(.048*h*sin(a+phase+k*.165) if style=='wall' else 0)+sx*dx+sd*dd+min(w,l)*cut
   layer.append(rocks.add(x+dx,y+ht,-d-dd,i/n,k/len(sections),ao,color))
  for i in range(n):
   if latest:rocks.quad(latest[i-1],layer[i-1],layer[i],latest[i])
   else:rocks.tri(peak,layer[i-1],layer[i])
  latest=layer
 bottom=rocks.add(x,y-1.22*h,-d,0.,0.,.3,color)
 for i in range(n):rocks.tri(bottom,latest[i],latest[i-1])
# Main broken terrace. Nonuniform shear and diagonal shoreline; right cliff cut.
for j,(d,start,end,scale) in enumerate([(6.48,-4.7,1.21,.84),(7.85,-5.6,1.61,.94),(9.51,-6.3,1.83,1.08),(11.29,-6.4,.68,1.13),(13.4,-9.2,.06,1.48)]):
 x=start
 while x<end-.24:
  w=min(U(.68,1.02)*scale,(end-x)*.5+.05)
  cx=x+w; cd=d+U(-.14,.14)-.13*cx
  cy=1.345-.185*cx+.147*(cd-8)+U(-.074,.074)
  block(cx,cd,cy,w*1.065,.925*scale,2.3+U(.17,.94),U(-.24,.16),-.165,.145,.39)
  x+=w*1.96
# Tall split ledges beyond the bright saddle
for x,d,y,w,l,h in [(-6.65,12.8,7.05,2.46,2.8,5.4),(-5.08,12.18,6.13,1.38,2.,4.9),(-4.6,13.7,5.18,1.45,1.92,5.1),(-3.74,13.52,4.78,1.84,1.79,5.1),(-2.28,14.2,3.76,1.36,2.,4.05),(-.91,15.,3.41,1.1,1.9,4.3),(-8.,17.,6.05,4.,2.9,6.),(-2.75,11.6,2.83,1.,1.29,3.01),(-8.,8.,5.3,2.1,1.8,4.83)]:
 block(x,d,y,w,l,h,U(-.32,.32),-.32,.21,.48,28,'wall')
# SEA03 v4. Each exposed nose is a closed, split lithic slab rather than a stack of radial blocks.
# Longest planar cuts follow the same ~19-degree mineral bed. Jaggedness is geometric at four scales.
def stoneNose(profile,run,shift,dip,seed,sub=2,weather=.049,bevel=.066):
 if seed in (468,276,604,746,142,590,201,824,763,753,384,948,1946,789,7521,2471,7712,1802,8175): return
 rg=random.Random(seed); R=rg.uniform
 face=np.array(profile,float)
 c=face.mean(0)
 n=len(face)
 # xy winding for positive forward z
 if np.sum(face[:,0]*np.roll(face[:,1],-1)-face[:,1]*np.roll(face[:,0],-1))<0:face=face[::-1]
 points=[];tri=[];ao=[]
 def add(pt,occ):
  points.append(pt);ao.append(occ);return len(points)-1
 core=add(c+np.array([0,0,-run*.103]),.61)
 prev=None
 for j,(size,depth,amb) in enumerate([(.76,-.063,.70),(1.-bevel,-.023,.80),(1.,.056,.92),(1.01,.19,.89),(.961,.42,.65),(.91,.49,.46),(.965,.55,.72),(.926,.98,.67)]):
  row=[]
  for i,p in enumerate(face):
   a=tau*i/n
   sp=size*(1+R(-.019,.019)+.016*sin(4*a+.65*j))
   u=c+(p-c)*sp
   u=u+np.array([shift*depth,dip*depth,run*depth+R(-.027,.027)])
   u[0]+=.013*R(-1,1);u[1]+=.014*R(-1,1)
   row.append(add(u,amb+R(-.072,.073)))
  for i in range(n):
   if prev is None:tri.append((core,row[i-1],row[i]))
   else:
    tri.extend([(prev[i-1],row[i-1],row[i]),(prev[i-1],row[i],prev[i])])
  prev=row
 rear=add(c+np.array([shift,dip,run*1.13]),.49)
 for i in range(n):tri.append((rear,row[i],row[i-1]))
 for step in range(sub):
  refined=[];splits={}
  def midpoint(a,b):
   k=(min(a,b),max(a,b))
   if k in splits:return splits[k]
   va=points[a];vb=points[b];m=(va+vb)*.5
   # Shared edge vertices keep these true solid models watertight from all positions.
   dist=np.linalg.norm(va-vb);amp=min(.038*.62**step,weather*dist**.76)
   m+=np.array([R(-1,1),R(-1,1),R(-1,1)])*amp
   ix=add(m,s((ao[a]+ao[b])*.5+R(-.087,.087)))
   splits[k]=ix;return ix
  for a,b,c1 in tri:
   ab=midpoint(a,b);bc=midpoint(b,c1);ca=midpoint(c1,a)
   refined.extend([(a,ab,ca),(ab,b,bc),(bc,c1,ca),(ab,bc,ca)])
  tri=refined
 k=len(rocks.v);fam=R(.11,.67)
 for idx,(x,y,d) in enumerate(points):
  # Dip-aligned grooves: sub-centimetre when viewed close, not a displacement texture.
  grain=sin((y+.33*x-.072*d)*73.+.9*sin(18*x+7*y))*.0053
  erosion=.012*sin(27*x+6*d+sin(12*y))*.52+.010*sin(41*d+9*y-7*x)
  rocks.add(x+erosion*.57,y+grain*.74,-d-erosion-grain,.5,.5,s(ao[idx]+erosion*7.),fam)
 for a,b,c1 in tri:rocks.tri(k+a,k+b,k+c1)
# A distant continuation behind the near-cut walls. No collision with the eelgrass cradle at depth 2.4-2.8m.
stoneNose([(-4.44,5.37,3.43),(-2.69,4.69,3.39),(-2.54,3.80,3.32),(-2.75,3.49,3.37),(-2.62,3.21,3.28),(-2.46,2.98,3.36),(-2.68,2.24,3.21),(-3.96,1.5,3.46)],1.53,-1.39,.45,590,2,.084)
stoneNose([(-3.35,3.48,2.97),(-2.54,3.12,3.02),(-2.14,2.81,3.10),(-2.08,2.59,3.18),(-2.01,2.02,3.19),(-2.53,1.72,2.83),(-3.66,1.64,2.91)],1.12,-.78,.18,201,3,.077)
# Asymmetric lip with a right-set diagonal fracture and a separate smaller cleavage below it.
stoneNose([(-3.25,2.70,2.71),(-2.63,2.59,2.56),(-2.21,2.43,2.64),(-1.85,2.23,2.91),(-1.67,1.99,2.99),(-1.58,1.63,2.97),(-1.98,1.23,2.73),(-2.91,1.17,2.69)],1.44,-.91,.23,824,3,.059)
stoneNose([(-3.18,2.24,2.36),(-2.33,2.225,2.41),(-1.88,2.11,2.61),(-1.74,2.01,2.67),(-1.84,1.81,2.64),(-2.07,1.5,2.51),(-2.58,1.32,2.27),(-3.25,1.46,2.27)],.72,-.45,.175,763,2,.064)
stoneNose([(-2.96,1.98,2.68),(-1.78,1.55,2.92),(-1.73,1.28,2.88),(-1.91,.91,2.72),(-2.67,.63,2.35),(-2.91,.79,2.38)],1.12,-.63,.27,753,2)
# Blue backlit shoulder and exposed planes on the left. Continuous broken bedding descends shoreward.
stoneNose([(-2.85,2.13,3.97),(-1.88,1.81,3.74),(-1.48,1.65,3.77),(-1.16,1.39,3.92),(-1.08,1.12,3.92),(-1.26,.91,3.81),(-1.74,.73,3.64),(-2.49,.89,3.81)],1.08,-.51,.31,431,3,.049)
stoneNose([(-2.09,1.36,3.58),(-1.25,1.03,3.49),(-.95,.84,3.52),(-.68,.49,3.66),(-.94,.12,3.62),(-1.85,.15,3.46),(-2.31,.47,3.42)],1.26,-.48,.23,124,2)
stoneNose([(-2.23,1.52,2.11),(-1.54,1.39,2.05),(-1.40,1.235,2.04),(-1.32,.96,2.07),(-1.62,.55,1.99),(-2.03,.63,2.19)],.82,-.51,.14,468,2,.051)
# Frame bottom: broad tilted charcoal stone, lower corner shards, smaller retreating sand lip.
stoneNose([(-2.07,1.37,1.79),(-1.57,1.266,1.76),(-1.28,1.064,1.71),(-1.15,.925,1.68),(-.74,.728,1.63),(-.49,.637,1.71),(-.22,.455,1.79),(-.31,-.48,1.68),(-2.14,-.77,1.52)],.53,-.21,.008,276,3,.050)
stoneNose([(-1.14,.756,1.58),(-.71,.653,1.53),(-.338,.532,1.61),(-.084,.39,1.79),(-.056,-.18,1.70),(-.94,-.34,1.63)],.62,-.28,.047,604,2,.064)
stoneNose([(-.683,.579,2.46),(-.37,.565,2.47),(-.11,.421,2.59),(.18,.144,2.78),(.36,-.38,2.65),(-.45,-.33,2.36)],.74,-.064,.01,264,2,.047)
stoneNose([(-1.21,.85,3.37),(-.65,.53,3.22),(-.36,.487,3.72),(-.05,.295,3.84),(-.28,-.39,3.64),(-.93,-.14,3.48)],.95,-.23,.16,772,2,.048)
# Angular planes across the saddle, with varied dip and edge heights.
stoneNose([(-1.98,1.03,5.31),(-.63,.865,5.28),(-.15,.734,5.29),(-.01,.634,5.21),(.16,.235,5.17),(-1.42,.11,5.24)],1.20,-.16,.171,152,2,.025,.022)
stoneNose([(-.34,.915,5.65),(.34,.944,5.67),(.71,1.013,5.74),(.397,.234,5.57),(-.331,-.26,5.45)],1.13,.19,.235,713,2,.026,.024)
stoneNose([(.45,.243,5.53),(.81,.998,5.73),(1.13,1.056,5.99),(1.31,.931,6.13),(1.014,.092,5.89),(.69,-.24,5.57)],1.21,.24,.29,836,2,.033,.021)

# Far canyon walls and isolated benches below. A swimmer can look around and see actual geometry.
for x,d,y,w,l,h in [(10.8,15.2,.78,3.24,2.41,5.02),(10.3,12.,-1.07,2.86,1.73,4.28),(13.7,17.1,3.68,2.81,2.44,8.),(11.6,17.2,2.35,2.,2.45,7.2),(5.,17.5,-2.16,2.42,2.4,3.65),(6.69,11.1,-2.96,2.41,1.92,4.06),(1.87,10.,-1.25,.97,1.51,3.3),(2.12,8.1,-1.67,1.27,1.58,3.45)]:
 block(x,d,y,w,l,h,U(-.42,.38),.08,.12,.40,24,'wall')
# Keep historical RNG consumption to avoid any changes to the heroes beyond the visible cone.
saveRocks=rocks
rocks=Mesh()
for i in range(44):
 a=U(-1.85,1.28);x=U(6.,11.)*sin(a);d=-U(5.,12.)*cos(a)
 block(x,d,terrain(x,d)+U(1.,3.4),U(.81,2.2),U(.8,2.1),4.3,U(-1.,1.),-.23,.2,.56,14)
rocks=saveRocks
for i in range(305):
 x=U(-3.15,3.48);d=U(1.9,7.64)
 if -1.72<x<-.31 and 2.21<d<3.14:continue
 w=U(.013,.052) if i<238 else U(.053,.23)
 block(x,d,terrain(x,d)+w*U(.27,.92),w,w*U(.49,1.13),w*1.48,U(-1.,1.),-.22,.11,.71,8,'shard')
# V5 | final shear and erosion over the interlocking stones. The high bluff has a more pronounced
# overhang and protruding lip; the talus is broken by tilted, irregularly buried chips. New facets stay
# behind the rooted grass bed, not on top of it. The original procedural RNG stream is untouched.
stoneNose([(-3.66,4.43,2.98),(-2.54,4.25,3.28),(-2.38,3.90,3.24),(-2.49,3.59,3.29),(-2.37,3.43,3.33),(-2.53,3.04,3.23),(-2.72,2.77,3.34),(-3.28,2.46,3.51)],.89,-.88,.19,384,3,.061,.108)
stoneNose([(-2.67,3.53,3.21),(-2.41,3.34,3.41),(-2.21,3.05,3.37),(-2.10,2.82,3.33),(-2.21,2.49,3.24),(-2.55,2.53,3.05),(-2.92,2.69,3.28)],.73,-.71,.44,948,2,.066,.127)
stoneNose([(-2.78,1.73,2.54),(-1.96,1.83,2.78),(-1.69,1.63,2.91),(-1.68,1.32,2.96),(-1.88,1.03,2.88),(-2.47,.92,2.98)],.94,-.44,.32,1946,2,.047,.10)
stoneNose([(-2.71,1.51,2.24),(-1.91,1.51,2.38),(-1.68,1.37,2.37),(-1.66,1.02,2.43),(-1.78,.73,2.49),(-2.35,.56,2.28)],.61,-.19,.09,789,3,.043,.095)
stoneNose([(-1.63,1.27,1.83),(-1.21,1.18,1.79),(-1.11,1.07,1.75),(-.971,.909,1.76),(-1.071,.731,1.71),(-1.48,.61,1.64)],.30,-.11,.055,746,2,.047,.115)
stoneNose([(-.991,.91,1.83),(-.85,.843,1.82),(-.64,.761,1.93),(-.38,.645,2.08),(-.25,.497,2.03),(-.43,.43,1.98),(-1.01,.38,1.72)],.19,-.11,.041,142,2,.057,.108)
# Scoured oblique facets interrupt the main terrace's row; lower shoulder blends into the sand.
stoneNose([(-1.61,1.224,5.21),(-1.13,1.121,5.25),(-.57,.876,5.17),(-.42,.68,5.23),(-1.08,.39,5.12),(-1.44,.73,5.15)],.44,-.10,.091,1451,2,.029,.126)
stoneNose([(-.61,.846,5.32),(-.22,.811,5.21),(.064,.624,5.39),(.147,.381,5.49),(-.033,.279,5.37),(-.49,.35,5.29)],.45,-.15,.104,1232,2,.035,.047)
stoneNose([(-.13,.575,5.46),(.27,.682,5.61),(.52,.78,5.73),(.49,.528,5.42),(.21,.26,5.33),(-.039,.34,5.35)],.39,-.024,.138,1259,2,.025,.065)
def deform(point):
 x,y,z,u,v,a,b=point
 d=-z
 if -5.4<x<-.75 and 2.51<d<4.85 and y>1.02:
  # Deliberately avoid the silhouette of evenly sized steps: a ridge dissolves into a narrower neck,
  # then the face bulges out once more over the sand.
  t=ease((y-1.02)/.49)*ease((d-2.51)/.38)*ease((4.85-d)/.76)
  k=.148+.105*sin(y*3.1+d*.88)+.056*sin(y*9.6+d*2.4)+.026*sin(y*18.7+x*1.26)
  if y>3.41:k*=.49
  x+=t*(k+.11*exp(-((y-2.83)/.53)**2))
  z-=t*(.111*sin(y*5.01+.93*d)+.031*sin(y*16.2-4.34*x))
  y+=t*.058*sin(x*2.65+d*1.38)
 if d<2.41 and -.65<y<1.5 and -2.29<x<.23:
  t=ease((2.41-d)/.33)*ease((y+.24)/.33)*ease((.23-x)/.57)
  y+=t*(.124+.059*sin(x*3.9+d*1.03)+.026*sin(x*11.6+d*3.63))
  x+=t*(.048*cos(y*7.3))
 if 4.48<d<11.68 and -4.5<x<2.24:
  t=ease((d-4.48)/.85)*ease((11.68-d)/1.16)
  j=.155*sin(2.46*x-.48*d)+.076*sin(5.52*x+2.63*y-.87*d)+.048*sin(8.55*x-.62*d)
  x+=t*(.073*sin(5.31*d+2.14*y)+.061*sin(5.47*y+.7*d))
  z-=t*j
  y+=t*(.053*sin(2.2*x+1.37*d)+.035*sin(3.48*d+2.75*x)+.025*sin(7.1*x+6.98*d))
 if -2.46<x<-.97 and 2.23<-z<3.39 and .7<y<2.20:
  clear=ease((x+2.46)/.58)*ease((-z-2.23)/.25)*ease((3.39+z)/.43)*ease((2.20-y)/.41)
  x-=.243*clear
 return x,y,z,u,v,a,b
rocks.v=[deform(row) for row in rocks.v]
# Batched buried grit and laminae. Use a private RNG so all living actors retain the same exact GLBs.
previous=r;r=random.Random(228); U=r.uniform
for i in range(142):
 x=U(-1.23,.72);d=U(2.24,4.51)
 if -1.61<x<-.69 and 2.29<d<2.96:continue
 w=U(.006,.033) if i<112 else U(.037,.094)
 if d<2.96 and x<-.35:w*=.68
 block(x,d,terrain(x,d)+w*U(.16,.48),w,w*U(.57,1.77),w*.99,U(-.78,.78),-.28,.14,.65,7,'shard')
r=previous;U=r.uniform
exec((Path(__file__).parent/'ring07.py').read_text())
exec((Path(__file__).parent/'sculpt08b.py').read_text())
exec((Path(__file__).parent/'bake06.py').read_text())

rocks.save('schist');sand.save('sand')
# Narrow eelgrass, with swaying tips but anchored roots.
for i in range(31):
 x=U(-1.47,-.91);d=U(2.46,2.76)
 h=terrain(x,d)-.038
 angle=U(-.71,.94); size=U(.13,.61);wid=U(.005,.014); curve=U(.32,1.07)
 spin=U(-1.,1.); seed=U(0.,1.)
 for j in range(13):
  t=j/12
  cy=h+size*(sin(t*2.21)*.95+.063*t)
  cx=x+size*(.79*t*t*curve+angle*t*.41)
  cd=d+.23*t*spin*size
  width=wid*(1.-t**4)*(.46+.64*sin(t*3.))+.0008
  a=angle+1.95*spin*t+.25*sin(6*t+seed)
  row=[]
  for u in [-1.,0.,1.]:
   row.append(leaves.add(cx+u*width*cos(a),cy-u*width*.52*t,-cd-u*width*sin(a)-width*.35*abs(u),(u+1)*.5,1.-t,seed,.5))
  if j:
   for z in range(2):leaves.quad(prev[z],prev[z+1],row[z+1],row[z])
  prev=row
# V7 real vegetation is baked separately on the south side.
leaves.save('eelgrass')
# World anchored luminous pearl & marine snow; no screen overlay.
cx,cy,cd=1.042,1.99,9.22
def bill(x,y,d,w,h=None):
 h=h or w;k=len(ember.v)
 for u,v in [(0,0),(1,0),(1,1),(0,1)]:ember.add(x+(2*u-1)*w,y+(2*v-1)*h,-d,u,v)
 ember.quad(k,k+1,k+2,k+3)
# Physical light-guide mantle and gas bubble: trajectories are supplied by the Kotlin layer.
def shell(name,radius,flag,longitude=40,latitude=24):
 obj=Mesh()
 last=None
 for j in range(1,latitude):
  a=tau*(j/latitude-.5)*.5;rad=cos(a)*radius
  row=[]
  for i in range(longitude):
   t=tau*i/longitude
   row.append(obj.add(rad*cos(t),sin(a)*radius,-rad*sin(t),flag+i/longitude,j/latitude))
  if last is not None:
   for i in range(longitude):obj.quad(last[i-1],last[i],row[i],row[i-1])
  else:
   q=obj.add(0.,-radius,0.,flag+.5,0.)
   for i in range(longitude):obj.tri(q,row[i],row[i-1])
  last=row
 q=obj.add(0.,radius,0.,flag+.5,1.)
 for i in range(longitude):obj.tri(q,row[i-1],row[i])
 obj.save(name)
shell('lure',.47,0.,48,28)
shell('gas',1.,4.,24,16)
for i in range(4100):
 x=U(-9.,10.);d=U(.8,17.);y=U(-3.,8.);w=U(.0015,.0123)
 bill(x,y,d,w,w*U(.8,1.6))
# Use UV quad corner coordinates to identify dust, not screen coordinates.
for i in range(0,len(ember.v)):
 a=list(ember.v[i]);a[3]+=2.;ember.v[i]=a
# Additional suspended flecks are fixed in space; no moving billboards or screen layer.
rg=random.Random(17042);pick=rg.uniform
for i in range(2370):
 a=pick(.94,5.34);rad=pick(2.3,12.29)
 x=sin(a)*rad;d=cos(a)*rad
 y=pick(-3.5,7.36)
 if y<terrain(x,d)+.05:continue
 w=pick(.0015,.009)*(.66+.43*ease(rad/6.1));h=w*pick(.84,1.29)
 k=len(ember.v)
 for u,v in [(0,0),(1,0),(1,1),(0,1)]:ember.add(x+(2*u-1)*w*cos(a),y+(2*v-1)*h,-d+(2*u-1)*w*sin(a),u+2.,v)
 ember.quad(k,k+1,k+2,k+3)
ember.save('spark')

