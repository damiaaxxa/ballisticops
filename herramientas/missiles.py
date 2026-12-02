"""
Generates the missile block models (one model per 16-unit segment) and their 32x32 skins.

Each missile is described once, bottom (engine) to top (nose), in global units (16 units = 1 block).
The script slices it into segment models, approximates round bodies with three overlapping boxes per
slice (a rounded octagon), builds smooth ogive noses from thin slices, adds fins / wings, and paints
per-segment skins (two per segment: N/S faces and E/W faces) with panel seams, rivets, NATO-style
warhead bands, stencils, soot and weathering.
"""
import json, math, os, random
from PIL import Image, ImageDraw, ImageFilter

ROOT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
TEX_DIR = f'{ROOT}/textures/block/missile'
MODEL_DIR = f'{ROOT}/models/block'
PX = 128  # texture resolution per block face (0.4.1: realistic, smooth)

# ---------------------------------------------------------------- palette (real-world military finishes)
OLIVE = (78, 86, 54)          # olive drab, FS 34087-ish
OLIVE_D = (60, 66, 42)
GREEN_RU = (70, 84, 62)        # Russian protective green
GREY = (150, 155, 152)         # light ghost grey (Tomahawk / ATACMS)
GREY_D = (96, 101, 103)
WHITE = (214, 216, 210)
BLACK = (30, 31, 33)
GUN = (66, 70, 76)             # gunmetal
STEEL = (126, 130, 134)
SAND = (170, 156, 118)
YELLOW = (205, 165, 38)        # NATO: high explosive band
LRED = (176, 74, 62)           # NATO: incendiary band
BROWN = (112, 76, 46)
RED = (150, 36, 30)
NOZZLE = (44, 42, 40)


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, k):
    return tuple(clamp(x * k) for x in c)


def mix(a, b, t):
    return tuple(clamp(a[i] * (1 - t) + b[i] * t) for i in range(3))


# ---------------------------------------------------------------- missile description helpers

class Missile:
    def __init__(self, name, segments, base_color):
        self.name = name
        self.segments = segments
        self.length = segments * 16
        self.base = base_color
        self.sections = []     # (y0, y1, r0, r1, kind)  kind: body | nozzle | nose
        self.fins = []         # (y0, root, tip, span, sweep, thick, color, count)
        self.wings = []        # (y0, chord, span, thick, color)
        self.bands = []        # (y0, y1, color)
        self.seams = []        # y positions of panel joints
        self.stencils = []     # (y, kind)  kind: 'text' 'warn' 'arrow'
        self.tip = None        # (len, color)
        self.soot = 10.0       # how high the engine soot reaches
        self.roll = None       # (y0, y1) black/white roll pattern
        self.raceway = True    # cable conduit drawn on the E/W faces
        self.paint_fn = None   # optional override: (y, u, face) -> color

    def body(self, y0, y1, r):
        self.sections.append((y0, y1, r, r, 'body'))
        return self

    def taper(self, y0, y1, r0, r1):
        self.sections.append((y0, y1, r0, r1, 'body'))
        return self

    def nozzle(self, y0, y1, r0, r1):
        self.sections.append((y0, y1, r0, r1, 'nozzle'))
        return self

    def nose(self, y0, y1, r, shape='ogive', blunt=0.0):
        self.sections.append((y0, y1, r, blunt, 'nose:' + shape))
        return self

    def radius_at(self, y):
        for (y0, y1, r0, r1, kind) in self.sections:
            if y0 <= y < y1:
                if kind.startswith('nose'):
                    return nose_radius(y - y0, y1 - y0, r0, kind.split(':')[1], r1)
                t = (y - y0) / max(1e-6, (y1 - y0))
                return r0 + (r1 - r0) * t
        return 0.0


def nose_radius(x, ln, r, shape, blunt):
    """Radius at distance x above the base of a nose of length ln and base radius r."""
    if shape == 'cone':
        rr = r * (1 - x / ln)
    elif shape == 'round':
        # hemisphere-ish (Tomahawk)
        rr = r * math.sqrt(max(0.0, 1 - (x / ln) ** 2))
    else:
        # tangent ogive: r(x) = sqrt(rho^2 - x^2) + R - rho, x measured from the base of the nose
        rho = (r * r + ln * ln) / (2 * r)
        rr = math.sqrt(max(0.0, rho * rho - x * x)) + r - rho
    return max(blunt, rr)


# ---------------------------------------------------------------- texture painting

import numpy as np
import hdtex as H

# Designations stencilled on the side of each missile (two lines, N/S faces)
LABELS = {
    'striker': ('Р-17', '8К14'), 'tempest': ('PERSHING II', 'U.S. ARMY'), 'titan': ('U.S. AIR FORCE', 'LGM-118A'),
    'cluster': ('MGM-140', 'U.S. ARMY'), 'perforator': ('GBU-28', 'BLU-113'), 'napalm': ('INCENDIARY', 'MK 77'),
    'cruise': ('BGM-109', 'U.S. NAVY'), 'interceptor': ('PAC-3', 'MSE'), 'tactical': ('9М723', 'ИСКАНДЕР'),
    'icbm': ('РТ-2ПМ2', 'ТОПОЛЬ-М'), 'thermobaric': ('THERMOBARIC', 'FAE'), 'supersonic': ('BRAHMOS', 'PJ-10'),
}


