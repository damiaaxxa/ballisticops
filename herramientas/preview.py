import json, sys, os
from PIL import Image
ROOT='/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
S=10
def tex(path):
    ns,p=path.split(':'); return Image.open(f'{ROOT}/textures/{p}.png').convert('RGBA')
def render(names, view='north'):
    # names: list of model names bottom->top
    W=48*S; H=16*S*len(names)+8
    img=Image.new('RGBA',(W,H),(48,52,58,255))
    for si,name in enumerate(names):
        d=json.load(open(f'{ROOT}/models/block/{name}.json'))
        texs={k:v for k,v in d['textures'].items()}
        els=d['elements']
        key=(lambda e:-e['from'][2]) if view=='north' else (lambda e:-e['to'][0])
        for e in sorted(els,key=key):
            fc=e['faces'].get(view)
            if not fc: continue
            t=tex(texs[fc['texture'][1:]])
            u0,v0,u1,v1=fc['uv']
            tw,th=t.size
            if view=='north': a0,a1=16-e['to'][0],16-e['from'][0]
            else: a0,a1=16-e['to'][2],16-e['from'][2]
            y0,y1=e['from'][1],e['to'][1]
            pw=max(1,int(round((a1-a0)*S))); ph=max(1,int(round((y1-y0)*S)))
            box=(int(min(u0,u1)*tw/16),int(min(v0,v1)*th/16),max(int(min(u0,u1)*tw/16)+1,int(max(u0,u1)*tw/16)),max(int(min(v0,v1)*th/16)+1,int(max(v0,v1)*th/16)))
            crop=t.crop(box).resize((pw,ph),Image.NEAREST)
            if u0>u1: crop=crop.transpose(Image.FLIP_LEFT_RIGHT)
            x=int((a0+16)*S); y=H-int((si*16+y1)*S)-4
            img.alpha_composite(crop,(x,y))
    return img
groups={'striker':2,'tempest':4,'titan':8,'cluster':2,'perforator':3,'napalm':3,'cruise':3,'interceptor':1,'bomblet':1,'tactical':3,'icbm':7,'thermobaric':3,'supersonic':3}
sel=sys.argv[1:] or list(groups)
imgs=[render([f'missile_{g}_{i}' for i in range(groups[g])], v) for g in sel for v in ('north','east')]
Hm=max(i.size[1] for i in imgs); Wt=sum(i.size[0] for i in imgs)
out=Image.new('RGBA',(Wt,Hm),(30,30,34,255)); x=0
for i in imgs: out.alpha_composite(i,(x,Hm-i.size[1])); x+=i.size[0]
out.save('/tmp/preview.png'); print(out.size)
