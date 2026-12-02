"""Smooth (non-pixel) textures for the engine flame, engine glow and halo. Premultiplied: dark = transparent."""
import numpy as np, os
from PIL import Image
OUT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/entity/fx'
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(11)

def smooth_noise(h, w, scale_y, scale_x, octaves=3, seed=0):
    r = np.random.default_rng(seed)
    acc = np.zeros((h, w))
    amp = 1.0
    tot = 0
    for o in range(octaves):
        gh, gw = max(2, int(h / scale_y * 2 ** o)), max(2, int(w / scale_x * 2 ** o))
        g = r.standard_normal((gh, gw))
        img = Image.fromarray(((g - g.min()) / (np.ptp(g) + 1e-9) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)
        acc += amp * (np.asarray(img) / 255.0 - 0.5)
        tot += amp
        amp *= 0.5
    return acc / tot

def save(name, rgb, a):
    a = np.clip(a, 0, 1)
    rgb = np.clip(rgb, 0, 1) * a[..., None]
    img = np.dstack([rgb, a])
    Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA').save(f'{OUT}/{name}.png', optimize=True)
    print('wrote', name, img.shape)

def lerp_colors(t, stops):
    t = np.clip(t, 0, 1)
    out = np.zeros(t.shape + (3,))
    xs = [s[0] for s in stops]
    for ch in range(3):
        out[..., ch] = np.interp(t, xs, [s[1][ch] / 255 for s in stops])
    return out

def plume_outer():
    h, w = 512, 128
    v = (np.arange(h) + 0.5)[:, None] / h          # 0 nozzle -> 1 tip
    u = (np.arange(w) + 0.5)[None, :] / w * 2 - 1  # -1..1 across
    # half-width profile: narrow at the nozzle, swelling, then a long taper
    hw = 0.5 + 0.5 * np.clip(v / 0.14, 0, 1) ** 0.6
    hw = hw * (1 - np.clip((v - 0.35) / 0.65, 0, 1) ** 1.6 * 0.92)
    n = smooth_noise(h, w, 40, 24, 4, 1)
    hw = hw * (1 + 0.18 * n)
    x = np.abs(u) / np.maximum(hw, 1e-3)
    across = np.exp(-(x ** 2) * 2.4) * np.clip(1.25 - x, 0, 1)
    along = np.clip(v / 0.02, 0, 1) * (1 - v) ** 1.35
    turb = 0.82 + 0.3 * smooth_noise(h, w, 22, 18, 4, 2)
    i = across * along * turb
    col = lerp_colors(v * 0.8 + 0.45 * x, [(0.0, (255, 240, 170)), (0.15, (255, 205, 80)), (0.4, (255, 150, 36)),
                                     (0.7, (230, 92, 18)), (1.0, (130, 36, 8))])
    save('plume_outer', col, i * 1.25)

def plume_core():
    h, w = 512, 64
    v = (np.arange(h) + 0.5)[:, None] / h
    u = (np.arange(w) + 0.5)[None, :] / w * 2 - 1
    hw = (0.55 + 0.45 * np.clip(v / 0.12, 0, 1) ** 0.5) * (1 - v) ** 0.8
    # shock diamonds: the core pinches and brightens periodically
    knots = np.zeros_like(v)
    for k, vk in enumerate([0.1, 0.22, 0.34, 0.46, 0.58]):
        knots += np.exp(-((v - vk) / 0.022) ** 2) * (1 - 0.15 * k)
    hw = hw * (1 - 0.25 * np.sin(np.clip(v, 0, 0.62) / 0.12 * np.pi) ** 2)
    x = np.abs(u) / np.maximum(hw, 1e-3)
    across = np.exp(-(x ** 2) * 3.0) * np.clip(1.2 - x, 0, 1)
    along = np.clip(v / 0.015, 0, 1) * (1 - v) ** 1.1
    i = across * along * (0.9 + 0.45 * knots)
    col = lerp_colors(v + 0.35 * x, [(0.0, (255, 255, 255)), (0.35, (255, 250, 228)), (0.7, (255, 226, 150)), (1.0, (255, 190, 90))])
    save('plume_core', col, i * 1.3)

def engine_glow():
    s = 128
    y, x = np.mgrid[0:s, 0:s]
    r = np.hypot(x - s / 2 + 0.5, y - s / 2 + 0.5) / (s / 2)
    core = np.exp(-(r / 0.09) ** 2)
    inner = np.exp(-(r / 0.28) ** 2) * 0.7
    halo = np.exp(-(r / 0.62) ** 1.6) * 0.38
    fade = np.clip((1.0 - r) / 0.15, 0, 1)
    i = (core + inner + halo) * fade
    t = np.clip(1 - (core * 1.0 + inner * 0.55) / 1.2, 0, 1)
    col = lerp_colors(t, [(0.0, (255, 255, 255)), (0.35, (255, 238, 190)), (0.7, (255, 170, 70)), (1.0, (240, 110, 30))])
    save('engine_glow', col, i)

def engine_halo():
    h, w = 256, 64
    v = (np.arange(h) + 0.5)[:, None] / h
    u = (np.arange(w) + 0.5)[None, :] / w * 2 - 1
    # centred near the nozzle (v ~ 0.15), much longer behind than in front
    dv = np.where(v < 0.15, (0.15 - v) / 0.15, (v - 0.15) / 0.85)
    r = np.sqrt(dv ** 2 + u ** 2)
    i = np.exp(-(r / 0.45) ** 1.7) * np.clip((1 - r) / 0.2, 0, 1) * 0.75
    col = lerp_colors(r, [(0.0, (255, 214, 140)), (0.4, (255, 150, 60)), (1.0, (220, 80, 20))])
    save('engine_halo', col, i)

if __name__ == '__main__':
    plume_outer(); plume_core(); engine_glow(); engine_halo()
