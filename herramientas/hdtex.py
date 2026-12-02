"""Shared helpers for the 0.4.1 high-resolution, realistic textures (numpy, float RGB 0..1)."""
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

FONT_BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSansCondensed-Bold.ttf'
FONT_MONO = '/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf'


def fbm(h, w, seed, base=4, octaves=5, gain=0.5, tile=True):
    """Smooth value noise (0..1), tileable."""
    rng = np.random.default_rng(seed)
    acc = np.zeros((h, w))
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        gy, gx = max(1, int(base * 2 ** o * h / max(h, w))), max(1, int(base * 2 ** o * w / max(h, w)))
        grid = rng.random((gy, gx))
        ys = np.linspace(0, gy, h, endpoint=False)
        xs = np.linspace(0, gx, w, endpoint=False)
        y0 = np.floor(ys).astype(int); x0 = np.floor(xs).astype(int)
        fy = ys - y0; fx = xs - x0
        fy = fy * fy * (3 - 2 * fy); fx = fx * fx * (3 - 2 * fx)
        y1 = (y0 + 1) % gy if tile else np.minimum(y0 + 1, gy - 1)
        x1 = (x0 + 1) % gx if tile else np.minimum(x0 + 1, gx - 1)
        a = grid[y0][:, x0]; b = grid[y1][:, x0]; c = grid[y0][:, x1]; d = grid[y1][:, x1]
        FY = fy[:, None]; FX = fx[None, :]
        acc += ((a * (1 - FY) + b * FY) * (1 - FX) + (c * (1 - FY) + d * FY) * FX) * amp
        tot += amp
        amp *= gain
    return acc / tot


def grain(h, w, seed, amount=0.03):
    """Fine per-pixel grain, slightly smoothed (not pixel noise)."""
    rng = np.random.default_rng(seed)
    g = rng.standard_normal((h, w))
    g = (g + np.roll(g, 1, 0) * 0.5 + np.roll(g, 1, 1) * 0.5) / 2.0
    return 1.0 + g * amount


def streaks(h, w, seed, n=40, amount=0.06, length=(0.3, 1.0), vertical=True):
    """Thin vertical rain / dirt streaks (multiplier around 1)."""
    rng = np.random.default_rng(seed)
    out = np.ones((h, w))
    for _ in range(n):
        x = rng.integers(0, w)
        y0 = rng.integers(0, h)
        ln = int(h * rng.uniform(*length))
        k = rng.uniform(-amount, amount * 0.6)
        wd = rng.choice([1, 1, 2])
        ys = np.arange(y0, y0 + ln) % h
        fade = np.linspace(1, 0, ln) ** 1.5
        for dx in range(wd):
            out[ys, (x + dx) % w] *= 1 + k * fade
    return out if vertical else out.T


def scratches(h, w, seed, n=30, amount=0.12, maxlen=0.25):
    """Light scratches in random directions (multiplier)."""
    rng = np.random.default_rng(seed)
    img = Image.new('L', (w, h), 128)
    d = ImageDraw.Draw(img)
    for _ in range(n):
        x, y = rng.uniform(0, w), rng.uniform(0, h)
        a = rng.uniform(0, np.pi)
        ln = rng.uniform(0.03, maxlen) * w
        v = int(128 + rng.uniform(0.4, 1.0) * 127 * (1 if rng.random() < 0.75 else -0.6))
        d.line([(x, y), (x + np.cos(a) * ln, y + np.sin(a) * ln)], fill=v, width=1)
    arr = np.asarray(img, float) / 128.0 - 1.0
    return 1.0 + arr * amount


def emboss(height, strength=1.0):
    """Lighting multiplier from a height map, light from the top-left."""
    gy, gx = np.gradient(height)
    return 1.0 + np.clip(-(gx + gy) * strength, -0.6, 0.6)


def save(arr, path, alpha=None):
    arr = np.clip(arr, 0, 1)
    if alpha is None:
        img = Image.fromarray((arr * 255 + 0.5).astype(np.uint8), 'RGB').convert('RGBA')
    else:
        img = Image.fromarray((np.dstack([arr, np.clip(alpha, 0, 1)]) * 255 + 0.5).astype(np.uint8), 'RGBA')
    img.save(path, optimize=True)
    return img


def col(rgb):
    return np.array(rgb, float) / 255.0


def fill(h, w, rgb):
    return np.ones((h, w, 3)) * col(rgb)


def text_mask(w, h, x, y, text, size, font=FONT_BOLD, anchor='la'):
    """Antialiased mask (0..1) of a text drawn at (x, y)."""
    img = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(font, max(4, int(size)))
    d.text((x, y), text, fill=255, font=f, anchor=anchor)
    return np.asarray(img, float) / 255.0


def rect_mask(h, w, x0, y0, x1, y1, soft=0.6):
    """Antialiased rectangle mask in pixel coordinates."""
    ys = np.arange(h)[:, None] + 0.5
    xs = np.arange(w)[None, :] + 0.5
    mx = np.clip((xs - x0) / soft + 0.5, 0, 1) * np.clip((x1 - xs) / soft + 0.5, 0, 1)
    my = np.clip((ys - y0) / soft + 0.5, 0, 1) * np.clip((y1 - ys) / soft + 0.5, 0, 1)
    return mx * my


def disc_mask(h, w, cx, cy, r, soft=0.8):
    ys = np.arange(h)[:, None] + 0.5
    xs = np.arange(w)[None, :] + 0.5
    d = np.hypot(xs - cx, ys - cy)
    return np.clip((r - d) / soft + 0.5, 0, 1)


def blend(base, color, mask):
    m = mask[..., None]
    return base * (1 - m) + np.asarray(color) * m


def rivet(arr, cx, cy, r, base_rgb=None):
    """Small dome-head rivet with a highlight and a shadow."""
    h, w, _ = arr.shape
    m = disc_mask(h, w, cx, cy, r)
    under = arr[int(min(h - 1, max(0, cy))), int(min(w - 1, max(0, cx)))] if base_rgb is None else col(base_rgb)
    arr[:] = blend(arr, under * 0.8, disc_mask(h, w, cx + r * 0.3, cy + r * 0.35, r * 1.15) * 0.5)
    arr[:] = blend(arr, under * 1.05, m)
    arr[:] = blend(arr, np.minimum(1, under * 1.45 + 0.06), disc_mask(h, w, cx - r * 0.3, cy - r * 0.3, r * 0.4) * 0.8)
    return arr


def hazard(h, w, period, seed=0, yellow=(214, 168, 30), black=(26, 26, 26), angle=1.0, wear=0.25):
    """Worn yellow/black diagonal hazard stripes (antialiased)."""
    ys = np.arange(h)[:, None] + 0.5
    xs = np.arange(w)[None, :] + 0.5
    t = ((xs + ys * angle) / period) % 1.0
    edge = 0.5
    m = np.clip((np.minimum(t, 1 - t) * period - (0.25 * period)) / 0.7 + 0.5, 0, 1)
    out = blend(fill(h, w, black), col(yellow), m)
    n = fbm(h, w, seed + 3, 6, 4)
    worn = (n > 1 - wear * 0.6) * 1.0
    out = blend(out, col((120, 118, 110)), worn * 0.5)
    return out * grain(h, w, seed, 0.03)[..., None]
