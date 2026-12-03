"""0.6: GeckoLib models of the base devices: laptop, siren, jammer, interceptor launcher, fuel tank, assembly table
and the launch pad's ring, clamps and umbilical mast. One shared texture atlas (textures/block/devices.png)."""
import math, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont
sys.path.insert(0, '/home/claude/work/tools')
from geo import Geo, Atlas, empty_animation, rx, ry, rz
import geo_mats as M

ROOT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
GEO = ROOT + '/geckolib/models/block'
ANIM = ROOT + '/geckolib/animations/block'
TEX = ROOT + '/textures/block'
C = 128


def cell(fn, *a, cells=(1, 1), **k):
    return fn((C * cells[1], C * cells[0]), *a, **k)


def screen(size):
    """Laptop display: dark green radar scope with range rings, a sweep, blips and a status bar."""
    h, w = size
    S = 4
    im = Image.new('RGB', (w * S, h * S), (6, 22, 12))
    d = ImageDraw.Draw(im)
    cx, cy, r = w * S * 0.36, h * S * 0.55, h * S * 0.38
    for k in range(1, 4):
        rr = r * k / 3
        d.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], outline=(40, 140, 70), width=S)
    d.line([(cx - r, cy), (cx + r, cy)], fill=(30, 100, 50), width=S)
    d.line([(cx, cy - r), (cx, cy + r)], fill=(30, 100, 50), width=S)
    for k in range(18):
        a = -0.9 + k * 0.04
        d.line([(cx, cy), (cx + math.cos(a) * r, cy + math.sin(a) * r)], fill=(30, 120 + k * 7, 60), width=S)
    for bx, by, col in ((0.5, -0.3, (255, 70, 60)), (-0.4, 0.45, (255, 180, 50)), (0.2, 0.6, (90, 200, 255))):
        x, y = cx + bx * r, cy + by * r
        d.ellipse([x - 2 * S, y - 2 * S, x + 2 * S, y + 2 * S], fill=col)
    # side panel text lines
    for k in range(7):
        y = h * S * 0.18 + k * h * S * 0.1
        d.rectangle([w * S * 0.72, y, w * S * (0.72 + 0.04 * (3 + (k * 7) % 5)), y + S * 2], fill=(60, 200, 100))
    d.rectangle([0, 0, w * S, h * S * 0.08], fill=(20, 60, 34))
    im = im.resize((w, h), Image.LANCZOS)
    a = np.asarray(im, float) / 255.0
    return np.dstack([a, np.ones(a.shape[:2])])


def keys(size):
    h, w = size
    img = np.ones((h, w, 3)) * 0.12
    kw, kh = w / 14.0, h / 5.0
    for row in range(5):
        for col in range(14):
            x0, y0 = int(col * kw + 1), int(row * kh + 1)
            img[y0:int(y0 + kh - 2), x0:int(x0 + kw - 2)] = 0.24
    return np.dstack([img, np.ones((h, w))])


def vent(size):
    h, w = size
    img = np.ones((h, w, 3)) * np.array([84, 92, 62]) / 255.0
    yy = np.arange(h)[:, None] * np.ones((1, w))
    k = np.where((yy % 8) < 3, 0.35, 1.0)
    return np.dstack([img * k[..., None], np.ones((h, w))])


def label(size, text, bg, fg):
    h, w = size
    im = Image.new('RGB', (w, h), bg)
    d = ImageDraw.Draw(im)
    try:
        f = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', int(h * 0.42))
    except Exception:
        f = ImageFont.load_default()
    tw = d.textlength(text, font=f)
    d.text(((w - tw) / 2, h * 0.24), text, fill=fg, font=f)
    d.rectangle([2, 2, w - 3, h - 3], outline=fg, width=3)
    a = np.asarray(im, float) / 255.0
    return np.dstack([a, np.ones((h, w))])


def concrete(size, seed):
    return M.paint(size, (150, 150, 144), seed, panels=0, rivets=False, wear=0.05, streak=0.1, grime=0.3)


