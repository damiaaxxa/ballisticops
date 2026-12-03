"""Item icons rendered from the GeckoLib models (0.5): flat-shaded, supersampled, with a soft dark outline."""
import json, math, os, sys, tempfile
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
sys.path.insert(0, os.path.dirname(__file__))
from geo_preview import load, Rxyz

ROOT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
OUT = ROOT + '/textures/item'


def faces_for(geo, tex, overrides=None, hide=()):
    if hide:
        d = json.load(open(geo))
        for b in d['minecraft:geometry'][0]['bones']:
            if b['name'] in hide:
                b['cubes'] = []
        fd, tmp = tempfile.mkstemp(suffix='.json')
        os.close(fd)
        json.dump(d, open(tmp, 'w'))
        f = load(tmp, tex, overrides)
        os.remove(tmp)
        return f
    return load(geo, tex, overrides)


def icon(faces, out, yaw, pitch, roll=0.0, size=64, ss=8, pad=0.04, light=(0.35, 0.85, 0.45), sat=1.15, gamma=0.92):
    R = Rxyz((0, 0, roll)) @ Rxyz((pitch, yaw, 0))
    L = np.array(light, float)
    L /= np.linalg.norm(L)
    items = []
    allp = []
    for pts, col, a in faces:
        Q = [R @ p for p in pts]
        n = np.cross(Q[1] - Q[0], Q[2] - Q[0])
        nl = np.linalg.norm(n)
        if nl < 1e-9:
            continue
        n /= nl
        z = np.mean([q[2] for q in Q])
        sh = 0.42 + 0.7 * abs(np.dot(n, L))
        items.append((z, Q, np.clip(col * sh, 0, 1), a))
        allp += Q
    allp = np.array(allp)
    xs, ys = -allp[:, 0], allp[:, 1]
    W = size * ss
    span = max(xs.max() - xs.min(), ys.max() - ys.min())
    k = W * (1 - 2 * pad) / span
    cx = W / 2 - (xs.max() + xs.min()) / 2 * k
    cy = W / 2 + (ys.max() + ys.min()) / 2 * k
    img = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, 'RGBA')
    items.sort(key=lambda t: t[0])
    for z, Q, col, a in items:
        poly = [(cx - q[0] * k, cy - q[1] * k) for q in Q]
        c = np.clip(col, 0, 1) ** gamma
        g = c.mean()
        c = np.clip(g + (c - g) * sat, 0, 1)
        d.polygon(poly, fill=tuple(int(v * 255) for v in c) + (int(max(90, a * 255)),))
    small = img.resize((size, size), Image.LANCZOS)
    # outline: dilate alpha one pixel, dark
    a = np.asarray(small)[..., 3]
    mask = Image.fromarray((a > 40).astype(np.uint8) * 255).filter(ImageFilter.MaxFilter(3))
    base = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    edge = Image.new('RGBA', (size, size), (22, 24, 20, 230))
    base.paste(edge, (0, 0), mask)
    base.alpha_composite(small)
    base.save(out)
    print('icon', os.path.basename(out))


if __name__ == '__main__':
    G = ROOT + '/geckolib/models'
    T = ROOT + '/textures'
    air = T + '/entity/aircraft.png'
    for name in ('plane_dive', 'plane_medium', 'plane_heavy', 'plane_fighter_light', 'plane_fighter_mid', 'plane_fighter_heavy'):
        f = faces_for(G + '/entity/%s.geo.json' % name, air, hide=('blur_1', 'blur_2', 'blur_3', 'blur_4'))
        icon(f, OUT + '/%s.png' % name, yaw=2.45, pitch=0.62)
    for name in ('bomb_250', 'bomb_500', 'bomb_incendiary', 'bomb_tallboy', 'bomb_grandslam', 'bomb_moab'):
        f = faces_for(G + '/entity/%s.geo.json' % name, T + '/entity/bombs.png', hide=('chute',))
        icon(f, OUT + '/%s.png' % name, yaw=math.pi / 2, pitch=0.25, roll=-0.75, pad=0.06)
    f = faces_for(G + '/block/flak.geo.json', T + '/block/flak.png', overrides={'barrel': (math.radians(38), 0, 0), 'turret': (0, math.radians(-35), 0)})
    icon(f, OUT + '/flak.png', yaw=0.7, pitch=0.45)
    for tier in range(1, 6):
        hide = tuple('lamps_t%d' % i for i in range(1, 6) if i != tier)
        f = faces_for(G + '/block/radar.geo.json', T + '/block/radar.png', hide=hide, overrides={'turret': (0, math.radians(30), 0)})
        icon(f, OUT + '/radar_mk%d.png' % tier, yaw=0.6, pitch=0.42)
