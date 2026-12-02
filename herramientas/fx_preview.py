import numpy as np
from PIL import Image
D='/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/entity/fx/'
def load(n): return np.asarray(Image.open(D+n+'.png').convert('RGBA')).astype(float)/255
PX=24  # pixels per block
def comp(bg, tex, x0, y0, wpx, hpx, bright=1.0, flipv=False):
    t = Image.fromarray((tex*255).astype(np.uint8)).resize((max(1,int(wpx)), max(1,int(hpx))), Image.BILINEAR)
    t = np.asarray(t).astype(float)/255
    if flipv: t=t[::-1]
    H,W=bg.shape[:2]; x0=int(x0); y0=int(y0)
    xs=slice(max(0,x0),min(W,x0+t.shape[1])); ys=slice(max(0,y0),min(H,y0+t.shape[0]))
    tt=t[ys.start-y0:ys.stop-y0, xs.start-x0:xs.stop-x0]
    bg[ys,xs,:3] += tt[...,:3]*bright
def scene(bgcol, plume, rn, body, glow=1.0, dist=40):
    H,W=900,360
    bg=np.ones((H,W,3))*np.array(bgcol)/255
    cx=W/2; tail=260
    # missile body (vertical, nose up)
    bw=int(rn*1.4*PX*2)
    bg[tail-int(body*PX):tail, int(cx-bw/2):int(cx+bw/2)] = np.array([70,84,62])/255
    L=max(rn*3, plume*body)
    o=load('plume_outer'); c=load('plume_core'); g=load('engine_glow'); h=load('engine_halo')
    wO=rn*3.3; comp(bg,o,cx-wO*PX, tail-rn*0.4*PX, 2*wO*PX, (L+rn*0.4)*PX)
    wC=rn*1.45; comp(bg,c,cx-wC*PX, tail-rn*0.2*PX, 2*wC*PX, (L*0.5+rn*0.2)*PX)
    size=(rn*4.2+dist*0.011)*(0.75+0.25*glow)
    comp(bg,g,cx-size*PX, tail+rn*0.6*PX-size*PX, 2*size*PX, 2*size*PX, glow)
    hl=(rn*16+dist*0.025)*(0.6+0.4*glow); hw=rn*3.2+dist*0.007
    comp(bg,h,cx-hw*PX, tail-hl*0.18*PX, 2*hw*PX, hl*1.18*PX, glow*0.9)
    return np.clip(bg,0,1)
a=scene((120,160,210), 2.7, 0.31, 7*1.0)   # ICBM main burn, day
b=scene((10,12,22), 2.7, 0.31, 7)          # night
c=scene((120,160,210), 0.85, 0.22, 3)      # booster small
d=scene((120,160,210), 1.75, 0.19, 2)      # striker cruise flight
img=np.concatenate([a,b,c,d],axis=1)
Image.fromarray((img*255).astype(np.uint8)).save('/home/claude/work/fx_preview.png')
