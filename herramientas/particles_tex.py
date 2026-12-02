import numpy as np, os
from PIL import Image
OUT='/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/particle'
N=32
def fbm(seed, octaves=5, size=N):
    rng=np.random.default_rng(seed); acc=np.zeros((size,size)); amp=1.0; tot=0
    for o in range(octaves):
        g=2**(o+1)
        grid=rng.random((g+1,g+1))
        # bilinear upsample
        xs=np.linspace(0,g,size,endpoint=False)
        x0=np.floor(xs).astype(int); fx=xs-x0
        fx=fx*fx*(3-2*fx)
        a=grid[x0][:,x0]; b=grid[x0+1][:,x0]; c=grid[x0][:,x0+1]; d=grid[x0+1][:,x0+1]
        fy=fx[:,None]; fxx=fx[None,:]
        v=(a*(1-fy)+b*fy)*(1-fxx)+(c*(1-fy)+d*fy)*fxx
        acc+=v*amp; tot+=amp; amp*=0.55
    return acc/tot
def puff(seed, core=0.55, rough=0.9, density=1.0, light=True):
    y,x=np.mgrid[0:N,0:N]; cx=cy=(N-1)/2
    r=np.hypot(x-cx,y-cy)/(N/2)
    n=fbm(seed)
    n2=fbm(seed+100,3)
    edge=1-np.clip((r-core*(0.75+0.5*n2))/(1.0-core*(0.75+0.5*n2)+1e-6),0,1)
    alpha=np.clip(edge**1.4*(0.55+rough*(n-0.5)*1.6)*density,0,1)
    alpha[r>0.98]=0
    # baked light from top-left: brighter where the noise is raised and toward the light
    lit=0.80+0.22*((cx-x)+(cy-y))/N+0.18*(n-0.5)
    col=np.clip(lit if light else np.ones_like(lit),0.55,1.0)
    img=np.zeros((N,N,4),np.uint8)
    img[...,0]=img[...,1]=img[...,2]=(col*255).astype(np.uint8)
    img[...,3]=(alpha*255).astype(np.uint8)
    return Image.fromarray(img,'RGBA')
def flame(seed):
    y,x=np.mgrid[0:N,0:N]; cx=cy=(N-1)/2
    r=np.hypot(x-cx,(y-cy)*0.9)/(N/2)
    n=fbm(seed,4)
    a=np.clip((1-r*(0.85+0.4*n))*1.6,0,1)**1.2
    core=np.clip(1-r*1.8,0,1)
    img=np.zeros((N,N,4),np.uint8)
    img[...,0]=255; img[...,1]=(np.clip(0.75+0.25*core,0,1)*255).astype(np.uint8); img[...,2]=(np.clip(0.45+0.55*core,0,1)*255).astype(np.uint8)
    img[...,3]=(a*255).astype(np.uint8)
    return Image.fromarray(img,'RGBA')
def diamond(seed):
    # shock diamond: bright lens-shaped glow with a hot white core
    y,x=np.mgrid[0:N,0:N]; cx=cy=(N-1)/2
    d=np.abs(x-cx)/(N/2)*1.0+np.abs(y-cy)/(N/2)*1.6
    a=np.clip(1-d,0,1)**1.6
    core=np.clip(1-d*2.2,0,1)
    img=np.zeros((N,N,4),np.uint8)
    img[...,0]=255; img[...,1]=(np.clip(0.8+0.2*core,0,1)*255).astype(np.uint8); img[...,2]=(np.clip(0.55+0.45*core,0,1)*255).astype(np.uint8)
    img[...,3]=(a*255).astype(np.uint8)
    return Image.fromarray(img,'RGBA')
def ring(seed):
    # vapour collar seen edge-on / face-on: soft white ring
    y,x=np.mgrid[0:N,0:N]; cx=cy=(N-1)/2
    r=np.hypot(x-cx,y-cy)/(N/2)
    n=fbm(seed,4)
    a=np.exp(-((r-0.62)/0.2)**2)*(0.6+0.6*(n-0.5)+0.4)
    a=np.clip(a,0,1)
    img=np.zeros((N,N,4),np.uint8); img[...,:3]=245; img[...,3]=(a*255).astype(np.uint8)
    return Image.fromarray(img,'RGBA')
os.makedirs(OUT,exist_ok=True)
for i in range(6): puff(10+i).save(f'{OUT}/big_smoke_{i}.png')
for i in range(4): puff(40+i,core=0.35,rough=0.7,density=1.25).save(f'{OUT}/trail_puff_{i}.png')
for i in range(4): flame(70+i).save(f'{OUT}/big_flame_{i}.png')
for i in range(2): diamond(90+i).save(f'{OUT}/mach_diamond_{i}.png')
for i in range(2): ring(95+i).save(f'{OUT}/vapor_ring_{i}.png')
# contact sheet
names=[f'big_smoke_{i}' for i in range(6)]+[f'trail_puff_{i}' for i in range(4)]+[f'big_flame_{i}' for i in range(4)]+['mach_diamond_0','vapor_ring_0']
sheet=Image.new('RGBA',(96*len(names),96),(70,90,120,255))
for k,nm in enumerate(names): sheet.alpha_composite(Image.open(f'{OUT}/{nm}.png').resize((96,96),Image.NEAREST),(k*96,0))
sheet.save('/tmp/ptex.png')
