"""GeckoLib models for 0.5: radar dish, flak gun, WWII bombers and bombs (+ their texture atlases)."""
import math, os, sys
import numpy as np
sys.path.insert(0, '/home/claude/work/tools')
from geo import Geo, Atlas, empty_animation, rx, ry, rz
import geo_mats as M

ROOT = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops'
GEO = ROOT + '/geckolib/models'
ANIM = ROOT + '/geckolib/animations'
TEX = ROOT + '/textures'
C = 128


def cell(fn, *a, cells=(1, 1), **k):
    return fn((C * cells[1], C * cells[0]), *a, **k)


# ====================================================================== radar

def radar():
    at = Atlas(512, 512, C)
    at.add('dish', cell(M.paint, (214, 218, 214), 11, panels=0, wear=0.12), density=8)
    at.add('steel', cell(M.metal, (118, 124, 128), 12), density=8)
    at.add('dark', cell(M.paint, (58, 62, 66), 13, panels=0, wear=0.2), density=8)
    at.add('base', cell(M.paint, (96, 102, 106), 14, panels=16, wear=0.3), density=8)
    at.add('hazard', cell(M.hazard, 15), density=8)
    at.add('horn', cell(M.metal, (70, 70, 72), 16), density=8)
    lamp_cols = {1: (235, 235, 225), 2: (76, 154, 217), 3: (76, 217, 123), 4: (230, 190, 70), 5: (230, 70, 60)}
    for t, c in lamp_cols.items():
        at.add('lamp%d' % t, cell(M.lamp, c, True), density=16)
    g = Geo('radar', at)
    root = g.bone('root', pivot=(0, 0, 0))
    # concrete-and-steel plinth with a hazard band
    g.cube(root, (0, 2, 0), (16, 4, 16), {'north': 'base', 'south': 'base', 'east': 'base', 'west': 'base', 'up': 'base', 'down': 'dark'})
    g.cube(root, (0, 4.5, 0), (14, 1, 14), 'hazard')
    for t in range(1, 6):
        b = g.bone('lamps_t%d' % t, parent=root, pivot=(0, 2, -8))
        for i in range(t):
            x = -5 + i * 2.5
            g.cube(b, (x, 2.5, -8.2), (1.6, 1.6, 0.6), 'lamp%d' % t)
    turret = g.bone('turret', parent=root, pivot=(0, 5, 0))
    g.revolve(turret, [(5, 6), (8, 6), (8.01, 4.5), (9, 4.5)], 'dark', axis='y', n=14, thick=1.0)
    g.revolve(turret, [(9, 1.6), (26, 1.3)], 'steel', axis='y', n=10, thick=0.6)
    # yoke arms holding the dish
    for s in (-1, 1):
        g.cube(turret, (s * 3.2, 26, 0), (1.2, 6, 2.4), 'steel')
    g.cube(turret, (0, 23.5, 0), (7.6, 1.2, 2.4), 'steel')
    dish = g.bone("dish", parent=turret, pivot=(0, 27, 0), rotation=(math.radians(30), 0, 0))
    # paraboloid dish facing -Z (front): two rings of panels, plus the hub
    prof = [(27 + 0, 0.6)]
    R = 13.0
    depth = 4.5
    pts = [(0.6, 0.0), (3.5, 0.33), (6.5, 1.1), (9.5, 2.4), (13.0, 4.5)]
    g.revolve(dish, [(2.0 - d, r) for (r, d) in pts], 'dish', axis='z', center=(0, 27), n=24, thick=0.6, overlap=1.12)
    g.cube(dish, (0, 27, 2.6), (3, 3, 2), 'dark')
    # rim
    g.revolve(dish, [(2.0 - depth - 0.6, R + 0.2), (2.0 - depth + 0.3, R + 0.2)], 'dark', axis='z', center=(0, 27), n=24, thick=0.8)
    # feed horn on three struts in front of the dish
    fz = 2.0 - 11.5
    g.cube(dish, (0, 27, fz), (2.2, 2.2, 3.0), 'horn')
    for k in range(3):
        a = math.pi / 2 + k * 2 * math.pi / 3
        rim = np.array([math.cos(a) * (R - 1.5), 27 + math.sin(a) * (R - 1.5), 2.0 - depth + 0.2])
        tip = np.array([0, 27, fz + 1.4])
        mid = (rim + tip) / 2
        dvec = tip - rim
        L = np.linalg.norm(dvec)
        ldir = dvec / L
        up = np.array([0, 0, 1.0]) if abs(ldir[2]) < 0.9 else np.array([1.0, 0, 0])
        side = np.cross(up, ldir); side /= np.linalg.norm(side)
        nrm = np.cross(ldir, side)
        Rm = np.column_stack([side, nrm, ldir])
        g.oriented(dish, tuple(mid), (0.6, 0.6, L), 'steel', Rm)
    n = g.save(GEO + '/block/radar.geo.json', 512, 512, bounds=(2.5, 3))
    at.save(TEX + '/block/radar.png')
    empty_animation(ANIM + '/block/radar.animation.json')
    print('radar cubes', n)


