"""Shared Oikos sofa geometry. X right, Y up, Z back. 64 units per block."""
from math import cos, sin, pi
import shapely as sh


W, D, C, G = 'wood', 'dark', 'cloth', 'brass'
SIDES = (-1, 1)
mesh = []


def face(mat, *pts):
    mesh.append({'mat': mat, 'pts': [[round(v, 5) for v in p] for p in pts]})


def link(mat, bottom, top, closed=True):
    assert len(bottom) == len(top)
    for i in range(len(bottom) if closed else len(bottom)-1):
        j = (i+1) % len(bottom)
        face(mat, bottom[i], bottom[j], top[j], top[i])


def cap(mat, row):
    for i in range(1, len(row)-1, 2):
        face(mat, row[0], *row[i:i+3])


def loft(rows, start=True, end=True):
    old = None
    for m, pts in rows:
        if old is not None:
            link(m, old, pts)
        elif start:
            cap(m, pts[::-1])
        old = pts
    if end:
        cap(m, pts)


def rect(w, h, r, n=2):
    # Counter-clockwise, with exact straight edges between the corner arcs.
    if not r:
        return [(w, h), (-w, h), (-w, -h), (w, -h)]
    r = min(r, w*.94, h*.94)
    return [(x*(w-r)+r*cos(a), y*(h-r)+r*sin(a))
            for k, (x, y) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1)))
            for j in range(n+1) for a in ((k+j/n)*pi/2,)]


def block(x0, x1, z0, z1, rows, n=1, warp=None, start=True, end=True):

    def xyz(u, v, y):
        x, z = (x0+x1)*.5+u, (z0+z1)*.5-v
        return (x, y, z) if warp is None else warp(x, y, z)
    loft([(mat, [xyz(u, v, y) for u, v in rect((x1-x0)*.5-inset, (z1-z0)*.5-inset, r, n)])
          for y, inset, r, mat in rows], start, end)


def circular(rows, transform, n=8, start=True, end=True):
    angles = [(i+.5)*2*pi/n for i in range(n)]
    loft([(mat, [transform(r*cos(a), r*sin(a), h) for a in angles]) for h, r, mat in rows], start, end)


def post(x, z, rows, n=8, start=True, end=True):
    circular(rows, lambda u, v, h:(x+u, h, z-v), n, start, end)


def stud(x, y, z, r, mat=G, depth=.88, n=6):
    # A convex metal tack with its shank sunk into the fabric.
    ring = [(x+r*cos(2*pi*i/n), y-r*sin(2*pi*i/n), z) for i in range(n)]
    tip = (x, y, z-r*depth)
    for i in range(n):
        face(mat, ring[i-1], ring[i], tip)


def triangulate(mat, ring, front=True):
    for p in sh.constrained_delaunay_triangles(sh.Polygon(ring)).geoms:
        points = list(sh.orient_polygons(p, exterior_cw=front).exterior.coords)
        face(mat, *points[:3])
