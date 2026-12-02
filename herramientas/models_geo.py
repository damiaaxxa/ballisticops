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
