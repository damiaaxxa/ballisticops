"""0.4.1: realistic 64x64 block textures (everything except the scorched / charred / ash blocks,
which stay in Minecraft style so they blend with the vanilla blocks around them)."""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage
import hdtex as H

OUT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/block'
N = 64
YY, XX = np.mgrid[0:N, 0:N] + 0.5


# ------------------------------------------------------------------ materials

def painted(rgb, seed, wear=0.25, grime=0.25, scratch=0.07, mottle=0.07):
    img = H.fill(N, N, rgb)
    k = H.grain(N, N, seed, 0.022) * (1 + mottle * (H.fbm(N, N, seed + 1, 3, 5) - 0.5))
    k *= H.scratches(N, N, seed + 2, n=14, amount=scratch, maxlen=0.25)
    k *= H.streaks(N, N, seed + 3, n=18, amount=0.06)
    k *= 1 - grime * 0.25 * (YY / N) ** 2
    img = img * k[..., None]
    if wear > 0:
        n = H.fbm(N, N, seed + 4, 8, 4)
        chip = np.clip((n - (1 - wear * 0.35)) * 14, 0, 1)
        img = H.blend(img, H.col((120, 118, 112)) * H.grain(N, N, seed + 5, 0.05)[..., None], chip * 0.8)
    return img


def steel(seed, rgb=(128, 132, 136), brushed=True):
    img = H.fill(N, N, rgb)
    k = H.grain(N, N, seed, 0.02) * (1 + 0.08 * (H.fbm(N, N, seed + 1, 2, 5) - 0.5))
    if brushed:
        rng = np.random.default_rng(seed)
        lines = rng.standard_normal(N)
        lines = ndimage.gaussian_filter1d(lines, 0.7)
        k *= 1 + 0.025 * lines[None, :]
    k *= H.scratches(N, N, seed + 2, n=24, amount=0.1, maxlen=0.3)
    return img * k[..., None]


def concrete(seed, rgb=(150, 148, 142)):
    img = H.fill(N, N, rgb)
    rng = np.random.default_rng(seed)
    k = (1 + 0.1 * (H.fbm(N, N, seed, 4, 6, 0.6) - 0.5)) * H.grain(N, N, seed + 1, 0.035)
    # aggregate: small light / dark specks
    sp = rng.random((N, N))
    k = k * np.where(sp > 0.985, 1.12, 1.0) * np.where(sp < 0.015, 0.85, 1.0)
    # pores
    pores = rng.random((N, N)) < 0.008
    k = k * np.where(pores, 0.62, 1.0)
    return img * k[..., None]


def seam(img, x0, y0, x1, y1, depth=0.45, light=1.15):
    """Recessed seam line (dark groove + highlight on its lower/right edge)."""
    m = H.rect_mask(N, N, x0, y0, x1, y1)
    if x1 - x0 > y1 - y0:
        hl = H.rect_mask(N, N, x0, y1, x1, y1 + 1)
    else:
        hl = H.rect_mask(N, N, x1, y0, x1 + 1, y1)
    img = img * (1 - (1 - depth) * m)[..., None]
    return img * (1 + (light - 1) * hl)[..., None]


def border(img, w=1.5, dark=0.6, light=1.12):
    """Bevelled edge around the whole texture (light top-left, dark bottom-right)."""
    t = np.clip(1 - np.minimum(XX, YY) / w, 0, 1)
    b = np.clip(1 - np.minimum(N - XX, N - YY) / w, 0, 1)
    img = img * (1 + (light - 1) * t)[..., None]
    return img * (1 - (1 - dark) * b)[..., None]


def bolt(img, cx, cy, r=1.6):
    return H.rivet(img, cx, cy, r)


def bolts_corners(img, inset=4.5, r=1.6):
    for (x, y) in ((inset, inset), (N - inset, inset), (inset, N - inset), (N - inset, N - inset)):
        bolt(img, x, y, r)
    return img


