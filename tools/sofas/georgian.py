"""A continuous, rolled Chesterfield. X across, Y up, Z back. 64 units per metre."""
from math import sin, cos, pi, hypot
from sofa import C, W, D, G, face, loft, link, rect, post, stud, triangulate
import shapely as sh


def wrap(width, n):
    # Sweep one continuous section along the inside of a U. The tuft grid
    # runs around both corners and over the crowns of the arms and back.
    across = 8*n-6
    rows = 5
    cols = 12+across

    def rail(u, a, y):
        right = u > cols/2
        t = cols-u if right else u
        if t <= 4:
            x, z = 10+a, 6+8*t
        elif t < 6:
            theta = (t-4)*pi/4
            x, z = 26-(16-a)*cos(theta), 38+(16-a)*sin(theta)
        else:
            # Exactly four button diamonds per repeating centre.
            if n == 3:
                x = 26+(t-6)*38/5 if t <= 11 else 64+(t-11)*8
            else:
                x = 26+(t-6)*(width-52)/across
            z = 54-a
        return (width-x if right else x, y, z)
    roll = [(5.8, 16), (6.0, 23), (6.65, 30.9), (8.35, 39), (9.3, 46.55),
          (7.0, 53.26), (1.3, 56.85), (-2.38, 56.8)]

    def point(u, v, pad):
        j = min(4, int(v))
        t = v-j

        def axis(k):
            a, b, c, d = (roll[i][k] for i in range(j, j+4))
            m = (c-a)/2
            q = (d-b)/2
            h = (c-b)*3-2*m-q
            r = (b-c)*2+m+q
            return b+t*(m+t*(h+r*t)), m+t*(2*h+3*r*t)
        x, dx = axis(0)
        y, dy = axis(1)
        # Tension fades at the piping, leaving a clean continuous welt.
        depth = pad*min(1, u*1.6, (cols-u)*1.6, v*1.6, (rows-v)*1.6)/hypot(dx, dy)
        return rail(u, x+dy*depth, y-dx*depth)
    # Every pair of opposite corners is pulled towards a recessed button.
    # Work outwards from the crown of each half-diamond into its two folds.

    def inside(b):
        u, v = b
        return 0 < u < cols and 0 < v < rows

    def panel(a, b, c):

        def f(r, t, d):
            return point(*(a[k]*(1-r)+r*(b[k]*(1-t)+c[k]*t) for k in (0, 1)), d)
        p = f(0, 0, 1.80)
        mid = [f(.58, 0, 1.2), f(.58, .5, 1.46), f(.58, 1, 1.2)]
        edge = [f(.865, 0, -2.25), f(.865, .21, .38), f(.865, .5, .86), f(.865, .79, .38), f(.865, 1, -2.25)]
        seam = [f(1, .095 if inside(b) else 0, -2.36), f(1, .275, -.71),
              f(1, .5, -.23), f(1, .725, -.71), f(1, .905 if inside(c) else 1, -2.36)]
        face(C, p, mid[0], mid[1])
        face(C, p, mid[1], mid[2])
        face(C, mid[0], edge[0], edge[1])
        face(C, mid[0], edge[1], edge[2], mid[1])
        face(C, mid[1], edge[2], edge[3], mid[2])
        face(C, mid[2], edge[3], edge[4])
        link(C, seam, edge, False)
    for i in range(cols):
        for j in range(rows):
            a, b, c, d = (i, j), (i, j+1), (i+1, j+1), (i+1, j)
            if (i+j)%2 == 0:
                a, b, c, d = b, c, d, a
            panel(a, b, d)
            panel(c, d, b)
    for i in range(1, cols):
        for j in range(1, rows):
            if (i+j)%2:
                continue
            root = point(i, j, -1.08)
            knot = []
            for k in range(8):
                a = -k*pi/4
                r = .135 if k%2 == 0 else .095*2**.5
                knot.append(point(i+r*cos(a), j+r*sin(a), -2.36 if k%2 else -2.25))
            for k in range(8):
                face(C, knot[k-1], knot[k], root)
    # Matching control points along tufted boundaries lead into a plain
    # outer roll. Detail stays on the top, where the silhouette needs it.
    rest = [(-1.9, 56.95), (-5.25, 55.71), (-7.94, 53.36), (-9.53, 50.34),
          (-9.98, 46.9), (-9.38, 43.25), (-7.75, 40.51), (-5.4, 38.59),
          (-3.48, 37.92), (-2.58, 37.83), (-3.25, 36.83), (-4.75, 33),
          (-5, 18), (-4.85, 11), (-4.15, 9.5), (5.8, 9.5), (5.8, 16)]

    def edge(t, k):
        return [(t+x) for x in ((0, .58, .865) if (t+k)%2 else (0, .135, .42))]
    ends = []
    for i in (0, cols):
        ends.append([point(i, t, 0) for j in range(rows) for t in edge(j, i)]
                    +[point(i, rows, 0)]+[rail(i, a, y) for a, y in rest])
    stations = [t for i in range(cols) for t in edge(i, rows)]+[cols]
    bottom = [t for i in range(cols) for t in edge(i, 0)]+[cols]
    # Reserve the subdivisions for the curved returns. Along straight
    # runs taper six tuft segments into a single panel on the plain reverse.
    keep = [i for i in range(cols*3+1) if i%6 == 0 or 12 < i < 18 or 12 < 3*cols-i < 18]

    def boundary(detail, plain, reverse):

        def emit(*pts):
            face(C, *(pts[::-1] if reverse else pts))
        for i, (a, b) in enumerate(zip(keep, keep[1:])):
            mid = (a+b-1)//2
            for j in range(a, mid):
                emit(plain[i], detail[j+1], detail[j])
            emit(plain[i], plain[i+1], detail[mid+1], detail[mid])
            for j in range(mid+1, b):
                emit(plain[i+1], detail[j+1], detail[j])
    rims = [[rail(i/3, a, y) for i in keep] for a, y in rest]
    boundary([point(u, rows, 0) for u in stations], rims[0], False)
    for low, high in zip(rims, rims[1:]):
        link(C, high, low, False)
    boundary([point(u, 0, 0) for u in bottom], rims[-1], True)
    for k, section in enumerate(ends):

        def X(x):
            return width-x if k else x

        def shrink(x, y, s, z):
            return (X(10+(X(x)-10)*(1-.115*s)), 33+(y-33)*(1-.055*s), z)
        # Nailhead line follows both lobes of the rolled arm and its tail.
        prev = section
        for s, z in ((.12, 3.36), (.62, 2.13), (1, 1.82), (1.26, 2.05)):
            new = [shrink(x, y, s, z) for x, y, _ in section]
            if k:
                link(C, prev, new)
            else:
                link(C, new, prev)
            prev = new
        triangulate(C, prev)
        rim = sh.Polygon([(x, y) for x, y, z in prev]).buffer(-1.15).exterior
        for j in range(38):
            pt = rim.interpolate((j+.5)/38, normalized=True)
            stud(pt.x, pt.y, 2.05, .72, G, 1.04, 6)


