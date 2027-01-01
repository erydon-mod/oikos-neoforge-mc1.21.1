"""Oikos Gothic sofa. Upholstered back, carved open crown and scalloped rail."""
from sofa import mesh, face, link, block, rect, loft, post, triangulate, C, W, D, SIDES
from math import pi, sin, cos, hypot


def bead(points, depth, thick=1.7, reach=2.7, mat=W):
    # An oval timber fillet following the design line, broad at its springing.
    rings = []
    for j, (x, y) in enumerate(points):
        a, b = points[max(j-1, 0)], points[min(j+1, len(points)-1)]
        dx, dy = b[0]-a[0], b[1]-a[1]
        rad = thick(j/(len(points)-1)) if callable(thick) else thick
        sc = rad/hypot(dx, dy)
        z = depth(x, y) if callable(depth) else depth
        ring = [(x-dy*r*sc, y+dx*r*sc, z+t*reach) for r, t in
              [(-1, .64), (-1, -.3), (-.58, -.82), (0, -1), (.58, -.82), (1, -.3), (1, .64)]]
        rings.append((mat, ring))
    loft(rings)


def petal(x, y, sx, sy, z):
    # Fluted, ridged palmette. Each leaf has a true ridge and tapers to its tip.
    for f in (-1, 0, 1):
        path = [(x+sx*f*u, y+sy*v) for u, v in
              ([(0, 0), (0, .29), (0, .61), (0, .8), (0, 1)] if not f else
               [(.11, .08), (.31, .35), (.68, .52), (.90, .51), (1, .39)])]
        bead(path, z, lambda v:sx*(.025+.162*sin(pi*v)), sx*.25)


def carving(cx, y, span, rise, z, curve=None):
    # Mirrored S scrolls flank a leaf. The same design hangs from the seat.
    for side in SIDES:
        step = side*span
        pts = [(1, 0), (.88, .037), (.76, .12), (.63, .32), (.50, .525), (.365, .60), (.224, .53),
             (.136, .39), (.17, .245), (.285, .167), (.40, .185), (.458, .284), (.409, .37), (.324, .364)]
        path = [(cx+u*step, (curve(cx+u*step) if curve else y)+v*rise) for u, v in pts]
        bead(path, z, lambda v:min(abs(rise)*.099, 1.85)*(.95+.24*sin(pi*v)-.41*v**8), 1.96)
    petal(cx, y-.025*rise, span*.35, rise*.94, z-.89)
    if rise > 14:
        # Paired leaves turn back in towards a fluted shell above the eye.
        for s in SIDES:
            path = [(cx+s*span*u, (curve(cx+s*span*u) if curve else y)+rise*v) for u, v in
                   [(1., 0), (.84, .089), (.65, .39), (.47, .715), (.29, .79), (.16, .77), (.074, .65), (.034, .58)]]
            bead(path, z+1, lambda t:1.23+.39*sin(pi*t), 1.35)


def ytop(w, x):
    u = (x-w*.5)/(w*.5-7)
    return 77+2.7*cos(pi*u)+min(1.45, w/128)*cos(3*pi*u)+5.9*abs(u)**7


