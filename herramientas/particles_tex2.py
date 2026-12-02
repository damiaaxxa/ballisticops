"""0.4.1: finer, more realistic particle textures (64x64 soft billowy smoke, fire, sparks)."""
import numpy as np, os
from PIL import Image
OUT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/particle'

def fbm(seed, size, octaves=6, base=3, gain=0.55):
    rng = np.random.default_rng(seed); acc = np.zeros((size, size)); amp = 1.0; tot = 0
    for o in range(octaves):
        g = base * 2 ** o
        grid = rng.random((g + 2, g + 2))
        xs = np.linspace(0, g, size, endpoint=False)
        x0 = np.floor(xs).astype(int); fx = xs - x0; fx = fx * fx * (3 - 2 * fx)
        a = grid[x0][:, x0]; b = grid[x0 + 1][:, x0]; c = grid[x0][:, x0 + 1]; d = grid[x0 + 1][:, x0 + 1]
        fy = fx[:, None]; fxx = fx[None, :]
        acc += ((a * (1 - fy) + b * fy) * (1 - fxx) + (c * (1 - fy) + d * fy) * fxx) * amp
        tot += amp; amp *= gain
    return acc / tot

def billow(seed, N=64, blobs=11, spread=0.42, rough=0.35, light=True, hot=False):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:N, 0:N]
    u = (x - (N - 1) / 2) / (N / 2); v = (y - (N - 1) / 2) / (N / 2)
    dens = np.zeros((N, N))
    for i in range(blobs):
        a = rng.random() * np.pi * 2; d = rng.random() ** 0.7 * spread
        bx, by = np.cos(a) * d, np.sin(a) * d
        br = 0.28 + rng.random() * 0.22
        dens += np.exp(-((u - bx) ** 2 + (v - by) ** 2) / (br ** 2))
    dens = dens / (dens.max() + 1e-9)
    n = fbm(seed + 7, N, 6, 3)
    n2 = fbm(seed + 9, N, 4, 6)
    dens = dens * (0.75 + rough * (n - 0.5) * 2.2) + 0.12 * (n2 - 0.5)
    r = np.hypot(u, v)
    dens *= np.clip((1.0 - r) / 0.3, 0, 1)
    alpha = np.clip((dens - 0.06) / 0.42, 0, 1)
    alpha = alpha * alpha * (3 - 2 * alpha)
    gy, gx = np.gradient(dens * 5 + n * 2.0)
    shade = 0.8 + 0.2 * np.clip(-(gx + gy) * 0.8, -1, 1) - 0.07 * v + 0.08 * (n - 0.5)
    if hot:
        shade = 0.7 + 0.3 * np.clip(dens, 0, 1) + 0.12 * (n - 0.5)  # brighter towards the inside
    col = np.clip(shade if light else np.ones_like(shade), 0.45, 1.0)
    img = np.dstack([col, col, col, alpha])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

def flame(seed, N=64):
    y, x = np.mgrid[0:N, 0:N]
    u = (x - (N - 1) / 2) / (N / 2); v = (y - (N - 1) / 2) / (N / 2)
    n = fbm(seed, N, 5, 3)
    r = np.hypot(u, v * 0.85)
    a = np.clip((1 - r * (0.8 + 0.5 * n)) * 1.7, 0, 1) ** 1.3
    core = np.clip(1 - r * 1.7, 0, 1)
    rgb = np.dstack([np.ones_like(u), 0.72 + 0.28 * core, 0.4 + 0.6 * core])
    img = np.dstack([rgb, a])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

def spark(seed, N=16):
    y, x = np.mgrid[0:N, 0:N]
    r = np.hypot(x - (N - 1) / 2, y - (N - 1) / 2) / (N / 2)
    a = np.clip(np.exp(-(r / 0.35) ** 2) * 1.3 + np.exp(-(r / 0.7) ** 2) * 0.35, 0, 1) * np.clip((1 - r) / 0.2, 0, 1)
    core = np.exp(-(r / 0.25) ** 2)
    img = np.dstack([np.ones_like(r), 0.8 + 0.2 * core, 0.5 + 0.5 * core, a])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