def lens(img, cx, cy, r, rgb, on, seed=0):
    """Round lamp lens: dome shading, fresnel rings, highlight; glows when on."""
    d = np.hypot(XX - cx, YY - cy) / r
    m = H.disc_mask(N, N, cx, cy, r)
    c = H.col(rgb)
    if on:
        core = np.clip(1 - d, 0, 1) ** 0.6
        col = c * (0.75 + 0.25 * core)[..., None] + (1 - c) * (core ** 3 * 0.75)[..., None]
    else:
        col = c * 0.42 * (0.8 + 0.35 * np.clip(1 - d, 0, 1))[..., None]
    rings = 1 - 0.08 * (np.sin(d * 28) > 0.6)
    col = col * rings[..., None]
    img = H.blend(img, H.col((30, 30, 32)), H.disc_mask(N, N, cx, cy, r + 1.6) * (1 - m))
    img = H.blend(img, col, m)
    hl = H.disc_mask(N, N, cx - r * 0.35, cy - r * 0.4, r * 0.28, 1.5)
    return H.blend(img, np.ones(3), hl * (0.55 if not on else 0.35))


def vents(img, x0, y0, x1, y1, n, horizontal=True):
    for i in range(n):
        if horizontal:
            yy = y0 + (y1 - y0) * (i + 0.5) / n
            slot = H.rect_mask(N, N, x0, yy - 1.0, x1, yy + 1.0)
            lip = H.rect_mask(N, N, x0, yy + 1.0, x1, yy + 2.0)
        else:
            xx = x0 + (x1 - x0) * (i + 0.5) / n
            slot = H.rect_mask(N, N, xx - 1.0, y0, xx + 1.0, y1)
            lip = H.rect_mask(N, N, xx + 1.0, y0, xx + 2.0, y1)
        img = img * (1 - 0.75 * slot)[..., None] * (1 + 0.18 * lip)[..., None]
    return img


def hazard_band(img, y0, y1, seed, period=10):
    hz = H.hazard(N, N, period, seed)
    hz = hz * (1 - 0.2 * (H.fbm(N, N, seed + 9, 4, 4) - 0.5))[..., None]
    return H.blend(img, hz, H.rect_mask(N, N, -2, y0, N + 2, y1))


def text(img, x, y, s, size, rgb, font=H.FONT_BOLD, anchor='mm', alpha=0.9):
    return H.blend(img, H.col(rgb), H.text_mask(N, N, x, y, s, size, font, anchor) * alpha)


def save(name, img, alpha=None):
    H.save(np.clip(img, 0, 1), f'{OUT}/{name}.png', alpha)


# ------------------------------------------------------------------ textures

STEEL_GREY = (104, 110, 116)
OLIVE = (82, 90, 60)
DARK = (58, 62, 68)


def reinforced_concrete():
    img = concrete(101, (156, 154, 148))
    # formwork panel joints and tie-rod holes (with rust streaks running down)
    img = seam(img, 0, 31.5, N, 32.3, 0.75, 1.06)
    for (x, y) in ((16, 16), (48, 16), (16, 48), (48, 48)):
        streak = np.clip(1 - np.abs(XX - x) / 1.4, 0, 1) * np.clip((YY - y) / 14, 0, 1) * np.clip(1 - (YY - y) / 16, 0, 1)
        img = H.blend(img, H.col((122, 96, 70)), streak * 0.35)
        img = H.blend(img, H.col((70, 68, 64)), H.disc_mask(N, N, x, y, 2.4))
        img = H.blend(img, H.col((40, 38, 36)), H.disc_mask(N, N, x + 0.4, y + 0.4, 1.4))
    img = img * (1 - 0.08 * H.fbm(N, N, 105, 2, 3)[..., None])
    save('reinforced_concrete', img)