class Skins:
    """Creates the per-segment textures of one missile (PX x PX per block face, smooth and weathered)."""

    def __init__(self, m: Missile, seed):
        self.m = m
        self.seed = seed

    def base_color(self, y):
        c = self.m.base
        for (y0, y1, colr) in self.m.bands:
            if y0 <= y < y1:
                c = colr
        if self.m.tip and y >= self.m.length - self.m.tip[0]:
            c = self.m.tip[1]
        return c

    def paint(self, seg, face, shading=True):
        N = PX
        m = self.m
        unit = 16.0 / N                      # model units per pixel
        sd = (abs(hash((m.name, seg, face))) % 100000) + self.seed * 7
        jj = np.arange(N)[:, None]
        ii = np.arange(N)[None, :]
        Y = seg * 16 + (N - 1 - jj + 0.5) * unit + 0 * ii   # model height of every pixel
        U = (ii + 0.5) * unit + 0 * jj                      # across the face
        # --- paint: base colour, bands (antialiased), tip
        img = H.fill(N, N, m.base)

        def band(y0, y1):
            return np.clip((Y - y0) / unit + 0.5, 0, 1) * np.clip((y1 - Y) / unit + 0.5, 0, 1)
        for (y0, y1, colr) in m.bands:
            img = H.blend(img, H.col(colr), band(y0, y1))
        if m.tip:
            img = H.blend(img, H.col(m.tip[1]), band(m.length - m.tip[0], 1e9))
        if m.paint_fn:
            basecov = np.ones((N, N))
            for (y0, y1, colr) in m.bands:
                basecov *= 1 - band(y0, y1)
            camo = np.vectorize(lambda y, u: 1.0 if m.paint_fn(y, u, face, m.base) != m.base else 0.0)(Y, U)
            camo = np.asarray(Image.fromarray((camo * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2)), float) / 255
            img = H.blend(img, img * 0.78, camo * basecov)
        # roll pattern (black / white quadrants) like real test missiles
        if m.roll:
            y0, y1 = m.roll
            upper = Y >= (y0 + y1) / 2
            black = ((face == 'ns') != upper) * band(y0, y1)
            img = H.blend(img, H.col(BLACK), black)
        # --- stencils and markings (drawn in model units, antialiased)
        under_lum = lambda y: sum(self.base_color(y)) / 3
        for (sy, kind) in m.stencils:
            if not (seg * 16 - 3 <= sy < (seg + 1) * 16 + 3):
                continue
            py = (seg * 16 + 16 - sy) / unit          # pixel row of the stencil baseline
            light = under_lum(sy) < 110
            ink = H.col(H_mix(self.base_color(sy), (226, 226, 214), 0.85) if light else H_mix(self.base_color(sy), (16, 16, 16), 0.85))
            if kind == 'text' and face == 'ns':
                l1, l2 = LABELS.get(m.name, ('', ''))
                size = 1.25 / unit
                # shrink long designations so they fit on the visible width of the body
                maxw = 2.0 * 0.78 * max(1.0, m.radius_at(sy)) / unit
                fnt = H.ImageFont.truetype(H.FONT_BOLD, int(size))
                widest = max(fnt.getlength(l1 or ' '), H.ImageFont.truetype(H.FONT_BOLD, int(size * 0.8)).getlength(l2 or ' '))
                if widest > maxw:
                    size *= maxw / widest
                if l1:
                    img = H.blend(img, ink, H.text_mask(N, N, N / 2, py - size * 1.05, l1, size, anchor='ms') * 0.92)
                if l2:
                    img = H.blend(img, ink, H.text_mask(N, N, N / 2, py + size * 0.25, l2, size * 0.8, anchor='ms') * 0.92)
            elif kind == 'warn' and face == 'ew':
                x0, x1 = N * 0.34, N * 0.66
                y0p, y1p = py - 2.2 / unit, py
                hz = H.hazard(N, N, 0.9 / unit, sd)
                box = H.rect_mask(N, N, x0, y0p, x1, y1p)
                img = H.blend(img, hz, box)
                inner = H.rect_mask(N, N, x0 + 1.5, y0p + 1.5, x1 - 1.5, y1p - 1.5)
                img = H.blend(img, H.col((20, 20, 20)), (box - inner).clip(0, 1) * 0.9)
            elif kind == 'panel' and face == 'ew':
                x0, x1 = N * 0.3, N * 0.7
                y0p, y1p = py - 2.6 / unit, py
                box = H.rect_mask(N, N, x0, y0p, x1, y1p)
                inner = H.rect_mask(N, N, x0 + 1.2, y0p + 1.2, x1 - 1.2, y1p - 1.2)
                img = img * (1 + 0.035 * inner)[..., None]
                img = H.blend(img, img * 0.55, (box - inner).clip(0, 1))
                for (cx, cy) in ((x0 + 3, y0p + 3), (x1 - 3, y0p + 3), (x0 + 3, y1p - 3), (x1 - 3, y1p - 3)):
                    H.rivet(img, cx, cy, 1.3)
            elif kind == 'serial' and face == 'ew':
                txt = '№ %04d-%s' % (sd % 9000 + 1000, 'АБВ'[sd % 3] if m.name in ('tactical', 'icbm', 'striker') else 'ABC'[sd % 3])
                img = H.blend(img, ink, H.text_mask(N, N, N / 2, py, txt, 0.7 / unit, H.FONT_MONO, anchor='ms') * 0.85)
        # --- cable raceway along the E/W faces (raised conduit with clamps)
        if m.raceway and face == 'ew':
            top = m.length - (m.tip[0] + 10 if m.tip else 14)
            along = (Y > m.soot + 2) & (Y < top)
            rx0, rx1 = 7.3, 8.7
            across = np.clip((U - rx0) / unit + 0.5, 0, 1) * np.clip((rx1 - U) / unit + 0.5, 0, 1) * along
            t = np.clip((U - rx0) / (rx1 - rx0), 0, 1)
            shade_c = 1.18 - 0.42 * t
            clamp = ((np.floor(Y / 3.0) != np.floor((Y - 0.35) / 3.0))) * across
            img = img * (1 + across * (shade_c - 1))[..., None]
            img = H.blend(img, img * 0.7, clamp * 0.8)
        # --- panel seams and rivet lines
        for sy in m.seams:
            if seg * 16 - 1 <= sy < (seg + 1) * 16 + 1:
                d = (Y - sy) / unit
                line = np.clip(1.0 - np.abs(d) / 0.9, 0, 1)
                hi = np.clip(1.0 - np.abs(d + 1.3) / 0.8, 0, 1)
                img = img * (1 - 0.42 * line)[..., None] * (1 + 0.14 * hi)[..., None]
                py = (seg * 16 + 16 - sy) / unit
                for k in range(16):
                    H.rivet(img, (k + 0.5) / 16 * N, py + 0.45 / unit, 0.7 + N / 256)
        # --- lighting and weathering
        if shading:
            k = 1.08 - 0.34 * (np.abs(U - 8) / 8) ** 1.6             # cylinder shading (block models only)
            k = k + 0.07 * np.exp(-((U - 5.2) / 1.4) ** 2)           # soft specular streak
        else:
            k = np.ones((N, N))                                      # smooth mesh: the game lights it
        k = k * (1 + 0.06 * (H.fbm(N, N, sd, 3, 4) - 0.5))           # large mottling
        k = k * H.grain(N, N, sd + 1, 0.018)
        k = k * H.streaks(N, N, sd + 2, n=int(N * 0.35), amount=0.07)
        k = k * H.scratches(N, N, sd + 3, n=int(N * 0.12), amount=0.08, maxlen=0.12)
        if m.soot > 0.05:
            sn = H.fbm(N, N, sd + 4, 6, 4)
            sootk = np.clip((Y + (sn - 0.5) * 2.5) / m.soot, 0, 1) ** 0.8
            k = k * (0.5 + 0.5 * sootk)
        img = img * k[..., None]
        return Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGB').convert('RGBA')

    def cap(self, color):
        N = PX
        yy, xx = np.mgrid[0:N, 0:N]
        r = np.hypot(xx - N / 2 + 0.5, yy - N / 2 + 0.5) / (N / 2)
        ang = np.arctan2(yy - N / 2, xx - N / 2)
        img = H.fill(N, N, color)
        brushed = 1 + 0.03 * np.sin(r * 80 + H.fbm(N, N, 7, 8, 3) * 6)
        k = (1.04 - 0.16 * r) * brushed * H.grain(N, N, 11, 0.02) * (1 + 0.04 * np.cos(ang - 2.3))
        ring = np.clip(1 - np.abs(r - 0.92) / 0.02, 0, 1)
        k = k * (1 - 0.3 * ring)
        return Image.fromarray((np.clip(img * k[..., None], 0, 1) * 255 + 0.5).astype(np.uint8), 'RGB').convert('RGBA')