def ash(seed, N=16):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:N, 0:N]
    u = (x - (N - 1) / 2) / (N / 2); v = (y - (N - 1) / 2) / (N / 2)
    ang = rng.random() * np.pi
    uu = u * np.cos(ang) - v * np.sin(ang); vv = u * np.sin(ang) + v * np.cos(ang)
    n = fbm(seed, N, 3, 2)
    a = np.clip(1 - (uu / 0.55) ** 2 - (vv / 0.32) ** 2 + (n - 0.5) * 0.6, 0, 1)
    a = np.clip(a * 3, 0, 1)
    g = 0.75 + 0.25 * n
    img = np.dstack([g, g, g, a])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

def splash(seed, N=32):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:N, 0:N]
    u = (x - (N - 1) / 2) / (N / 2); v = (y - (N - 1) / 2) / (N / 2)
    a = np.zeros((N, N))
    for i in range(14):
        bx, by = rng.normal(0, 0.35, 2); br = 0.08 + rng.random() * 0.16
        a = np.maximum(a, np.clip(1 - ((u - bx) ** 2 + (v - by) ** 2) / br ** 2, 0, 1))
    a *= np.clip((1 - np.hypot(u, v)) / 0.15, 0, 1)
    img = np.dstack([0.86 + 0 * u, 0.93 + 0 * u, 1.0 + 0 * u, np.clip(a * 1.4, 0, 1)])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

def diamond(seed, N=32):
    y, x = np.mgrid[0:N, 0:N]; cx = cy = (N - 1) / 2
    d = np.abs(x - cx) / (N / 2) + np.abs(y - cy) / (N / 2) * 1.6
    a = np.clip(1 - d, 0, 1) ** 1.6; core = np.clip(1 - d * 2.2, 0, 1)
    img = np.dstack([np.ones_like(d), 0.8 + 0.2 * core, 0.55 + 0.45 * core, a])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

def ring(seed, N=64):
    y, x = np.mgrid[0:N, 0:N]
    r = np.hypot(x - (N - 1) / 2, y - (N - 1) / 2) / (N / 2)
    n = fbm(seed, N, 5)
    a = np.clip(np.exp(-((r - 0.62) / 0.18) ** 2) * (0.7 + 0.8 * (n - 0.5)), 0, 1)
    img = np.dstack([0.96 + 0 * r, 0.96 + 0 * r, 0.97 + 0 * r, a])
    return Image.fromarray((img * 255 + 0.5).astype(np.uint8), 'RGBA')

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for i in range(6): billow(10 + i, spread=0.5).save(f'{OUT}/big_smoke_{i}.png')
    for i in range(4): billow(40 + i, blobs=9, spread=0.4, rough=0.25).save(f'{OUT}/trail_puff_{i}.png')
    for i in range(4): billow(60 + i, blobs=12, spread=0.48, rough=0.3, hot=True).save(f'{OUT}/fireball_{i}.png')
    for i in range(4): flame(70 + i).save(f'{OUT}/big_flame_{i}.png')
    for i in range(2): spark(80 + i).save(f'{OUT}/spark_{i}.png')
    for i in range(3): ash(85 + i).save(f'{OUT}/ash_{i}.png')
    for i in range(3): splash(88 + i).save(f'{OUT}/splash_{i}.png')
    for i in range(2): diamond(90 + i).save(f'{OUT}/mach_diamond_{i}.png')
    for i in range(2): ring(95 + i).save(f'{OUT}/vapor_ring_{i}.png')
    names = [f'big_smoke_{i}' for i in range(6)] + [f'trail_puff_{i}' for i in range(4)] + [f'fireball_{i}' for i in range(4)] + \
            [f'big_flame_{i}' for i in range(2)] + ['spark_0', 'ash_0', 'splash_0', 'far_glow_0']
    sheet = Image.new('RGBA', (96 * 10, 96 * 2), (70, 90, 120, 255))
    for k, nm in enumerate(names):
        sheet.alpha_composite(Image.open(f'{OUT}/{nm}.png').resize((96, 96), Image.NEAREST), ((k % 10) * 96, (k // 10) * 96))
    sheet.save('/home/claude/work/ptex.png')