def blast_door(bottom):
    img = painted((92, 100, 104), 111 if bottom else 112, wear=0.2)
    # heavy horizontal reinforcement ribs
    for y in (14, 34, 54) if bottom else (10, 30, 50):
        img = H.blend(img, img * 1.12, H.rect_mask(N, N, 2, y - 3, N - 2, y + 3))
        img = img * (1 - 0.4 * H.rect_mask(N, N, 2, y + 3, N - 2, y + 4.2))[..., None]
        img = img * (1 + 0.2 * H.rect_mask(N, N, 2, y - 3.8, N - 2, y - 3))[..., None]
        for x in range(6, N, 13):
            bolt(img, x, y, 1.5)
    img = seam(img, 31.5, 0, 32.5, N, 0.5)
    if bottom:
        img = hazard_band(img, N - 10, N, 113, 9)
    else:
        # armoured viewing slot
        img = H.blend(img, H.col((36, 38, 40)), H.rect_mask(N, N, 20, 17, 44, 25))
        glass = H.blend(H.fill(N, N, (40, 62, 74)), H.col((140, 170, 185)), np.clip(1 - np.abs((XX - YY) - 6) / 3, 0, 1) * 0.5)
        img = H.blend(img, glass, H.rect_mask(N, N, 21.5, 18.5, 42.5, 23.5))
    img = border(img, 2.0)
    save('blast_door_bottom' if bottom else 'blast_door_top', img)


def pad_plate():
    img = steel(121, (124, 128, 132))
    # diamond tread pattern
    u = (XX + YY) % 8
    v = (XX - YY) % 8
    bump = (np.abs(u - 4) < 0.9) & (np.abs(v - 4) < 2.6)
    img = img * (1 + 0.12 * ndimage.gaussian_filter(bump.astype(float), 0.6))[..., None]
    img = seam(img, 0, 31.5, N, 32.5, 0.45)
    img = bolts_corners(img, 4.5)
    img = border(img, 1.5)
    save('pad_plate', img)


def pad_hazard(name, seed, period=12):
    img = H.hazard(N, N, period, seed, wear=0.35)
    img = img * (1 - 0.18 * H.fbm(N, N, seed + 2, 3, 4) * (YY / N))[..., None]
    img = img * H.scratches(N, N, seed + 3, 20, 0.1)[..., None]
    img = border(img, 1.2)
    save(name, img)


def pad_side():
    img = painted(STEEL_GREY, 131, wear=0.3)
    img = seam(img, 0, 20, N, 21, 0.5)
    img = hazard_band(img, N - 14, N, 132, 10)
    img = bolts_corners(img, 4)
    save('pad_side', img)


def pad_core():
    img = steel(141, (118, 122, 126))
    d = np.hypot(XX - 32, YY - 32)
    # hazard ring
    ang = np.arctan2(YY - 32, XX - 32)
    stripes = ((ang / (2 * np.pi) * 16 + d / 12) % 1.0) < 0.5
    ring = np.clip((d - 16) / 0.8 + 0.5, 0, 1) * np.clip((24 - d) / 0.8 + 0.5, 0, 1)
    img = H.blend(img, np.where(stripes[..., None], H.col((210, 165, 30)), H.col((28, 28, 28))), ring * 0.95)
    # flame duct: dark hole with heat-tinted rim
    heat = np.clip(1 - np.abs(d - 15) / 3, 0, 1)
    img = H.blend(img, H.col((92, 72, 60)), heat * 0.6)
    img = H.blend(img, H.col((22, 20, 20)) * (0.6 + 0.4 * (d / 14))[..., None], H.disc_mask(N, N, 32, 32, 13.5))
    for k in range(8):
        a = k * np.pi / 4 + np.pi / 8
        bolt(img, 32 + np.cos(a) * 27.5, 32 + np.sin(a) * 27.5, 1.5)
    save('pad_core', img)


def pad_grate():
    img = H.fill(N, N, (20, 20, 22))
    bars = painted((84, 88, 92), 151, wear=0.15)
    bx = (XX % 8) < 2.6
    by = (YY % 16) < 3.0
    m = ndimage.gaussian_filter((bx | by).astype(float), 0.5)
    shade = 1 + 0.25 * np.cos((XX % 8) / 2.6 * np.pi)
    img = H.blend(img * (0.7 + 0.6 * H.fbm(N, N, 152, 3, 3))[..., None], bars * shade[..., None], m)
    rust = np.clip((H.fbm(N, N, 153, 5, 4) - 0.6) * 5, 0, 1)
    img = H.blend(img, H.col((110, 64, 34)), rust * m * 0.45)
    save('pad_grate', img)


def pad_lamp():
    img = steel(161, (96, 100, 104))
    img = lens(img, 32, 32, 22, (220, 50, 40), True)
    save('pad_lamp', img)


