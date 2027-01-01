"""Slim track arms and a tufted bench on splayed wood pegs."""
from math import sin, cos, pi
import shapely as sh
from modern_caps import triangles
from sofa import mesh, face, link, rect, circular, loft, C, W


def shell(w, arm):
    # A U-shaped arm, rail and deck in one piece. The deck turns upward
    # behind the pads to close the back, with no buried box end faces.
    last = None
    for z, k, deck in [(1.75, 1.45, 20.3), (1.54, .98, 20.3), (1.64, .63, 20.3),
                     (2.03, .53, 20.3), (2.51, .68, 20.3), (3.03, .25, 20.3),
                     (4.35, 0, 20.3), (53.6, 0, 20.3), (55, 0, 21.6),
                     (56, 0, 46), (57.8, 0, 49.6), (60, 0, 50.2), (61, .43, 49.8), (61.6, 1.04, 49.4)]:
        b, t, a = 12.4+k, 53.2-k, arm-k
        half = []
        for x, y, r, start, direction in [(a-.94, t-.94, .94, 0, 1),
                                    (k+1.65, t-1.65, 1.65, 1, 1),
                                    (k+1.65, b+1.65, 1.65, 2, 1)]:
            for j in range(4):
                ang = (start+direction*j/3)*pi*.5
                half.append((x+r*cos(ang), y+r*sin(ang), z))
        l = deck-k
        half = [(a+.95, l, z), (a+.28, l+.28, z), (a, l+.95, z)] + half
        row = half+[(w-x, y, z) for x, y, z in reversed(half)]
        if last is not None:
            link(C, last, row)
        else:
            fill(row, True, w//64)
        last = row
    fill(last, False, w//64)


def fill(row, front, seats):
    boundary = sh.Polygon([(x, y) for x, y, z in row])
    assert boundary.is_valid
    for tri in triangles('front' if front else 'back', seats, boundary):
        face(C, *((x, y, row[0][2]) for x, y in tri))


def bench(w, arm, n):
    # Same colour piping rolled into the seam above and below the boxing.
    a = w*.5-arm-.32
    b = 25.5
    rows = []
    for y, shrink, r in [(20.3, 3.2, 1.5), (20.53, 1.6, 2.1), (21.25, .68, 2.75),
                       (21.59, .22, 3.15), (21.86, .18, 3.19), (22.14, .56, 2.81),
                       (24.1, .21, 3.16), (26.8, 0, 3.37), (30.45, .54, 2.83),
                       (30.83, .23, 3.14), (31.21, .26, 3.11), (31.54, .77, 2.60),
                       (32.45, 1.74, 1.63), (33.12, 3.25, .12)]:
        ring = [(w*.5+x, y, 27-z) for x, z in rect(a-shrink, b-shrink, r, 2)]
        rows.append((C, ring))
    loft(rows, start=False, end=False)
    rim = rows[-1][1]
    # A gently drawn grid, 3 rows along the depth. Local wells tighten
    # at each crossing. The front edge remains smooth in silhouette.
    # Thirteen crossings split into 4/5/4, with ridges at tile joins.
    nx = 13 if n == 3 else round((2*a-7)/14.2)

    def axis(k):
        return [-.5]+[j+i for j in range(k-1) for i in (-.24, -.085, 0, .085, .24, .50)]+[k-1+i for i in (-.24, -.085, 0, .085, .24, .50)]

    def grid(i, j):
        x = (i+.5)/nx
        v = (j+.5)/3
        u = (cos(2*pi*i)+1)*.5
        s = (cos(2*pi*j)+1)*.5
        lofting = min(1, 8*x, 8*(1-x), max(0, 6*(v-.17)), 7*(1-v))
        y = 33.12+lofting*(2.25-1.18*(u+s)-3.56*(u*s)**4.25)
        u = w*.5+(2*x-1)*(a-4)
        if n == 3:
            slot = min(i+.5, nx-i-.5)
            start = w*.5-a+4
            u = start+(64-start)*slot/4 if slot <= 4 else 64+(slot-4)*64/5
            if x > .5:
                u = w-u
        return (u, y, 27-(2*v-1)*(b-4))
    rows = [[grid(i, j) for i in axis(nx)] for j in axis(3)]
    for prev, cur in zip(rows, rows[1:]):
        link(C, prev, cur, False)
    sides = (rows[-1][::-1], [row[0] for row in reversed(rows)], rows[0], [row[-1] for row in rows])
    for k, edge in enumerate(sides):
        i = k*3
        # Fan the rounded corner into the inset square mesh.
        for off in (0, 1):
            face(C, rim[i+off], rim[i+off+1], edge[0])
        p, q = rim[i+2], rim[(i+3)%12]
        mid = len(edge)//2
        face(C, p, q, edge[mid])
        for j in range(len(edge)-1):
            face(C, p if j < mid else q, edge[j+1], edge[j])


def back(w, arm, count):
    step = (w-2*arm)/count
    for i in range(count):
        cx = arm+step*(i+.5)
        rows = []
        for depth, inset, radius in [(-8.15, 12, 2.7), (-7.78, 7.5, 3.6), (-7.13, 4.1, 3.8),
                (-6.28, 2.05, 3.8), (-4.52, .93, 3.6), (-2.6, .42, 3.4),
                (-.9, .41, 3.35), (-.54, .17, 3.6), (-.2, .18, 3.6), (.18, .48, 3.3),
                (2.55, .73, 3.2), (4.7, 1.7, 3.15), (5.84, 3.8, 2.9), (6.5, 7.1, 2.5)]:
            pts = []
            for u, v in rect(step*.5-inset, 15.75-inset, radius, 3):
                pts.append((cx+u, 50.25+.992*v-.125*depth-min(1, max(0, -v/12))*(1.52+.26*max(0, -depth)), 49.35+.125*v+.992*depth))
            rows.append((C, pts))
        loft(rows, False, False)
        for ring, d in [(rows[0][1][::-1], -8.25), (rows[-1][1], 6.65)]:
            for j in range(len(ring)):
                face(C, ring[j-1], ring[j], (cx, 50.25-.125*d, 49.35+.992*d))


def join_contacts(w):
    # The pads and legs leave their contact rings open. Carve these exact
    # boundaries into the supporting deck and underside, sharing each edge.
    from collections import Counter
    edges = Counter()
    for part in mesh:
        p = part['pts']
        for a, b in zip(p, p[1:]+p[:1]):
            edges[(tuple(a), tuple(b))] += 1
    for y, holes in [(20.3, 1), (12.4, 4)]:
        border = [sh.LineString([(a[0], a[2]), (b[0], b[2])])
                for (a, b) in list(edges) if a[1] == b[1] == y and not edges[b, a]]
        contacts = [list(ring.exterior.coords) for ring in sh.polygonize(border).geoms]
        assert len(contacts) == holes

        def is_plate(part):
            p = part['pts']
            return (all(a[1] == y for a in p) and {a[2] for a in p} == {4.35, 53.6}
                    and max(a[0] for a in p)-min(a[0] for a in p) > w/2)
        plate, = filter(is_plate, mesh)
        mesh.remove(plate)
        area = sh.Polygon([(x, z) for x, _, z in plate['pts']], contacts)
        assert area.is_valid
        for tri in triangles('deck' if y == 20.3 else 'base', w//64, area):
            face(C, *((x, y, z) for x, z in tri))


def modern(n):
    w = 64*n
    arm = 9.85 if n > 1 else 8
    shell(w, arm)
    for side in (-1, 1):
        for end in (-1, 1):

            def leg(u, v, h):
                # Modest splay and a fuller shoulder where the peg meets the frame.
                x = w*.5+side*(w*.5-9.7+(12.4-h)*.135)
                z = 31+end*(19.5+(12.4-h)*.12)
                return (x+u, h, z-v)
            circular([(0, 1.49, W), (.44, 1.71, W), (10.65, 2.62, W), (11.32, 2.74, W),
                      (12.4, 2.74, W)], leg, 10, end=False)
    bench(w, arm, n)
    back(w, arm, min(2, n))
    join_contacts(w)