def build_atlas():
    at = Atlas(1024, 1024, C)
    at.add('olive', cell(M.paint, (84, 92, 62), 201, panels=16, wear=0.3), density=8)
    at.add('olive_d', cell(M.paint, (62, 68, 46), 202, panels=0, wear=0.2), density=8)
    at.add('grey', cell(M.paint, (108, 114, 118), 203, panels=16, wear=0.25), density=8)
    at.add('dark', cell(M.paint, (44, 46, 48), 204, panels=0, wear=0.15), density=8)
    at.add('steel', cell(M.metal, (122, 126, 130), 205), density=8)
    at.add('rubber', cell(M.rubber, 206), density=8)
    at.add('hazard', cell(M.hazard, 207), density=6)
    at.add('red', cell(M.paint, (168, 40, 32), 208, panels=0, wear=0.2), density=8)
    at.add('white', cell(M.paint, (214, 214, 206), 209, panels=16, wear=0.15), density=6)
    at.add('concrete', cell(concrete, 210), density=4)
    at.add('screen', cell(screen), density=11)
    at.add('keys', cell(keys), density=11)
    at.add('vent', cell(vent), density=8)
    at.add('panel', cell(M.instrument_panel, 211), density=10)
    at.add('label_fuel', cell(label, 'JP-8', (214, 214, 206), (170, 30, 24)), density=20)
    at.add('glass', cell(M.glass, 212), density=8)
    at.add('lamp_red', cell(M.lamp, (230, 60, 50), True), density=16)
    at.add('lamp_amber', cell(M.lamp, (240, 180, 60), True), density=16)
    at.add('lamp_green', cell(M.lamp, (80, 220, 110), True), density=16)
    at.add('lamp_off', cell(M.lamp, (90, 60, 40), False), density=16)
    at.add('cap', cell(M.paint, (190, 50, 40), 213, panels=0, wear=0.1), density=8)
    at.add('wood', cell(M.paint, (120, 88, 56), 214, panels=8, rivets=False, wear=0.2), density=8)
    return at


def save(g, name, bounds=(1.5, 1.5)):
    n = g.save(GEO + '/%s.geo.json' % name, 1024, 1024, bounds=bounds)
    empty_animation(ANIM + '/%s.animation.json' % name)
    print(name, n, 'cubes')


# ---------------------------------------------------------------------- laptop

def laptop(at):
    g = Geo('laptop', at, seed=301)
    root = g.bone('root')
    g.cube(root, (0, 0.9, 0.5), (12.6, 1.8, 10), {'up': 'olive', 'down': 'dark', 'north': 'olive_d', 'south': 'olive_d', 'east': 'olive_d', 'west': 'olive_d'})
    for x in (-6.3, 6.3):
        for z in (-4.5, 5.5):
            g.cube(root, (x, 1.0, z), (2.0, 2.2, 2.0), 'rubber')
    g.cube(root, (0, 1.86, 1.2), (10.6, 0.12, 5.0), 'keys', faces=('up',))
    g.cube(root, (0, 1.84, -2.6), (3.0, 0.1, 1.8), 'dark', faces=('up',))
    g.cube(root, (0, 1.0, -5.0), (7.0, 0.9, 0.9), 'rubber')
    for x in (-3.8, 3.8):
        g.cube(root, (x, 1.0, -4.55), (0.9, 0.9, 0.9), 'rubber')
    for z in (-1.0, 1.0, 3.0):
        g.cube(root, (-6.35, 1.0, z), (0.2, 0.5, 1.0), 'dark')
    lid = g.bone('lid', parent=root, pivot=(0, 1.8, 5.4), rotation=(math.radians(14), 0, 0))
    g.cube(lid, (0, 6.3, 5.9), (12.6, 9.0, 1.0), {'north': 'olive_d', 'south': 'olive', 'up': 'olive_d', 'down': 'olive_d', 'east': 'olive_d', 'west': 'olive_d'})
    g.cube(lid, (0, 6.5, 5.38), (10.8, 7.0, 0.1), 'screen', faces=('north',))
    for x in (-6.0, 6.0):
        for y in (2.4, 10.3):
            g.cube(lid, (x, y, 5.9), (1.6, 1.6, 1.4), 'rubber')
    g.cube(lid, (5.4, 13.0, 6.2), (0.35, 4.0, 0.35), 'dark')
    g.cube(lid, (5.4, 11.0, 6.2), (0.8, 0.8, 0.8), 'rubber')
    g.cube(lid, (-4.0, 2.3, 5.36), (0.6, 0.6, 0.1), 'lamp_green', faces=('north',))
    save(g, 'laptop')


# ---------------------------------------------------------------------- siren

