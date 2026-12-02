"""Turns old pixel-art textures into smooth, higher resolution, more realistic ones.

The layout of the original is kept (where the panels, bolts, lamps and stripes are), but the
stair-stepped pixel edges become smooth, the flat colours get fine material grain, soft mottling,
a little bevel lighting on edges and no pixel noise.
"""
import numpy as np
from PIL import Image
from scipy import ndimage
import hdtex as H


def kmeans(colors, k, iters=12, seed=0):
    rng = np.random.default_rng(seed)
    k = min(k, len(colors))
    cent = colors[rng.choice(len(colors), k, replace=False)].astype(float)
    for _ in range(iters):
        d = ((colors[:, None, :] - cent[None, :, :]) ** 2).sum(-1)
        lab = d.argmin(1)
        for c in range(k):
            if (lab == c).any():
                cent[c] = colors[lab == c].mean(0)
    d = ((colors[:, None, :] - cent[None, :, :]) ** 2).sum(-1)
    return d.argmin(1), cent


def remaster(src, size=64, clusters=10, tile=True, grain=0.022, mottle=0.06, bevel=0.9, sigma=None, seed=1,
             keep_detail=0.35, metal=True):
    img = np.asarray(Image.open(src).convert('RGBA'), float) / 255.0
    h, w = img.shape[:2]
    f = size / w
    rgb = img[..., :3]
    a = img[..., 3]
    opaque = a > 0.5
    # cluster the colours of the old texture
    flat = rgb.reshape(-1, 3)
    lab, cent = kmeans(flat[opaque.reshape(-1)] if opaque.any() else flat, clusters, seed=seed)
    full = np.full(h * w, -1)
    full[opaque.reshape(-1)] = lab
    full = full.reshape(h, w)
    up = lambda x: np.kron(x, np.ones((int(f), int(f))))
    mode = 'wrap' if tile else 'nearest'
    s = sigma if sigma is not None else 0.55 * f
    rgb_up = np.dstack([up(rgb[..., c]) for c in range(3)])
    best = None
    score = np.full((size, size), -1.0)
    colour = np.zeros((size, size, 3))
    for c in range(len(cent)):
        m = up((full == c).astype(float))
        if m.sum() == 0:
            continue
        mb = ndimage.gaussian_filter(m, s, mode=mode)
        # colour field of this cluster: smooth version of the original colours inside it
        cf = np.dstack([ndimage.gaussian_filter(rgb_up[..., k] * m, s * 1.6, mode=mode) for k in range(3)])
        cw = ndimage.gaussian_filter(m, s * 1.6, mode=mode)[..., None]
        cf = np.where(cw > 1e-4, cf / np.maximum(cw, 1e-4), cent[c])
        better = mb > score
        score = np.where(better, mb, score)
        colour = np.where(better[..., None], cf, colour)
    alpha = ndimage.gaussian_filter(up(opaque.astype(float)), s, mode=mode)
    alpha = np.clip((alpha - 0.5) * 3 + 0.5, 0, 1) if not opaque.all() else np.ones((size, size))
    # material
    lum = colour.mean(-1)
    height = ndimage.gaussian_filter(lum, 0.8 * f / 2, mode=mode)
    k = H.emboss(height * 6, bevel) if bevel > 0 else 1.0
    k = k * H.grain(size, size, seed, grain)
    k = k * (1 + mottle * (H.fbm(size, size, seed + 1, 3, 5) - 0.5))
    if metal:
        k = k * H.scratches(size, size, seed + 2, n=size // 5, amount=0.06, maxlen=0.2)
    out = np.clip(colour * k[..., None], 0, 1)
    return out, alpha


if __name__ == '__main__':
    import sys
    out, al = remaster(sys.argv[1], int(sys.argv[3]) if len(sys.argv) > 3 else 64)
    H.save(out, sys.argv[2], al)