def H_mix(a, b, t):
    return tuple(int(a[i] * (1 - t) + b[i] * t) for i in range(3))


def nozzle_texture():
    N = PX
    yy, xx = np.mgrid[0:N, 0:N]
    d = np.hypot(xx - N / 2 + 0.5, yy - N / 2 + 0.5) / (N / 2)
    # burnt bell seen from below: dark throat, blue/bronze heat tint rings, soot
    throat = np.clip(1 - d / 0.35, 0, 1)
    base = H.blend(H.fill(N, N, (36, 34, 33)), H.col((112, 86, 60)), throat ** 1.5)
    tint = 0.5 + 0.5 * np.sin(d * 34)
    base = H.blend(base, H.col((70, 70, 96)), (np.clip(1 - np.abs(d - 0.62) / 0.12, 0, 1) * tint) * 0.35)
    k = (0.85 + 0.15 * (0.5 + 0.5 * np.sin(d * 52))) * H.grain(N, N, 3, 0.03) * (0.8 + 0.4 * H.fbm(N, N, 4, 5, 4))
    k = k * (1 - 0.45 * np.clip((d - 0.93) / 0.07, 0, 1))
    img = base * k[..., None]
    return Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGB').convert('RGBA')


def nozzle_side_texture():
    N = PX
    yy, xx = np.mgrid[0:N, 0:N]
    t = yy / N
    base = H.blend(H.fill(N, N, (78, 74, 70)), H.col((34, 32, 31)), t)
    bands = 1 - 0.18 * (np.abs(((yy / N * 16) % 2.0) - 1.0) < 0.12)
    k = bands * H.grain(N, N, 5, 0.03) * H.streaks(N, N, 6, 30, 0.08) * (0.85 + 0.3 * H.fbm(N, N, 7, 4, 4))
    img = base * k[..., None]
    return Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGB').convert('RGBA')


def fin_texture(color, seed):
    N = PX
    yy, xx = np.mgrid[0:N, 0:N]
    img = H.fill(N, N, color)
    u = (xx % (N / 2)) / (N / 2)
    v = (yy % (N / 2)) / (N / 2)
    edge = np.clip(1 - np.minimum(np.minimum(u, 1 - u), np.minimum(v, 1 - v)) / 0.05, 0, 1)
    k = (1 - 0.22 * edge) * H.grain(N, N, seed, 0.02) * (1 + 0.06 * (H.fbm(N, N, seed + 1, 3, 4) - 0.5))
    k = k * H.scratches(N, N, seed + 2, 20, 0.1, 0.15)
    k = k * (0.6 + 0.4 * np.clip(1 - (yy / N - 0.55) / 0.45, 0, 1) ** 0.5)   # soot on the trailing part
    img = img * k[..., None]
    return Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGB').convert('RGBA')