def siren(at):
    g = Geo('siren', at, seed=302)
    root = g.bone('root')
    g.cube(root, (0, 0.6, 0), (10, 1.2, 10), 'grey')
    for x in (-4, 4):
        for z in (-4, 4):
            g.cube(root, (x, 1.3, z), (0.9, 0.3, 0.9), 'steel')
    g.revolve(root, [(1.2, 1.3), (7.6, 1.3)], 'steel', axis='y', n=10, thick=0.6)
    head = g.bone('head', parent=root, pivot=(0, 7.6, 0))
    g.cube(head, (0, 8.4, 0), (2.4, 1.6, 4.0), 'dark')
    cy = 11.4
    g.revolve(head, [(1.6, 2.3), (6.4, 2.3)], 'olive', axis='z', center=(0, cy), n=12, thick=0.7)
    g.disc(head, (0, cy, 6.4), 2.3, 'olive_d', n=12, thick=0.5, axis='z')
    g.revolve(head, [(-2.6, 3.5), (1.6, 3.5)], 'olive', axis='z', center=(0, cy), n=14, thick=0.7)
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        R = rz(a)
        c = R @ np.array([0, 3.6, 0])
        g.oriented(head, (c[0], cy + c[1], -0.4), (1.6, 0.2, 2.6), 'dark', R)
    g.revolve(head, [(-2.6, 3.6), (-4.0, 3.95), (-5.4, 4.6)], 'olive', axis='z', center=(0, cy), n=14, thick=0.6)
    rotor = g.bone('rotor', parent=head, pivot=(0, cy, -2.0))
    for k in range(6):
        a = k * math.pi / 3
        R = rz(a)
        c = R @ np.array([0, 1.7, 0])
        g.oriented(rotor, (c[0], cy + c[1], -2.0), (0.7, 3.0, 0.4), 'steel', R @ ry(0.4))
    g.disc(rotor, (0, cy, -2.1), 0.9, 'dark', n=8, thick=0.6, axis='z')
    lamp = g.bone('lamp', parent=head, pivot=(0, cy + 3.6, 2))
    g.cube(lamp, (0, cy + 4.2, 2.5), (1.4, 1.2, 1.4), 'lamp_red')
    save(g, 'siren')


# ---------------------------------------------------------------------- jammer

def jammer(at):
    g = Geo('radar_jammer', at, seed=303)
    root = g.bone('root')
    g.cube(root, (0, 4.6, 0), (11, 9.2, 11), {'north': 'panel', 'south': 'vent', 'east': 'vent', 'west': 'vent', 'up': 'olive', 'down': 'dark'})
    g.cube(root, (0, 0.5, 0), (12, 1.0, 12), 'dark')
    for x in (-5.6, 5.6):
        g.cube(root, (x, 4.6, 0), (0.4, 9.4, 11.4), 'olive_d')
    g.cube(root, (0, 9.4, 0), (11.6, 0.4, 11.6), 'olive_d')
    g.revolve(root, [(9.6, 0.8), (14.0, 0.6)], 'steel', axis='y', n=8, thick=0.5)
    for s, x in ((-1, -3.6), (1, 3.6)):
        g.revolve(root, [(9.6, 0.5), (11.0, 0.5)], 'steel', axis='y', center=(x, 3.4), n=6, thick=0.4)
        g.revolve(root, [(-0.3 + 3.4, 0.3), (0.6 + 3.4, 1.7), (1.0 + 3.4, 2.1)], 'grey', axis='z', center=(x, 11.6), n=12, thick=0.4)
    arr = g.bone('array', parent=root, pivot=(0, 13.8, 0))
    g.cube(arr, (0, 14.0, 0), (0.6, 0.6, 10.0), 'steel')
    for k in range(7):
        z = 4.4 - k * 1.45
        L = 11.0 - k * 1.25
        g.cube(arr, (0, 14.45, z), (L, 0.3, 0.3), 'steel')
        g.cube(arr, (0, 13.55, z + 0.4), (L * 0.95, 0.3, 0.3), 'steel')
    on = g.bone('lamp_on', parent=root, pivot=(0, 8, -5.6))
    g.cube(on, (3.6, 8.3, -5.62), (1.2, 1.2, 0.2), 'lamp_amber', faces=('north', 'up', 'east', 'west'))
    off = g.bone('lamp_off', parent=root, pivot=(0, 8, -5.6))
    g.cube(off, (3.6, 8.3, -5.62), (1.2, 1.2, 0.2), 'lamp_off', faces=('north', 'up', 'east', 'west'))
    g.cube(root, (-5.9, 2.0, -3.0), (0.5, 3.0, 0.5), 'rubber')
    g.cube(root, (-5.9, 0.9, -1.5), (0.5, 0.5, 3.0), 'rubber')
    save(g, 'radar_jammer')


