import json, math, os, random
import numpy as np
from PIL import Image
from scipy import ndimage
import hdtex as H
ROOT='/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
TEX=f'{ROOT}/textures/block/truck'; os.makedirs(TEX,exist_ok=True)
N=128
YY, XX = np.mgrid[0:N, 0:N] + 0.5
OL=(74,84,56); DK=(52,56,50); CAN=(66,82,60)

def painted(rgb, seed, camo=True, grime=0.3):
    img = H.fill(N, N, rgb)
    k = H.grain(N, N, seed, 0.02) * (1 + 0.07 * (H.fbm(N, N, seed + 1, 3, 5) - 0.5))
    k *= H.scratches(N, N, seed + 2, n=30, amount=0.07, maxlen=0.2) * H.streaks(N, N, seed + 3, n=40, amount=0.06)
    k *= 1 - grime * (YY / N) ** 3 * 0.5
    img = img * k[..., None]
    if camo:
        blot = H.fbm(N, N, seed + 4, 2, 4)
        m = np.clip((blot - 0.58) * 12, 0, 1)
        img = H.blend(img, img * 0.8, m)
    mud = np.clip((H.fbm(N, N, seed + 5, 6, 4) - 0.55) * 6, 0, 1) * (YY / N) ** 2
    img = H.blend(img, H.col((92, 80, 60)), mud * 0.5)
    # bevelled panel edge with a row of rivets
    e = np.clip(1 - np.minimum(np.minimum(XX, YY), np.minimum(N - XX, N - YY)) / 2.5, 0, 1)
    img = img * (1 - 0.25 * e)[..., None]
    for t in range(8, N, 16):
        for (x, y) in ((t, 5), (t, N - 5), (5, t), (N - 5, t)):
            H.rivet(img, x, y, 1.6)
    return img

def save(name, img, alpha=None):
    H.save(img, f'{TEX}/{name}.png', alpha)

save('olive', painted(OL, 2))
save('dark', painted(DK, 3, camo=False))
# tyre tread: chunky blocks across the face
tread = ((YY % 16) < 9) & (np.abs(XX - 64) < 56)
t = H.fill(N, N, (34, 34, 36)) * H.grain(N, N, 4, 0.05)[..., None]
t = t * (1 - 0.45 * ndimage.gaussian_filter(tread.astype(float), 1.0))[..., None]
t = t * (1 + 0.15 * (H.fbm(N, N, 5, 4, 4) - 0.5))[..., None]
t = H.blend(t, H.col((90, 78, 60)), np.clip((H.fbm(N, N, 6, 5, 4) - 0.6) * 5, 0, 1) * 0.4)
save('tire', t)
# wheel side: tyre wall, steel rim, hub with nuts
d = np.hypot(XX - 64, YY - 64) / 64
w = H.fill(N, N, (30, 30, 32)) * H.grain(N, N, 7, 0.04)[..., None]
w = w * (1 + 0.06 * np.sin(d * 90))[..., None]
rim = H.fill(N, N, OL) * (1.05 - 0.3 * d)[..., None] * H.grain(N, N, 8, 0.02)[..., None]
w = H.blend(w, rim, np.clip((0.56 - d) * 64, 0, 1))
w = w * (1 - 0.4 * np.clip(1 - np.abs(d - 0.56) / 0.02, 0, 1))[..., None]
w = w * (1 - 0.3 * np.clip(1 - np.abs(d - 0.4) / 0.015, 0, 1))[..., None]
w = H.blend(w, H.col((40, 40, 40)), np.clip((0.13 - d) * 64, 0, 1))
for k in range(8):
    a = k * math.pi / 4
    H.rivet(w, 64 + math.cos(a) * 21, 64 + math.sin(a) * 21, 2.4)
alpha = np.clip((0.99 - d) * 64, 0, 1)
save('wheel_side', w, alpha)
# windscreen glass: dark tint, reflection band, rubber frame
g = H.fill(N, N, (38, 54, 62))
g = H.blend(g, H.col((150, 180, 196)), np.clip(1 - np.abs((XX - YY) - 20) / 14, 0, 1) * 0.35)
g = H.blend(g, H.col((150, 180, 196)), np.clip(1 - np.abs((XX - YY) + 30) / 6, 0, 1) * 0.2)
g = g * H.grain(N, N, 9, 0.01)[..., None]
fr = np.clip(1 - np.minimum(np.minimum(XX, YY), np.minimum(N - XX, N - YY)) / 5, 0, 1)
g = H.blend(g, H.col((24, 24, 24)), fr)
save('glass', g)
# launch canister: ribbed tube
c = painted(CAN, 10, camo=False, grime=0.2)
c = c * (1 + 0.1 * np.cos((YY % 32) / 32 * 2 * np.pi))[..., None]
for y in range(0, N, 32):
    c = c * (1 - 0.35 * H.rect_mask(N, N, 0, y, N, y + 3))[..., None]
