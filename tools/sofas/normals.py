"""Crease-aware silk normals in Oikos model coordinates."""
from collections import defaultdict
from math import atan2, cos, hypot, radians

_SMOOTH = frozenset(('cloth', 'border'))
_LIMIT = cos(radians(52))


def _dot(p, q):
    return p[0]*q[0] + p[1]*q[1] + p[2]*q[2]


def _cross(p, q):
    x, y, z = p
    a, b, c = q
    return y*c-z*b, z*a-x*c, x*b-y*a


def _sub(p, q):
    return p[0]-q[0], p[1]-q[1], p[2]-q[2]


def _unit(p, fallback):
    length = hypot(*p)
    return tuple(v/length for v in p) if length > 1e-12 else fallback


def smooth(rows):
    """Return one normal per input corner, leaving all positions untouched.

    Split fans at seams, steep bends, open edges and non-manifold junctions.
    """
    normals, parents, weights, corners = [], [], [], []
    edges = defaultdict(list)
    for f, row in enumerate(rows):
        pts = [tuple(p) for p in row["pts"]]
        # Signed triangle areas for a fan, including nonplanar quads.
        rays = [_sub(p, pts[0]) for p in pts[1:]]
        area = [_cross(a, b) for a, b in zip(rays, rays[1:])]
        n = _unit(tuple(map(sum, zip(*area))), (0., 0., 1.))
        normals.append([n]*len(pts))
        cloth = row['mat'] in _SMOOTH
        start = len(parents)
        for i, p in enumerate(pts):
            j = (i+1) % len(pts)
            q = pts[j]
            edge = (p, q) if p < q else (q, p)
            if not cloth:
                # A third incident face should prevent a fabric join.
                edges[edge].append(None)
                continue
            edges[edge].append((p, start+i, start+j))
            a, b = _sub(pts[i-1], p), _sub(q, p)
            angle = atan2(hypot(*_cross(a, b)), _dot(a, b))
            parents.append(start+i)
            corners.append((f, i, n))
            weights.append(tuple(angle*t for t in n))

    def root(k):
        while parents[k] != k:
            parents[k] = parents[parents[k]]
            k = parents[k]
        return k

    for pair in edges.values():
        if len(pair) != 2 or None in pair:
            continue
        (p, a, b), (q, c, d) = pair
        if p == q or _dot(corners[a][2], corners[c][2]) < _LIMIT:
            continue
        # Opposite directed half-edges match at both endpoints.
        parents[root(a)] = root(d)
        parents[root(b)] = root(c)

    totals = defaultdict(lambda: [0., 0., 0.])
    for k, weight in enumerate(weights):
        total = totals[root(k)]
        for axis in range(3):
            total[axis] += weight[axis]
    for k, (f, i, n) in enumerate(corners):
        result = _unit(totals[root(k)], n)
        if _dot(n, result) > 0:
            normals[f][i] = result
    return normals
