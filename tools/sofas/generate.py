"""Build the shared OIK3 sofa bank. Run python -B tools/sofas/generate.py [--check].

Each style is authored at one, two and three seats. Split the finished surface
at block planes without closing the cuts. For longer runs, repeat the middle
of the three-seat piece. Each cut must match the adjacent tile edge for edge.
"""
import argparse
from collections import Counter
import gzip
from math import hypot
from pathlib import Path
from struct import Struct, pack

from sofa import mesh
from modern import modern
from georgian import georgian
from gothic import gothic
from normals import smooth, _cross, _dot, _sub

BANK = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oikos/sofas/meshes.bin.gz"
TAGS = {'wood': 0, 'dark': 1, 'brass': 4, 'cloth': 5, 'border': 6}
ROLES = [('single',), ('pair_left', 'pair_right'), ('left', 'middle', 'right')]
VERTEX = Struct('>hhhHHbbb')
TILE = 16384


def clip(points, axis, value):
    """Bisect one polygon. Interpolate the two sides of a cut identically."""
    low, high = [], []
    a = points[-1]
    for b in points:
        if min(a[axis], b[axis]) < value < max(a[axis], b[axis]):
            p, q = sorted((a, b))
            t = (value-p[axis])/(q[axis]-p[axis])
            cross = tuple(value if i == axis else x+t*(y-x)
                          for i, (x, y) in enumerate(zip(p, q)))
            low.append(cross)
            high.append(cross)
        if b[axis] <= value:
            low.append(b)
        if b[axis] >= value:
            high.append(b)
        a = b
    return low, high


def divide(polys, axis, at):
    for poly in polys:
        if min(v[axis] for v in poly) < at < max(v[axis] for v in poly):
            yield from clip(poly, axis, at)
        else:
            yield poly


def emit(vertices, tile, kind):
    corners = []
    for x, y, z, *normal in vertices:
        pos = (round((x-64*tile)*256), round(y*256), round(z*256))
        if corners and corners[-1][:3] == pos:
            continue
        scale = 127/hypot(*normal)
        corners.append((*pos, *(round(n*scale) for n in normal)))
    if corners and corners[0][:3] == corners[-1][:3]:
        corners.pop()
    assert len(corners) >= 3
    # Decompose polygons with more than four vertices after clipping.
    for i in range(1, len(corners)-1, 2):
        quad = [corners[0], *corners[i:i+3]]
        a, b, c = quad[:3]
        area = _cross(_sub(b, a), _sub(c, a))
        if len(quad) == 4:
            area = tuple(u+v for u, v in zip(area, _cross(_sub(c, a), _sub(quad[3], a))))
        assert any(area)
        axis = max(range(3), key=lambda i:abs(area[i]))

        def vertex(v):
            x, y, z, *n = v
            u = z if axis == 0 else x
            v = z if axis == 1 else y/2
            return (x, y, z, 1024+round(u*14/16), 15360-round(v*14/16), *n)
        if len(quad) == 3:
            quad.append(quad[-1])
        yield kind, tuple(vertex(v) for v in quad)


def pieces(style, n):
    mesh.clear()
    style(n)
    groups = [[] for _ in range(n)]
    for row, normals in zip(mesh, smooth(mesh)):
        kind = TAGS[row['mat']]
        polys = [list(tuple(p)+normal for p, normal in zip(row['pts'], normals))]
        for k in range(1, n):
            polys = list(divide(polys, 0, 64*k))
        if kind in (0, 1):
            polys = list(divide(polys, 1, 64))
        for poly in polys:
            tile = min(n-1, int(sum(p[0] for p in poly)/(len(poly)*64)))
            groups[tile].extend(emit(poly, tile, kind))
    return dict(zip(ROLES[n-1], groups))