# ---------------------------------------------------------------- geometry → model elements

def q(v, step=0.5):
    return round(v / step) * step


def face(tex, uv, cull=None):
    f = {'uv': [round(x, 3) for x in uv], 'texture': tex}
    return f


def side_faces(x0, z0, x1, z1, ly0, ly1, tns, tew):
    """Side faces of a body box; uv: u centred on the face width, v from the segment-local height."""
    v0, v1 = 16 - ly1, 16 - ly0
    wx, wz = min(16.0, x1 - x0), min(16.0, z1 - z0)  # wider than a block: stretch the skin instead of leaving the atlas
    ux = (8 - wx / 2, 8 + wx / 2)
    uz = (8 - wz / 2, 8 + wz / 2)
    return {
        'north': face(tns, [ux[0], v0, ux[1], v1]),
        'south': face(tns, [ux[0], v0, ux[1], v1]),
        'east': face(tew, [uz[0], v0, uz[1], v1]),
        'west': face(tew, [uz[0], v0, uz[1], v1]),
    }


def ring_boxes(r):
    """Three boxes whose union looks like a circle of radius r (rounded octagon)."""
    r = max(0.25, q(r, 0.25))
    a = max(0.25, q(r * 0.72, 0.25))
    b = max(0.25, q(r * 0.42, 0.25))
    out = {(r, b), (b, r), (a, a)}
    return [(hx, hz) for (hx, hz) in out if hx > 0 and hz > 0]


def slices(m: Missile, step_body=16.0, step_nose=0.5):
    """Cut the profile into horizontal slices: (y0, y1, radius, kind)."""
    out = []
    for (y0, y1, r0, r1, kind) in m.sections:
        if kind == 'body' and abs(r0 - r1) < 1e-6:
            # split at segment boundaries only
            y = y0
            while y < y1 - 1e-6:
                nb = min(y1, (math.floor(y / 16) + 1) * 16)
                out.append((y, nb, r0, 'body'))
                y = nb
        else:
            n = max(1, int(round((y1 - y0) / step_nose)))
            for k in range(n):
                a = y0 + (y1 - y0) * k / n
                b = y0 + (y1 - y0) * (k + 1) / n
                mid = (a + b) / 2
                if kind.startswith('nose'):
                    r = nose_radius(mid - y0, y1 - y0, r0, kind.split(':')[1], r1)
                else:
                    r = r0 + (r1 - r0) * (mid - y0) / (y1 - y0)
                out.append((a, b, r, 'nozzle' if kind == 'nozzle' else 'body'))
    # merge consecutive slices with the same (quantised) radius
    merged = []
    for s in out:
        if merged and merged[-1][3] == s[3] and q(merged[-1][2], 0.25) == q(s[2], 0.25) and \
                math.floor(merged[-1][0] / 16) == math.floor((s[1] - 1e-6) / 16):
            p = merged[-1]
            merged[-1] = (p[0], s[1], p[2], p[3])
        else:
            merged.append(s)
    return merged


