"""Build the timber shell of the Gothic window head from ERYDON's master.

Coordinates are in Blockbench units (16 per block), facing north. The panes and
lead are independent materials and stay with the caller. Requires Shapely 2.1.
"""

from collections import defaultdict
import math
import struct

from shapely import constrained_delaunay_triangles, set_precision, snap
from shapely.geometry import LineString, Point, Polygon, box
from shapely.geometry.polygon import orient
from shapely.ops import unary_union


FRAME = {"Lintel", "Transom", "Head jamb", "Pointed arch", "Splayed jamb", "Spandrel", "Spandrel foot"}
TRACERY = {"Central stem", "Lancet return", "Lancet point", "Lancet spring"}
FRONT, BACK = .57, 3.43  # The original stem, inset from the 4/16 frame on each side.
GRID = 1e-9


def _polygons(shape):
    if shape.is_empty:
        return
    if shape.geom_type == "Polygon":
        yield shape
    elif hasattr(shape, "geoms"):
        for part in shape.geoms:
            yield from _polygons(part)


def tiles(shape):
    """Yield counterclockwise triangles or convex quads without bridging holes.

    Follow ERYDON's large-column mesher, favouring the longest shared diagonal.
    Every corner must survive both possible triangle splits in a chunk renderer.
    """
    for part in _polygons(shape):
        triangles = [p for p in constrained_delaunay_triangles(part).geoms if p.area > 1e-12]
        edges = defaultdict(list)
        for i, triangle in enumerate(triangles):
            ring = triangle.exterior.coords
            for a, b in zip(ring, ring[1:]):
                edges[tuple(sorted((a, b)))].append(i)
        pairs = [(-math.dist(*edge), *indices) for edge, indices in edges.items() if len(indices) == 2]
        used = set()
        for _, i, j in sorted(pairs):
            if i in used or j in used:
                continue
            merged = triangles[i].union(triangles[j])
            if merged.geom_type != "Polygon" or abs(merged.convex_hull.area - merged.area) >= 1e-10:
                continue
            points = list(orient(merged).exterior.coords)[:-1]
            if len(points) != 4 or any(Polygon([points[k-1], points[k], points[(k+1) % 4]]).area < 1e-8
                                       for k in range(4)):
                continue
            used.update((i, j))
            yield points
        for i, triangle in enumerate(triangles):
            if i not in used:
                yield list(orient(triangle).exterior.coords)[:-1]


def _outline(element):
    x1, y1, _ = element["from"]
    x2, y2, _ = element["to"]
    corners = [(x2, y1), (x1, y1), (x1, y2), (x2, y2)]
    rotation = element.get("rotation")
    if not rotation or not rotation["angle"]:
        return Polygon(corners)
    if rotation["axis"] != "z" or rotation.get("rescale"):
        raise ValueError("Gothic head expects a flat XY profile")
    ox, oy, _ = rotation["origin"]
    angle = math.radians(rotation["angle"])
    c, s = math.cos(angle), math.sin(angle)
    return Polygon([((x-ox)*c - (y-oy)*s + ox, (x-ox)*s + (y-oy)*c + oy) for x, y in corners])


def profiles(model):
    """Outer frame and complete silhouette before trimming intersections."""
    frame, full = [], []
    for element in model["elements"]:
        if element["faces"].get("north", {}).get("texture") != "#stone":
            continue
        name = element["name"]
        if name not in FRAME | TRACERY:
            raise ValueError(f"Unclassified relief in Gothic head: {name}")
        full.append(_outline(element))
        if name in FRAME:
            frame.append(full[-1])
    return unary_union(frame).simplify(GRID), unary_union(full).simplify(GRID)