# ---------------------------------------------------------------------- interceptor launcher

def launcher(at):
    g = Geo('interceptor_launcher', at, seed=304)
    root = g.bone('root')
    g.cube(root, (0, 1.8, 0), (16, 3.6, 16), {'up': 'grey', 'north': 'grey', 'south': 'grey', 'east': 'grey', 'west': 'grey', 'down': 'dark'})
    for s in (-1, 1):
        g.cube(root, (s * 7.6, 3.7, 0), (0.6, 0.2, 15.8), 'hazard', faces=('up',))
        g.cube(root, (0, 3.7, s * 7.6), (14.6, 0.2, 0.6), 'hazard', faces=('up',))
    tur = g.bone('turret', parent=root, pivot=(0, 3.6, 0))
    g.revolve(tur, [(3.6, 6.6), (5.0, 6.6), (5.01, 5.4), (5.8, 5.0)], 'olive', axis='y', n=16, thick=0.9)
    for s in (-1, 1):
        g.cube(tur, (s * 5.8, 8.0, 0), (1.6, 6.0, 4.0), 'olive')
        g.revolve(tur, [(s * 5.0 - 0.6 * s, 1.2), (s * 6.6, 1.2)], 'steel', axis='x', center=(9.6, 0), n=8, thick=0.6) if False else None
    g.cube(tur, (0, 6.0, 4.2), (4.0, 2.4, 3.0), 'dark')
    box = g.bone('box', parent=tur, pivot=(0, 9.6, 0), rotation=(math.radians(48), 0, 0))
    g.cube(box, (0, 9.6, 0), (9.6, 5.2, 13.0), {'north': 'dark', 'south': 'olive_d', 'up': 'olive', 'down': 'olive', 'east': 'olive', 'west': 'olive'})
    for z in (-4.0, 0.0, 4.0):
        g.cube(box, (0, 12.3, z), (9.8, 0.3, 0.8), 'olive_d')
    k = 0
    for row in range(2):
        for col in range(4):
            x = -3.45 + col * 2.3
            y = 8.3 + row * 2.6
            g.revolve(box, [(-6.7, 1.0), (-6.45, 1.0)], 'olive_d', axis='z', center=(x, y), n=8, thick=0.25)
            cb = g.bone('cap_%d' % k, parent=box, pivot=(x, y, -6.6))
            g.cube(cb, (x, y, -6.62), (1.6, 1.6, 0.25), 'cap')
            k += 1
    save(g, 'interceptor_launcher', bounds=(1.5, 2))


# ---------------------------------------------------------------------- fuel tank

def fuel_tank(at):
    g = Geo('fuel_tank', at, seed=305)
    root = g.bone('root')
    g.cube(root, (0, 0.8, 0), (13.4, 1.6, 13.4), 'dark')
    for x in (-5.2, 5.2):
        for z in (-5.2, 5.2):
            g.cube(root, (x, 1.8, z), (1.4, 1.6, 1.4), 'olive_d')
    g.revolve(root, [(2.2, 6.2), (12.6, 6.2)], 'white', axis='y', n=18, thick=0.8)
    g.revolve(root, [(1.6, 5.6), (2.3, 6.1)], 'white', axis='y', n=18, thick=0.8)
    g.revolve(root, [(12.5, 6.2), (13.8, 5.4), (14.8, 3.6), (15.3, 0.8)], 'white', axis='y', n=18, thick=0.8)
    for y in (4.3, 10.6):
        g.revolve(root, [(y, 6.3), (y + 0.8, 6.3)], 'red', axis='y', n=18, thick=0.4)
    g.cube(root, (0, 7.5, -6.32), (5.6, 2.8, 0.1), 'label_fuel', faces=('north',))
    # ladder on the east side
    for z in (-1.0, 1.0):
        g.cube(root, (6.7, 8.5, z), (0.35, 13.0, 0.35), 'steel')
    for y in range(3, 15, 2):
        g.cube(root, (6.7, y, 0), (0.3, 0.3, 2.0), 'steel')
    # outlet pipe, valve and hose coupling
    g.revolve(root, [(-6.0, 0.9), (-8.0, 0.9)], 'steel', axis='z', center=(-3.0, 3.0), n=8, thick=0.5)
    g.cube(root, (-3.0, 4.6, -7.0), (0.6, 2.0, 0.6), 'steel')
    g.disc(root, (-3.0, 5.7, -7.0), 1.6, 'red', n=10, thick=0.4, axis='y')
    g.cube(root, (-3.0, 3.0, -8.2), (2.2, 2.2, 0.6), 'dark')
    # sight glass with the fuel level
    g.cube(root, (-4.6, 8.0, -4.6), (0.9, 9.0, 0.9), 'glass')
    g.cube(root, (-4.6, 6.0, -4.6), (0.6, 5.0, 0.6), 'lamp_amber')
    # top hatch and pressure gauge
    g.revolve(root, [(15.2, 1.6), (15.8, 1.6)], 'steel', axis='y', n=10, thick=0.5)
    g.cube(root, (2.4, 14.6, -2.4), (1.4, 1.4, 0.3), 'panel')
    save(g, 'fuel_tank')