def fill(width, n):
    # Upholstered front rail on turned bun feet. A single brass collar
    # separates each wood turning from its darker lower disk.
    for x in [11, width-11]+([width/2] if n == 3 else []):
        for z in (10, 54):
            post(x if z < 20 or x == width/2 else (15 if x < width/2 else width-15), min(z, 48.5), [(0, 2.85, D), (.95, 3.28, D), (1.58, 3.05, W), (2.04, 3.71, G),
                      (2.65, 4.3, W), (4.34, 4.92, W), (5.62, 4.45, W), (6.31, 3.53, W),
                      (7.1, 3.5, D), (7.6, 4.47, W), (8.8, 4.5, W)], 10, end=False)
    # Lower rail follows the rear radius. Its corners do not project
    # through the outer wrap at the rear of the sofa.
    deck = []
    for h, inset, radius, m in [(8, 2.1, 2.3, D), (8.58, .75, 2.85, D),
          (9.67, .34, 3.4, C), (11.18, 0, 3.8, C), (15, 0, 3.8, C), (16.53, .36, 3.8, C),
          (17.4, 1.56, 3.95, C)]:
        front = rect(width/2-5.2-inset, 27.75-inset, radius, 2)[:6]
        rear = rect(width/2-5.2-inset, 27.75-inset, 20.8-inset, 6)[14:]
        deck.append((m, [(x+width/2, h, 31.2-y) for x, y in front+rear]))
    loft(deck)
    # Individual feather cushions on a common deck. Self-welted edges,
    # broad radii and a shallow crown give the top seams a soft break.
    # Each seat spans one tile. Outermost cushions stop at the arms.

    for i in range(n):
        x0 = 64*i+(17.8 if i == 0 else 0)
        x1 = 64*(i+1)-(17.8 if i == n-1 else 0)
        seat = x1-x0
        cx = (x0+x1)*.5
        rings = []
        for y, inset, m in [(16.9, 3.5, C), (17.45, 1.72, C), (18.4, .84, C),
             (18.84, .41, C), (19.45, .67, C), (22.55, .19, C), (25.59, .60, C),
             (26.1, .24, C), (26.68, .41, C), (27.05, .93, C), (28.6, 1.99, C),
             (29.55, 4.03, C), (30.05, 7, C)]:
            ring = [(cx+u, y, 22.5-v) for u, v in rect(seat/2-inset, 20.85-inset, 4.3-inset*.29, 3)]
            rings.append((m, ring))
        loft(rings)
    for i in range(4*n+1):
        x = 21+(width-42)*i/(4*n)
        stud(x, 12.88, 3.45, 1.22, C, 1, 8)


def georgian(n):
    wrap(64*n, n)
    fill(64*n, n)