def _mitred(profile):
    # Extend the long straight edges past the small teeth from the intersecting
    # construction boxes. Reject changes to the apertures or larger details.
    def det(x, y):
        return x[0]*y[1] - x[1]*y[0]

    def sub(p, q):
        return p[0]-q[0], p[1]-q[1]

    def ring(path):
        runs = [(p, q) for p, q in zip(path.coords, path.coords[1:]) if math.dist(p, q) > .15]
        vertices = []
        for (a, b), (c, d) in zip(runs[-1:] + runs[:-1], runs):
            if b == c:
                vertices.append(b)
                continue
            u, v, gap = sub(b, a), sub(d, c), sub(c, b)
            if abs(det(u, v)) < GRID:
                if abs(det(u, gap)) >= GRID:
                    raise ValueError("Separate parallel edges cannot share a mitre")
                continue
            t = det(gap, v) / det(u, v)
            joint = b[0] + t*u[0], b[1] + t*u[1]
            if max(math.dist(joint, p) for p in (b, c)) >= .09:
                raise ValueError("Gothic mitre exceeds its local allowance")
            vertices.append(joint)
        return vertices

    result = Polygon(ring(profile.exterior), [ring(r) for r in profile.interiors])
    if not result.is_valid or len(result.interiors) != len(profile.interiors):
        raise ValueError("Gothic mitre changed the window openings")
    if result.symmetric_difference(profile).area >= .004:
        raise ValueError("Gothic mitre changed too much of the projected profile")
    return result


def _segments(profile):
    for part in _polygons(profile):
        shape = orient(part)
        for ring in (shape.exterior, *shape.interiors):
            yield from zip(ring.coords, ring.coords[1:])


def shell(frame, full, front=FRONT, back=BACK, holes=3):
    """Extrude nested contours into a four-unit frame and recessed tracery.

    Emit polygons in outward winding. The caller pads triangles for the renderer.
    Pass holes=None for masters with varying aperture counts.
    """
    if not 0 < front < back < 4:
        raise ValueError("Tracery must fit within the frame depth")
    # Split the boundary at the contacts only on the inner wall. This retains
    # an unbroken edge on the visible face of the rail.
    outline = set_precision(frame, GRID)
    outer = set_precision(snap(frame, full, 1e-7), GRID)
    combined = set_precision(snap(full, frame, 1e-7), GRID)
    if not combined.covers(outer):
        raise ValueError("Expected nested window profiles")
    if holes is not None and sum(len(p.interiors) for p in _polygons(combined)) != holes:
        raise ValueError(f"Expected {holes} window apertures")
    inset = combined - outer
    for shape, near, far in [(outline, 0., 4.), (inset, front, back)]:
        for tile in tiles(shape):
            yield [(*v, near) for v in reversed(tile)]
            yield [(*v, far) for v in tile]

    for p, q in _segments(inset):
        if combined.boundary.covers(LineString([p, q])):
            yield [(*p, front), (*q, front), (*q, back), (*p, back)]

    # Cut the stem and lancet contacts out of the frame's interior walls.
    contacts = [(a, b) for a, b in _segments(outer) if inset.boundary.covers(LineString([a, b]))]
    for p, q in _segments(outline):
        line = LineString([p, q])
        knots = {0.: p, 1.: q}
        wall = box(0, 0, 1, 4)
        for a, b in contacts:
            if max(line.distance(Point(v)) for v in (a, b)) > 1e-7:
                continue
            lo, hi = (line.project(Point(v), normalized=True) for v in (a, b))
            knots[lo], knots[hi] = a, b
            wall = wall.difference(box(lo, front, hi, back))
        for tile in tiles(wall):
            yield [(*knots[t], z) for t, z in tile]


def gothic_head(model):
    """Return outward-wound timber quads. Triangles repeat the last vertex."""
    frame, full = profiles(model)
    result = []
    for face in shell(_mitred(frame), _mitred(full)):
        quad = [struct.unpack("fff", struct.pack("fff", *vertex)) for vertex in face]
        if len(quad) == 3:
            quad.append(quad[-1])
        result.append(quad)
    if len(result) > 90:
        raise ValueError("Gothic head exceeds its 90 timber face budget")
    return result