if __name__ == '__main__':
    radar()


# ====================================================================== flak gun

def flak():
    at = Atlas(512, 512, C)
    at.add('paint', cell(M.paint, (92, 96, 84), 41, panels=16, wear=0.3), density=8)
    at.add('dark', cell(M.paint, (58, 60, 56), 42, panels=0, wear=0.2), density=8)
    at.add('steel', cell(M.metal, (100, 104, 108), 43), density=8)
    at.add('barrel', cell(M.metal, (70, 72, 74), 44), density=8)
    at.add('rubber', cell(M.rubber, 45), density=8)
    at.add('hazard', cell(M.hazard, 46), density=8)
    g = Geo('flak', at)
    root = g.bone('root', pivot=(0, 0, 0))
    # cruciform platform with four outriggers and levelling jacks
    for a in range(4):
        R = ry(a * math.pi / 2)
        d = R @ np.array([0, 0, 13.0])
        g.oriented(root, (d[0], 1.5, d[2]), (4, 3, 22), 'paint', R)
        jack = R @ np.array([0, 0, 23.5])
        g.cube(root, (jack[0], 1.2, jack[2]), (5, 2.4, 5), 'dark')
    g.revolve(root, [(0, 9), (5, 8), (5.01, 5.5), (9, 5)], 'paint', axis='y', n=16, thick=1.2)
    turret = g.bone('turret', parent=root, pivot=(0, 9, 0))
    g.revolve(turret, [(9, 6.5), (11, 6.5)], 'dark', axis='y', n=16, thick=1.5)
    # carriage side frames, shield, seats and hand-wheels
    for s in (-1, 1):
        g.cube(turret, (s * 4.5, 15, 1), (2, 10, 12), 'paint')
        g.cube(turret, (s * 7.5, 14, 4), (3, 1, 3), 'dark')
        g.oriented(turret, (s * 6.2, 15, 0), (0.8, 4, 4), 'steel', rx(0.0))
    g.cube(turret, (0, 17, -7.5), (18, 12, 0.8), 'paint')
    g.cube(turret, (0, 23.5, -7.5), (8, 1.5, 0.8), 'dark')
    barrel = g.bone('barrel', parent=turret, pivot=(0, 18, 1))
    g.cube(barrel, (0, 18, 2), (6, 5, 16), 'dark')
    g.revolve(barrel, [(-38, 1.0), (-8, 1.3), (-7.9, 2.2), (-6, 2.2)], 'barrel', axis='z', center=(0, 18), n=12, thick=0.8)
    g.revolve(barrel, [(-40.5, 1.6), (-37.5, 1.6)], 'dark', axis='z', center=(0, 18), n=12, thick=1.0)
    g.revolve(barrel, [(9, 1.8), (12, 1.6)], 'steel', axis='z', center=(0, 21), n=10, thick=0.8)
    g.revolve(barrel, [(9, 1.8), (12, 1.6)], 'steel', axis='z', center=(0, 15), n=10, thick=0.8)
    n = g.save(GEO + '/block/flak.geo.json', 512, 512, bounds=(5, 3))
    at.save(TEX + '/block/flak.png')
    empty_animation(ANIM + '/block/flak.animation.json')
    print('flak cubes', n)


# ====================================================================== bombs

BOMBS = {
    # name: (length m, radius m, body colour, band colour, tail fins, scale units per metre)
    'bomb_250': (1.5, 0.19, (70, 76, 50), (214, 172, 40), 'box', 10),
    'bomb_500': (1.9, 0.24, (70, 76, 50), (214, 172, 40), 'box', 10),
    'bomb_incendiary': (1.6, 0.2, (70, 76, 50), (176, 58, 40), 'box', 10),
    'bomb_tallboy': (6.4, 0.48, (52, 60, 50), (214, 172, 40), 'tall', 6),
    'bomb_grandslam': (7.7, 0.58, (60, 64, 56), (214, 172, 40), 'tall', 6),
    'bomb_moab': (9.2, 0.52, (150, 150, 140), (214, 172, 40), 'grid', 5),
}