def back(w, n):
    nx = [0, 6, 14, 22][n]
    ny = 5

    def panel(i, j, d=0):
        x = 7+(w-14)*i/nx
        if n == 3:
            u = min(i, nx-i)
            x = 7+u*57/7 if u <= 7 else 64+8*(u-7)
            if i > nx/2:
                x = w-x
        y = 30+(ytop(w, x)-30)*j/ny
        k = abs(2*i/nx-1)
        return x, y, 45.6+.181*(y-30)-3.8*k**4 - d
    # Button pockets share a small ring with the four pleats around each fold.

    def pad(pt):
        x, y = pt
        return 0 < x < nx and 0 < y < ny

    def cell(a, b, c):

        def Q(r, t, d):
            i, j = [a[v]*(1-r)+r*((1-t)*b[v]+t*c[v]) for v in (0, 1)]
            return panel(i, j, d*min(1, 1.3*i, 1.3*(nx-i), 1.4*j, 1.4*(ny-j)))
        p = Q(0, 0, 3.03)
        mid = [Q(.64, 0, 2.37), Q(.61, .5, 2.81), Q(.64, 1, 2.37)]
        outer = [Q(.889, 0, -.88), Q(.88, .22, 1.46), Q(.89, .5, 2), Q(.88, .78, 1.46), Q(.889, 1, -.88)]
        seam = [Q(1, .0785 if pad(b) else 0, -.92), Q(1, .265, .62), Q(1, .5, 1.58),
              Q(1, .735, .62), Q(1, .9215 if pad(c) else 1, -.92)]
        face(C, p, mid[0], mid[1])
        face(C, p, mid[1], mid[2])
        face(C, mid[0], outer[0], outer[1])
        face(C, mid[0], outer[1], outer[2], mid[1])
        face(C, mid[1], outer[2], outer[3], mid[2])
        face(C, mid[2], outer[3], outer[4])
        link(C, seam, outer, False)
    for i in range(nx):
        for j in range(ny):
            a, b, c, d = (i, j), (i, j+1), (i+1, j+1), (i+1, j)
            if (i+j)%2 == 0:
                a, b, c, d = b, c, d, a
            cell(a, b, d)
            cell(c, d, b)
    for i in range(1, nx):
        for j in range(1, ny):
            if (i+j)%2:
                continue
            ring = [panel(i+r*cos(a), j+r*sin(a), -.92 if k%2 else -.88) for k in range(8)
                  for r, a in [(.0785*2**.5 if k%2 else .111, -pi*k/4)]]
            for k in range(8):
                face(C, ring[k-1], ring[k], panel(i, j, .41))

    def edge(t, k):
        return [(t+x) for x in ((0, .64, .889) if (t+k)%2 else (0, .111, .36))]
    stations = [u for i in range(nx) for u in edge(i, ny)]+[nx]
    rail = []
    for k, u in enumerate(stations):
        x, y, z = panel(u, ny)
        rail.append((x, y+1.77))
        path = [(x, y, z), (x, y+1.6, z+1.8), (x, y+2, z+4), (x, y+.3, z+7.5),
              (x, y-2, z+8.5), (x, 23, 58), (x, 23, 45), panel(u, 0)]
        if k:
            link(C, prev, path, False)
        prev = path
        if k == 0 or k == len(stations)-1:
            outline = path+[panel(u, t) for j in range(ny) for t in edge(j, 0) if t > 0]
            for j in range(len(outline)):
                pts = [outline[j-1], outline[j], (x, 50, 52)]
                face(C, *(pts if k else pts[::-1]))

    def line(x, y):
        return 45.4+.181*(y-30)-3.8*abs((2*x-w)/(w-14))**4
    bead(rail, line, 2.21, 3.1)
    bead([(x, y-1.53) for x, y in rail], lambda x, y:line(x, y)-1.53, .58, .92)
    # The centre rises highest. Smaller flourishes span the outer rails.
    centre = w/2
    crownWidth = 32 if n == 3 else min(28, (w-13)*.46)

    def ledge(x):
        return ytop(w, x)+2.82
    carving(centre, ledge(centre), crownWidth, 17.7, 55.6, ledge)
    for s in SIDES:

        def X(u):
            return centre+s*(centre-u)
        for j in range(n-1):
            gap = (centre-crownWidth-7)/(n-1)
            xx = X(7+gap*(.5+j))
            carving(xx, ledge(xx), gap*.5, 10.25, line(xx, 79)+.47, ledge)
        # Reverse scrolls frame the sides of the padded back.
        path = [(10, 46), (6, 53), (6, 62), (6.5, 71), (7, 77), (6.1, 81.4), (4, 83.5),
              (3.15, 83.1), (2.12, 80.94), (2.28, 78.5), (3.8, 77.5), (5.18, 78.54)]
        bead([(X(a), b) for a, b in path], lambda x, y:line(x, y)+.25, lambda v:2.19-1.38*v**4, 2.52)
        bead([(X(a), b) for a, b in ((6, 56), (2.5, 58), (1.55, 61), (2.0, 65), (3.3, 68.6), (3.6, 73), (2, 77.4))],
             lambda x, y:line(x, y)+1.2, 1.2, 2.16)


