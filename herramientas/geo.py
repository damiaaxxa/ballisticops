"""Tiny builder for GeckoLib (.geo.json, Bedrock 1.12 format) models with a generated texture atlas.

Coordinates are given in GAME space (units of 1/16 block): +Y up, the model's front is -Z.
They are converted to the Bedrock/Blockbench convention GeckoLib expects (x mirrored, x/y rotations negated).
Every cube face gets per-face UVs pointing into a 'material' swatch of the atlas, so long fuselage planks,
wings and panels all get a realistic painted/metal surface instead of box-UV stretching.
"""
import json, math, os
import numpy as np
from PIL import Image


def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


class Material:
    def __init__(self, name, region, density=4.0):
        self.name = name
        self.region = region      # (x, y, w, h) in the atlas
        self.density = density    # texture pixels per model unit


class Atlas:
    def __init__(self, w=1024, h=1024, cell=128):
        self.w, self.h, self.cell = w, h, cell
        self.img = np.zeros((h, w, 4))
        self.free = [(x, y) for y in range(0, h, cell) for x in range(0, w, cell)]
        self.mats = {}

    def add(self, name, rgba, cells=(1, 1), density=4.0):
        """rgba: float array (cell*cy, cell*cx, 4). Reserves a block of cells."""
        cx, cy = cells
        for (x, y) in list(self.free):
            need = [(x + i * self.cell, y + j * self.cell) for i in range(cx) for j in range(cy)]
            if all(n in self.free for n in need):
                for n in need:
                    self.free.remove(n)
                h, w = rgba.shape[:2]
                self.img[y:y + h, x:x + w] = rgba
                m = Material(name, (x, y, w, h), density)
                self.mats[name] = m
                return m
        raise RuntimeError('atlas full')

    def save(self, path):
        Image.fromarray((np.clip(self.img, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGBA').save(path, optimize=True)


class Geo:
    def __init__(self, ident, atlas, seed=1):
        self.ident = ident
        self.atlas = atlas
        self.bones = []
        self.index = {}
        self.rng = np.random.default_rng(seed)

    def bone(self, name, parent=None, pivot=(0, 0, 0), rotation=None):
        b = {'name': name, 'pivot': [-pivot[0], pivot[1], pivot[2]], 'cubes': []}
        if parent:
            b['parent'] = parent
        if rotation:
            # radians in, degrees out (x/y negated for the Bedrock convention)
            b['rotation'] = [round(-math.degrees(rotation[0]), 4), round(-math.degrees(rotation[1]), 4), round(math.degrees(rotation[2]), 4)]
        self.bones.append(b)
        self.index[name] = b
        return name

    def _uv(self, mat, fw, fh, flip=False):
        m = self.atlas.mats[mat] if isinstance(mat, str) else mat
        x, y, w, h = m.region
        uw = min(w - 1, max(1.0, abs(fw) * m.density))
        uh = min(h - 1, max(1.0, abs(fh) * m.density))
        ox = x + self.rng.uniform(0, max(0, w - uw - 1))
        oy = y + self.rng.uniform(0, max(0, h - uh - 1))
        return {'uv': [round(ox, 2), round(oy, 2)], 'uv_size': [round(uw, 2), round(uh, 2)]}

    def cube(self, bone, center, size, mat, rot=None, pivot=None, faces=None, inflate=0.0, fixed_uv=None):
        """center/size in game units; rot = (rx, ry, rz) radians applied as Rz*Ry*Rx about pivot (game frame).
        mat: material name or dict face->material. faces: subset of faces to keep."""
        sx, sy, sz = size
        origin_g = (center[0] - sx / 2, center[1] - sy / 2, center[2] - sz / 2)
        c = {'origin': [round(-(origin_g[0] + sx), 4), round(origin_g[1], 4), round(origin_g[2], 4)],
             'size': [round(sx, 4), round(sy, 4), round(sz, 4)]}
        if rot is not None and any(abs(a) > 1e-6 for a in rot):
            p = pivot if pivot is not None else center
            c['pivot'] = [round(-p[0], 4), round(p[1], 4), round(p[2], 4)]
            c['rotation'] = [round(-math.degrees(rot[0]), 4), round(-math.degrees(rot[1]), 4), round(math.degrees(rot[2]), 4)]
        if inflate:
            c['inflate'] = inflate
        dims = {'north': (sx, sy), 'south': (sx, sy), 'east': (sz, sy), 'west': (sz, sy), 'up': (sx, sz), 'down': (sx, sz)}
        uv = {}
        for f, (fw, fh) in dims.items():
            if faces is not None and f not in faces:
                continue
            m = mat[f] if isinstance(mat, dict) else mat
            if m is None:
                continue
            if fixed_uv and f in fixed_uv:
                uv[f] = fixed_uv[f]
            else:
                uv[f] = self._uv(m, fw, fh)
        c['uv'] = uv
        self.index[bone]['cubes'].append(c)
        return c

    def oriented(self, bone, center, size, mat, R, faces=None, fixed_uv=None):
        """Cube whose final orientation is the rotation matrix R (game frame), rotating about its own centre."""
        # decompose R = Rz(c) * Ry(b) * Rx(a)
        b = -math.asin(max(-1.0, min(1.0, R[2, 0])))
        if abs(math.cos(b)) > 1e-6:
            a = math.atan2(R[2, 1], R[2, 2])
            cz = math.atan2(R[1, 0], R[0, 0])
        else:
            a = math.atan2(-R[1, 2], R[1, 1])
            cz = 0.0
        return self.cube(bone, center, size, mat, rot=(a, b, cz), pivot=center, faces=faces, fixed_uv=fixed_uv)

    # ------------------------------------------------------------------ shapes

    def revolve(self, bone, profile, mat, axis='z', center=(0, 0), n=16, thick=0.7, squash=1.0, overlap=1.1,
                start=0.0, arc=2 * math.pi, mat_fn=None):
        """Round body made of planks around an axis. profile: [(t, r)] along the axis (game units).
        axis 'z': along Z through (x=center[0], y=center[1]), angle 0 = +Y (top), squash = x/y radius ratio.
        axis 'y': along Y through (x=center[0], z=center[1]). axis 'x': along X through (y=center[0], z=center[1])."""
        if axis == 'z':
            A = np.array([0, 0, 1.0]); U = np.array([0, 1.0, 0]); V = np.array([-1.0, 0, 0])
            base = lambda t: np.array([center[0], center[1], t])
        elif axis == 'y':
            A = np.array([0, 1.0, 0]); U = np.array([1.0, 0, 0]); V = np.array([0, 0, 1.0])
            base = lambda t: np.array([center[0], t, center[1]])
        else:
            A = np.array([1.0, 0, 0]); U = np.array([0, 1.0, 0]); V = np.array([0, 0, 1.0])
            base = lambda t: np.array([t, center[0], center[1]])
        for i in range(len(profile) - 1):
            t0, r0 = profile[i]
            t1, r1 = profile[i + 1]
            if r0 < 0.05 and r1 < 0.05:
                continue
            dt, dr = t1 - t0, r1 - r0
            L = math.hypot(dt, dr)
            if L < 1e-3:
                continue
            rm = (r0 + r1) / 2
            tm = (t0 + t1) / 2
            for k in range(n):
                th = start + arc * (k + 0.5) / n
                m = mat_fn(i, k, th, tm) if mat_fn else mat
                if m is None:
                    continue
                # point on the (possibly squashed) section and its outward normal
                sq_u, sq_v = 1.0, squash
                radial = U * math.cos(th) + V * math.sin(th) * sq_v
                out = U * math.cos(th) + V * math.sin(th) / sq_v
                out /= np.linalg.norm(out)
                pos = base(tm) + radial * (rm - thick / 2)
                slope = dr / dt if abs(dt) > 1e-6 else 0.0
                ldir = A * (1.0 if dt >= 0 else -1.0) * abs(dt) + out * dr
                ldir /= np.linalg.norm(ldir)
                nrm = out - ldir * np.dot(out, ldir)
                nrm /= np.linalg.norm(nrm)
                side = np.cross(nrm, ldir)
                R = np.column_stack([side, nrm, ldir])
                w = 2 * max(rm, 0.3) * math.tan(arc / n / 2) * overlap * np.linalg.norm(U * 0 + V * math.cos(th) * sq_v - U * math.sin(th))
                self.oriented(bone, tuple(pos), (max(0.2, w), thick, L + 0.12), m, R)

    def disc(self, bone, center, r, mat, n=12, thick=0.5, axis='z'):
        """Flat round plate (a stack of rotated slabs) facing along an axis."""
        for k in range(n // 2):
            a = math.pi * k / (n // 2)
            w = 2 * r * math.tan(math.pi / n) * 1.05
            if axis == 'z':
                R = rz(a)
                self.oriented(bone, center, (w, 2 * r, thick), mat, R)
            elif axis == 'y':
                R = ry(a)
                self.oriented(bone, center, (w, thick, 2 * r), mat, R)
            else:
                R = rx(a)
                self.oriented(bone, center, (thick, w, 2 * r), mat, R)

    def save(self, path, tex_w, tex_h, bounds=(4, 3)):
        d = {'format_version': '1.12.0', 'minecraft:geometry': [{
            'description': {'identifier': 'geometry.' + self.ident, 'texture_width': tex_w, 'texture_height': tex_h,
                            'visible_bounds_width': bounds[0], 'visible_bounds_height': bounds[1], 'visible_bounds_offset': [0, bounds[1] / 2, 0]},
            'bones': self.bones}]}
        os.makedirs(os.path.dirname(path), exist_ok=True)
        json.dump(d, open(path, 'w'), separators=(',', ':'))
        return sum(len(b['cubes']) for b in self.bones)


def empty_animation(path, names=('idle',)):
    d = {'format_version': '1.8.0', 'animations': {n: {'loop': True, 'animation_length': 1.0, 'bones': {}} for n in names}}
    os.makedirs(os.path.dirname(path), exist_ok=True)
    json.dump(d, open(path, 'w'), indent=1)
