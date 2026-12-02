"""32x32 item icons rendered from the new missile models (diagonal, vanilla-style outline + old badge)."""
import os, shutil, sys
from PIL import Image, ImageFilter
sys.path.insert(0, '/home/claude/work/tools')
import preview

ROOT = preview.ROOT
BAK = '/home/claude/work/tools/old_icons'
GROUPS = {'striker': 2, 'tempest': 4, 'titan': 8, 'cluster': 2, 'perforator': 3, 'napalm': 3, 'cruise': 3}
BG = (48, 52, 58, 255)


def side_view(g, n):
    preview.S = 4
    img = preview.render([f'missile_{g}_{i}' for i in range(n)], 'north')
    mask = Image.new('L', img.size, 0)
    px, mp = img.load(), mask.load()
    for y in range(img.size[1]):
        for x in range(img.size[0]):
            if px[x, y] != BG:
                mp[x, y] = 255
    img.putalpha(mask)
    return img.crop(mask.getbbox())


def icon(g, n, badge_src):
    side = side_view(g, n)
    w, h = side.size
    length = 40.0
    small = side.resize((max(3, round(w * length / h)), int(length)), Image.LANCZOS)
    rot = small.rotate(-45, resample=Image.BICUBIC, expand=True)
    canvas = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    rw, rh = rot.size
    if rw > 32 or rh > 32:
        rot = rot.crop(((rw - 32) // 2, (rh - 32) // 2, (rw - 32) // 2 + 32, (rh - 32) // 2 + 32))
        rw, rh = rot.size
    canvas.alpha_composite(rot, ((32 - rw) // 2 + 1, (32 - rh) // 2 + 1))
    alpha = canvas.split()[3].point(lambda v: 255 if v > 100 else 0)
    canvas.putalpha(alpha)
    out = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    outline = Image.new('RGBA', (32, 32), (20, 20, 22, 255))
    outline.putalpha(alpha.filter(ImageFilter.MaxFilter(3)))
    out.alpha_composite(outline)
    out.alpha_composite(canvas)
    # engine glow at the tail, like the old icons
    old = Image.open(badge_src).convert('RGBA')
    out.alpha_composite(old.crop((0, 0, 6, 6)).resize((12, 12), Image.NEAREST), (0, 0))
    return out


if __name__ == '__main__':
    os.makedirs(BAK, exist_ok=True)
    sheet = Image.new('RGBA', (32 * 4 * len(GROUPS), 128), (60, 60, 60, 255))
    for i, (g, n) in enumerate(GROUPS.items()):
        dst = f'{ROOT}/textures/item/missile_{g}.png'
        bak = f'{BAK}/missile_{g}.png'
        if not os.path.exists(bak):
            shutil.copy(dst, bak)
        im = icon(g, n, bak)
        im.save(dst)
        sheet.alpha_composite(im.resize((128, 128), Image.NEAREST), (i * 128, 0))
    sheet.save('/tmp/icons_new.png')