def bombs():
    at = Atlas(512, 512, C)
    cols = {}
    for name, (L, r, body, band, fins, k) in BOMBS.items():
        if body not in cols:
            cols[body] = 'c%d' % len(cols)
            at.add(cols[body], cell(M.paint, body, 50 + len(cols), panels=0, wear=0.25), density=6)
    at.add('band', cell(M.paint, (214, 172, 40), 60, panels=0, wear=0.2), density=6)
    at.add('red', cell(M.paint, (176, 58, 40), 61, panels=0, wear=0.2), density=6)
    at.add('fin', cell(M.paint, (64, 66, 60), 62, panels=0, wear=0.2), density=6)
    at.add('chute', cell(M.solid, (196, 184, 150), 63, 0.06), density=2)
    at.add('line', cell(M.solid, (220, 216, 200), 64, 0.02), density=2)
    for name, (L, r, body, band, fins, k) in BOMBS.items():
        g = Geo(name, at, seed=hash(name) % 1000)
        u = lambda m: m * k
        b = g.bone('body', pivot=(0, 0, 0))
        # nose toward -Z: ogive nose, cylindrical body, boat-tail
        if fins == 'tall':
            prof = [(-L / 2, 0.02), (-L * 0.44, r * 0.55), (-L * 0.36, r * 0.9), (-L * 0.25, r), (L * 0.05, r), (L * 0.32, r * 0.7), (L * 0.42, r * 0.5)]
        elif fins == 'grid':
            prof = [(-L / 2, 0.05), (-L * 0.45, r * 0.6), (-L * 0.38, r * 0.92), (-L * 0.3, r), (L * 0.35, r), (L * 0.45, r * 0.85)]
        else:
            prof = [(-L / 2, 0.02), (-L * 0.42, r * 0.7), (-L * 0.3, r), (L * 0.15, r), (L * 0.38, r * 0.45)]
        g.revolve(b, [(u(a), u(rr)) for (a, rr) in prof], cols[body], axis='z', n=14, thick=0.8)
        bandmat = 'red' if band == (176, 58, 40) else 'band'
        for zb in (-L * 0.28, L * 0.1):
            g.revolve(b, [(u(zb), u(r) + 0.06), (u(zb + 0.08), u(r) + 0.06)], bandmat, axis='z', n=14, thick=0.6)
        for kf in range(4):
            a = kf * math.pi / 2 + math.pi / 4
            if fins == 'grid':
                # lattice (grid) fins of the MOAB
                g.oriented(b, (-math.sin(a) * u(r * 1.15), math.cos(a) * u(r * 1.15), u(L * 0.46)), (u(r * 1.0), u(r * 0.7), 0.6), 'fin', rz(a))
            elif fins == 'tall':
                g.oriented(b, (-math.sin(a) * u(r * 0.75), math.cos(a) * u(r * 0.75), u(L * 0.38)), (0.5, u(r * 1.1), u(L * 0.24)), 'fin', rz(a) @ ry(math.radians(5)))
            else:
                g.oriented(b, (-math.sin(a) * u(r * 0.95), math.cos(a) * u(r * 0.95), u(L * 0.4)), (0.5, u(r * 1.3), u(L * 0.2)), 'fin', rz(a))
                g.revolve(b, [(u(L * 0.32), u(r * 1.25)), (u(L * 0.48), u(r * 1.25))], 'fin', axis='z', n=10, thick=0.4)
        if name == 'bomb_moab':
            ch = g.bone('chute', pivot=(0, 0, u(L * 0.5)))
            # parachute canopy behind the bomb (opens after release), with rigging lines
            prof = [(u(L * 0.5 + 6.5), u(0.2)), (u(L * 0.5 + 6.3), u(2.2)), (u(L * 0.5 + 5.7), u(3.6)), (u(L * 0.5 + 4.8), u(4.2))]
            g.revolve(ch, prof, 'chute', axis='z', n=16, thick=0.6)
            for kf in range(8):
                a = kf * math.pi / 4
                p0 = np.array([0, 0, u(L * 0.48)])
                p1 = np.array([-math.sin(a) * u(4.1), math.cos(a) * u(4.1), u(L * 0.5 + 4.8)])
                mid = (p0 + p1) / 2
                dvec = p1 - p0
                Lr = np.linalg.norm(dvec)
                ldir = dvec / Lr
                up = np.array([1.0, 0, 0]) if abs(ldir[0]) < 0.9 else np.array([0, 1.0, 0])
                side = np.cross(up, ldir); side /= np.linalg.norm(side)
                nrm = np.cross(ldir, side)
                g.oriented(ch, tuple(mid), (0.25, 0.25, Lr), 'line', np.column_stack([side, nrm, ldir]))
        n = g.save(GEO + '/entity/%s.geo.json' % name, 512, 512, bounds=(3, 3))
        print(name, n)
    at.save(TEX + '/entity/bombs.png')
    empty_animation(ANIM + '/entity/bombs.animation.json')


if __name__ == '__main__':
    flak()
    bombs()