def lower(w, n):
    feet = [10]+[64*j for j in range(1, n)]+[w-10]
    for x in feet:
        for z in (7, 53):
            post(x, z, [(0, 2.31, D), (1, 2.52, W), (2.6, 3.1, W), (4.55, 2.88, W),
                      (5.4, 2.27, D), (6.4, 2.55, W), (13.7, 3.96, W), (16.5, 4.54, W), (20, 3.56, W)], 8, end=False)
        bead([(x, 6.2), (x, 9.6), (x, 14.2), (x, 16.85)], lambda u, v:5-.165*v, lambda a:.24+1.32*sin(pi*a), 1.04)
    for a, b in zip(feet, feet[1:]):
        carving((a+b)/2, 17.36, (b-a)/2, -11, 6)
    block(6, w-6, 5.6, 59, [(16.5, 1.45, 1.9, W), (17, .07, 1.9, W), (18.5, 0, 1.95, W),
                         (19.66, .93, 1.85, D), (20.07, .7, 1.5, C), (22.42, .38, 2.1, C), (23.5, 1, 2.2, C)], 2)
    bead([(x, 17.96+.65*sin(j*pi/4)**2) for j, x in enumerate(
        [a+(b-a)*k/8 for a, b in zip(feet, feet[1:]) for k in range(8)]+[feet[-1]])], 5.3, 1.52, 1.76)
    rings = []
    for y, d in [(22.75, 2), (23.44, .88), (24.06, .14), (24.6, .4), (28.64, .28), (31.55, .57),
                (32.55, .12), (33.02, .53), (33.71, 1.26), (34.52, 3.4), (34.96, 6.2)]:
        ring = [(w/2+u, y, 23.85-v) for u, v in rect(w/2-14.4-d, 20.55-d, max(1.2, 3.11-.28*d), 3)]
        rings.append((C, ring))
    loft(rings)


def arms(w):
    for side in SIDES:

        def X(x):
            return x if side < 0 else w-x
        shape = [(6.4, 21), (12.2, 21), (13.9, 24.4), (14.4, 34), (15.8, 42), (15.2, 47.2), (13.2, 49.66),
               (9, 51.1), (5.6, 51.12), (2.71, 50.42), (.76, 48.1), (.27, 45.5), (.95, 42.3),
               (3.44, 39.9), (5.54, 39), (6, 30)]
        rings = []
        for z, r, dy in [(4.2, .73, -2), (3.56, .9, -1.52), (5, .985, -.72), (8, 1, 0), (14, 1, 1),
                       (25, .97, 1.08), (34, .946, 1.13), (43, .89, 1.26), (48, .82, 2.11)]:
            ring = [(X(8.4+(x-8.4)*r), y+(y-21)/30*dy, z) for x, y in shape]
            rings.append((C, ring if side < 0 else ring[::-1]))
        loft(rings, False, False)
        triangulate(C, rings[0][1])
        triangulate(C, rings[-1][1], False)
        path = [(9.5, 17.9), (8, 23), (7, 29), (7.7, 34), (9.6, 39.25), (10.4, 43.6), (9.16, 46.77),
              (6.2, 48.04), (3.36, 47.19), (2.28, 44.77), (3.12, 42.25), (5.05, 41.66), (6.95, 42.89), (6.55, 44.78)]
        bead([(X(x), y) for x, y in path], 3.16, lambda t:2.25-1.14*t**4, 2.54)
        bead([(X(8.99), 18.5), (X(8), 22), (X(7), 28), (X(7.7), 34)], 1.5, lambda t:.4+.8*sin(pi*t), 1.2)


def gothic(n):
    mesh.clear()
    lower(64*n, n)
    back(64*n, n)
    arms(64*n)
    return mesh