def launcher_base():
    img = painted(DARK, 171, wear=0.3)
    img = H.blend(img, painted((206, 164, 32), 172, wear=0.4), H.rect_mask(N, N, 20, 20, 44, 44))
    img = seam(img, 19.5, 19.5, 44.5, 20.5, 0.4)
    img = seam(img, 19.5, 43.5, 44.5, 44.5, 0.4)
    img = seam(img, 19.5, 19.5, 20.5, 44.5, 0.4)
    img = seam(img, 43.5, 19.5, 44.5, 44.5, 0.4)
    for (x, y) in ((23, 23), (41, 23), (23, 41), (41, 41)):
        bolt(img, x, y, 1.3)
    img = bolts_corners(img, 5)
    img = border(img)
    save('launcher_base', img)


def launcher_side():
    img = painted(OLIVE, 181, wear=0.3)
    img = H.blend(img, H.col((24, 26, 24)), H.rect_mask(N, N, 12, 26, 52, 36))
    img = img * (1 + 0.15 * H.rect_mask(N, N, 12, 36, 52, 37))[..., None]
    img = lens(img, 16, 18, 2.6, (240, 170, 40), True)
    img = lens(img, 48, 18, 2.6, (240, 170, 40), True)
    img = text(img, 32, 48, 'ОПАСНО', 6.5, (210, 206, 190), alpha=0.7)
    img = bolts_corners(img, 4)
    img = border(img)
    save('launcher_side', img)


def launcher_tubes():
    img = painted(OLIVE, 191, wear=0.25)
    for (cx, cy) in ((17, 17), (47, 17), (17, 47), (47, 47)):
        d = np.hypot(XX - cx, YY - cy)
        img = H.blend(img, img * 1.18, H.disc_mask(N, N, cx, cy, 13) * (1 - H.disc_mask(N, N, cx, cy, 11)))
        img = H.blend(img, H.col((14, 14, 14)) * (0.5 + 0.5 * np.clip(d / 11, 0, 1))[..., None], H.disc_mask(N, N, cx, cy, 11))
        img = H.blend(img, H.col((170, 40, 32)), H.disc_mask(N, N, cx + 5, cy - 5, 1.6))
    img = border(img)
    save('launcher_tubes', img)


def fuel_tank_side():
    img = painted((166, 44, 38), 201, wear=0.3)
    img = img * (0.9 + 0.2 * np.cos((XX / N - 0.4) * np.pi))[..., None]      # curved tank
    img = hazard_band(img, 6, 16, 202, 9)
    img = hazard_band(img, N - 16, N - 6, 203, 9)
    plate = H.rect_mask(N, N, 18, 24, 46, 40)
    img = H.blend(img, H.col((222, 220, 208)) * H.grain(N, N, 204, 0.03)[..., None], plate)
    img = text(img, 32, 29.5, 'FUEL', 8, (30, 30, 30))
    img = text(img, 32, 36, 'UN 1863', 5, (150, 36, 30))
    for x in range(4, N, 12):
        bolt(img, x, 3, 1.2)
        bolt(img, x, N - 3, 1.2)
    save('fuel_tank_side', img)


def fuel_tank_top():
    img = steel(211, (112, 116, 120))
    d = np.hypot(XX - 32, YY - 32)
    img = img * (1 - 0.15 * np.clip(1 - np.abs(d - 26) / 1.5, 0, 1))[..., None]
    img = H.blend(img, painted((214, 170, 30), 212, wear=0.4), H.disc_mask(N, N, 32, 32, 9))
    img = img * (1 - 0.35 * np.clip(1 - np.abs(d - 9) / 1.0, 0, 1))[..., None]
    for k in range(6):
        a = k * np.pi / 3
        bolt(img, 32 + np.cos(a) * 6, 32 + np.sin(a) * 6, 1.2)
    for k in range(12):
        a = k * np.pi / 6
        bolt(img, 32 + np.cos(a) * 22, 32 + np.sin(a) * 22, 1.3)
    save('fuel_tank_top', img)


def missile_dark():
    img = painted((52, 55, 60), 221, wear=0.2)
    img = border(img, 1.5)
    save('missile_dark', img)