def edges(group, side):
    boundary = Counter()
    for kind, quad in group:
        for a, b in zip(quad, quad[1:]+quad[:1]):
            if a[0] != side or b[0] != side or a[:3] == b[:3]:
                continue
            aa, bb = a[1:3], b[1:3]
            if boundary[kind, bb, aa] > 0:
                boundary[kind, bb, aa] -= 1
            else:
                boundary[kind, aa, bb] += 1
    return +boundary


def seam(a, b):
    left = edges(a, TILE)
    right = Counter({(k, q, p):n for (k, p, q), n in edges(b, 0).items()})
    return left-right, right-left


def align_panels(groups):
    # The top and underside of a bench are long flat panels. Their fan
    # diagonals meet the two cut planes at different points. Subdivide
    # only those straight cuts to remove T-junctions on repeated seats.
    split = {}
    for unmatched in seam(groups['middle'], groups['middle']):
        for kind, p, q in unmatched:
            axis = 0 if p[0] == q[0] else 1
            assert p[axis] == q[axis], ('unequal edge profiles', kind, p, q)
            split.setdefault((kind, axis+1, p[axis]), set()).update((p[1-axis], q[1-axis]))

    def breaks(kind, a, b, planes):
        if a[0] not in planes or a[0] != b[0] or a[:3] == b[:3]:
            return []
        axis = 1 if a[1] == b[1] else 2
        if a[axis] != b[axis]:
            return []
        start, end = a[3-axis], b[3-axis]
        stations = sorted(split.get((kind, axis, a[axis]), ()), reverse=end < start)

        def station(z):
            v = [x+(z-start)*(y-x)/(end-start) for x, y in zip(a, b)]
            length = hypot(*v[5:])
            return tuple(map(round, v[:5]))+tuple(round(n*127/length) for n in v[5:])
        return [station(z) for z in stations if min(start, end) < z < max(start, end)]

    def conform(group, planes):
        for kind, quad in group:
            if not any(breaks(kind, a, b, planes) for a, b in zip(quad, quad[1:]+quad[:1])):
                yield kind, quad
                continue
            for tri in ((quad[0], quad[1], quad[2]), (quad[0], quad[2], quad[3])):
                if tri[1] == tri[2]:
                    continue
                for a, b, c in (tri, tri[1:]+tri[:1], tri[2:]+tri[:2]):
                    insert = breaks(kind, a, b, planes)
                    if insert:
                        for l, r in zip([a]+insert, insert+[b]):
                            yield kind, (l, r, c, c)
                        break
                else:
                    yield kind, (*tri, tri[-1])
    for role, planes in (('left', (TILE,)), ('middle', (0, TILE)), ('right', (0,))):
        groups[role] = list(conform(groups[role], planes))


def align_normals(groups):
    # A continuous bench crosses both cuts on the three-seat sofa. Blend
    # matching silk normals on these two profiles so longer benches have
    # no lighting seam. Match each side of a piping crease separately.
    profiles = {}
    for kind, quad in groups['middle']:
        if kind not in (5, 6):
            continue
        for v in quad:
            if v[0] in (0, TILE):
                pair = profiles.setdefault((kind, v[1:3]), {0: set(), TILE: set()})
                pair[v[0]].add(v[5:])

    def nearest(n, candidates):
        return max(sorted(candidates), key=lambda a: _dot(a, n) / hypot(*a))

    updates = {}
    for key, pair in profiles.items():
        left, right = pair[0], pair[TILE]
        if not right:
            continue
        for n in sorted(left):
            m = nearest(n, right)
            if nearest(m, left) != n or _dot(n, m) < .9 * hypot(*n) * hypot(*m):
                continue
            total = tuple(x + y for x, y in zip(m, n))
            average = tuple(round(q * 127 / hypot(*total)) for q in total)
            updates[key, n] = updates[key, m] = average

    def adjust(kind, vertex, planes):
        if vertex[0] not in planes:
            return vertex
        key = (kind, vertex[1:3]), vertex[5:]
        return vertex[:5] + updates.get(key, vertex[5:])

    for role, planes in (('left', (TILE,)), ('middle', (0, TILE)), ('right', (0,))):
        groups[role] = [(kind, tuple(adjust(kind, v, planes) for v in quad))
                        for kind, quad in groups[role]]