def build(m: Missile, seed=1):
    os.makedirs(TEX_DIR, exist_ok=True)
    skins = Skins(m, seed)
    texvars = {}
    for s in range(m.segments):
        for fc in ('ns', 'ew'):
            skins.paint(s, fc).save(f'{TEX_DIR}/{m.name}_{s}_{fc}.png')
    skins.cap(m.base).save(f'{TEX_DIR}/{m.name}_cap.png')
    if m.tip:
        skins.cap(m.tip[1]).save(f'{TEX_DIR}/{m.name}_tipcap.png')
    fin_colors = {}
    for f in m.fins + [(0, 0, 0, w[2], 0, w[3], w[4], 2) for w in m.wings]:
        fin_colors[f[6]] = True
    for i, col in enumerate(fin_colors):
        fin_texture(col, seed * 31 + i).save(f'{TEX_DIR}/{m.name}_fin{i}.png')
    fin_index = {col: i for i, col in enumerate(fin_colors)}

    sl = slices(m)
    models = []
    for s in range(m.segments):
        els = []
        lo, hi = s * 16, (s + 1) * 16
        tns, tew = f'#s{s}ns', f'#s{s}ew'
        for idx, (y0, y1, r, kind) in enumerate(sl):
            a, b = max(y0, lo), min(y1, hi)
            if b - a < 1e-6:
                continue
            ly0, ly1 = a - lo, b - lo
            prev_r = sl[idx - 1][2] if idx > 0 else 0
            next_r = sl[idx + 1][2] if idx + 1 < len(sl) else 0
            top_tex = '#tipcap' if (m.tip and y1 > m.length - m.tip[0]) else '#cap'
            for (hx, hz) in ring_boxes(r):
                x0, x1 = 8 - hx, 8 + hx
                z0, z1 = 8 - hz, 8 + hz
                if kind == 'nozzle':
                    faces = {d: face('#nozside', [8 - (x1 - x0) / 2, 16 - ly1, 8 + (x1 - x0) / 2, 16 - ly0]) for d in
                             ('north', 'south')}
                    faces.update({d: face('#nozside', [8 - (z1 - z0) / 2, 16 - ly1, 8 + (z1 - z0) / 2, 16 - ly0]) for d in
                                  ('east', 'west')})
                else:
                    faces = side_faces(x0, z0, x1, z1, ly0, ly1, tns, tew)
                k = min(1.0, 16.0 / max(x1 - x0, z1 - z0))
                cap_uv = [8 - (8 - x0) * k, 8 - (8 - z0) * k, 8 + (x1 - 8) * k, 8 + (z1 - 8) * k]
                if y1 <= hi + 1e-6 and q(next_r, 0.25) < q(r, 0.25) and abs(b - y1) < 1e-6:
                    faces['up'] = face(top_tex, cap_uv)
                if y0 >= lo - 1e-6 and q(prev_r, 0.25) < q(r, 0.25) and abs(a - y0) < 1e-6:
                    faces['down'] = face('#nozzle' if (kind == 'nozzle' or idx == 0) else '#cap', cap_uv)
                els.append({'from': [x0, ly0, z0], 'to': [x1, ly1, z1], 'faces': faces})
        # fins: trapezoids built from 3 stacked steps, one per side
        for (fy0, root, tip, span, sweep, thick, col, count) in m.fins:
            r_here = m.radius_at(fy0 + root / 2)
            ft = f'#fin{fin_index[col]}'
            steps = 4
            for st in range(steps):
                o0 = r_here - 0.5 + span * st / steps
                o1 = r_here - 0.5 + span * (st + 1) / steps
                t = (st + 0.5) / steps
                ch = root + (tip - root) * t
                fyb = fy0 + sweep * t
                fyt = fyb + ch
                a, b = max(fyb, lo), min(fyt, hi)
                if b - a < 0.25:
                    continue
                ly0, ly1 = a - lo, b - lo
                dirs = [(1, 0), (-1, 0), (0, 1), (0, -1)][:count if count != 2 else 2]
                for (dx, dz) in dirs:
                    if dx:
                        x0, x1 = sorted((8 + dx * o0, 8 + dx * o1))
                        z0, z1 = 8 - thick / 2, 8 + thick / 2
                    else:
                        z0, z1 = sorted((8 + dz * o0, 8 + dz * o1))
                        x0, x1 = 8 - thick / 2, 8 + thick / 2
                    fc = {}
                    for d in ('north', 'south'):
                        fc[d] = face(ft, [x0 % 16 if x1 - x0 < 16 else 0, 16 - ly1, (x0 % 16) + (x1 - x0) if x1 - x0 < 16 else 16, 16 - ly0])
                    for d in ('east', 'west'):
                        fc[d] = face(ft, [z0 % 16 if z1 - z0 < 16 else 0, 16 - ly1, (z0 % 16) + (z1 - z0) if z1 - z0 < 16 else 16, 16 - ly0])
                    fc['up'] = face(ft, [0, 0, max(0.5, min(16, x1 - x0)), max(0.5, min(16, z1 - z0))])
                    fc['down'] = face(ft, [0, 0, max(0.5, min(16, x1 - x0)), max(0.5, min(16, z1 - z0))])
                    for k in fc.values():
                        u = k['uv']
                        k['uv'] = [min(16, max(0, v)) for v in u]
                    els.append({'from': [x0, ly0, z0], 'to': [x1, ly1, z1], 'faces': fc})
        # wings (cruise missiles): thin plates along X, swept back
        for (wy0, chord, span, thick, col) in m.wings:
            r_here = m.radius_at(wy0 + chord / 2)
            ft = f'#fin{fin_index[col]}'
            steps = 4
            for st in range(steps):
                o0 = r_here - 0.5 + span * st / steps
                o1 = r_here - 0.5 + span * (st + 1) / steps
                t = (st + 0.5) / steps
                ch = chord * (1 - 0.45 * t)
                fyb = wy0 - 2.0 * t
                fyt = fyb + ch
                a, b = max(fyb, lo), min(fyt, hi)
                if b - a < 0.25:
                    continue
                ly0, ly1 = a - lo, b - lo
                for dx in (1, -1):
                    x0, x1 = sorted((8 + dx * o0, 8 + dx * o1))
                    z0, z1 = 8 - thick / 2, 8 + thick / 2
                    fc = {d: face(ft, [0, 16 - ly1, min(16, x1 - x0), 16 - ly0]) for d in ('north', 'south')}
                    fc.update({d: face(ft, [0, 16 - ly1, max(0.5, z1 - z0), 16 - ly0]) for d in ('east', 'west')})
                    fc['up'] = face(ft, [0, 0, min(16, x1 - x0), max(0.5, z1 - z0)])
                    fc['down'] = face(ft, [0, 0, min(16, x1 - x0), max(0.5, z1 - z0)])
                    els.append({'from': [x0, ly0, z0], 'to': [x1, ly1, z1], 'faces': fc})
        for e in els:
            for fc in e['faces'].values():
                u = fc['uv']
                fc['uv'] = [round(min(16.0, max(0.0, v)), 3) for v in u]
                if fc['uv'][0] == fc['uv'][2]:
                    fc['uv'][2] = min(16.0, fc['uv'][0] + 0.5) if fc['uv'][0] < 16 else 16.0
                    if fc['uv'][0] == 16.0: fc['uv'][0] = 15.5
                if fc['uv'][1] == fc['uv'][3]:
                    fc['uv'][3] = min(16.0, fc['uv'][1] + 0.5) if fc['uv'][1] < 16 else 16.0
                    if fc['uv'][1] == 16.0: fc['uv'][1] = 15.5
            for k in ('from', 'to'):
                e[k] = [round(v, 3) for v in e[k]]
                assert all(-16 <= v <= 32 for v in e[k]), (m.name, s, e[k])
        textures = {
            f's{s}ns': f'ballisticops:block/missile/{m.name}_{s}_ns',
            f's{s}ew': f'ballisticops:block/missile/{m.name}_{s}_ew',
            'cap': f'ballisticops:block/missile/{m.name}_cap',
            'nozzle': 'ballisticops:block/missile/nozzle',
            'nozside': 'ballisticops:block/missile/nozzle_side',
            'particle': f'ballisticops:block/missile/{m.name}_{s}_ns',
        }
        if m.tip:
            textures['tipcap'] = f'ballisticops:block/missile/{m.name}_tipcap'
        for col, i in fin_index.items():
            textures[f'fin{i}'] = f'ballisticops:block/missile/{m.name}_fin{i}'
        model = {'parent': 'block/block', 'ambientocclusion': False, 'textures': textures, 'elements': els}
        path = f'{MODEL_DIR}/missile_{m.name}_{s}.json'
        with open(path, 'w') as fh:
            json.dump(model, fh, indent=1)
        models.append((path, len(els)))
    return models


