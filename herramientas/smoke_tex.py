"""0.5 patch: billowy, volumetric smoke puffs for explosion clouds (128x128, filled to ~90% of the quad)."""
import numpy as np, os, sys
from PIL import Image
from scipy.ndimage import gaussian_filter, sobel

OUT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/particle'


def fbm(rng, n, octaves=5, base=4, gain=0.55):
    out = np.zeros((n, n))
    amp = 1.0
    tot = 0.0
    for o in range(octaves):
        f = base * 2 ** o
        g = rng.standard_normal((f + 3, f + 3))
        img = np.array(Image.fromarray(g.astype(np.float32), mode='F').resize((n, n), Image.BICUBIC))
        out += amp * img
        tot += amp
        amp *= gain
    out /= tot
    return (out - out.min()) / (out.max() - out.min() + 1e-9)


def puff(seed, n=128):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / (n - 1) * 2 - 1      # -1..1, y down
    dens = np.zeros((n, n))
    k = rng.integers(8, 13)
    for i in range(k):
        a = rng.uniform(0, 2 * np.pi)
        d = rng.uniform(0.0, 0.36) * (1.0 if i else 0.0)
        cx, cy = np.cos(a) * d, np.sin(a) * d * 0.85
        rad = rng.uniform(0.3, 0.46) * (1.2 if i == 0 else 1.0)
        dens = np.maximum(dens, np.exp(-((x - cx) ** 2 + (y - cy) ** 2) / (2 * (rad * 0.85) ** 2)))
    noise = fbm(rng, n, 5, 4)
    fine = fbm(rng, n, 4, 10, 0.6)
    edge = dens + 0.32 * (noise - 0.5) + 0.08 * (fine - 0.5)
    # keep it inside the quad
    r = np.sqrt(x ** 2 + y ** 2)
    edge *= np.clip((1.0 - r) / 0.12, 0, 1)
    alpha = np.clip((edge - 0.2) / 0.32, 0, 1)
    alpha = alpha ** 0.8
    # volume shading from the density as a height field, light from above-left-front
    h = gaussian_filter(edge, 2.0) + 0.15 * fine
    gx = sobel(h, axis=1)
    gy = sobel(h, axis=0)
    nrm = np.dstack([-gx * 6, -gy * 6, np.ones_like(h)])
    nrm /= np.linalg.norm(nrm, axis=2, keepdims=True)
    L = np.array([-0.35, -0.6, 0.72])
    L /= np.linalg.norm(L)
    lit = np.clip((nrm * L).sum(axis=2), 0, 1)
    shade = 0.58 + 0.45 * lit
    shade *= 0.82 + 0.3 * fine
    shade *= 0.9 + 0.15 * np.clip(-y, -1, 1)           # tops a bit brighter, undersides darker
    shade = np.clip(shade, 0, 1)
    rgba = np.zeros((n, n, 4))
    rgba[..., 0] = shade
    rgba[..., 1] = shade
    rgba[..., 2] = shade
    rgba[..., 3] = alpha
    return Image.fromarray((rgba * 255).astype(np.uint8), 'RGBA')


if __name__ == '__main__':
    for i in range(8):
        im = puff(900 + i)
        im.save(os.path.join(OUT, 'blast_smoke_%d.png' % i))
    print('ok')