def assembly_side():
    img = painted((74, 80, 86), 231, wear=0.25)
    img = H.blend(img, H.col((44, 46, 50)), H.rect_mask(N, N, 6, 8, 58, 30))
    img = vents(img, 8, 10, 56, 28, 6)
    panel = H.rect_mask(N, N, 8, 38, 40, 56)
    img = H.blend(img, H.col((40, 42, 46)), panel)
    img = lens(img, 14, 47, 2.3, (220, 40, 30), True)
    img = lens(img, 22, 47, 2.3, (50, 200, 80), True)
    img = lens(img, 30, 47, 2.3, (230, 180, 30), False)
    img = H.blend(img, H.hazard(N, N, 6, 233), H.rect_mask(N, N, 44, 38, 56, 56))
    img = bolts_corners(img, 3.5, 1.3)
    img = border(img)
    save('assembly_side', img)


def assembly_top():
    img = H.fill(N, N, (36, 78, 140)) * H.grain(N, N, 241, 0.02)[..., None]
    img = img * (1 + 0.06 * (H.fbm(N, N, 242, 3, 4) - 0.5))[..., None]
    grid = (np.abs((XX % 8) - 4) > 3.6) | (np.abs((YY % 8) - 4) > 3.6)
    img = H.blend(img, H.col((120, 160, 210)), grid * 0.35)
    # white line drawing (blueprint) of a missile on the assembly table
    sk = Image.new('L', (N * 4, N * 4), 0)
    d = ImageDraw.Draw(sk)
    S = 4
    body = [(28, 50), (28, 22), (36, 22), (36, 50)]
    d.line([(x * S, y * S) for (x, y) in body], fill=255, width=3)
    d.line([(28 * S, 22 * S), (29 * S, 16 * S), (32 * S, 9 * S), (35 * S, 16 * S), (36 * S, 22 * S)], fill=255, width=3, joint='curve')
    d.line([(28 * S, 50 * S), (36 * S, 50 * S)], fill=255, width=3)
    for sx in (-1, 1):
        x0 = 28 if sx < 0 else 36
        d.line([(x0 * S, 42 * S), ((x0 + 5 * sx) * S, 49 * S), ((x0 + 5 * sx) * S, 52 * S), (x0 * S, 50 * S)], fill=255, width=3)
    d.line([(28 * S, 30 * S), (36 * S, 30 * S)], fill=200, width=2)
    d.line([(28 * S, 38 * S), (36 * S, 38 * S)], fill=200, width=2)
    # dimension line with arrows
    d.line([(44 * S, 9 * S), (44 * S, 50 * S)], fill=200, width=2)
    for yy, dy in ((9, 1), (50, -1)):
        d.polygon([(44 * S, yy * S), (43 * S, (yy + 2 * dy) * S), (45 * S, (yy + 2 * dy) * S)], fill=200)
    d.line([(14 * S, 56 * S), (50 * S, 56 * S)], fill=170, width=2)
    sk = sk.resize((N, N), Image.LANCZOS)
    m = np.asarray(sk, float) / 255
    img = H.blend(img, H.col((232, 238, 244)), np.clip(m * 1.3, 0, 1))
    img = border(img, 2.5, 0.5, 1.1)
    save('assembly_top', img)


def jammer_side():
    img = painted((50, 54, 58), 251, wear=0.2)
    img = vents(img, 10, 10, 54, 40, 7)
    img = lens(img, 52, 52, 2.4, (230, 40, 30), True)
    img = text(img, 24, 52, 'EW-3', 7, (190, 194, 196), alpha=0.75)
    img = bolts_corners(img, 4, 1.3)
    img = border(img)
    save('jammer_side', img)


def jammer_top():
    img = painted((70, 74, 80), 261, wear=0.2)
    img = H.blend(img, H.col((44, 46, 50)), H.rect_mask(N, N, 22, 22, 42, 42))
    img = img * (1 + 0.15 * H.rect_mask(N, N, 22, 22, 42, 23))[..., None]
    img = bolts_corners(img, 5)
    img = border(img)
    save('jammer_top', img)


def jammer_antenna():
    img = H.fill(N, N, (214, 216, 212)) * H.grain(N, N, 271, 0.02)[..., None]
    img = img * (0.85 + 0.2 * np.cos((XX / N - 0.35) * np.pi))[..., None]
    img = img * H.streaks(N, N, 272, 16, 0.05)[..., None]
    for y in range(4, N, 16):
        img = seam(img, 0, y, N, y + 1, 0.75)
    save('jammer_antenna', img)


