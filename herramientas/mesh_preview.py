"""Software preview of the smooth missile mesh (same math as MissileMesh.java) to check skins and UVs."""
import sys, re, math
import numpy as np
from PIL import Image
sys.path.insert(0, '/home/claude/work/tools')
import missiles as MS
ROOT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/textures/'

def render(m, yaw_deg=30, S=6):
    pts = MS.profile_points(m)
    ys = np.array([p[0] for p in pts]); rs = np.array([p[1] for p in pts])
    skin = np.asarray(Image.open(ROOT + f'entity/missile/{m.name}.png').convert('RGB'), float) / 255
    th, tw = skin.shape[:2]
    L = m.segments * 16
    noz = max([y1 for (y0, y1, r0, r1, k) in m.sections if k == 'nozzle'] + [0])
    nside = np.asarray(Image.open(ROOT + 'block/missile/nozzle_side.png').convert('RGB'), float) / 255
    W = int(40 * S); Hh = int((m.length + 4) * S)
    img = np.ones((Hh, W, 3)) * np.array([0.42, 0.55, 0.72]); zb = np.full((Hh, W), -1e9)
    yaw = math.radians(yaw_deg)
    light = np.array([0.4, 0.7, 0.6]); light /= np.linalg.norm(light)
    Y = np.arange(0, m.length, 0.08)
    R = np.interp(Y, ys, rs)
    dR = np.gradient(R, Y)
    TH = np.linspace(-math.pi / 4, -math.pi / 4 + 2 * math.pi, 900, endpoint=False)
    YY, TT = np.meshgrid(Y, TH, indexing='ij')
    RR = np.repeat(R[:, None], len(TH), 1); DR = np.repeat(dR[:, None], len(TH), 1)
    x = RR * np.cos(TT); z = RR * np.sin(TT)
    n = np.stack([np.cos(TT), -DR, np.sin(TT)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True)
    u = 1 - (TT - TH[0]) / (2 * math.pi)
    v = 1 - YY / L
    tex = skin[np.clip((v * th).astype(int), 0, th - 1), np.clip((u * tw).astype(int), 0, tw - 1)]
    nz_mask = YY < noz
    if noz > 0:
        vn = 1 - YY / noz
        tn = nside[np.clip((vn * nside.shape[0]).astype(int), 0, nside.shape[0] - 1), np.clip((u * nside.shape[1]).astype(int), 0, nside.shape[1] - 1)]
        tex = np.where(nz_mask[..., None], tn, tex)
    # rotate around Y by yaw, view from +Z
    xr = x * math.cos(yaw) - z * math.sin(yaw); zr = x * math.sin(yaw) + z * math.cos(yaw)
    nx = n[..., 0] * math.cos(yaw) - n[..., 2] * math.sin(yaw); nzr = n[..., 0] * math.sin(yaw) + n[..., 2] * math.cos(yaw)
    nn = np.stack([nx, n[..., 1], nzr], -1)
    shade = 0.45 + 0.6 * np.clip((nn * light).sum(-1), 0, 1)
    col = tex * shade[..., None]
    px = (W / 2 + xr * S).astype(int); py = (Hh - 2 * S - YY * S).astype(int)
    ok = (px >= 0) & (px < W) & (py >= 0) & (py < Hh) & (nzr > -0.05)
    for a, b, zz, c in zip(px[ok], py[ok], zr[ok], col[ok]):
        if zz > zb[b, a]:
            zb[b, a] = zz; img[b, a] = c
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))

if __name__ == '__main__':
    ms = {m.name: m for m in MS.missiles()}
    names = sys.argv[1:] or ['striker', 'tempest', 'supersonic', 'tactical', 'cruise']
    ims = [render(ms[nm], yaw) for nm in names for yaw in (0, 90)]
    Hm = max(i.size[1] for i in ims)
    out = Image.new('RGB', (sum(i.size[0] for i in ims), Hm), (30, 30, 34)); x = 0
    for i in ims:
        out.paste(i, (x, Hm - i.size[1])); x += i.size[0]
    out.save('/home/claude/work/mesh_prev.png'); print(out.size)