# ---------------------------------------------------------------------- assembly table

def assembly_table(at):
    g = Geo('assembly_table', at, seed=306)
    root = g.bone('root')
    g.cube(root, (0, 12.8, 0), (16, 1.6, 16), {'up': 'steel', 'down': 'olive_d', 'north': 'olive', 'south': 'olive', 'east': 'olive', 'west': 'olive'})
    for x in (-7, 7):
        for z in (-7, 7):
            g.cube(root, (x, 6.0, z), (2.0, 12.0, 2.0), 'olive')
    g.cube(root, (0, 3.0, 0), (14.4, 1.0, 14.4), 'olive_d')
    g.cube(root, (0, 9.6, -7.2), (12, 4.4, 1.0), 'olive', faces=('north', 'up', 'down', 'east', 'west'))
    for x in (-3, 3):
        g.cube(root, (x, 9.6, -7.8), (2.4, 0.6, 0.4), 'steel')
    # boxes of parts on the shelf
    g.cube(root, (-3.5, 4.8, 1.5), (5, 2.6, 5), 'wood')
    g.cube(root, (3.5, 4.4, -1.5), (4, 1.8, 6), 'olive_d')
    # cradle with a missile section being assembled
    for z in (-4.5, 4.5):
        for s in (-1, 1):
            g.cube(root, (s * 2.0, 14.4, z), (2.0, 1.6, 1.6), 'rubber', rot=(0, 0, s * -0.55), pivot=(s * 2.0, 14.4, z))
    g.revolve(root, [(-6.5, 2.3), (5.0, 2.3)], 'white', axis='z', center=(0, 16.3), n=14, thick=0.6)
    g.revolve(root, [(5.0, 2.3), (6.4, 1.9), (7.6, 1.2), (8.4, 0.3)], 'white', axis='z', center=(0, 16.3), n=14, thick=0.6)
    for y0 in (-1.0, 1.0):
        pass
    g.revolve(root, [(-1.0, 2.35), (-0.4, 2.35)], 'red', axis='z', center=(0, 16.3), n=14, thick=0.3)
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        R = rz(a)
        c = R @ np.array([0, 3.1, 0])
        g.oriented(root, (c[0], 16.3 + c[1], -5.4), (0.3, 1.8, 2.4), 'grey', R)
    # open access panel lying next to it
    g.cube(root, (5.4, 13.75, 4.8), (3.0, 0.3, 4.0), 'white')
    # jib crane at the back corner
    g.cube(root, (-6.8, 19.5, 6.8), (1.2, 11.0, 1.2), 'olive')
    g.cube(root, (-3.0, 24.6, 6.8), (9.0, 1.0, 1.0), 'olive')
    g.cube(root, (-5.6, 23.0, 6.8), (2.8, 0.5, 0.5), 'olive', rot=(0, 0, 0.7), pivot=(-5.6, 23.0, 6.8))
    g.cube(root, (1.0, 22.6, 6.8), (0.25, 3.8, 0.25), 'dark')
    g.cube(root, (1.0, 20.5, 6.8), (1.0, 0.6, 0.6), 'steel')
    # tools: a wrench and a vise
    g.cube(root, (5.5, 13.75, -5.0), (4.0, 0.3, 0.7), 'steel')
    g.cube(root, (7.0, 13.75, -5.0), (1.2, 0.3, 1.2), 'steel')
    g.cube(root, (-6.0, 14.4, -6.0), (2.6, 1.6, 2.0), 'dark')
    g.cube(root, (-6.0, 15.4, -6.0), (2.0, 0.6, 2.6), 'steel')
    save(g, 'assembly_table', bounds=(1.5, 2))