def lamps():
    for name, rgb, on in (('jammer_lamp_off', (200, 40, 36), False), ('jammer_lamp_on', (255, 50, 40), True),
                          ('siren_lamp_off', (200, 50, 36), False), ('siren_lamp_on', (255, 60, 36), True)):
        base = H.fill(N, N, (36, 36, 38)) * H.grain(N, N, 281, 0.03)[..., None]
        img = lens(base, 32, 32, 28, rgb, on)
        save(name, img)


def laptop_shell():
    img = H.fill(N, N, (176, 180, 184))
    rng = np.random.default_rng(291)
    brushed = ndimage.gaussian_filter1d(rng.standard_normal(N), 0.6)
    img = img * (1 + 0.02 * brushed[None, :])[..., None] * H.grain(N, N, 292, 0.012)[..., None]
    img = img * (1 + 0.05 * (H.fbm(N, N, 293, 2, 3) - 0.5))[..., None]
    img = border(img, 1.5, 0.82, 1.05)
    save('laptop_shell', img)


def laptop_keyboard():
    img = H.fill(N, N, (40, 42, 46)) * H.grain(N, N, 301, 0.02)[..., None]
    rows = [(6, 14, 8), (17, 25, 8), (28, 36, 8), (39, 47, 7)]
    for (y0, y1, n) in rows:
        w = (N - 8) / n
        for i in range(n):
            x0 = 4 + i * w + 0.8
            x1 = 4 + (i + 1) * w - 0.8
            key = H.rect_mask(N, N, x0, y0, x1, y1, 0.8)
            img = H.blend(img, H.col((24, 25, 28)), key)
            img = img * (1 + 0.25 * H.rect_mask(N, N, x0, y0, x1, y0 + 1))[..., None]
    sp = H.rect_mask(N, N, 16, 50, 48, 57, 0.8)
    img = H.blend(img, H.col((24, 25, 28)), sp)
    pad = H.rect_mask(N, N, 22, 59, 42, 64, 0.8)
    img = H.blend(img, H.col((52, 54, 58)), pad)
    save('laptop_keyboard', img)


def laptop_screen():
    img = H.fill(N, N, (18, 30, 52))
    img = H.blend(img, H.col((26, 60, 108)), np.clip(1 - YY / N, 0, 1) * 0.8)
    # windows / icons of the launch-control desktop
    win = H.rect_mask(N, N, 24, 14, 58, 44, 0.8)
    img = H.blend(img, H.col((214, 222, 232)), win)
    img = H.blend(img, H.col((60, 110, 170)), H.rect_mask(N, N, 24, 14, 58, 19, 0.8))
    for i, y in enumerate((24, 29, 34, 39)):
        img = H.blend(img, H.col((120, 130, 146)), H.rect_mask(N, N, 28, y, 28 + (24 if i % 2 == 0 else 16), y + 2, 0.8))
    for i, c in enumerate(((70, 150, 230), (240, 190, 50), (220, 70, 60))):
        img = H.blend(img, H.col(c), H.rect_mask(N, N, 6, 10 + i * 10, 14, 17 + i * 10, 0.8))
    img = H.blend(img, H.col((10, 16, 26)), H.rect_mask(N, N, 0, 56, N, N, 0.8))
    img = H.blend(img, H.col((70, 150, 230)), H.rect_mask(N, N, 3, 58, 8, 62, 0.8))
    # glossy reflection
    img = H.blend(img, np.ones(3), np.clip(1 - np.abs(XX - YY * 0.6 - 18) / 10, 0, 1) * 0.06)
    save('laptop_screen', img)


def radar_base():
    img = painted(STEEL_GREY, 311, wear=0.3)
    img = hazard_band(img, 26, 38, 312, 10)
    img = bolts_corners(img, 4)
    img = border(img)
    save('radar_base', img)


