"""Flat-shaded software preview of a GeckoLib geo.json (same transforms as GeckoLib, game frame)."""
import json, math, sys
import numpy as np
from PIL import Image, ImageDraw

def Rxyz(r):  # r in game radians (x, y, z); matrix Rz*Ry*Rx
    a, b, c = r
    ca, sa, cb, sb, cc, sc = math.cos(a), math.sin(a), math.cos(b), math.sin(b), math.cos(c), math.sin(c)
    Rx = np.array([[1, 0, 0], [0, ca, -sa], [0, sa, ca]])
    Ry = np.array([[cb, 0, sb], [0, 1, 0], [-sb, 0, cb]])
    Rz = np.array([[cc, -sc, 0], [sc, cc, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx

def load(path, tex, overrides=None):
    d = json.load(open(path))['minecraft:geometry'][0]
    img = np.asarray(Image.open(tex).convert('RGBA'), float) / 255
    bones = {b['name']: b for b in d['bones']}
    overrides = overrides or {}
    def bone_mat(name):
        b = bones[name]
        p = np.array([-b['pivot'][0], b['pivot'][1], b['pivot'][2]])
        r = b.get('rotation', [0, 0, 0])
        rot = [math.radians(-r[0]), math.radians(-r[1]), math.radians(r[2])]
        o = overrides.get(name, (0, 0, 0))
        rot = [rot[0] + o[0], rot[1] + o[1], rot[2] + o[2]]
        M = np.eye(4); T1 = np.eye(4); T1[:3, 3] = p; T2 = np.eye(4); T2[:3, 3] = -p
        Rm = np.eye(4); Rm[:3, :3] = Rxyz(rot)
        local = T1 @ Rm @ T2
        if 'parent' in b:
            return bone_mat(b['parent']) @ local
        return local
    faces = []
    for name, b in bones.items():
        BM = bone_mat(name)
        for c in b['cubes']:
            s = np.array(c['size']); o = np.array(c['origin'])
            og = np.array([-(o[0] + s[0]), o[1], o[2]])
            corners = {}
            for ix in (0, 1):
                for iy in (0, 1):
                    for iz in (0, 1):
                        corners[(ix, iy, iz)] = og + s * np.array([ix, iy, iz])
            CM = np.eye(4)
            if 'rotation' in c:
                p = np.array([-c['pivot'][0], c['pivot'][1], c['pivot'][2]])
                r = c['rotation']
                rot = [math.radians(-r[0]), math.radians(-r[1]), math.radians(r[2])]
                T1 = np.eye(4); T1[:3, 3] = p; T2 = np.eye(4); T2[:3, 3] = -p
                Rm = np.eye(4); Rm[:3, :3] = Rxyz(rot)
                CM = T1 @ Rm @ T2
            F = BM @ CM
            P = {k: (F @ np.append(v, 1))[:3] for k, v in corners.items()}
            fdefs = {'north': [(0,0,0),(1,0,0),(1,1,0),(0,1,0)], 'south': [(0,0,1),(1,0,1),(1,1,1),(0,1,1)],
                     'west': [(0,0,0),(0,0,1),(0,1,1),(0,1,0)], 'east': [(1,0,0),(1,0,1),(1,1,1),(1,1,0)],
                     'down': [(0,0,0),(1,0,0),(1,0,1),(0,0,1)], 'up': [(0,1,0),(1,1,0),(1,1,1),(0,1,1)]}
            for f, ks in fdefs.items():
                if f not in c['uv']:
                    continue
                u = c['uv'][f]; (ux, uy), (uw, uh) = u['uv'], u['uv_size']
                reg = img[int(uy):int(uy + max(1, uh)), int(ux):int(ux + max(1, uw))]
                if reg.size == 0:
                    continue
                col = reg[..., :3].reshape(-1, 3).mean(0); a = reg[..., 3].mean()
                faces.append(([P[k] for k in ks], col, a))
    return faces

def render(faces, view=(0.6, 0.5), S=8, size=(700, 500), bg=(110, 140, 175)):
    yaw, pitch = view
    R = Rxyz((pitch, yaw, 0))
    img = Image.new('RGB', size, bg); d = ImageDraw.Draw(img, 'RGBA')
    L = np.array([0.4, 0.8, 0.5]); L /= np.linalg.norm(L)
    items = []
    for pts, col, a in faces:
        Q = [R @ p for p in pts]
        n = np.cross(Q[1] - Q[0], Q[2] - Q[0]); nl = np.linalg.norm(n)
        if nl < 1e-9: continue
        n /= nl
        z = np.mean([q[2] for q in Q])
        sh = 0.45 + 0.6 * abs(np.dot(n, L))
        items.append((z, Q, col * sh, a))
    items.sort(key=lambda t: t[0])
    cx, cy = size[0] / 2, size[1] * 0.62
    for z, Q, col, a in items:
        poly = [(cx + q[0] * S / 16 * 16 / 16 * 1.0 * 1, cy - q[1] * S / 16 * 16 / 16) for q in Q]
        poly = [(cx - q[0] * S / 2, cy - q[1] * S / 2) for q in Q]
        c = tuple(int(min(255, v * 255)) for v in col) + (int(max(60, a * 255)),)
        d.polygon(poly, fill=c)
    return img

if __name__ == '__main__':
    geo, tex, out = sys.argv[1:4]
    S = float(sys.argv[4]) if len(sys.argv) > 4 else 8
    faces = load(geo, tex)
    ims = [render(faces, v, S) for v in [(0.7, 0.35), (2.6, 0.3), (math.pi / 2, 0.0)]]
    W = sum(i.size[0] for i in ims); Hh = ims[0].size[1]
    o = Image.new('RGB', (W, Hh)); x = 0
    for i in ims: o.paste(i, (x, 0)); x += i.size[0]
    o.save(out)
