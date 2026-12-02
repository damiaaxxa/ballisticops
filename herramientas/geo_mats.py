"""Material swatches (painted metal, glass, rubber...) for the GeckoLib model atlases."""
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import hdtex as H


def _rgba(rgb, a=1.0):
    return np.dstack([np.clip(rgb, 0, 1), np.full(rgb.shape[:2], a)])


def paint(size, color, seed, panels=32, rivets=True, wear=0.25, streak=0.06, grime=0.15):
    """Painted aircraft-style metal: fine grain, mottling, panel lines, rivet rows, scratches and wear."""
    h, w = size
    img = np.ones((h, w, 3)) * np.array(color) / 255.0
    k = H.grain(h, w, seed, 0.018) * (1 + 0.08 * (H.fbm(h, w, seed + 1, 3, 5) - 0.5))
    k *= H.streaks(h, w, seed + 2, n=w // 5, amount=streak)
    k *= H.scratches(h, w, seed + 3, n=w // 8, amount=0.06, maxlen=0.15)
    yy, xx = np.mgrid[0:h, 0:w]
    if panels:
        line = ((xx % panels) < 1) | ((yy % (panels * 2)) < 1)
        k *= np.where(line, 0.72, 1.0)
        if rivets:
            rv = (((xx % panels) == 3) | ((xx % panels) == panels - 3)) & ((yy % 4) == 2)
            k *= np.where(rv, 1.12, 1.0)
    k *= 1 - grime * (yy / h) ** 2 * 0.3
    img = img * k[..., None]
    if wear > 0:
        n = H.fbm(h, w, seed + 4, 10, 4)
        chip = np.clip((n - (1 - wear * 0.3)) * 12, 0, 1)
        img = H.blend(img, np.array([0.62, 0.62, 0.6]) * H.grain(h, w, seed + 5, 0.05)[..., None], chip * 0.7)
    return _rgba(img)


def metal(size, color, seed, brushed=True):
    h, w = size
    img = np.ones((h, w, 3)) * np.array(color) / 255.0
    k = H.grain(h, w, seed, 0.02) * (1 + 0.1 * (H.fbm(h, w, seed + 1, 2, 5) - 0.5))
    if brushed:
        rng = np.random.default_rng(seed)
        k *= 1 + 0.03 * rng.standard_normal(w)[None, :]
    k *= H.scratches(h, w, seed + 2, n=w // 4, amount=0.1, maxlen=0.3)
    return _rgba(img * k[..., None])


def rubber(size, seed):
    h, w = size
    img = np.ones((h, w, 3)) * 0.13
    k = H.grain(h, w, seed, 0.05) * (1 + 0.1 * (H.fbm(h, w, seed + 1, 6, 4) - 0.5))
    yy, xx = np.mgrid[0:h, 0:w]
    k *= np.where((xx % 8) < 3, 0.8, 1.0)
    return _rgba(img * k[..., None])


def glass(size, seed, tint=(150, 180, 196), alpha=0.32):
    h, w = size
    yy, xx = np.mgrid[0:h, 0:w]
    img = np.ones((h, w, 3)) * np.array(tint) / 255.0
    refl = np.clip(1 - np.abs((xx - yy * 0.7) % w - w * 0.3) / (w * 0.08), 0, 1)
    a = alpha + 0.35 * refl
    img = img * (1 + 0.5 * refl[..., None])
    return np.dstack([np.clip(img, 0, 1), np.clip(a, 0, 1)])


def solid(size, color, seed, noise=0.03, alpha=1.0):
    h, w = size
    img = np.ones((h, w, 3)) * np.array(color) / 255.0 * H.grain(h, w, seed, noise)[..., None]
    return _rgba(img, alpha)


def prop_blade(size, seed, tip=(220, 180, 30)):
    """Black propeller blade with yellow tip (v = along the blade, tip at the top)."""
    h, w = size
    img = np.ones((h, w, 3)) * 0.1 * H.grain(h, w, seed, 0.05)[..., None]
    yy, xx = np.mgrid[0:h, 0:w]
    tipm = yy < h * 0.12
    img = np.where(tipm[..., None], np.array(tip) / 255.0 * H.grain(h, w, seed + 1, 0.03)[..., None], img)
    return _rgba(img)


def prop_disc(size, seed):
    """Spinning propeller blur: a faint grey disc with a brighter ring at the tips."""
    h, w = size
    yy, xx = np.mgrid[0:h, 0:w]
    r = np.hypot(xx - w / 2 + 0.5, yy - h / 2 + 0.5) / (w / 2)
    a = np.clip(0.18 + 0.12 * np.sin(r * 18), 0, 1) * (r < 1) * (r > 0.08)
    a = a + 0.25 * np.clip(1 - np.abs(r - 0.92) / 0.05, 0, 1) * (r < 1)
    img = np.ones((h, w, 3)) * 0.25
    img = H.blend(img, np.array([0.85, 0.7, 0.2]), np.clip(1 - np.abs(r - 0.93) / 0.05, 0, 1))
    return np.dstack([img, np.clip(a, 0, 1)])


def star_insignia(size, seed):
    """White five-pointed star on a blue disc (WWII style roundel)."""
    h, w = size
    S = 4
    im = Image.new('RGBA', (w * S, h * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    cx, cy, R = w * S / 2, h * S / 2, w * S * 0.48
    d.ellipse([cx - R, cy - R, cx + R, cy + R], fill=(28, 44, 96, 255))
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        rr = R * 0.92 if i % 2 == 0 else R * 0.37
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    d.polygon(pts, fill=(236, 236, 230, 255))
    im = im.resize((w, h), Image.LANCZOS)
    arr = np.asarray(im, float) / 255.0
    rgb = arr[..., :3] * H.grain(h, w, seed, 0.03)[..., None]
    return np.dstack([rgb, arr[..., 3]])


def instrument_panel(size, seed):
    """Black instrument panel with round gauges."""
    h, w = size
    S = 4
    im = Image.new('RGBA', (w * S, h * S), (24, 24, 26, 255))
    d = ImageDraw.Draw(im)
    rng = np.random.default_rng(seed)
    gauges = [(0.14, 0.32), (0.32, 0.32), (0.5, 0.32), (0.68, 0.32), (0.86, 0.32), (0.23, 0.72), (0.41, 0.72), (0.59, 0.72), (0.77, 0.72)]
    for (gx, gy) in gauges:
        cx, cy, r = gx * w * S, gy * h * S, h * S * 0.16
        d.ellipse([cx - r * 1.1, cy - r * 1.1, cx + r * 1.1, cy + r * 1.1], fill=(70, 70, 72, 255))
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(12, 12, 12, 255))
        for t in range(10):
            a = math.pi * 0.75 + t * math.pi * 1.5 / 9
            d.line([(cx + math.cos(a) * r * 0.75, cy + math.sin(a) * r * 0.75), (cx + math.cos(a) * r * 0.92, cy + math.sin(a) * r * 0.92)],
                   fill=(220, 220, 200, 255), width=S)
        a = math.pi * 0.75 + rng.random() * math.pi * 1.5
        d.line([(cx, cy), (cx + math.cos(a) * r * 0.8, cy + math.sin(a) * r * 0.8)], fill=(240, 240, 220, 255), width=S)
    im = im.resize((w, h), Image.LANCZOS)
    return np.asarray(im, float) / 255.0


def hazard(size, seed):
    h, w = size
    return _rgba(H.hazard(h, w, max(8, w // 8), seed))


def lamp(size, color, on=True):
    h, w = size
    yy, xx = np.mgrid[0:h, 0:w]
    r = np.hypot(xx - w / 2 + 0.5, yy - h / 2 + 0.5) / (w / 2)
    c = np.array(color) / 255.0
    img = c * (0.75 + 0.25 * np.clip(1 - r, 0, 1))[..., None]
    img = img + (1 - c) * (np.clip(1 - r * 1.5, 0, 1) ** 2 * (0.7 if on else 0.15))[..., None]
    return _rgba(img)
