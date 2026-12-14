from s4_depth import mesh,grid,read,np,root

def reset():
    global P,N,C,I
    P=[];N=[];C=[];I=[]
def part(p,n,c,idx):
    I.extend(idx.flatten()+len(P))
    P.extend(p);N.extend(n);C.extend(c)
def finish(name,blend=False):
    mesh(name+'.glb',np.array(P),np.array(N),np.array(C),np.array(I),blend)
def bulb(center,radii,color,axis=(0,1,0),steps=10):
    y=np.array(axis,float)
    y/=np.linalg.norm(y)
    x=np.cross(y,[0,0,1] if abs(y[2])<.95 else [1,0,0])
    x/=np.linalg.norm(x)
    rot=np.array([x,y,np.cross(x,y)])
    a,b=np.meshgrid(np.linspace(0,2*np.pi,steps+1),np.linspace(-1.57,1.57,steps//2+1))
    unit=np.stack([np.cos(a)*np.cos(b),np.sin(b),np.sin(a)*np.cos(b)],2).reshape(-1,3)
    n=unit/radii@rot
    n/=np.linalg.norm(n,axis=1)[:,None]
    shade=.48+.47*np.maximum(0,n@[-.4,.8,.44])+.21*(1-abs(n[:,2]))**3
    part(center+unit*radii@rot,n,np.column_stack([shade[:,None]*color,np.ones(len(n))]),grid(steps+1,steps//2+1))
def segment(a,b,r,c):
    d=np.subtract(b,a)
    bulb((np.array(a)+b)/2,[r,np.linalg.norm(d)*.59,r],c,d,8)
reset()
shell=[.025,.30,.43];edge=[.058,.64,.78];violet=[.28,.21,.71]
bulb([0,.125,0],[.185,.087,.135],shell,steps=24)
bulb([0,.179,-.01],[.135,.04,.098],[.048,.43,.56],steps=16)
for s in (-1,1):
    for k in range(4):
        z=.067-.053*k
        a=[s*.128,.108,z];b=[s*(.24+.014*k),.159,z*1.65];c=[s*(.315+.012*k),.008,z*2.16]
        segment(a,b,.023,shell);segment(b,c,.013,violet)
        bulb(b,[.022]*3,edge,steps=8)
    segment([s*.119,.12,.062],[s*.238,.18,.18],.038,shell)
    bulb([s*.218,.204,.21],[.077,.056,.05],violet,steps=14)
    for sign in (-1,1):
        segment([s*.20,.20+.024*sign,.219],[s*.123,.212+.045*sign,.255],.021,edge)
    segment([s*.065,.16,.09],[s*.077,.239,.13],.017,shell)
    bulb([s*.077,.24,.13],[.029]*3,[.006,.012,.044])
    bulb([s*.077,.25,.151],[.009]*3,[.46,.95,1])
    for i in range(3):
        bulb([s*(.045+.026*i),.217-.009*i,.012],[.009,.006,.017],edge,steps=8)
finish('reef_crab')
# Three gently rounded basalt shelves, embedded in the side slopes.
reset()
bulb([0,-.228,0],[.65,.23,.55],[.015,.074,.113],steps=24)
bulb([0,-.84,0],[.55,.72,.48],[.009,.044,.077],steps=14)
finish('shelf')
# Broken tapered filaments tracing an uneven spiral over a sphere.
reset()
for i in range(29):
    t=np.linspace(0,1,32)
    v=-1.28+2.56*i/28+.16*np.sin(5*t+i)
    a=2.4*i+t*(1.7+.6*np.sin(i))
    w=.056*np.sin(np.pi*t)**.75
    b=np.stack([v-w,v+w],1).flatten()
    a=np.repeat(a,2)
    n=np.stack([np.cos(a)*np.cos(b),np.sin(b),np.sin(a)*np.cos(b)],1)
    rgba=np.tile([1,.48+.22*np.cos(i),.086,.75],(len(n),1))
    rgba[:,3]*=np.repeat(np.sin(np.pi*t)**.45,2)
    part(n*(.113+.009*np.sin(i*3)),n,rgba,grid(2,len(t)))
finish('ink_orb',True)
