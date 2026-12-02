import os, sys
from PIL import Image
sys.path.insert(0,'/home/claude/work/tools')
import icons
ROOT=icons.ROOT
def badge(symbol, color):
    b=Image.new('RGBA',(6,6),(22,22,24,255)); px=b.load()
    pts={'zigzag':[(1,4),(2,3),(3,4),(4,3),(4,2),(3,1),(4,1)],
         'star':[(2,1),(3,1),(1,2),(2,2),(3,2),(4,2),(2,3),(3,3),(1,4),(4,4)],
         'ring':[(2,1),(3,1),(1,2),(4,2),(1,3),(4,3),(2,4),(3,4)],
         'chevron':[(1,1),(2,2),(3,3),(2,4),(1,5),(3,1),(4,2),(5,3),(4,4),(3,5)]}[symbol]
    for (x,y) in pts:
        if 0<=x<6 and 0<=y<6: px[x,y]=(*color,255)
    path=f'/tmp/badge_{symbol}.png'
    b2=Image.new('RGBA',(16,16),(0,0,0,0)); b2.alpha_composite(b,(0,0)); b2.save(path)
    return path
specs={'tactical':(3,'zigzag',(230,190,60)),'icbm':(7,'star',(230,70,60)),'thermobaric':(3,'ring',(255,150,40)),'supersonic':(3,'chevron',(120,200,255))}
for g,(n,sym,col) in specs.items():
    im=icons.icon(g,n,badge(sym,col))
    im.save(f'{ROOT}/textures/item/missile_{g}.png')
# warheads: recolour the heavy warhead icon with each missile's paint and a band
from PIL import ImageOps
base=Image.open(f'{ROOT}/textures/item/heavy_warhead.png').convert('RGBA')
def tint(img, rgb):
    g=ImageOps.grayscale(img.convert('RGB'))
    out=Image.new('RGBA',img.size)
    po,pg,pi=out.load(),g.load(),img.load()
    for y in range(img.size[1]):
        for x in range(img.size[0]):
            r_,g_,b_,a=pi[x,y]
            sat=max(r_,g_,b_)-min(r_,g_,b_)
            if sat>40:  # keep coloured details (bands)
                po[x,y]=(r_,g_,b_,a)
            else:
                k=pg[x,y]/170
                po[x,y]=(min(255,int(rgb[0]*k)),min(255,int(rgb[1]*k)),min(255,int(rgb[2]*k)),a)
    return out
for name,rgb in {'tactical_warhead':(70,84,62),'strategic_warhead':(60,75,58),'fuel_air_warhead':(60,66,42),'ramjet_warhead':(176,180,178)}.items():
    tint(base,rgb).save(f'{ROOT}/textures/item/{name}.png')
sheet=Image.new('RGBA',(128*8,128),(60,60,60,255))
for i,n in enumerate(['missile_tactical','missile_icbm','missile_thermobaric','missile_supersonic','tactical_warhead','strategic_warhead','fuel_air_warhead','ramjet_warhead']):
    sheet.alpha_composite(Image.open(f'{ROOT}/textures/item/{n}.png').resize((128,128),Image.NEAREST),(i*128,0))
sheet.save('/tmp/icons_p2.png')