def radar_pole():
    img = H.fill(N, N, (120, 124, 128)) * H.grain(N, N, 321, 0.02)[..., None]
    img = img * (0.8 + 0.3 * np.cos((XX / N - 0.4) * np.pi))[..., None]
    for y in range(0, N, 16):
        img = H.blend(img, img * 1.15, H.rect_mask(N, N, 0, y + 1, N, y + 4))
        img = img * (1 - 0.35 * H.rect_mask(N, N, 0, y + 4, N, y + 5))[..., None]
    img = img * H.streaks(N, N, 322, 20, 0.08)[..., None]
    save('radar_pole', img)


def radar_dish(level, rgb):
    img = H.fill(N, N, (204, 208, 212)) * H.grain(N, N, 330 + level, 0.015)[..., None]
    d = np.hypot(XX - 32, YY - 32)
    ang = np.arctan2(YY - 32, XX - 32)
    img = img * (1.06 - 0.22 * (d / 32) ** 2)[..., None]                       # concave dish shading
    img = img * (1 - 0.18 * np.clip(1 - np.abs((ang / (2 * np.pi) * 12) % 1.0 - 0.5) / 0.03, 0, 1) * (d > 6))[..., None]
    for r in (12, 22):
        img = img * (1 - 0.2 * np.clip(1 - np.abs(d - r) / 0.6, 0, 1))[..., None]
    img = img * (1 - 0.5 * np.clip((d - 30) / 2, 0, 1))[..., None]
    img = H.blend(img, H.col((54, 58, 64)), H.disc_mask(N, N, 32, 32, 5))
    img = H.blend(img, H.col((120, 124, 130)), H.disc_mask(N, N, 31, 31, 2))
    if rgb:
        for k in range(level - 1):
            a = -np.pi / 2 + k * 0.5
            img = lens(img, 32 + np.cos(a) * 17, 32 + np.sin(a) * 17, 2.0, rgb, True)
    save(f'radar_dish_mk{level}', img)


def silo_hatch():
    img = painted((96, 102, 106), 341, wear=0.25)
    img = hazard_band(img, 0, 8, 342, 9)
    img = hazard_band(img, N - 8, N, 343, 9)
    img = seam(img, 31.5, 8, 32.5, N - 8, 0.4)
    for y in (14, 50):
        for x in range(6, N, 9):
            bolt(img, x, y, 1.3)
    save('silo_hatch', img)


def siren_body():
    img = painted((168, 40, 34), 351, wear=0.25)
    img = img * (1 + 0.07 * np.cos((YY % 8) / 8 * 2 * np.pi))[..., None]
    img = img * (0.85 + 0.22 * np.cos((XX / N - 0.4) * np.pi))[..., None]
    save('siren_body', img)


def siren_horn():
    img = painted((60, 62, 66), 361, wear=0.15)
    d = np.hypot(XX - 32, YY - 32)
    grille = ((np.abs(((d % 4) - 2)) < 0.8) & (d < 24)).astype(float)
    img = H.blend(img, H.col((16, 16, 18)), H.disc_mask(N, N, 32, 32, 24) * 0.85)
    img = H.blend(img, H.col((96, 100, 104)), ndimage.gaussian_filter(grille, 0.5) * 0.9)
    img = H.blend(img, H.col((130, 134, 138)), H.disc_mask(N, N, 32, 32, 4))
    save('siren_horn', img)


ALL = [reinforced_concrete, lambda: blast_door(True), lambda: blast_door(False), pad_plate,
       lambda: pad_hazard('pad_hazard', 371, 13), lambda: pad_hazard('pad_post', 372, 9), pad_side, pad_core, pad_grate,
       pad_lamp, launcher_base, launcher_side, launcher_tubes, fuel_tank_side, fuel_tank_top, missile_dark, assembly_side,
       assembly_top, jammer_side, jammer_top, jammer_antenna, lamps, laptop_shell, laptop_keyboard, laptop_screen,
       radar_base, radar_pole, silo_hatch, siren_body, siren_horn,
       lambda: radar_dish(1, None), lambda: radar_dish(2, (76, 154, 217)), lambda: radar_dish(3, (76, 217, 123)),
       lambda: radar_dish(4, (217, 180, 76)), lambda: radar_dish(5, (217, 76, 76))]

if __name__ == '__main__':
    for f in ALL:
        f()
    print('ok')