# ---------------------------------------------------------------------- launch pad: ring, clamps, umbilical mast

def pad(at):
    g = Geo('launch_pad', at, seed=307)
    root = g.bone('root')
    g.cube(root, (0, 2.0, 0), (16, 4.0, 16), {'up': 'concrete', 'north': 'concrete', 'south': 'concrete', 'east': 'concrete', 'west': 'concrete', 'down': 'dark'})
    # flame deflector grate in the middle, the launch ring around it
    g.cube(root, (0, 4.05, 0), (10, 0.1, 10), 'dark', faces=('up',))
    for k in range(-4, 5, 2):
        g.cube(root, (k, 4.35, 0), (0.7, 0.6, 10.0), 'steel')
    g.revolve(root, [(4.0, 6.0), (6.0, 6.0), (6.01, 5.2), (6.4, 5.2)], 'steel', axis='y', n=16, thick=1.0)
    for k in range(8):
        a = k * math.pi / 4
        g.cube(root, (math.cos(a) * 6.9, 4.4, math.sin(a) * 6.9), (1.0, 0.8, 1.0), 'dark')
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        R = ry(-a)
        ca, sa = math.cos(a), math.sin(a)
        cb = g.bone('clamp_%d' % k, parent=root, pivot=(ca * 7.2, 6.0, sa * 7.2))
        base = R @ np.array([7.4, 0, 0])
        g.oriented(cb, (base[0], 7.0, base[2]), (2.2, 2.0, 2.4), 'olive', R)
        arm = R @ np.array([6.2, 0, 0])
        g.oriented(cb, (arm[0], 9.0, arm[2]), (1.2, 3.4, 1.6), 'olive', R)
        tip = R @ np.array([5.6, 0, 0])
        g.oriented(cb, (tip[0], 10.4, tip[2]), (1.4, 0.8, 1.8), 'hazard', R)
    # umbilical mast two blocks east of the core (lattice tower), its arm reaches the missile
    mx = 32.0
    for x in (mx - 2.2, mx + 2.2):
        for z in (-2.2, 2.2):
            g.cube(root, (x, 24.0, z), (0.8, 40.0, 0.8), 'red')
    for y in range(8, 44, 6):
        for z in (-2.2, 2.2):
            g.cube(root, (mx, y, z), (4.4, 0.5, 0.5), 'white')
        for x in (mx - 2.2, mx + 2.2):
            g.cube(root, (x, y, 0), (0.5, 0.5, 4.4), 'white')
        g.cube(root, (mx, y + 3, 2.2), (0.4, 6.4, 0.4), 'red', rot=(0, 0, 0.6), pivot=(mx, y + 3, 2.2))
        g.cube(root, (mx, y + 3, -2.2), (0.4, 6.4, 0.4), 'red', rot=(0, 0, -0.6), pivot=(mx, y + 3, -2.2))
    g.cube(root, (mx, 4.6, 0), (6.4, 1.2, 6.4), 'dark')
    g.cube(root, (mx, 44.4, 0), (5.2, 0.8, 5.2), 'grey')
    g.cube(root, (mx, 45.6, 0), (1.2, 1.2, 1.2), 'lamp_red')
    arm = g.bone('umbilical', parent=root, pivot=(mx - 2.2, 36.0, 0))
    g.cube(arm, ((mx - 2.2 + 7.0) / 2, 36.0, 0), (mx - 2.2 - 7.0, 1.4, 1.6), 'grey')
    g.cube(arm, ((mx - 2.2 + 7.0) / 2, 34.8, 0), (mx - 2.2 - 7.0, 0.5, 0.5), 'rubber', rot=(0, 0, 0.04), pivot=((mx - 2.2 + 7.0) / 2, 34.8, 0))
    g.cube(arm, (7.6, 36.0, 0), (1.6, 2.4, 2.4), 'dark')
    # cable run from the mast to the ring
    g.cube(root, (19.0, 4.3, 0), (22.0, 0.6, 1.0), 'rubber')
    save(g, 'launch_pad', bounds=(5, 4))


def all_devices():
    at = build_atlas()
    laptop(at)
    siren(at)
    jammer(at)
    launcher(at)
    fuel_tank(at)
    assembly_table(at)
    pad(at)
    at.save(TEX + '/devices.png')


if __name__ == '__main__':
    all_devices()