def shared_textures():
    os.makedirs(TEX_DIR, exist_ok=True)
    nozzle_texture().save(f'{TEX_DIR}/nozzle.png')
    nozzle_side_texture().save(f'{TEX_DIR}/nozzle_side.png')


# ---------------------------------------------------------------- the missiles

def missiles():
    out = []

    # MK1 "Striker" — after the R-17 / SS-1 "Scud": olive drab, conical nose, four tail fins.
    m = Missile('striker', 2, OLIVE)
    m.nozzle(0, 2, 2.5, 3.0).body(2, 19, 4).nose(19, 32, 4, 'ogive', 0.0)
    m.bands = [(16, 18, YELLOW)]
    m.tip = (1.5, BLACK)
    m.seams = [6, 13, 19]
    m.stencils = [(11, 'text'), (16, 'warn'), (9, 'panel')]
    m.fins = [(1.5, 8, 4, 5, 3, 1, OLIVE_D, 4)]
    out.append(m)

    # MK2 "Tempest" — after the Pershing II: two olive stages, dark interstage, re-entry vehicle with
    # small control fins and a black ablative tip.
    m = Missile('tempest', 4, OLIVE)
    m.nozzle(0, 2, 3.0, 3.5).body(2, 27, 5).body(27, 29, 5).body(29, 44, 5).taper(44, 47, 5, 4.5).nose(47, 64, 4.5, 'ogive', 0.0)
    m.bands = [(27, 29, BLACK), (44, 47, OLIVE_D), (45, 46.5, YELLOW)]
    m.tip = (3, BLACK)
    m.seams = [8, 16, 24, 29, 36, 44, 47]
    m.stencils = [(19, 'text'), (38, 'text'), (12, 'warn'), (33, 'serial'), (40, 'panel')]
    m.fins = [(2.0, 10, 5, 4, 4, 1, OLIVE_D, 4), (47.0, 4, 2, 2, 1.5, 0.5, BLACK, 4)]
    out.append(m)

    # MK3 "Titan" — after the Peacekeeper / Minuteman III ICBMs: white with black roll-pattern
    # quadrants, three stages, ogive shroud. Wide body (1.25 blocks).
    m = Missile('titan', 8, WHITE)
    m.nozzle(0, 3, 6, 7).body(3, 55, 10).body(55, 58, 10).body(58, 92, 10).taper(92, 95, 10, 9).body(95, 111, 9) \
        .taper(111, 113, 9, 8.5).nose(113, 128, 8.5, 'ogive', 0.0)
    m.bands = [(55, 58, BLACK), (92, 95, GREY_D), (111, 113, GREY_D), (109, 110.5, YELLOW)]
    m.roll = (70, 86)
    m.tip = (2, BLACK)
    m.seams = [12, 24, 36, 48, 58, 70, 86, 95, 103, 111, 113]
    m.stencils = [(30, 'text'), (64, 'text'), (100, 'text'), (20, 'warn'), (44, 'serial'), (98, 'panel'), (40, 'panel')]
    m.fins = [(3.0, 14, 6, 4, 6, 1.5, GREY_D, 4)]
    m.soot = 14
    out.append(m)

    # Cluster — after the MGM-140 ATACMS: light grey, black radome, tail fins.
    m = Missile('cluster', 2, GREY)
    m.nozzle(0, 2, 2.5, 3.0).body(2, 22, 4).nose(22, 32, 4, 'ogive', 0.0)
    m.bands = [(19, 21, YELLOW), (14, 15, BLACK)]
    m.tip = (4, BLACK)
    m.seams = [7, 14, 22]
    m.stencils = [(10, 'text'), (17, 'warn')]
    m.fins = [(1.5, 7, 5, 5, 1.5, 1, GREY_D, 4)]
    out.append(m)

    # Perforator — bunker buster (GBU-28 / BLU-113 style penetrator): olive body, long hardened steel
    # penetrator nose with a dark tip.
    m = Missile('perforator', 3, OLIVE_D)
    m.nozzle(0, 2, 2.5, 3.0).body(2, 26, 4).taper(26, 28, 4, 3.5).nose(28, 48, 3.5, 'ogive', 0.0)
    m.bands = [(26, 28, BLACK), (22, 24, YELLOW), (28, 48, STEEL)]
    m.tip = (3, GUN)
    m.seams = [8, 16, 26, 28, 36]
    m.stencils = [(13, 'text'), (19, 'warn'), (34, 'serial')]
    m.fins = [(1.5, 8, 4, 5, 3, 1, OLIVE, 4)]
    out.append(m)

    # Napalm — incendiary: olive drab with the NATO light-red incendiary bands, blunt ogive.
    m = Missile('napalm', 3, OLIVE)
    m.nozzle(0, 2, 3.0, 3.5).body(2, 34, 5).nose(33, 48, 5, 'ogive', 0.0)
    m.bands = [(22, 24, LRED), (30, 32, LRED), (26, 28, BROWN)]
    m.tip = (2, BLACK)
    m.seams = [8, 17, 25, 34]
    m.stencils = [(14, 'text'), (25, 'text'), (11, 'warn'), (29, 'panel')]
    m.fins = [(1.5, 9, 4, 5, 3, 1, OLIVE_D, 4)]
    out.append(m)

    # Cruise — after the BGM-109 Tomahawk: grey, rounded nose, pop-out wings, small tail fins.
    m = Missile('cruise', 3, GREY)
    m.nozzle(0, 1, 2.5, 3.0).taper(1, 4, 3, 4).body(4, 44, 4).nose(44, 48, 4, 'round', 1.0)
    m.bands = [(20, 22, YELLOW), (36, 37, BLACK)]
    m.tip = (2, GREY_D)
    m.seams = [4, 12, 22, 30, 37, 44]
    m.stencils = [(26, 'text'), (14, 'warn'), (33, 'serial'), (40, 'panel')]
    m.fins = [(1.0, 5, 3, 4, 2, 0.75, GREY_D, 4)]
    m.wings = [(22.0, 7, 10, 0.75, GREY_D)]
    m.soot = 5
    out.append(m)

    # Interceptor — after the PAC-3 MSE: white, dark radome, small fins.
    m = Missile('interceptor', 1, WHITE)
    m.nozzle(0, 1, 2.5, 3.0).body(1, 11, 3.5).nose(11, 16, 3.5, 'ogive', 0.0)
    m.bands = [(8, 9, RED)]
    m.tip = (2, BLACK)
    m.seams = [5, 11]
    m.stencils = []
    m.fins = [(1.0, 4, 3, 3, 1, 0.75, GREY_D, 4), (9.0, 2, 1, 1.5, 0.5, 0.5, GREY_D, 4)]
    m.soot = 3
    m.raceway = False
    out.append(m)

    # Bomblet — after the M77 DPICM submunition: olive cylinder, yellow HE band, ribbon stub.
    m = Missile('bomblet', 1, OLIVE)
    m.body(0, 7, 3.0).nose(7, 9, 3.0, 'round', 1.0)
    m.bands = [(4, 5.5, YELLOW)]
    m.seams = [2]
    m.fins = [(0.0, 3, 2, 1.5, 0, 0.5, BLACK, 4)]
    m.soot = 0.01
    m.raceway = False
    out.append(m)

    # ---- 0.4 new missiles ----

    # Tactical — after the 9K720 Iskander: Russian protective green with darker camouflage blotches,
    # long ogive nose, small trapezoid tail fins.
    m = Missile('tactical', 3, GREEN_RU)
    m.nozzle(0, 2, 2.5, 3.0).body(2, 30, 4.5).nose(30, 48, 4.5, 'ogive', 0.0)
    m.bands = [(27, 28.5, BLACK)]
    m.tip = (2, BLACK)
    m.seams = [8, 16, 24, 30]
    m.stencils = [(13, 'text'), (20, 'warn'), (35, 'serial')]
    m.fins = [(1.5, 7, 3.5, 3.5, 3, 1, OLIVE_D, 4)]
    def camo(y, u, face, c, _seed=random.Random(3)):
        k = math.sin(y * 0.55 + (3 if face == 'ew' else 0)) + math.sin(u * 0.9 + y * 0.21) + math.sin((u + y) * 0.37)
        return shade(c, 0.78) if k > 1.2 and 4 < y < 46 and c == GREEN_RU else c
    m.paint_fn = camo
    out.append(m)

    # Mobile ICBM — after the RT-2PM2 Topol-M: green three-stage missile, no fins, blunt nose shroud.
    m = Missile('icbm', 7, GREEN_RU)
    m.nozzle(0, 3, 4, 5).body(3, 48, 6).body(48, 50, 6).body(50, 80, 6).body(80, 82, 6).body(82, 94, 5.5) \
        .taper(94, 96, 5.5, 5).nose(96, 112, 5, 'ogive', 0.25)
    m.bands = [(48, 50, BLACK), (80, 82, BLACK), (94, 96, GREY_D), (92, 93, RED)]
    m.tip = (2, GREY_D)
    m.seams = [12, 24, 36, 50, 65, 82, 96, 104]
    m.stencils = [(30, 'text'), (60, 'text'), (88, 'text'), (20, 'warn'), (44, 'serial'), (72, 'panel'), (100, 'panel')]
    m.fins = []
    m.soot = 12
    out.append(m)

    # Thermobaric — fuel-air warhead on a tactical airframe: dark olive, blunt nose,
    # yellow (HE) and light-red (incendiary) bands.
    m = Missile('thermobaric', 3, OLIVE_D)
    m.nozzle(0, 2, 3.0, 3.5).body(2, 32, 5).nose(32, 48, 5, 'ogive', 0.25)
    m.bands = [(24, 25.5, YELLOW), (26.5, 28, LRED), (29, 30.5, YELLOW)]
    m.tip = (2, BLACK)
    m.seams = [8, 17, 32]
    m.stencils = [(13, 'text'), (25, 'text'), (10, 'warn'), (20, 'panel')]
    m.fins = [(1.5, 9, 4, 5, 3, 1, OLIVE, 4)]
    out.append(m)

    # Supersonic cruise — after the BrahMos: light grey ramjet with a dark intake ring around the
    # nose cone, small mid-body wings and tail fins.
    m = Missile('supersonic', 3, (176, 180, 178))
    m.nozzle(0, 1, 3.0, 3.5).body(1, 35, 4.5).body(35, 36, 4.5).nose(36, 48, 4.5, 'ogive', 0.0)
    m.bands = [(35, 36, GUN), (18, 19, BLACK), (31, 32.5, YELLOW)]
    m.tip = None
    m.seams = [6, 14, 22, 30, 35]
    m.stencils = [(26, 'text'), (10, 'warn'), (28, 'serial')]
    m.fins = [(1.0, 6, 3, 4, 2.5, 0.75, GREY_D, 4), (22.0, 6, 2, 2.5, 3, 0.5, GREY_D, 4)]
    m.soot = 4
    out.append(m)
    return out


