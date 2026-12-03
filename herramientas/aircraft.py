"""0.5: WWII bombers (GeckoLib models + shared texture atlas).

Game frame, units of 1/16 block: +Y up, nose toward -Z, model y = 0 is the ground under the main wheels
(level-flight attitude; taildraggers are pitched up on the ground by the renderer).
"""
import math, sys
import numpy as np
sys.path.insert(0, '/home/claude/work/tools')
from geo import Geo, Atlas, empty_animation, rx, ry, rz
import geo_mats as M

ROOT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
C = 128
OD = (84, 88, 58)
GREY = (138, 142, 140)


def atlas():
    at = Atlas(1024, 1024, C)
    c = lambda fn, *a, **k: fn((C, C), *a, **k)
    at.add('od', c(M.paint, OD, 1, panels=32), density=4)
    at.add('od2', c(M.paint, (78, 82, 54), 2, panels=24), density=4)
    at.add('grey', c(M.paint, GREY, 3, panels=32), density=4)
    at.add('black', c(M.paint, (34, 34, 34), 4, panels=0, wear=0.1), density=4)
    at.add('frame', c(M.paint, (56, 60, 42), 5, panels=0, wear=0.15), density=4)
    at.add('glass', c(M.glass, 6), density=2)
    at.add('interior', c(M.paint, (96, 112, 64), 7, panels=16, wear=0.3), density=4)
    at.add('seat', c(M.solid, (96, 62, 40), 8, 0.06), density=4)
    at.add('rubber', c(M.rubber, 9), density=4)
    at.add('hub', c(M.metal, (150, 152, 150), 10), density=4)
    at.add('metal', c(M.metal, (122, 126, 130), 11), density=4)
    at.add('gun', c(M.metal, (46, 48, 50), 12), density=4)
    at.add('engine', c(M.metal, (64, 64, 62), 13), density=4)
    at.add('exhaust', c(M.solid, (92, 64, 44), 14, 0.12), density=4)
    at.add('blade', c(M.prop_blade, 15), density=2)
    at.add('disc', c(M.prop_disc, 16), density=1)
    at.add('star', c(M.star_insignia, 17), density=1)
    at.add('red', c(M.lamp, (230, 50, 40), True), density=8)
    at.add('green', c(M.lamp, (60, 220, 90), True), density=8)
    at.add('bomb', c(M.paint, (70, 76, 50), 18, panels=0, wear=0.2), density=4)
    at.add('yellow', c(M.paint, (214, 172, 40), 19, panels=0, wear=0.2), density=4)
    at.add('panel', M.instrument_panel((C, 2 * C), 20), cells=(2, 1), density=1)
    at.add('wood', c(M.solid, (120, 90, 60), 21, 0.08), density=4)
    # 0.6 fighters
    at.add('raf', c(M.paint, (64, 74, 50), 22, panels=32), density=4)
    at.add('sky', c(M.paint, (176, 186, 168), 23, panels=32), density=4)
    at.add('silver', c(M.paint, (176, 180, 184), 24, panels=40, wear=0.12), density=4)
    at.add('nose_red', c(M.paint, (176, 40, 34), 25, panels=0, wear=0.15), density=4)
    at.add('roundel', c(roundel, 26), density=1)
    return at


