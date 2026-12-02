"""0.4.1: realistic 64x64 item icons, rendered at 4x with smooth 3D shading and downsampled."""
import math, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
sys.path.insert(0, '/home/claude/work/tools')
import hdtex as H
import missiles as MS

OUT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/item'
SS = 4
SZ = 64 * SS
LIGHT = np.array([0.25, -0.62, 0.74])
LIGHT = LIGHT / np.linalg.norm(LIGHT)
HALF = (LIGHT + np.array([0, 0, 1.0]))
HALF = HALF / np.linalg.norm(HALF)


def shade_cyl(v_over_r):
    """Lighting of a cylinder seen from the side (v/r in -1..1, -1 = top edge)."""
    t = np.clip(v_over_r, -1, 1)
    nz = np.sqrt(np.clip(1 - t * t, 0, 1))
    n = np.stack([np.zeros_like(t), t, nz], -1)
    diff = np.clip((n * LIGHT).sum(-1), 0, 1)
    spec = np.clip((n * HALF).sum(-1), 0, 1) ** 24
    return 0.32 + 0.72 * diff, 0.38 * spec


def profile(length, radius, color, fins=(), scale=None, extra=None, metal=0.0, seed=1):
    """Side view of a round body lying along +x (tail at x=0). Returns RGBA float image."""
    rmax = max(radius(x) for x in np.linspace(0, length, 200))
    fin_span = max([f[3] for f in fins] + [0])
    sc = scale or 10.0
    W = int(length * sc) + 8
    Hh = int(2 * (rmax + fin_span) * sc) + 8
    cy = Hh / 2
    img = np.zeros((Hh, W, 3))
    alpha = np.zeros((Hh, W))
    # fins behind the body (upper and lower)
    fin_layer = Image.new('RGBA', (W, Hh), (0, 0, 0, 0))
    d = ImageDraw.Draw(fin_layer)
    for (y0, root, tip, span, sweep, rgb) in fins:
        r = radius(y0 + root / 2)
        for sgn, k in ((-1, 0.95), (1, 0.62)):
            pts = [(y0, r * 0.5), (y0 + root, r * 0.5), (y0 + sweep + tip, r + span), (y0 + sweep, r + span)]
            d.polygon([(4 + x * sc, cy + sgn * v * sc) for (x, v) in pts], fill=tuple(int(c * k) for c in rgb) + (255,))
    fl = np.asarray(fin_layer, float) / 255
    img = fl[..., :3].copy()
    alpha = fl[..., 3].copy()
    # body
    xs = (np.arange(W) + 0.5 - 4) / sc
    ys = (np.arange(Hh) + 0.5 - cy) / sc
    R = np.array([radius(x) if 0 <= x <= length else 0 for x in xs])
    V = ys[:, None] / np.maximum(R[None, :], 1e-6)
    inside = np.clip((R[None, :] - np.abs(ys[:, None])) * sc + 0.5, 0, 1)
    diff, spec = shade_cyl(V)
    cols = np.array([color(x) if 0 <= x <= length else (0, 0, 0) for x in xs], float) / 255
    body = cols[None, :, :] * diff[..., None] + spec[..., None] * (0.6 + 0.4 * metal)
    n = H.fbm(Hh, W, seed, 3, 4, tile=False)
    body = body * (1 + 0.05 * (n - 0.5))[..., None]
    if extra is not None:
        body = extra(body, xs, ys, R, sc)
    img = img * (1 - inside[..., None]) + body * inside[..., None]
    alpha = np.maximum(alpha, inside)
    return np.dstack([np.clip(img, 0, 1), alpha])