KIND = {'striker': 1, 'tempest': 2, 'titan': 3, 'cluster': 4, 'perforator': 5, 'napalm': 6, 'interceptor': 7,
        'bomblet': 8, 'cruise': 9, 'tactical': 10, 'icbm': 11, 'thermobaric': 12, 'supersonic': 13}
SKIN_DIR = f'{ROOT}/textures/entity/missile'


def body_radius(m):
    return max(r0 for (y0, y1, r0, r1, kind) in m.sections if kind == 'body')


def unwrapped_skin(m, seed):
    """One texture wrapped all around the smooth missile: 4 tiles (-Z, -X, +Z, +X) per block of height."""
    os.makedirs(SKIN_DIR, exist_ok=True)
    skins = Skins(m, seed)
    a = min(8.0, math.pi / 4 * body_radius(m))       # half of a quarter circumference, in model units
    c0, c1 = int(round((8 - a) / 16 * PX)), int(round((8 + a) / 16 * PX))
    out = Image.new('RGBA', (4 * PX, m.segments * PX))
    for sgm in range(m.segments):
        for k in range(4):
            tile = skins.paint(sgm, 'ns' if k % 2 == 0 else 'ew', shading=False)
            tile = tile.crop((c0, 0, c1, PX)).resize((PX, PX), Image.LANCZOS)
            out.paste(tile, (k * PX, (m.segments - 1 - sgm) * PX))
    out.save(f'{SKIN_DIR}/{m.name}.png', optimize=True)