def roundel(size, seed):
    """RAF type C1 roundel: yellow ring, blue, white, red centre."""
    from PIL import Image, ImageDraw
    import hdtex as H
    h, w = size
    S = 4
    im = Image.new('RGBA', (w * S, h * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    cx, cy = w * S / 2, h * S / 2
    for frac, col in [(0.48, (214, 178, 44)), (0.43, (34, 52, 110)), (0.27, (232, 232, 226)), (0.18, (176, 36, 34))]:
        R = w * S * frac
        d.ellipse([cx - R, cy - R, cx + R, cy + R], fill=col + (255,))
    im = im.resize((w, h), Image.LANCZOS)
    arr = np.asarray(im, float) / 255.0
    rgb = arr[..., :3] * H.grain(h, w, seed, 0.03)[..., None]
    return np.dstack([rgb, arr[..., 3]])


def full_uv(at, name, faces=('north', 'south')):
    x, y, w, h = at.mats[name].region
    return {f: {'uv': [x + 0.5, y + 0.5], 'uv_size': [w - 1, h - 1]} for f in faces}


class Plane:
    def __init__(self, name, at, k, seed=1, paint='od', belly='grey', cowl='od2', insignia='star'):
        self.paint, self.belly, self.cowl, self.insignia = paint, belly, cowl, insignia
        self.g = Geo(name, at, seed)
        self.at = at
        self.k = k          # model units per metre
        self.name = name
        self.root = self.g.bone('root', pivot=(0, 0, 0))

    def u(self, m):
        return m * self.k

    # ---------------------------------------------------------------- fuselage

    def fuselage(self, prof, cy, squash=0.9, n=16, step=0.55, cut=(), top_mat=None):
        top_mat = top_mat or self.paint
        """prof: [(z_m, r_m)] nose->tail (r = half height). cut: [(z0_m, z1_m, half_angle_deg)] openings on top."""
        zs = [p[0] for p in prof]
        pts = []
        z = zs[0]
        while z < zs[-1] - 1e-6:
            pts.append(z)
            z += step
        pts.append(zs[-1])
        for (z0, z1, a) in cut:
            pts += [z0, z1]
        pts = sorted(set(round(p, 4) for p in pts))
        R = lambda zz: float(np.interp(zz, zs, [p[1] for p in prof]))
        profile = [(self.u(zz), self.u(R(zz))) for zz in pts]
        self.fus_r = R
        self.fus_cy = cy
        self.squash = squash

        def mat_fn(i, k, th, tm):
            zm = tm / self.k
            a = math.degrees(min(th, 2 * math.pi - th))
            for (z0, z1, half) in cut:
                if z0 <= zm <= z1 and a < half:
                    return None
            c = math.cos(th)
            if c < -0.35:
                return self.belly
            return top_mat
        self.g.revolve(self.root, profile, 'od', axis='z', center=(0, self.u(cy)), n=n, thick=0.8, squash=squash,
                       overlap=1.12, mat_fn=mat_fn)

    def canopy(self, z0, z1, height, width_frac=0.82, frames=4, cy_off=0.0, mat='glass'):
        """Glass greenhouse over an opening, with frame ribs."""
        g = self.g
        n = 14
        zs = np.linspace(z0, z1, 12)
        zc = (z0 + z1) / 2
        L = (z1 - z0) / 2
        prof = []
        for z in zs:
            f = max(0.0, 1 - ((z - zc) / L) ** 6) ** 0.5
            prof.append((self.u(z), self.u(self.fus_r(z) * width_frac * max(0.25, f) * height)))
        top = self.fus_cy + self.fus_r(zc) * 0.55 + cy_off
        arc = math.radians(200)
        g.revolve(self.root, prof, mat, axis='z', center=(0, self.u(top)), n=n, thick=0.4, squash=1.0 / max(0.3, height),
                  start=-arc / 2, arc=arc, overlap=1.05)
        for fz in np.linspace(z0 + 0.15, z1 - 0.15, frames):
            r = self.fus_r(fz) * width_frac * height
            g.revolve(self.root, [(self.u(fz - 0.04), self.u(r) + 0.3), (self.u(fz + 0.04), self.u(r) + 0.3)], 'frame', axis='z',
                      center=(0, self.u(top)), n=n, thick=0.7, squash=1.0 / max(0.3, height), start=-arc / 2, arc=arc)

    def interior(self, seats, panel_z, floor_y, panel_w, yoke=False):
        g, u = self.g, self.u
        zc = sum(s[1] for s in seats) / len(seats)
        g.cube(self.root, (0, u(floor_y), u(zc)), (u(panel_w), 0.8, u(1.8 * len(set(s[1] for s in seats)))), 'interior')
        for (x, z) in seats:
            g.cube(self.root, (u(x), u(floor_y + 0.3), u(z + 0.05)), (u(0.5), u(0.12), u(0.5)), 'seat')
            g.cube(self.root, (u(x), u(floor_y + 0.65), u(z + 0.32)), (u(0.5), u(0.7), u(0.1)), 'seat')
            if yoke:
                g.cube(self.root, (u(x), u(floor_y + 0.55), u(z - 0.55)), (u(0.06), u(0.5), u(0.06)), 'black')
                g.cube(self.root, (u(x), u(floor_y + 0.82), u(z - 0.58)), (u(0.34), u(0.06), u(0.06)), 'black')
            else:
                g.cube(self.root, (u(x), u(floor_y + 0.45), u(z - 0.45)), (u(0.05), u(0.5), u(0.05)), 'black')
        # instrument panel facing the crew (gauges on the +Z face) with an anti-glare top
        py = self.fus_cy + 0.05
        uv = full_uv(self.at, 'panel', ('south',))
        g.cube(self.root, (0, u(py), u(panel_z)), (u(panel_w), u(0.45), u(0.08)),
               {'south': 'panel', 'north': 'black', 'east': 'black', 'west': 'black', 'up': 'black', 'down': 'black'}, fixed_uv=uv)
        g.cube(self.root, (0, u(py + 0.25), u(panel_z - 0.12)), (u(panel_w), u(0.05), u(0.3)), 'black')

    # ---------------------------------------------------------------- lifting surfaces

    def wing(self, side, le_root, c_root, c_tip, half_span, le_tip, dihedral, y_root, t_root, t_tip, root_x=0.0,
             aileron=(0.55, 0.95), n=12, bone=None, top=None, bottom=None, star=None, light=None, elevator=False):
        """One wing half (side = +1 or -1 along X). Box-built airfoil: leading edge, thick middle, thin trailing part."""
        g, u = self.g, self.u
        top = top or self.paint
        bottom = bottom or self.belly
        b = bone or self.root
        dih = math.radians(dihedral)
        mats = {'up': top, 'down': bottom, 'north': top, 'south': top, 'east': top, 'west': top}
        ail = None
        if aileron:
            s0 = aileron[0]
            xh = root_x + half_span * (aileron[0] + aileron[1]) / 2
            zh = lambda f: le_root + (le_tip - le_root) * f + (c_root + (c_tip - c_root) * f) * 0.72
            hz = zh((aileron[0] + aileron[1]) / 2)
            hy = y_root + math.tan(dih) * (xh - root_x)
            name = ('elev_' if elevator else 'aileron_') + ('r' if side > 0 else 'l')
            ail = g.bone(name, parent=b, pivot=(u(side * xh), u(hy), u(hz)))
        for i in range(n):
            f0, f1 = i / n, (i + 1) / n
            fm = (f0 + f1) / 2
            x0 = root_x + half_span * f0
            x1 = root_x + half_span * f1
            xm = (x0 + x1) / 2
            c = c_root + (c_tip - c_root) * fm
            le = le_root + (le_tip - le_root) * fm
            t = t_root + (t_tip - t_root) * fm
            y = y_root + math.tan(dih) * (xm - root_x)
            R = rz(side * dih)
            dx = (x1 - x0) / math.cos(dih) + 0.02
            parts = [(0.0, 0.1, 0.62), (0.1, 0.6, 1.0), (0.6, 0.72, 0.6), (0.72, 1.0, 0.38)]
            for (a, bb, tf) in parts:
                in_ail = ail is not None and a >= 0.72 and aileron[0] <= fm <= aileron[1]
                zc = le + c * (a + bb) / 2
                g.oriented(ail if in_ail else b, (u(side * xm), u(y), u(zc)), (u(dx), max(0.5, u(t * tf)), u(c * (bb - a)) + 0.05), mats, R)
        if star:
            fm = star
            xm = root_x + half_span * fm
            c = c_root + (c_tip - c_root) * fm
            le = le_root + (le_tip - le_root) * fm
            y = y_root + math.tan(dih) * (xm - root_x)
            t = t_root + (t_tip - t_root) * fm
            s = min(c * 0.8, half_span * 0.22)
            face = 'up' if side < 0 else 'down'
            yy = y + (t / 2 + 0.012) * (1 if face == 'up' else -1)
            g.oriented(b, (u(side * xm), u(yy), u(le + c * 0.45)), (u(s), 0.12, u(s)), {face: self.insignia}, rz(side * dih),
                       faces=(face,), fixed_uv=full_uv(self.at, self.insignia, (face,)))
        if light:
            xm = root_x + half_span
            y = y_root + math.tan(dih) * half_span
            g.cube(b, (u(side * (xm + 0.04)), u(y), u(le_tip + c_tip * 0.25)), (1.2, 1.0, 1.6), light)

    def fin(self, z_le_root, c_root, c_tip, height, z_le_tip, y_root, t, rudder=0.62, n=8):
        g, u = self.g, self.u
        hz = z_le_root + c_root * rudder
        rud = g.bone('rudder', parent=self.root, pivot=(0, u(y_root), u(hz)))
        for i in range(n):
            f = (i + 0.5) / n
            y = y_root + height * f
            c = c_root + (c_tip - c_root) * f
            le = z_le_root + (z_le_tip - z_le_root) * f
            h = height / n + 0.01
            for (a, b, tf) in [(0.0, 0.12, 0.6), (0.12, 0.62, 1.0), (0.62, 1.0, 0.45)]:
                bone = rud if a >= 0.62 else self.root
                g.cube(bone, (0, u(y), u(le + c * (a + b) / 2)), (max(0.5, u(t * tf)), u(h), u(c * (b - a)) + 0.05), self.paint)

    # ---------------------------------------------------------------- engines and props

    def nacelle(self, x, y, z0, r, length, cowl='od2'):
        g, u = self.g, self.u
        prof = [(z0, r * 0.92), (z0 + 0.25, r), (z0 + length * 0.45, r * 0.98), (z0 + length * 0.8, r * 0.7), (z0 + length, r * 0.3)]
        g.revolve(self.root, [(u(z), u(rr)) for (z, rr) in prof], 'od', axis='z', center=(u(x), u(y)), n=14, thick=0.8,
                  mat_fn=lambda i, k, th, tm: cowl if tm / self.k < z0 + 0.6 else ('grey' if math.cos(th) < -0.4 else 'od'))
        self.engine_face(x, y, z0 + 0.12, r * 0.85)

    def engine_face(self, x, y, z, r):
        """Radial engine behind the cowling ring: dark crankcase and nine cylinders."""
        g, u = self.g, self.u
        g.disc(self.root, (u(x), u(y), u(z + 0.08)), u(r), 'engine', n=12, thick=0.8, axis='z')
        for k in range(9):
            a = k * 2 * math.pi / 9
            cx, cyy = x + math.cos(a) * r * 0.6, y + math.sin(a) * r * 0.6
            g.oriented(self.root, (u(cx), u(cyy), u(z)), (u(r * 0.22), u(r * 0.55), u(0.12)), 'metal', rz(a - math.pi / 2))
        g.disc(self.root, (u(x), u(y), u(z - 0.05)), u(r * 0.28), 'metal', n=10, thick=1.0, axis='z')

    def propeller(self, idx, x, y, z, radius, blades=3, spinner=0.22, spinner_mat=None):
        spinner_mat = spinner_mat or self.cowl
        g, u = self.g, self.u
        b = g.bone('prop_%d' % idx, parent=self.root, pivot=(u(x), u(y), u(z)))
        for k in range(blades):
            a = k * 2 * math.pi / blades
            rm = (radius + spinner * 0.6) / 2
            R = rz(a) @ ry(math.radians(22))
            pos = (u(x) - math.sin(a) * u(rm), u(y) + math.cos(a) * u(rm), u(z))
            g.oriented(b, pos, (u(0.22), u(radius - spinner * 0.6), u(0.05)), 'blade', R)
        g.revolve(b, [(u(z - 0.45), 0.2), (u(z - 0.25), u(spinner * 0.7)), (u(z + 0.05), u(spinner))], spinner_mat, axis='z',
                  center=(u(x), u(y)), n=10, thick=0.8)
        blur = g.bone('blur_%d' % idx, parent=self.root, pivot=(u(x), u(y), u(z)))
        d = u(radius) * 2
        g.cube(blur, (u(x), u(y), u(z - 0.02)), (d, d, 0.1), 'disc', faces=('north', 'south'), fixed_uv=full_uv(self.at, 'disc'))

    def exhausts(self, x, y, z, r, side_list=(-1, 1)):
        for s in side_list:
            for j in range(3):
                self.g.cube(self.root, (self.u(x + s * r * 0.95), self.u(y - 0.15 + j * 0.12), self.u(z + j * 0.1)),
                            (self.u(0.1), self.u(0.07), self.u(0.3)), 'exhaust')

    # ---------------------------------------------------------------- landing gear

    def wheel(self, bone, x, y, z, r, w):
        u = self.u
        self.g.revolve(bone, [(u(x - w / 2), u(r * 0.75)), (u(x - w / 2 + 0.02), u(r)), (u(x + w / 2 - 0.02), u(r)), (u(x + w / 2), u(r * 0.75))],
                       'rubber', axis='x', center=(u(y), u(z)), n=14, thick=1.0)
        self.g.disc(bone, (u(x), u(y), u(z)), u(r * 0.62), 'hub', n=10, thick=u(w) * 0.9, axis='x')

    def gear(self, name, x, z, top_y, wheel_r, wheel_w, bottom=0.0):
        g, u = self.g, self.u
        b = g.bone(name, parent=self.root, pivot=(u(x), u(top_y), u(z)))
        wy = bottom + wheel_r
        L = top_y - wy
        g.cube(b, (u(x), u(wy + L / 2), u(z)), (u(0.12), u(L), u(0.12)), 'metal')
        g.cube(b, (u(x + 0.08), u(wy + L * 0.65), u(z - 0.12)), (u(0.06), u(L * 0.6), u(0.06)), 'metal')
        self.wheel(b, x, wy, z, wheel_r, wheel_w)
        return b

    # ---------------------------------------------------------------- misc

    def star_side(self, z, size):
        for s in (-1, 1):
            r = self.fus_r(z) * self.squash
            face = 'east' if s > 0 else 'west'
            self.g.cube(self.root, (self.u(s * (r + 0.015)), self.u(self.fus_cy), self.u(z)), (0.12, self.u(size), self.u(size)),
                        {face: self.insignia}, faces=(face,), fixed_uv=full_uv(self.at, self.insignia, (face,)))

    def guns(self, bone, x, y, z, length, n=2, gap=0.18, pitch=0.0):
        for i in range(n):
            xx = x + (i - (n - 1) / 2) * gap
            self.g.oriented(bone, (self.u(xx), self.u(y), self.u(z - length / 2)), (self.u(0.06), self.u(0.06), self.u(length)), 'gun', rx(pitch))

    def bomb_body(self, bone, x, y, z, length, r):
        u = self.u
        prof = [(z - length / 2, 0.02), (z - length * 0.38, r * 0.8), (z - length * 0.25, r), (z + length * 0.2, r), (z + length * 0.42, r * 0.45)]
        self.g.revolve(bone, [(u(a), u(b)) for (a, b) in prof], 'bomb', axis='z', center=(u(x), u(y)), n=10, thick=0.8)
        self.g.revolve(bone, [(u(z - length * 0.2), u(r) + 0.05), (u(z - length * 0.14), u(r) + 0.05)], 'yellow', axis='z',
                       center=(u(x), u(y)), n=10, thick=0.6)
        for k in range(4):
            a = k * math.pi / 2 + math.pi / 4
            self.g.oriented(bone, (u(x) - math.sin(a) * u(r * 0.9), u(y) + math.cos(a) * u(r * 0.9), u(z + length * 0.42)),
                            (0.5, u(r * 1.2), u(length * 0.18)), 'bomb', rz(a))

    def save(self, bounds, zref=0.0):
        dz = self.u(zref)
        for b in self.g.bones:
            b['pivot'][2] = round(b['pivot'][2] - dz, 4)
            for c in b['cubes']:
                c['origin'][2] = round(c['origin'][2] - dz, 4)
                if 'pivot' in c:
                    c['pivot'][2] = round(c['pivot'][2] - dz, 4)
        n = self.g.save(ROOT + '/geckolib/models/entity/%s.geo.json' % self.name, 1024, 1024, bounds=bounds)
        print(self.name, 'cubes', n)


# ==================================================================== the three bombers

def dive_bomber(at):
    """Single-engine dive bomber in the style of the SBD Dauntless (two crew, bomb on a swinging yoke)."""
    p = Plane('plane_dive', at, 10, seed=31)
    cy = 1.55
    # z from the propeller plane (0) toward the tail
    prof = [(0.0, 0.62), (0.35, 0.68), (1.3, 0.7), (2.6, 0.7), (4.2, 0.66), (5.4, 0.58), (7.0, 0.42), (8.6, 0.26), (9.6, 0.14), (9.9, 0.08)]
    p.fuselage(prof, cy, squash=0.88, n=16, step=0.5, cut=[(2.7, 5.4, 55)])
    p.canopy(2.6, 5.5, height=0.85, width_frac=0.85, frames=5)
    p.interior([(0, 3.35), (0, 4.75)], panel_z=2.75, floor_y=cy - 0.3, panel_w=0.95)
    # rear gunner's twin guns
    gunb = p.g.bone('rear_guns', parent=p.root, pivot=(0, p.u(cy + 0.55), p.u(5.0)))
    p.guns(gunb, 0, cy + 0.55, 5.6, 1.0, pitch=math.radians(-8))
    p.engine_face(0, cy, 0.18, 0.6)
    p.g.revolve(p.root, [(p.u(-0.02), p.u(0.6)), (p.u(0.4), p.u(0.69))], 'od2', axis='z', center=(0, p.u(cy)), n=16, thick=0.9)
    p.exhausts(0, cy, 0.7, 0.68)
    p.propeller(1, 0, cy, -0.12, 1.6, blades=3, spinner=0.22)
    for s in (-1, 1):
        p.wing(s, root_x=0.5, le_root=1.6, c_root=3.0, c_tip=1.25, half_span=6.35, le_tip=2.6, dihedral=6.5, y_root=cy - 0.42,
               t_root=0.42, t_tip=0.14, aileron=(0.55, 0.95), star=0.78 if s < 0 else 0.78, light='red' if s < 0 else 'green')
        # perforated dive brakes (split flaps) along the inner trailing edge
        b = p.g.bone('brake_' + ('r' if s > 0 else 'l'), parent=p.root, pivot=(p.u(s * 1.9), p.u(cy - 0.4), p.u(4.1)))
        for i in range(4):
            x = s * (0.9 + i * 0.55)
            p.g.cube(b, (p.u(x), p.u(cy - 0.36), p.u(4.25)), (p.u(0.56), 0.6, p.u(0.38)), 'od2')
    for s in (-1, 1):
        p.wing(s, le_root=8.4, c_root=1.45, c_tip=0.8, half_span=2.25, le_tip=8.9, dihedral=0, y_root=cy + 0.08,
               t_root=0.16, t_tip=0.08, aileron=(0.05, 0.98), elevator=True, n=6)
    p.fin(8.2, 1.7, 0.85, 1.55, 9.1, cy + 0.1, 0.16)
    p.star_side(6.2, 0.75)
    # undercarriage (taildragger): main legs under the wing, small tail wheel
    for s in (-1, 1):
        p.gear('gear_' + ('r' if s > 0 else 'l'), s * 1.65, 2.25, cy - 0.45, 0.38, 0.2)
    gp = math.radians(11)
    tw_y = (9.0 - 2.25) * math.tan(gp)
    p.gear('gear_t', 0, 9.0, cy - 0.15, 0.14, 0.09, bottom=tw_y)
    # the 500 kg bomb on its swinging yoke under the belly
    yoke = p.g.bone('bomb_yoke', parent=p.root, pivot=(0, p.u(cy - 0.6), p.u(2.9)))
    p.bomb_body(yoke, 0, cy - 0.95, 3.05, 2.0, 0.24)
    for s in (-1, 1):
        p.g.oriented(yoke, (p.u(s * 0.22), p.u(cy - 0.75), p.u(2.7)), (0.6, p.u(0.45), 0.6), 'metal', rx(0.6))
    p.save(bounds=(10, 4), zref=2.25)
    return p


def medium_bomber(at):
    """Twin-engine medium bomber in the style of the B-25 Mitchell (glass nose, twin tails, tricycle gear)."""
    p = Plane('plane_medium', at, 9, seed=32)
    cy = 1.9
    prof = [(0.0, 0.2), (0.4, 0.55), (1.2, 0.78), (2.4, 0.86), (4.0, 0.88), (8.0, 0.84), (11.5, 0.68), (14.0, 0.45), (15.6, 0.3), (16.1, 0.2)]
    p.fuselage(prof, cy, squash=0.82, n=18, step=0.6, cut=[(2.5, 4.6, 52), (0.0, 1.3, 180)])
    # bombardier's glass nose and the cockpit greenhouse
    p.g.revolve(p.root, [(p.u(z), p.u(r)) for (z, r) in [(0.0, 0.18), (0.4, 0.55), (0.9, 0.72), (1.35, 0.8)]], 'glass', axis='z',
                center=(0, p.u(cy)), n=14, thick=0.5, squash=0.82)
    for fz in (0.45, 0.9, 1.3):
        r = float(np.interp(fz, [0, 0.4, 0.9, 1.35], [0.18, 0.55, 0.72, 0.8]))
        p.g.revolve(p.root, [(p.u(fz - 0.03), p.u(r) + 0.3), (p.u(fz + 0.03), p.u(r) + 0.3)], 'frame', axis='z', center=(0, p.u(cy)), n=14, thick=0.6, squash=0.82)
    p.canopy(2.4, 4.7, height=0.7, width_frac=0.8, frames=5)
    p.interior([(-0.38, 3.4), (0.38, 3.4), (0, 1.0)], panel_z=2.75, floor_y=cy - 0.45, panel_w=1.2, yoke=True)
    # dorsal turret behind the cockpit
    tur = p.g.bone('turret_top', parent=p.root, pivot=(0, p.u(cy + 0.8), p.u(7.2)))
    p.g.revolve(tur, [(p.u(cy + 0.75), p.u(0.55)), (p.u(cy + 1.05), p.u(0.5)), (p.u(cy + 1.3), p.u(0.3)), (p.u(cy + 1.38), 0.3)], 'glass',
                axis='y', center=(0, p.u(7.2)), n=12, thick=0.5)
    p.guns(tur, 0, cy + 1.05, 6.8, 1.2)
    # tail gun position
    p.guns(p.root, 0, cy + 0.1, 16.7, 0.9)
    for s in (-1, 1):
        p.wing(s, root_x=0.62, le_root=4.4, c_root=3.6, c_tip=1.5, half_span=10.3, le_tip=5.4, dihedral=4.0, y_root=cy + 0.35,
               t_root=0.55, t_tip=0.16, aileron=(0.6, 0.95), star=0.75, light='red' if s < 0 else 'green')
        x = s * 2.9
        p.nacelle(x, cy + 0.25, 3.1, 0.72, 4.2)
        p.exhausts(x, cy + 0.25, 3.7, 0.72)
        p.propeller(1 if s < 0 else 2, x, cy + 0.25, 2.95, 1.9, blades=3, spinner=0.25)
        p.gear('gear_' + ('r' if s > 0 else 'l'), x, 5.6, cy - 0.1, 0.55, 0.3)
    p.gear('gear_n', 0, 1.9, cy - 0.6, 0.38, 0.22)
    # horizontal tail with twin fins at the tips
    for s in (-1, 1):
        p.wing(s, le_root=14.1, c_root=1.8, c_tip=1.3, half_span=3.3, le_tip=14.4, dihedral=0, y_root=cy + 0.2,
               t_root=0.2, t_tip=0.12, aileron=(0.05, 0.92), elevator=True, n=6)
    for s in (-1, 1):
        g = p.g
        rud = g.bone('rudder_' + ('r' if s > 0 else 'l'), parent=p.root, pivot=(p.u(s * 3.3), p.u(cy + 0.2), p.u(15.3)))
        for i in range(6):
            f = (i + 0.5) / 6
            y = cy - 0.55 + 1.9 * f
            c = 1.7 - 0.5 * abs(f - 0.5) * 2
            for (a, b, tf, bone) in [(0, 0.15, 0.6, p.root), (0.15, 0.62, 1.0, p.root), (0.62, 1.0, 0.5, rud)]:
                g.cube(bone, (p.u(s * 3.35), p.u(y), p.u(14.2 + c * (a + b) / 2)), (p.u(0.14 * tf), p.u(1.9 / 6) + 0.05, p.u(c * (b - a))), 'od')
    p.star_side(10.0, 0.95)
    # bomb bay doors
    for s in (-1, 1):
        b = p.g.bone('door_' + ('r' if s > 0 else 'l'), parent=p.root, pivot=(p.u(s * 0.6), p.u(cy - 0.78), p.u(6.6)))
        p.g.cube(b, (p.u(s * 0.33), p.u(cy - 0.8), p.u(6.6)), (p.u(0.56), 0.6, p.u(2.8)), 'grey')
    p.save(bounds=(14, 5), zref=5.6)
    return p


def heavy_bomber(at):
    """Four-engine heavy bomber in the style of the B-17 Flying Fortress (turrets, waist guns, big bomb bay)."""
    p = Plane('plane_heavy', at, 8, seed=33)
    cy = 2.35
    prof = [(0.0, 0.25), (0.5, 0.7), (1.5, 0.95), (3.0, 1.05), (5.5, 1.12), (9.0, 1.12), (13.0, 0.98), (17.0, 0.7), (20.5, 0.42), (22.0, 0.3), (22.6, 0.22)]
    p.fuselage(prof, cy, squash=0.86, n=20, step=0.7, cut=[(3.2, 5.0, 48), (0.0, 1.4, 180)])
    p.g.revolve(p.root, [(p.u(z), p.u(r)) for (z, r) in [(0.0, 0.25), (0.5, 0.7), (1.0, 0.86), (1.45, 0.93)]], 'glass', axis='z',
                center=(0, p.u(cy)), n=16, thick=0.5, squash=0.86)
    for fz in (0.5, 1.0, 1.42):
        r = float(np.interp(fz, [0, 0.5, 1.0, 1.45], [0.25, 0.7, 0.86, 0.93]))
        p.g.revolve(p.root, [(p.u(fz - 0.03), p.u(r) + 0.3), (p.u(fz + 0.03), p.u(r) + 0.3)], 'frame', axis='z', center=(0, p.u(cy)), n=16, thick=0.6, squash=0.86)
    p.canopy(3.1, 5.1, height=0.6, width_frac=0.8, frames=5)
    p.interior([(-0.42, 4.1), (0.42, 4.1), (0, 1.1)], panel_z=3.35, floor_y=cy - 0.55, panel_w=1.4, yoke=True)
    # chin turret, top turret, ball turret, tail guns, waist guns
    chin = p.g.bone('turret_chin', parent=p.root, pivot=(0, p.u(cy - 0.75), p.u(0.9)))
    p.g.revolve(chin, [(p.u(cy - 1.05), p.u(0.15)), (p.u(cy - 0.95), p.u(0.4)), (p.u(cy - 0.75), p.u(0.42))], 'od2', axis='y', center=(0, p.u(0.9)), n=10, thick=0.8)
    p.guns(chin, 0, cy - 0.9, 0.5, 0.9)
    top = p.g.bone('turret_top', parent=p.root, pivot=(0, p.u(cy + 1.0), p.u(5.8)))
    p.g.revolve(top, [(p.u(cy + 0.95), p.u(0.62)), (p.u(cy + 1.25), p.u(0.56)), (p.u(cy + 1.5), p.u(0.34)), (p.u(cy + 1.6), 0.3)], 'glass',
                axis='y', center=(0, p.u(5.8)), n=12, thick=0.5)
    p.guns(top, 0, cy + 1.25, 5.3, 1.3)
    ball = p.g.bone('turret_ball', parent=p.root, pivot=(0, p.u(cy - 1.2), p.u(11.5)))
    sph = [(-0.55, 0.05), (-0.45, 0.33), (-0.25, 0.5), (0.0, 0.55), (0.25, 0.5), (0.45, 0.33), (0.55, 0.05)]
    p.g.revolve(ball, [(p.u(cy - 1.25 + a), p.u(b)) for (a, b) in sph], 'od2', axis='y', center=(0, p.u(11.5)), n=12, thick=0.7)
    p.guns(ball, 0, cy - 1.3, 11.0, 1.1, pitch=math.radians(10))
    p.guns(p.root, 0, cy + 0.05, 23.1, 1.0)
    for s in (-1, 1):
        p.g.cube(p.root, (p.u(s * 0.96), p.u(cy + 0.15), p.u(13.0)), (0.6, p.u(0.5), p.u(1.1)), 'black')
        p.g.oriented(p.root, (p.u(s * 1.25), p.u(cy + 0.1), p.u(12.9)), (p.u(0.06), p.u(0.06), p.u(1.0)), 'gun', ry(s * 1.2))
    for s in (-1, 1):
        p.wing(s, root_x=0.85, le_root=5.3, c_root=5.6, c_tip=2.2, half_span=15.8, le_tip=7.8, dihedral=4.5, y_root=cy - 0.35,
               t_root=0.8, t_tip=0.22, aileron=(0.62, 0.95), star=0.72, light='red' if s < 0 else 'green')
        for j, (xx, rr) in enumerate([(3.4, 0.7), (6.6, 0.68)]):
            x = s * xx
            y = cy - 0.35 + math.tan(math.radians(4.5)) * xx + 0.1
            p.nacelle(x, y, 3.9, rr, 4.0)
            p.exhausts(x, y, 4.5, rr, side_list=(-1,))
            idx = (1 + j) if s < 0 else (4 - j)
            p.propeller(idx, x, y, 3.75, 1.75, blades=3, spinner=0.24)
        p.gear('gear_' + ('r' if s > 0 else 'l'), s * 3.4, 6.2, cy - 0.5, 0.65, 0.32)
    gp = math.radians(10)
    tw_y = (20.3 - 6.2) * math.tan(gp)
    p.gear('gear_t', 0, 20.3, cy - 0.3, 0.26, 0.15, bottom=tw_y)
    for s in (-1, 1):
        p.wing(s, le_root=18.6, c_root=3.2, c_tip=1.5, half_span=5.4, le_tip=19.8, dihedral=0, y_root=cy + 0.1,
               t_root=0.28, t_tip=0.12, aileron=(0.05, 0.95), elevator=True, n=7)
    p.fin(16.2, 5.6, 1.6, 3.0, 20.0, cy + 0.6, 0.3, rudder=0.68, n=9)
    p.star_side(15.0, 1.1)
    for s in (-1, 1):
        b = p.g.bone('door_' + ('r' if s > 0 else 'l'), parent=p.root, pivot=(p.u(s * 0.75), p.u(cy - 0.98), p.u(8.0)))
        p.g.cube(b, (p.u(s * 0.4), p.u(cy - 1.0), p.u(8.0)), (p.u(0.7), 0.6, p.u(3.6)), 'grey')
    p.save(bounds=(20, 6), zref=6.2)
    return p


# ==================================================================== 0.6: the three fighters

def _stacks(p, cy, z0, n, x, y_off=0.12):
    """Ejector exhaust stacks along an inline engine's nose."""
    for s in (-1, 1):
        for j in range(n):
            p.g.cube(p.root, (p.u(s * x), p.u(cy + y_off), p.u(z0 + j * 0.2)), (p.u(0.1), p.u(0.08), p.u(0.13)), 'exhaust')


def _info(p, cy, zref, seats, guns, gp, extra=None):
    k = p.k / 16.0
    print('  %s: blocks/m %.4f axisY %.3f groundPitch %d' % (p.name, k, cy * k, gp))
    for (x, y, z) in seats:
        print('   seat eye (%.2f, %.2f, %.2f)' % (x * k, y * k, (z - zref) * k))
    for (x, y, z) in guns:
        print('   gun (%.2f, %.2f, %.2f)' % (x * k, y * k, (z - zref) * k))
    if extra:
        for name, (x, y, z) in extra.items():
            print('   %s (%.2f, %.2f, %.2f)' % (name, x * k, y * k, (z - zref) * k))


def fighter_light(at):
    """Light, very agile fighter in the style of the Spitfire: long inline nose, elliptical wings, RAF colours."""
    p = Plane('plane_fighter_light', at, 10, seed=41, paint='raf', belly='sky', cowl='raf', insignia='roundel')
    cy = 1.4
    prof = [(0.0, 0.36), (0.5, 0.46), (1.4, 0.52), (2.4, 0.55), (3.4, 0.56), (4.4, 0.52), (5.6, 0.42), (6.9, 0.3), (8.0, 0.18), (8.7, 0.07)]
    p.fuselage(prof, cy, squash=0.82, n=16, step=0.45, cut=[(2.9, 4.2, 50)])
    p.canopy(2.8, 4.4, height=0.95, width_frac=0.8, frames=4)
    p.interior([(0, 3.55)], panel_z=2.95, floor_y=cy - 0.3, panel_w=0.75)
    _stacks(p, cy, 0.55, 6, 0.47)
    p.propeller(1, 0, cy, -0.1, 1.6, blades=4, spinner=0.26)
    guns = []
    for s in (-1, 1):
        # elliptical wing: three tapered panels
        p.wing(s, root_x=0.42, le_root=1.55, c_root=2.5, c_tip=1.9, half_span=2.2, le_tip=1.7, dihedral=6, y_root=cy - 0.38,
               t_root=0.32, t_tip=0.26, aileron=None, n=6)
        y2 = cy - 0.38 + math.tan(math.radians(6)) * 2.2
        p.wing(s, root_x=2.62, le_root=1.7, c_root=1.9, c_tip=0.7, half_span=3.0, le_tip=2.45, dihedral=6, y_root=y2,
               t_root=0.26, t_tip=0.08, aileron=(0.35, 0.95), star=0.25, light='red' if s < 0 else 'green', n=10)
        # 20 mm cannon and .303 machine guns in the leading edge
        p.guns(p.root, s * 1.9, cy - 0.3, 1.55, 0.7, n=1)
        p.guns(p.root, s * 2.9, cy - 0.27, 1.75, 0.25, n=1)
        p.guns(p.root, s * 3.3, cy - 0.25, 1.8, 0.2, n=1)
        guns += [(s * 1.9, cy - 0.3, 0.85), (s * 2.9, cy - 0.27, 1.5), (s * 3.3, cy - 0.25, 1.6)]
        p.wing(s, le_root=7.5, c_root=1.25, c_tip=0.65, half_span=1.55, le_tip=7.9, dihedral=0, y_root=cy + 0.05,
               t_root=0.12, t_tip=0.06, aileron=(0.05, 0.98), elevator=True, n=6)
    p.fin(7.3, 1.45, 0.7, 1.25, 8.0, cy + 0.1, 0.12)
    p.star_side(5.9, 0.7)
    for s in (-1, 1):
        p.gear('gear_' + ('r' if s > 0 else 'l'), s * 0.95, 2.05, cy - 0.4, 0.33, 0.14)
    gp = 12
    p.gear('gear_t', 0, 8.3, cy - 0.12, 0.12, 0.08, bottom=(8.3 - 2.05) * math.tan(math.radians(gp)))
    p.save(bounds=(10, 4), zref=2.05)
    _info(p, cy, 2.05, [(0, cy + 0.62, 3.55)], guns, gp, {'prop': (0, cy, -0.1)})
    return p


def fighter_mid(at):
    """Long-range escort fighter in the style of the P-51 Mustang: bubble canopy, belly radiator, natural metal."""
    p = Plane('plane_fighter_mid', at, 10, seed=42, paint='silver', belly='silver', cowl='silver', insignia='star')
    cy = 1.5
    prof = [(0.0, 0.36), (0.5, 0.47), (1.5, 0.54), (2.7, 0.58), (3.7, 0.6), (4.9, 0.56), (6.3, 0.43), (7.8, 0.27), (9.0, 0.12), (9.5, 0.06)]
    p.fuselage(prof, cy, squash=0.78, n=16, step=0.45, cut=[(3.4, 4.8, 52)])
    p.canopy(3.3, 4.95, height=1.15, width_frac=0.78, frames=2)
    p.interior([(0, 4.05)], panel_z=3.45, floor_y=cy - 0.3, panel_w=0.75)
    _stacks(p, cy, 0.6, 6, 0.48, 0.15)
    # belly radiator scoop
    p.g.cube(p.root, (0, p.u(cy - 0.62), p.u(5.2)), (p.u(0.52), p.u(0.32), p.u(2.3)), 'silver')
    p.g.cube(p.root, (0, p.u(cy - 0.62), p.u(4.03)), (p.u(0.44), p.u(0.24), p.u(0.06)), 'black')
    # olive anti-glare panel ahead of the windscreen
    p.g.cube(p.root, (0, p.u(cy + 0.41), p.u(1.9)), (p.u(0.3), 0.5, p.u(2.6)), 'od')
    p.propeller(1, 0, cy, -0.1, 1.7, blades=4, spinner=0.28, spinner_mat='nose_red')
    guns = []
    for s in (-1, 1):
        p.wing(s, root_x=0.45, le_root=2.0, c_root=2.7, c_tip=1.2, half_span=5.2, le_tip=2.85, dihedral=5, y_root=cy - 0.42,
               t_root=0.36, t_tip=0.12, aileron=(0.55, 0.95), star=0.68, light='red' if s < 0 else 'green', n=12)
        for i, x in enumerate((2.3, 2.55, 2.8)):
            p.guns(p.root, s * x, cy - 0.32 + i * 0.02, 2.05, 0.35, n=1)
            guns.append((s * x, cy - 0.32 + i * 0.02, 1.7))
        p.wing(s, le_root=8.0, c_root=1.35, c_tip=0.75, half_span=1.6, le_tip=8.35, dihedral=0, y_root=cy + 0.08,
               t_root=0.13, t_tip=0.06, aileron=(0.05, 0.98), elevator=True, n=6)
    p.fin(7.8, 1.6, 0.75, 1.35, 8.5, cy + 0.12, 0.13)
    p.star_side(6.6, 0.7)
    for s in (-1, 1):
        p.gear('gear_' + ('r' if s > 0 else 'l'), s * 1.75, 2.4, cy - 0.42, 0.36, 0.15)
    gp = 11
    p.gear('gear_t', 0, 8.9, cy - 0.15, 0.12, 0.08, bottom=(8.9 - 2.4) * math.tan(math.radians(gp)))
    p.save(bounds=(10, 4), zref=2.4)
    _info(p, cy, 2.4, [(0, cy + 0.68, 4.05)], guns, gp, {'prop': (0, cy, -0.1)})
    return p


def fighter_heavy(at):
    """Heavy fighter-bomber in the style of the P-47 Thunderbolt: huge radial, eight guns, two bombs under the wings."""
    p = Plane('plane_fighter_heavy', at, 10, seed=43, paint='od', belly='grey', cowl='od2', insignia='star')
    cy = 1.6
    prof = [(0.0, 0.72), (0.35, 0.78), (1.2, 0.8), (2.4, 0.78), (3.6, 0.74), (4.8, 0.68), (6.2, 0.52), (7.8, 0.3), (9.2, 0.14), (9.8, 0.07)]
    p.fuselage(prof, cy, squash=0.85, n=18, step=0.5, cut=[(3.0, 4.4, 48)])
    p.canopy(2.9, 4.55, height=1.05, width_frac=0.72, frames=2)
    p.interior([(0, 3.65)], panel_z=3.05, floor_y=cy - 0.3, panel_w=0.8)
    p.engine_face(0, cy, 0.18, 0.7)
    p.g.revolve(p.root, [(p.u(-0.02), p.u(0.7)), (p.u(0.35), p.u(0.79))], 'yellow', axis='z', center=(0, p.u(cy)), n=18, thick=0.9)
    p.exhausts(0, cy, 0.85, 0.78)
    p.propeller(1, 0, cy, -0.12, 1.85, blades=4, spinner=0.3)
    guns = []
    for s in (-1, 1):
        p.wing(s, root_x=0.62, le_root=2.2, c_root=2.9, c_tip=1.3, half_span=5.6, le_tip=3.0, dihedral=5, y_root=cy - 0.45,
               t_root=0.4, t_tip=0.13, aileron=(0.55, 0.95), star=0.72, light='red' if s < 0 else 'green', n=12)
        for i in range(4):
            x = 2.4 + i * 0.25
            p.guns(p.root, s * x, cy - 0.34 + i * 0.02, 2.2, 0.45, n=1)
            guns.append((s * x, cy - 0.34 + i * 0.02, 1.75))
        # 250 kg bomb on a wing pylon (shown while loaded)
        bb = p.g.bone('bomb_' + ('r' if s > 0 else 'l'), parent=p.root, pivot=(p.u(s * 2.0), p.u(cy - 0.5), p.u(3.0)))
        p.g.cube(bb, (p.u(s * 2.0), p.u(cy - 0.55), p.u(3.0)), (p.u(0.08), p.u(0.15), p.u(0.7)), 'metal')
        p.bomb_body(bb, s * 2.0, cy - 0.82, 3.0, 1.5, 0.2)
        p.wing(s, le_root=8.4, c_root=1.4, c_tip=0.8, half_span=1.8, le_tip=8.8, dihedral=0, y_root=cy + 0.1,
               t_root=0.14, t_tip=0.07, aileron=(0.05, 0.98), elevator=True, n=6)
    p.fin(8.2, 1.7, 0.8, 1.45, 8.95, cy + 0.15, 0.14)
    p.star_side(6.6, 0.8)
    for s in (-1, 1):
        p.gear('gear_' + ('r' if s > 0 else 'l'), s * 1.9, 2.6, cy - 0.45, 0.42, 0.17)
    gp = 12
    p.gear('gear_t', 0, 9.3, cy - 0.15, 0.14, 0.09, bottom=(9.3 - 2.6) * math.tan(math.radians(gp)))
    p.save(bounds=(10, 4), zref=2.6)
    _info(p, cy, 2.6, [(0, cy + 0.7, 3.65)], guns, gp, {'prop': (0, cy, -0.12), 'bomb_l': (-2.0, cy - 0.82, 3.0), 'bomb_r': (2.0, cy - 0.82, 3.0)})
    return p


if __name__ == '__main__':
    at = atlas()
    dive_bomber(at)
    medium_bomber(at)
    heavy_bomber(at)
    fighter_light(at)
    fighter_mid(at)
    fighter_heavy(at)
    at.save(ROOT + '/textures/entity/aircraft.png')
    empty_animation(ROOT + '/geckolib/animations/entity/aircraft.animation.json')