c = c * (0.85 + 0.25 * np.cos((XX / N - 0.4) * np.pi))[..., None]
save('canister', c)
# headlight
dl = np.hypot(XX - 64, YY - 64) / 64
l = H.fill(N, N, (255, 236, 170)) * (1.0 - 0.35 * dl)[..., None]
l = l * (1 - 0.08 * (np.sin(dl * 60) > 0.5))[..., None]
l = H.blend(l, np.ones(3), H.disc_mask(N, N, 50, 46, 14, 4) * 0.6)
save('light', l)
# canister end cap (round)
cp = H.fill(N, N, DK) * (1.0 - 0.2 * d)[..., None] * H.grain(N, N, 11, 0.02)[..., None]
cp = cp * (1 - 0.35 * np.clip(1 - np.abs(d - 0.8) / 0.03, 0, 1))[..., None]
for k in range(12):
    a = k * math.pi / 6
    H.rivet(cp, 64 + math.cos(a) * 44, 64 + math.sin(a) * 44, 2.2)
save('cap', cp, np.clip((1.0 - d) * 64, 0, 1))

def cube(t):
    f={d:{'uv':[0,0,16,16],'texture':'#t'} for d in ('north','south','east','west','up','down')}
    return {'parent':'block/block','ambientocclusion':False,'textures':{'t':f'ballisticops:block/truck/{t}','particle':f'ballisticops:block/truck/{t}'},
            'elements':[{'from':[0,0,0],'to':[16,16,16],'faces':f}]}
def ring(r):
    a=round(r*0.72*2)/2; b=round(r*0.42*2)/2
    return [(r,b),(b,r),(a,a)]
def wheel():
    els=[]
    for (hy,hz) in ring(8):
        f={'north':{'uv':[0,8-hy,16,8+hy],'texture':'#tire'},'south':{'uv':[0,8-hy,16,8+hy],'texture':'#tire'},
           'up':{'uv':[0,8-hz,16,8+hz],'texture':'#tire'},'down':{'uv':[0,8-hz,16,8+hz],'texture':'#tire'},
           'east':{'uv':[8-hz,8-hy,8+hz,8+hy],'texture':'#side'},'west':{'uv':[8-hz,8-hy,8+hz,8+hy],'texture':'#side'}}
        els.append({'from':[0,8-hy,8-hz],'to':[16,8+hy,8+hz],'faces':f})
    return {'parent':'block/block','ambientocclusion':False,'textures':{'tire':'ballisticops:block/truck/tire','side':'ballisticops:block/truck/wheel_side','particle':'ballisticops:block/truck/tire'},'elements':els}
def tube():
    els=[]
    for (hx,hz) in ring(8):
        f={'north':{'uv':[8-hx,0,8+hx,16],'texture':'#c'},'south':{'uv':[8-hx,0,8+hx,16],'texture':'#c'},
           'east':{'uv':[8-hz,0,8+hz,16],'texture':'#c'},'west':{'uv':[8-hz,0,8+hz,16],'texture':'#c'},
           'up':{'uv':[8-hx,8-hz,8+hx,8+hz],'texture':'#cap'},'down':{'uv':[8-hx,8-hz,8+hx,8+hz],'texture':'#cap'}}
        els.append({'from':[8-hx,0,8-hz],'to':[8+hx,16,8+hz],'faces':f})
    return {'parent':'block/block','ambientocclusion':False,'textures':{'c':'ballisticops:block/truck/canister','cap':'ballisticops:block/truck/cap','particle':'ballisticops:block/truck/canister'},'elements':els}
models={'truck_olive':cube('olive'),'truck_dark':cube('dark'),'truck_tire':cube('tire'),'truck_glass':cube('glass'),
        'truck_canister':cube('canister'),'truck_light':cube('light'),'truck_wheel':wheel(),'truck_tube':tube()}
for n,m in models.items(): json.dump(m,open(f'{ROOT}/models/block/{n}.json','w'),indent=1)
order=['truck_olive','truck_dark','truck_tire','truck_glass','truck_canister','truck_light','truck_wheel','truck_tube']
json.dump({'variants':{f'part={i}':{'model':f'ballisticops:block/{n}'} for i,n in enumerate(order)}},open(f'{ROOT}/blockstates/truck_part.json','w'),indent=2)
print('ok')