def profile_points(m):
    """(y, r) points along the missile, tail to nose, fine enough for a smooth nose."""
    pts = []
    for (y0, y1, r0, r1, kind) in m.sections:
        if kind.startswith('nose'):
            shape = kind.split(':')[1]
            n = max(2, int(round((y1 - y0) / 0.25)))
            seg = [(y0 + (y1 - y0) * i / n, nose_radius((y1 - y0) * i / n, y1 - y0, r0, shape, r1)) for i in range(n + 1)]
            if r1 <= 0.0:
                seg[-1] = (y1, 0.0)
        else:
            seg = [(y0, r0), (y1, r1)]
        for p in seg:
            if pts and abs(pts[-1][0] - p[0]) < 1e-6 and abs(pts[-1][1] - p[1]) < 1e-6:
                continue
            pts.append(p)
    return pts


def export_java(ms):
    lines = ['package com.ballisticops.client;', '',
             '/** GENERATED by tools/missiles.py - smooth missile shapes (units: 16 = 1 block). */',
             'final class MissileShapes {', '    private MissileShapes() {', '    }', '',
             '    static final MissileMesh.Shape[] ALL = new MissileMesh.Shape[14];', '', '    static {']
    for m in ms:
        pts = profile_points(m)
        ys = ', '.join('%.3ff' % p[0] for p in pts)
        rs = ', '.join('%.3ff' % p[1] for p in pts)
        noz = max([y1 for (y0, y1, r0, r1, kind) in m.sections if kind == 'nozzle'] + [0.0])
        fin_colors = {}
        for f in m.fins + [(0, 0, 0, w[2], 0, w[3], w[4], 2) for w in m.wings]:
            fin_colors[f[6]] = True
        idx = {c: i for i, c in enumerate(fin_colors)}
        fins = []
        for (y0, root, tip, span, sweep, thick, col, count) in m.fins:
            rr = max(0.5, m.radius_at(y0 + root / 2) - 0.5)
            fins.append('new MissileMesh.Fin(%.3ff, %.3ff, %.3ff, %.3ff, %.3ff, %.3ff, %.3ff, %d, %d)' % (
                y0, root, tip, span, sweep, max(0.5, thick), rr, count, idx[col]))
        for (wy0, chord, span, thick, col) in m.wings:
            rr = max(0.5, m.radius_at(wy0 + chord / 2) - 0.5)
            fins.append('new MissileMesh.Fin(%.3ff, %.3ff, %.3ff, %.3ff, %.3ff, %.3ff, %.3ff, %d, %d)' % (
                wy0 - 2.0, chord, chord * 0.55, span, 2.0, max(0.5, thick), rr, 2, idx[col]))
        lines.append('        ALL[%d] = new MissileMesh.Shape("%s", %d, %.3ff, %.3ff, new float[]{%s}, new float[]{%s}, new MissileMesh.Fin[]{%s}, %d);' % (
            KIND[m.name], m.name, m.segments, m.length, noz, ys, rs, ', '.join(fins), len(fin_colors)))
    lines += ['    }', '}', '']
    open('/home/claude/work/proyecto/src/main/java/com/ballisticops/client/MissileShapes.java', 'w').write('\n'.join(lines))


if __name__ == '__main__':
    shared_textures()
    ms = missiles()
    export_java(ms)
    for i, m in enumerate(ms):
        unwrapped_skin(m, i + 1)
    for i, m in enumerate(ms):
        res = build(m, seed=i + 1)
        print(m.name, [(os.path.basename(p), n) for p, n in res])
