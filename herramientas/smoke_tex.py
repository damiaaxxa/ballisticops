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


# ---------------------------------------------------------------- 0.6: rocket trail wisps

def warp(rng, n, field, amount):
    """Domain-warp a 2D field with smooth noise (torn, irregular edges)."""
    from scipy.ndimage import map_coordinates
    wx = (fbm(rng, n, 4, 3) - 0.5) * amount * n
    wy = (fbm(rng, n, 4, 3) - 0.5) * amount * n
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    return map_coordinates(field, [np.clip(yy + wy, 0, n - 1), np.clip(xx + wx, 0, n - 1)], order=1)


def wisp(seed, n=128):
    """An irregular piece of rocket exhaust smoke: a lumpy, stretched cluster with torn edges and thin spots,
    never a round blob. Rotated at random in game, overlapping wisps make a continuous, uneven ribbon."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / (n - 1) * 2 - 1
    # stretched along a random axis
    a0 = rng.uniform(0, np.pi)
    ca, sa = np.cos(a0), np.sin(a0)
    u = x * ca + y * sa
    v = -x * sa + y * ca
    stretch = rng.uniform(1.25, 1.8)
    dens = np.zeros((n, n))
    k = rng.integers(5, 9)
    for i in range(k):
        cu = rng.uniform(-0.42, 0.42)
        cv = rng.uniform(-0.18, 0.18)
        rad = rng.uniform(0.18, 0.34)
        dens += rng.uniform(0.6, 1.0) * np.exp(-(((u - cu) / stretch) ** 2 * stretch ** 2 * 0.55 + (v - cv) ** 2) / (2 * rad ** 2))
    dens = dens / dens.max()
    noise = fbm(rng, n, 5, 3)
    fine = fbm(rng, n, 4, 9, 0.6)
    edge = dens * (0.65 + 0.7 * noise) + 0.1 * (fine - 0.5)
    edge = warp(rng, n, edge, 0.16)
    r = np.sqrt(x ** 2 + y ** 2)
    edge *= np.clip((1.0 - r) / 0.18, 0, 1)
    alpha = np.clip((edge - 0.16) / 0.5, 0, 1) ** 0.9
    # thin, see-through spots inside (smoke is not a solid lump)
    holes = fbm(rng, n, 3, 6, 0.5)
    alpha *= 0.72 + 0.28 * np.clip((holes - 0.25) / 0.5, 0, 1)
    h = gaussian_filter(edge, 2.5) + 0.1 * fine
    gx = sobel(h, axis=1)
    gy = sobel(h, axis=0)
    nrm = np.dstack([-gx * 4, -gy * 4, np.ones_like(h)])
    nrm /= np.linalg.norm(nrm, axis=2, keepdims=True)
    L = np.array([-0.3, -0.65, 0.7])
    L /= np.linalg.norm(L)
    lit = np.clip((nrm * L).sum(axis=2), 0, 1)
    shade = 0.7 + 0.32 * lit
    shade *= 0.88 + 0.2 * fine
    shade = np.clip(shade, 0, 1)
    rgba = np.zeros((n, n, 4))
    rgba[..., 0] = shade
    rgba[..., 1] = shade
    rgba[..., 2] = shade
    rgba[..., 3] = alpha
    return Image.fromarray((rgba * 255).astype(np.uint8), 'RGBA')


def wisps():
    for i in range(8):
        wisp(1300 + i).save(os.path.join(OUT, 'trail_wisp_%d.png' % i))
    print('wisps ok')