def validate(groups):
    for role, group in groups.items():
        seen = set()
        assert 0 < len(group) < 65536
        for kind, quad in group:
            assert kind in TAGS.values()
            for x, y, z, u, v, *normal in quad:
                assert 0 <= x <= TILE and 0 <= z <= TILE and 0 <= y <= TILE*1.6
                assert 1024 <= u <= 15360 and 1024 <= v <= 15360
                assert abs(hypot(*normal)-127) < 1
            if kind in (0, 1):
                heights = [p[1] for p in quad]
                assert not min(heights) < TILE < max(heights)
            positions = tuple(sorted(set(p[:3] for p in quad)))
            assert len(positions) == (3 if quad[2] == quad[3] else 4)
            assert positions not in seen, ('duplicate surface', role, positions)
            seen.add(positions)
            a, b, c, d = quad
            area = tuple(u+v for u, v in zip(_cross(_sub(b, a), _sub(c, a)),
                                         _cross(_sub(c, a), _sub(d, a))))
            assert all(_dot(area, p[5:]) > 0 for p in quad), ('winding or normal', role, quad)

    def silk_profile(group, side):
        return {(kind, v[1:3], v[5:]) for kind, quad in group
                if kind in (5, 6) for v in quad if v[0] == side}

    # These four transitions cover an arbitrary length run, also reversed.
    for l, r in [('pair_left', 'pair_right'), ('left', 'middle'), ('middle', 'middle'), ('middle', 'right')]:
        assert edges(groups[l], TILE)
        assert not any(seam(groups[l], groups[r])), ('unmatched join', l, r)
        # The two-seat modern bench has a sharp button fold at the cut.
        # The repeat cuts, in contrast, should all have identical lighting.
        if 'middle' in (l, r):
            assert silk_profile(groups[l], TILE) == silk_profile(groups[r], 0)


def generate():
    bank = {}
    for style in (modern, georgian, gothic):
        groups = {}
        for n in range(1, 4):
            groups.update(pieces(style, n))
        align_panels(groups)
        align_normals(groups)
        # Fit the actual two-seat profile into one item. Preserve its seam,
        # UVs and normals, without changing the six placement meshes.
        groups['icon'] = [
            (kind, tuple(((x + side*TILE)//2, (y + TILE//4)//2, (z + TILE//2)//2, *attrs)
                         for x, y, z, *attrs in quad))
            for side, part in enumerate(('pair_left', 'pair_right'))
            for kind, quad in groups[part]
        ]
        validate(groups)
        for role, quads in groups.items():
            bank[f'{style.__name__}/{role}'] = quads

    output = bytearray(pack('>4sH', b'OIK3', len(bank)))
    for group, quads in bank.items():
        name = group.encode('ascii')
        output.extend(pack('>H', len(name)))
        output.extend(name)
        output.extend(pack('>H', len(quads)))
        for kind, quad in quads:
            output.append(kind)
            for v in quad:
                output.extend(VERTEX.pack(*v))
    return bytes(output)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='validate geometry and compare the shipped bank')
    args = parser.parse_args()
    data = generate()
    if args.check:
        if gzip.decompress(BANK.read_bytes()) != data:
            raise SystemExit('Out-of-date sofa bank. Run tools/sofas/generate.py')
    else:
        BANK.parent.mkdir(parents=True, exist_ok=True)
        with BANK.open('wb') as file, gzip.GzipFile(filename='', mode='wb', fileobj=file, mtime=0) as packed:
            packed.write(data)
    print('Verified 21 sofa groups, including repeated centre seams.', BANK.stat().st_size, 'bytes')