def to_icon(rgba, angle, margin=3, label=None, label_rgb=(235, 235, 230)):
    im = Image.fromarray((rgba * 255 + 0.5).astype(np.uint8), 'RGBA')
    im = im.rotate(angle, resample=Image.BICUBIC, expand=True)
    bb = im.getbbox()
    im = im.crop(bb)
    w, h = im.size
    avail = SZ - 2 * margin * SS
    k = min(avail / w, avail / h)
    im = im.resize((max(1, int(w * k)), max(1, int(h * k))), Image.LANCZOS)
    can = Image.new('RGBA', (SZ, SZ), (0, 0, 0, 0))
    can.alpha_composite(im, ((SZ - im.size[0]) // 2, (SZ - im.size[1]) // 2))
    can = outline(can)
    if label:
        can = add_label(can, label, label_rgb)
    return can.resize((64, 64), Image.LANCZOS)


def outline(can, rgb=(18, 18, 20), width=SS):
    """Thin dark outline so the icon reads well on any inventory background."""
    a = np.asarray(can, float)[..., 3] / 255
    from scipy import ndimage
    grown = ndimage.grey_dilation(a, size=(width * 2 + 1, width * 2 + 1))
    ring = np.clip(grown - a, 0, 1)
    base = np.asarray(can, float) / 255
    out = base.copy()
    out[..., :3] = base[..., :3] * a[..., None] + np.array(rgb) / 255 * ring[..., None] * (1 - a[..., None]) \
        + base[..., :3] * 0 * ring[..., None]
    out[..., :3] = np.where(a[..., None] > 0, base[..., :3], np.array(rgb) / 255)
    out[..., 3] = np.maximum(a, ring * 0.9)
    return Image.fromarray((np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGBA')


def add_label(can, text, rgb):
    f = ImageFont.truetype(H.FONT_BOLD, 9 * SS)
    d = ImageDraw.Draw(can)
    tw = d.textlength(text, font=f)
    x0, y0 = 1 * SS, 1 * SS
    d.rounded_rectangle([x0, y0, x0 + tw + 4 * SS, y0 + 11 * SS], radius=2 * SS, fill=(16, 18, 20, 225))
    d.text((x0 + 2 * SS, y0 + 0.5 * SS), text, font=f, fill=rgb + (255,))
    return can


def save(name, img):
    img.save(f'{OUT}/{name}.png', optimize=True)


# ------------------------------------------------------------------ missiles

TAGS = {'striker': 'MK1', 'tempest': 'MK2', 'titan': 'MK3', 'cluster': 'CL', 'perforator': 'BB', 'napalm': 'NP',
        'cruise': 'CR', 'tactical': 'TAC', 'icbm': 'ICBM', 'thermobaric': 'FAE', 'supersonic': 'SS'}
TAG_RGB = {'MK1': (235, 235, 230), 'MK2': (235, 235, 230), 'MK3': (235, 235, 230), 'CL': (240, 200, 60), 'BB': (200, 200, 210),
           'NP': (255, 150, 60), 'CR': (120, 200, 255), 'TAC': (240, 200, 60), 'ICBM': (255, 90, 80), 'FAE': (255, 160, 60),
           'SS': (120, 200, 255)}


def missile_icon(m, tag=True):
    skins = MS.Skins(m, 1)

    def color(y):
        for (y0, y1, r0, r1, kind) in m.sections:
            if y0 <= y < y1 and kind == 'nozzle':
                return (54, 50, 48)
        return skins.base_color(y)
    fins = [(f[0], f[1], f[2], f[3], f[4], f[6]) for f in m.fins]
    fins += [(w[0] - 2, w[1], w[1] * 0.55, w[2], 2.0, w[4]) for w in m.wings]

    def extra(body, xs, ys, R, sc):
        # panel seams
        for sy in m.seams:
            k = np.clip(1 - np.abs(xs - sy) * sc / 0.8, 0, 1)
            body = body * (1 - 0.35 * k)[None, :, None]
        # soot near the tail
        if m.soot > 0.05:
            body = body * (0.55 + 0.45 * np.clip(xs / m.soot, 0, 1) ** 0.8)[None, :, None]
        return body
    r = lambda y: m.radius_at(min(y, m.length - 1e-6))
    img = profile(m.length, r, color, fins, scale=12, extra=extra, metal=0.3, seed=hash(m.name) % 1000)
    t = TAGS.get(m.name) if tag else None
    return to_icon(img, 45, 2, t, TAG_RGB.get(t, (235, 235, 230)) if t else None)


# ------------------------------------------------------------------ warheads, airframes, engine

def ogive(x, ln, r):
    rho = (r * r + ln * ln) / (2 * r)
    return max(0.0, math.sqrt(max(0.0, rho * rho - x * x)) + r - rho)


def warhead(name, base, band, r=5.0, body=8.0, nose=14.0, shape='ogive', band_at=(5, 7), tip=None, band2=None):
    L = body + nose

    def radius(y):
        if y < body:
            return r
        x = y - body
        if shape == 'cone':
            return r * (1 - x / nose)
        if shape == 'round':
            return r * math.sqrt(max(0, 1 - (x / nose) ** 2))
        return ogive(x, nose, r)

    def color(y):
        if band_at[0] <= y < band_at[1]:
            return band
        if band2 and band2[0] <= y < band2[1]:
            return band2[2]
        if tip and y > L - tip[0]:
            return tip[1]
        if y < 1.0:
            return tuple(int(c * 0.7) for c in base)
        return base
    img = profile(L, radius, color, (), scale=12, metal=0.4)
    save(name, to_icon(img, 90, 6))


def airframe(name, base, band, fin_rgb):
    L = 26.0
    radius = lambda y: 4.5
    color = lambda y: band if 17 <= y < 19 else base

    def extra(body, xs, ys, R, sc):
        for sy in (6, 13, 22):
            k = np.clip(1 - np.abs(xs - sy) * sc / 0.8, 0, 1)
            body = body * (1 - 0.3 * k)[None, :, None]
        return body
    img = profile(L, radius, color, [(0.5, 7, 4, 4, 3, fin_rgb)], scale=12, extra=extra, metal=0.3)
    save(name, to_icon(img, 90, 4))


def rocket_engine():
    def radius(y):
        if y < 10:
            return 6.0 - 3.6 * (y / 10) ** 0.7        # bell
        if y < 11:
            return 2.6
        if y < 19:
            return 4.2
        return 4.2 * math.sqrt(max(0, 1 - ((y - 19) / 3) ** 2))
    color = lambda y: (150, 92, 62) if y < 10 else (120, 124, 128) if y < 19 else (98, 102, 106)

    def extra(body, xs, ys, R, sc):
        k = 1 + 0.08 * np.sin(xs * 6)[None, :]           # regenerative cooling tubes look
        body = body * np.where((xs < 10)[None, :, None], k[..., None], 1)
        return body
    img = profile(22, radius, color, (), scale=12, extra=extra, metal=0.7)
    save('rocket_engine', to_icon(img, 90, 5))


# ------------------------------------------------------------------ flat-drawn items (rendered at 4x)

def canvas():
    return Image.new('RGBA', (SZ, SZ), (0, 0, 0, 0))


def finish(name, can, outline_on=True):
    if outline_on:
        can = outline(can)
    save(name, can.resize((64, 64), Image.LANCZOS))


def shade_poly(can, pts, rgb, grad=(1.15, 0.8), seed=0, noise=0.05):
    """Polygon filled with a vertical light gradient and a little material noise."""
    m = Image.new('L', can.size, 0)
    ImageDraw.Draw(m).polygon([(x * SS, y * SS) for (x, y) in pts], fill=255)
    a = np.asarray(m, float) / 255
    ys = np.arange(SZ)[:, None] / SZ
    ymin = min(p[1] for p in pts) / 64
    ymax = max(p[1] for p in pts) / 64
    t = np.clip((ys - ymin) / max(1e-3, ymax - ymin), 0, 1)
    k = grad[0] + (grad[1] - grad[0]) * t
    k = k * (1 + noise * (H.fbm(SZ, SZ, seed, 6, 4) - 0.5))
    col = np.ones((SZ, SZ, 3)) * np.array(rgb) / 255 * k[..., None] if np.ndim(k) == 2 else None
    base = np.asarray(can, float) / 255
    out = base.copy()
    out[..., :3] = base[..., :3] * (1 - a[..., None]) + np.clip(col, 0, 1) * a[..., None]
    out[..., 3] = np.maximum(base[..., 3], a)
    can.paste(Image.fromarray((out * 255 + 0.5).astype(np.uint8), 'RGBA'))
    return can


def ellipse(can, box, rgb, a=255):
    ImageDraw.Draw(can).ellipse([v * SS for v in box], fill=tuple(rgb) + (a,))


def rect(can, box, rgb, a=255, r=0):
    d = ImageDraw.Draw(can)
    if r:
        d.rounded_rectangle([v * SS for v in box], radius=r * SS, fill=tuple(rgb) + (a,))
    else:
        d.rectangle([v * SS for v in box], fill=tuple(rgb) + (a,))


def iso_box(can, cx, cy, w, d, h, top, left, right, seed=0):
    """Small isometric box: (cx, cy) is the top-front corner of the top face."""
    tw, td = w * 0.866, d * 0.866
    T = [(cx, cy), (cx + tw, cy - w * 0.5), (cx + tw - td, cy - w * 0.5 - d * 0.5), (cx - td, cy - d * 0.5)]
    L = [(cx - td, cy - d * 0.5), (cx, cy), (cx, cy + h), (cx - td, cy - d * 0.5 + h)]
    R = [(cx, cy), (cx + tw, cy - w * 0.5), (cx + tw, cy - w * 0.5 + h), (cx, cy + h)]
    shade_poly(can, L, left, (1.0, 0.8), seed)
    shade_poly(can, R, right, (0.95, 0.72), seed + 1)
    shade_poly(can, T, top, (1.12, 1.0), seed + 2)
    return T, L, R


def explosive_compound():
    c = canvas()
    iso_box(c, 30, 30, 26, 18, 18, (214, 200, 160), (186, 172, 134), (160, 146, 112), 1)
    # olive wrapping film band and label
    shade_poly(c, [(30, 38), (52.5, 25), (52.5, 31), (30, 44)], (150, 40, 34), (1.0, 0.85), 3)
    shade_poly(c, [(14.4, 21), (30, 30), (30, 36), (14.4, 27)], (170, 46, 38), (1.0, 0.85), 4)
    finish('explosive_compound', c)


def he_charge():
    c = canvas()
    iso_box(c, 32, 30, 24, 22, 22, (96, 108, 58), (82, 92, 48), (68, 76, 40), 5)
    shade_poly(c, [(32, 40), (52.8, 28), (52.8, 34), (32, 46)], (210, 170, 40), (1.05, 0.85), 6)
    # fuse well with a detonator
    ellipse(c, (25, 15, 33, 20), (40, 40, 40))
    rect(c, (27.5, 8, 30.5, 18), (180, 160, 120), r=1)
    rect(c, (27, 6, 31, 9), (180, 40, 30), r=1)
    finish('he_charge', c)


def blast_door():
    c = canvas()
    shade_poly(c, [(14, 4), (50, 4), (50, 60), (14, 60)], (110, 118, 124), (1.12, 0.82), 7)
    for y in (14, 30, 46):
        shade_poly(c, [(15, y - 2), (49, y - 2), (49, y + 2), (15, y + 2)], (130, 138, 144), (1.2, 0.9), 8)
    rect(c, (23, 7, 41, 11), (36, 50, 58))
    for k in range(6):
        x0 = 14 + k * 6
        rect(c, (x0, 54, x0 + 3, 60), (214, 168, 30))
        rect(c, (x0 + 3, 54, x0 + 6, 60), (26, 26, 26))
    rect(c, (44, 30, 47, 38), (60, 62, 66), r=1)
    finish('blast_door', c)


def circuit_board():
    c = canvas()
    shade_poly(c, [(6, 10), (58, 10), (58, 54), (6, 54)], (30, 110, 60), (1.1, 0.85), 9)
    d = ImageDraw.Draw(c)
    rng = np.random.default_rng(3)
    for _ in range(18):
        x, y = rng.uniform(9, 55), rng.uniform(13, 51)
        x2 = x + rng.choice([-1, 1]) * rng.uniform(5, 14)
        d.line([(x * SS, y * SS), (x2 * SS, y * SS), (x2 * SS, (y + rng.uniform(-6, 6)) * SS)], fill=(200, 170, 80, 255), width=SS)
    shade_poly(c, [(22, 22), (42, 22), (42, 42), (22, 42)], (30, 30, 34), (1.1, 0.8), 10)
    for i in range(6):
        for (x0, y0, x1, y1) in ((20, 24 + i * 3, 22, 25 + i * 3), (42, 24 + i * 3, 44, 25 + i * 3)):
            rect(c, (x0, y0, x1, y1), (210, 190, 120))
    for (x, y, col) in ((12, 46, (60, 60, 64)), (50, 16, (140, 120, 60)), (50, 46, (60, 60, 64))):
        rect(c, (x - 3, y - 2, x + 3, y + 2), col, r=1)
    finish('circuit_board', c)


def guidance_chip():
    c = canvas()
    for i in range(7):
        for (x0, y0, x1, y1) in ((10, 16 + i * 5, 16, 18 + i * 5), (48, 16 + i * 5, 54, 18 + i * 5),
                                 (16 + i * 5, 10, 18 + i * 5, 16), (16 + i * 5, 48, 18 + i * 5, 54)):
            rect(c, (x0, y0, x1, y1), (205, 175, 90))
    shade_poly(c, [(15, 15), (49, 15), (49, 49), (15, 49)], (34, 36, 40), (1.15, 0.8), 11)
    shade_poly(c, [(24, 24), (40, 24), (40, 40), (24, 40)], (70, 140, 200), (1.3, 0.8), 12)
    d = ImageDraw.Draw(c)
    for k in range(4):
        d.line([(26 * SS, (27 + k * 3.5) * SS), (38 * SS, (27 + k * 3.5) * SS)], fill=(160, 210, 240, 200), width=SS // 2)
    ellipse(c, (17, 17, 20, 20), (90, 92, 96))
    finish('guidance_chip', c)


def silicon_wafer():
    c = canvas()
    yy, xx = np.mgrid[0:SZ, 0:SZ] / SS
    d = np.hypot(xx - 32, yy - 32)
    m = np.clip((27 - d) * SS / 2, 0, 1) * (yy < 56)
    ang = np.arctan2(yy - 32, xx - 32)
    ph = ang * 2 + d * 0.12
    irid = np.stack([0.62 + 0.1 * np.sin(ph), 0.64 + 0.1 * np.sin(ph + 2.1), 0.72 + 0.1 * np.sin(ph + 4.2)], -1)
    grid = ((xx % 6) < 0.4) | ((yy % 6) < 0.4)
    col = irid * (1 - 0.25 * grid[..., None]) * (1.1 - 0.3 * (d / 27))[..., None]
    out = np.dstack([np.clip(col, 0, 1), m])
    c = Image.fromarray((out * 255 + 0.5).astype(np.uint8), 'RGBA')
    finish('silicon_wafer', c)


def fuel_canister():
    c = canvas()
    shade_poly(c, [(14, 14), (46, 14), (50, 18), (50, 60), (14, 60)], (176, 40, 34), (1.2, 0.75), 13)
    d = ImageDraw.Draw(c)
    d.line([(18 * SS, 24 * SS), (46 * SS, 54 * SS)], fill=(140, 28, 24, 255), width=2 * SS)
    d.line([(46 * SS, 24 * SS), (18 * SS, 54 * SS)], fill=(140, 28, 24, 255), width=2 * SS)
    rect(c, (18, 6, 34, 14), (150, 32, 28), r=2)
    rect(c, (21, 8, 31, 12), (0, 0, 0), 0)
    rect(c, (40, 6, 48, 14), (40, 40, 42), r=2)
    finish('fuel_canister', c)


def propellant_grain():
    c = canvas()
    shade_poly(c, [(14, 22), (50, 22), (50, 54), (14, 54)], (176, 148, 108), (1.1, 0.8), 14)
    ellipse(c, (14, 48, 50, 60), (150, 124, 88))
    ellipse(c, (14, 14, 50, 30), (206, 180, 140))
    # star-shaped bore
    pts = []
    for k in range(12):
        a = k * math.pi / 6
        rr = 8 if k % 2 == 0 else 3.5
        pts.append((32 + math.cos(a) * rr, 22 + math.sin(a) * rr * 0.45))
    ImageDraw.Draw(c).polygon([(x * SS, y * SS) for x, y in pts], fill=(50, 40, 30, 255))
    finish('propellant_grain', c)


def propellant_mix():
    c = canvas()
    yy, xx = np.mgrid[0:SZ, 0:SZ] / SS
    h = np.clip(1 - ((xx - 32) / 27) ** 2 - ((yy - 50) / 10) ** 2 * 0 - 0, 0, 1)
    top = 54 - 26 * h ** 0.8
    m = (yy > top) & (yy < 56)
    n = H.fbm(SZ, SZ, 21, 16, 3)
    base = np.array([96, 94, 90]) / 255
    col = base * (0.75 + 0.5 * n)[..., None] * (1.15 - 0.4 * np.clip((yy - top) / 26, 0, 1))[..., None]
    rng = np.random.default_rng(4)
    specks = rng.random((SZ, SZ))
    col = np.where((specks > 0.992)[..., None], np.array([0.85, 0.7, 0.3]), col)
    col = np.where((specks < 0.006)[..., None], np.array([0.75, 0.25, 0.2]), col)
    out = np.dstack([np.clip(col, 0, 1), m.astype(float)])
    c = Image.fromarray((out * 255 + 0.5).astype(np.uint8), 'RGBA').filter(ImageFilter.GaussianBlur(0.6))
    finish('propellant_mix', c)


def signal_goggles():
    c = canvas()
    d = ImageDraw.Draw(c)
    d.line([(2 * SS, 32 * SS), (62 * SS, 32 * SS)], fill=(70, 60, 50, 255), width=3 * SS)
    for cx in (19, 45):
        ellipse(c, (cx - 13, 19, cx + 13, 45), (40, 42, 44))
        yy, xx = np.mgrid[0:SZ, 0:SZ] / SS
        dd = np.hypot(xx - cx, yy - 32) / 10
        lens = np.clip((1 - dd) * 10, 0, 1)
        col = np.array([0.25, 0.75, 0.95]) * (0.7 + 0.5 * np.clip(1 - dd, 0, 1))[..., None]
        col = col + np.clip(1 - np.hypot(xx - cx + 4, yy - 28) / 3, 0, 1)[..., None] * 0.6
        base = np.asarray(c, float) / 255
        base[..., :3] = base[..., :3] * (1 - lens[..., None]) + np.clip(col, 0, 1) * lens[..., None]
        c = Image.fromarray((base * 255 + 0.5).astype(np.uint8), 'RGBA')
    rect(c, (29, 29, 35, 34), (40, 42, 44))
    finish('signal_goggles', c)


def signal_linker():
    c = canvas()
    rect(c, (34, 2, 37, 20), (40, 40, 42), r=1)
    ellipse(c, (33, 1, 38, 5), (200, 40, 30))
    shade_poly(c, [(20, 16), (44, 16), (44, 62), (20, 62)], (52, 56, 60), (1.2, 0.8), 15)
    rect(c, (24, 21, 40, 35), (20, 30, 36), r=1)
    rect(c, (25, 22, 39, 34), (70, 170, 220), r=1)
    for i in range(3):
        for j in range(3):
            rect(c, (24 + i * 6, 40 + j * 6, 28 + i * 6, 44 + j * 6), (90, 94, 98), r=1)
    finish('signal_linker', c)


def launch_pad():
    c = canvas()
    shade_poly(c, [(4, 4), (60, 4), (60, 60), (4, 60)], (120, 124, 128), (1.1, 0.85), 16)
    hz = H.hazard(SZ, SZ, 8 * SS, 3)
    a = np.zeros((SZ, SZ))
    a[4 * SS:60 * SS, 4 * SS:60 * SS] = 1
    a[11 * SS:53 * SS, 11 * SS:53 * SS] = 0
    base = np.asarray(c, float) / 255
    base[..., :3] = base[..., :3] * (1 - a[..., None]) + hz * a[..., None]
    c = Image.fromarray((base * 255 + 0.5).astype(np.uint8), 'RGBA')
    ellipse(c, (19, 19, 45, 45), (60, 62, 66))
    ellipse(c, (24, 24, 40, 40), (20, 20, 22))
    finish('launch_pad', c)


def launcher_truck():
    c = canvas()
    # chassis, cab, launch canister, wheels (side view)
    shade_poly(c, [(4, 34), (60, 34), (60, 44), (4, 44)], (66, 74, 50), (1.1, 0.8), 17)
    shade_poly(c, [(44, 20), (56, 20), (60, 28), (60, 36), (44, 36)], (82, 92, 60), (1.15, 0.8), 18)
    shade_poly(c, [(50, 22), (55, 22), (58, 28), (50, 28)], (50, 70, 80), (1.3, 0.8), 19)
    shade_poly(c, [(2, 22), (44, 22), (44, 32), (2, 32)], (78, 96, 68), (1.25, 0.75), 20)
    for x in (10, 22, 34, 52):
        ellipse(c, (x - 6, 40, x + 6, 52), (26, 26, 28))
        ellipse(c, (x - 3, 43, x + 3, 49), (74, 84, 56))
    finish('launcher_truck', c)


def all_icons():
    ms = {m.name: m for m in MS.missiles()}
    for name in ('striker', 'tempest', 'titan', 'cluster', 'perforator', 'napalm', 'cruise', 'tactical', 'icbm',
                 'thermobaric', 'supersonic'):
        save(f'missile_{name}', missile_icon(ms[name]))
    save('interceptor', missile_icon(ms['interceptor'], tag=False))
    warhead('light_warhead', (150, 155, 162), (226, 180, 22))
    warhead('heavy_warhead', (84, 88, 92), (180, 38, 30), r=6)
    warhead('cluster_warhead', (100, 105, 112), (226, 180, 22), band2=(9, 10, (30, 30, 30)))
    warhead('cruise_warhead', (157, 162, 168), (57, 150, 220), shape='round', nose=8)
    warhead('napalm_warhead', (82, 92, 44), (224, 112, 28), band2=(2, 3, (224, 112, 28)))
    warhead('penetrator_warhead', (60, 62, 66), (180, 38, 30), r=3.5, body=6, nose=22, tip=(3, (110, 114, 120)))
    warhead('titan_warhead', (44, 44, 50), (138, 43, 226), r=6, nose=18, shape='cone', tip=(2, (24, 24, 26)))
    warhead('tactical_warhead', (64, 76, 56), (205, 165, 38))
    warhead('strategic_warhead', (56, 70, 54), (190, 40, 34), r=6, nose=17, band2=(2, 3, (230, 230, 220)))
    warhead('fuel_air_warhead', (58, 64, 40), (226, 180, 22), band2=(2.5, 4, (176, 74, 62)))
    warhead('ramjet_warhead', (176, 180, 178), (70, 74, 80), shape='cone', nose=12)
    airframe('airframe_large', (88, 100, 54), (233, 233, 228), (60, 66, 42))
    airframe('airframe_medium', (214, 218, 208), (226, 180, 22), (110, 114, 118))
    airframe('airframe_small', (216, 214, 210), (180, 38, 30), (110, 114, 118))
    rocket_engine()
    for f in (explosive_compound, he_charge, blast_door, circuit_board, guidance_chip, silicon_wafer, fuel_canister,
              propellant_grain, propellant_mix, signal_goggles, signal_linker, launch_pad, launcher_truck):
        f()


if __name__ == '__main__':
    all_icons()
    import glob
    fs = sorted(glob.glob(OUT + '/*.png'))
    S = 96
    sheet = Image.new('RGBA', (S * 10, S * ((len(fs) + 9) // 10)), (139, 139, 139, 255))
    for k, f in enumerate(fs):
        sheet.alpha_composite(Image.open(f).convert('RGBA').resize((S - 8, S - 8), Image.NEAREST), ((k % 10) * S + 4, (k // 10) * S + 4))
    sheet.save('/home/claude/work/icons_hd.png')
    print(len(fs))
