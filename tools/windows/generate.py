"""Bake one north-facing OIK1 component bank for all timber windows.

Usage: python -B tools/windows/generate.py <erydon-public checkout>
No Minecraft classes, generated Java or installed resource packs are required.
"""
import argparse
import gzip
import hashlib
import json
import math
from pathlib import Path
import struct

from shapely.geometry import Point, Polygon, box
from shapely.geometry.polygon import orient
from shapely.ops import unary_union

from georgian import fixed_member, georgian_head
from gothic_head import gothic_head, tiles

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oikos"
WOOD, PANE, LEAD, BRONZE = 0, 3, 4, 5
MATERIAL = {"#stone": WOOD, "#pane": PANE, "#lead": LEAD}
# Outward winding in Minecraft axes. Each bit selects the high end of X,Y,Z.
FACES = dict(north=(0, 2, 3, 1), south=(4, 5, 7, 6), west=(0, 4, 6, 2),
             east=(1, 3, 7, 5), down=(0, 1, 5, 4), up=(2, 6, 7, 3))
PARTS = {
    "gothic": "head lower single_lh single_rh multi_lh multi_rh top_rail_lh top_rail_rh post",
    "georgian": ("closed_upper_single closed_lower_single open_upper_single_lh open_upper_single_rh "
                 "open_lower_single_lh open_lower_single_rh open_lower_multi_lh open_lower_multi_rh "
                 "open_upper_single_edge_lh open_upper_single_edge_rh open_upper_single_mid open_corner_post")
}


def point(e, i):
    v = [e["to" if i & (1 << k) else "from"][k] for k in range(3)]
    r = e.get("rotation")
    if r and r["angle"]:
        if r.get("rescale"):
            raise ValueError("Unexpected rescaled element")
        axis = "xyz".index(r["axis"])
        u, w = (axis+1) % 3, (axis+2) % 3
        a = math.radians(r["angle"])
        x, y = v[u] - r["origin"][u], v[w] - r["origin"][w]
        v[u] = r["origin"][u] + x * math.cos(a) - y * math.sin(a)
        v[w] = r["origin"][w] + x * math.sin(a) + y * math.cos(a)
    return tuple(v)


def clip(poly, distance):
    # Clip in double precision. Both arms of a mitre use the same diagonal.
    result = []
    for a, b in zip(poly[-1:] + poly[:-1], poly):
        da, db = distance(a), distance(b)
        if da * db < 0:
            t = da / (da - db)
            result.append(tuple(x + t*(y-x) for x, y in zip(a, b)))
        if db >= 0:
            result.append(b)
    return result


def normal(poly):
    a, b, c = poly[:3]
    p = [v-u for u,v in zip(a,b)]
    q = [v-u for u,v in zip(a,c)]
    return [p[j]*q[k] - p[k]*q[j] for j,k in ((1,2),(2,0),(0,1))]


def start_corner(poly):
    # GEOS can start a ring at a different corner across platforms. Preserve
    # the three reviewed arch faces' starting vertices before mitre clipping.
    # Only rotate a matching ring. Its positions and winding stay unchanged.
    anchors = {
        # arch spring / apex, expressed in the OIK1 grid
        (1536, 5992, 4096): (14848, 5992, 4096),
        (8653, 1556, 3512): (7731, 1556, 3512),
        (8192, 14191, 4096): (8192, 14191, 0),
    }
    points = [tuple(round(c * 1024) for c in p) for p in poly]
    for i, key in enumerate(points):
        if anchors.get(key) == points[(i + 1) % len(points)]:
            return poly[i:] + poly[:i]
    return poly


def faces(style, name, doc):
    gothic = style == 'gothic' and name == 'head'
    fanlight = style == 'georgian' and 'upper' in name
    if gothic or fanlight:
        merged = gothic_head(doc) if gothic else georgian_head(doc)
        yield from ((WOOD, start_corner(poly)) for poly in merged)
    if fanlight:
        jambs = unary_union([Polygon([(x,z) for x,y,z in face]) for face in merged
                             if all(y == 0 for x,y,z in face)])
    for e in doc["elements"]:
        wood = next(iter(e["faces"].values()))["texture"] == "#stone"
        if wood and (gothic or fanlight and fixed_member(e)):
            continue
        for side, face in e["faces"].items():
            material = MATERIAL[face["texture"]]
            # Horizontal pane caps are buried in the next pane or rail.
            if material == PANE and side in ("up", "down"):
                continue
            poly = [point(e, i) for i in FACES[side]]
            if fanlight:
                # A lead strip at the pivot can end inside the new jamb.
                # Keep the exposed strips and discard only fully covered caps.
                if (material == LEAD and side == "down" and all(y == 0 for x,y,z in poly)
                        and jambs.covers(Polygon([(x,z) for x,y,z in poly]))):
                    continue
                # Join the turned top rail at the rear of the fixed transom.
                if wood and e["from"][1] > 4:
                    poly = [(x, 4.852 if y < 5 else 5.852, z) for x,y,z in clip(poly, lambda p: p[2]-4)]
                elif wood or e["to"][1] <= 5.36:
                    poly = clip(poly, lambda p: 4.852-p[1])
            if len(poly) >= 3:
                yield material, poly


def sill_profile(doc, inward):
    # The three authoring boxes share a single profiled cross section.
    profile = unary_union([Polygon([point(e, i)[1:] for i in FACES["east"]]) for e in doc["elements"]])
    # Level the bearing edge to meet the underside of the frame.
    return orient(Polygon([(1.5 if y > 1.47 else y, 4-z if inward else z)
                           for y, z in list(profile.exterior.coords)[:-1]]).simplify(.002))


def sill(profile, end="", x0=0, x1=16, bearing=None):
    def side(v, right):
        y, z = v
        return ((16-z if right else z) if end == ("right" if right else "left") else (x1 if right else x0), y, z)
    for a, b in zip(profile.exterior.coords, list(profile.exterior.coords)[1:]):
        if bearing is not None:
            if bearing.boundary.distance(Point((a[0]+b[0])/2, (a[1]+b[1])/2)) < 1e-7:
                continue
        yield WOOD, [side(a, False), side(b, False), side(b, True), side(a, True)]
    for p in tiles(profile):
        if end != "left":
            yield WOOD, [side(v, False) for v in reversed(p)]
        if end != "right":
            yield WOOD, [side(v, True) for v in p]


def quadify(poly):
    # Match the exact 1/1024-texel grid of OIK1, including cut vertices.
    vertices = list(dict.fromkeys(tuple(round(v*1024)/1024 for v in p) for p in poly))
    while len(vertices) >= 3:
        face = vertices[:4]
        if sum(v*v for v in normal(face)) > 1e-14:
            yield face if len(face) == 4 else face+[face[-1]]
        vertices = vertices[:1] + vertices[3:]


def sections(material, poly):
    if len(poly) < 3:
        return
    # Split projecting sills at repeat boundaries before projecting any UVs.
    pieces = [poly]
    if material == WOOD:
        for axis in range(3):
            for value in (0,16):
                def delta(v):
                    return v[axis] - value
                divided = []
                for p in pieces:
                    spans = [delta(v) for v in p]
                    if min(spans) < -.0005 and max(spans) > .0005:
                        divided.extend((clip(p, delta), clip(p, lambda v: -delta(v))))
                    else:
                        divided.append(p)
                pieces = divided
    for p in pieces:
        for q in quadify(p):
            yield material, q


def prepare(parts, cut="", base=False):
    for kind, poly in parts:
        if base:
            poly = clip(poly, lambda p: p[1]-1.5)
        if cut:
            poly = clip(poly, (lambda p: p[0]-p[2]) if cut == "left" else (lambda p: 16-p[0]-p[2]))
        yield from sections(kind, poly)


def groups(source):
    for style, names in PARTS.items():
        folder = 'french_georgian' if style == 'georgian' else style
        def load(name):
            path = source/'models/block/window'/folder/f'window_{folder}_{name}.json'
            model = json.loads(path.read_text(encoding='utf8'))
            for index, element in enumerate(model["elements"]):
                for side, face in element["faces"].items():
                    if face.get("erydon_normal_offset", 0) != 0:
                        raise ValueError(f"{path} element {index}/{side}: cannot import a normal offset. "
                                         "Supply a fitted surface.")
            return model
        prefix = "window/" + style + "/"
        for name in names.split():
            doc = load(name)
            parts = list(faces(style, name, doc))
            closed = name == 'lower' or name.startswith('closed_')
            moving = name.endswith(('_lh','_rh')) and not name.startswith('top_rail')
            post = name in ('post', 'open_corner_post')
            turns = closed or name in ('head', 'open_upper_single_mid')
            if name == "open_corner_post":
                short = [(kind, clip(poly, lambda p: 4.852-p[1])) for kind,poly in parts]
                yield prefix + name + "_top", list(prepare(short))
                yield prefix + name + "_top_base", list(prepare(short, base=True))
            for end in ("", "left", "right") if turns else ("",):
                for base in (False, True) if closed or moving or post or name == "head" else (False,):
                    label = name + ("_base" if base else "") + ("_"+end if end else "")
                    mesh = list(prepare(parts, end, base))
                    yield prefix + label, mesh
                    if not end and not base and ("upper" in name or name == "head"):
                        budget = sum(len(e['faces']) for e in doc['elements'])
                        print(f'{style}/{name}: {len(mesh)} / {budget} source faces')
                        if len(mesh) > budget:
                            raise ValueError("Head exceeds source budget")
        profiles = [sill_profile(load("sill"), inward) for inward in (False, True)]
        # The moving bottom rail spans both stiles. Cope the pivot end to
        # each sill moulding and remove the contact faces inside the joint.
        for side, x0, x1, jamb in (("lh",13,16,0), ("rh",0,3,14.5)):
            key = prefix + "sill_" + side
            rail = box(0, 0, 1.5, 16)
            bare = list(prepare(sill(rail, x0=x0, x1=x1)))
            yield key, bare
            yield key+"_single", bare + list(prepare(sill(box(0,0,1.5,4), x0=jamb, x1=jamb+1.5)))
            for suffix, profile in zip(("_out", "_in"), profiles):
                cut = box(0, 4, 1.5, 16).difference(profile)
                # Discard any tiny island under the profiled nose.
                foot = orient(max(getattr(cut, "geoms", [cut]), key=lambda p: p.area))
                yield key+suffix, list(prepare(sill(foot, x0=x0, x1=x1, bearing=profile)))
        for end in ("", "left", "right"):
            suffix = "_"+end if end else ""
            rail = {"from": [0,0,0], "to": [16,1.5,4],
                    "faces": {s: {"texture":"#stone"} for s in FACES}}
            yield prefix+"rail"+suffix, list(prepare(faces(style,"rail",{"elements":[rail]}), end))
            for inward, profile in enumerate(profiles):
                name = ("sill_in" if inward else "sill")+suffix
                yield prefix+name, list(prepare(sill(profile, end)))


def casements(source):
    """Fit ERYDON's single-column casements to the same timber and glazing grid."""
    parts = json.loads((source / 'meshes/casement_windows.json').read_bytes())
    materials = dict(stone=WOOD, pane=PANE, lead=LEAD, bronze=BRONZE)
    for style in ('modern', 'romanesque', 'byzantine'):
        prefix = f'window/{style}/'

        def load(name):
            return [(materials[m], face) for m, faces in parts[style][name].items() for face in faces]

        # Separate caps let two touching windows omit just the buried ends,
        # without four copies of every tracery mesh or a per-quad world test.
        heads = ('head', 'head_single') if style == 'byzantine' else ('head',)
        for name in (*heads, 'bottom', 'flush', 'middle', 'sill', 'nose'):
            ledge = name in ('sill', 'nose')
            for inward in ((False, True) if ledge else (False,)):
                key = prefix + name + ('_in' if inward else '')
                caps = {0: [], 16: []}
                skin = []
                for kind, face in load(name):
                    if inward:
                        face = [(x, y, 4-z) for x, y, z in reversed(face)]
                    edge = face[0][0]
                    if edge in caps and all(x == edge for x, _, _ in face):
                        caps[edge].append((kind, face))
                    else:
                        skin.append((kind, face))
                if style == 'byzantine' and name in ('bottom', 'flush', 'middle'):
                    # ERYDON splits the 4-deep jamb where the adjacent sash
                    # stops. Only hide its front contact on a joined run.
                    depth = max(z for _, face in caps[16] for _, _, z in face)
                    exposed = [part for part in caps[0] if min(p[2] for p in part[1]) >= depth]
                    if not exposed:
                        raise ValueError(f'{key}: missing exposed jamb behind the sash')
                    for part in exposed:
                        caps[0].remove(part)
                        skin.append(part)
                yield key, list(prepare(skin))
                for edge, end in ((0, 'left'), (16, 'right')):
                    yield key + '_cap_' + end, list(prepare(caps[edge]))
                    if ledge:
                        # Projecting noses continue past the front plane to
                        # meet on the same mitre as the other arm of the sill.
                        cut = [(kind, [((z if edge == 0 else 16-z) if x == edge else x, y, z)
                                       for x, y, z in face]) for kind, face in skin]
                        yield key + '_' + end, list(prepare(cut))
                    else:
                        yield key + '_' + end, list(prepare(skin, end))
        for name in ('post', 'post_bottom', 'rail_lh', 'rail_rh'):
            yield prefix + name, list(prepare(load(name)))
        for name in ('bottom', 'flush', 'middle'):
            for hinge in ('_lh', '_rh'):
                key = prefix + name + hinge
                wing = load(name + hinge)
                yield key, list(prepare(wing))
                if style == 'romanesque' and name == 'bottom':
                    # Only this profile has a flat top beyond the back of
                    # the frame. Omit the hidden underside of the open leaf.
                    limit = 4 - min(z for _, face in load('sill') for _, y, z in face if y == 1.5)
                    fitted = [(kind, clip(face, lambda p: p[2]-limit) if all(y == 1.5 for _, y, _ in face)
                               else face) for kind, face in wing]
                    yield key + '_in', list(prepare(fitted))
        # Match the two-storey, centred inventory silhouettes of the other timbers.
        yield prefix + 'icon', [(kind, [(4 + x/2, dy + y/2, 7 + z/2) for x, y, z in face])
                                 for name, dy in [('head', 8), ('bottom', 0), ('sill', 0)]
                                 for kind, face in prepare(load(name))]


def pack(bank):
    data = bytearray(struct.pack(">4sH", b"OIK1", len(bank)))
    for name, mesh in sorted(bank.items()):
        data.extend(struct.pack(">H", len(name)) + name.encode("ascii") + struct.pack(">H",len(mesh)))
        for kind, q in mesh:
            data.append(kind)
            vector = normal(q)
            axis = max(range(3), key=lambda k: abs(vector[k]))
            projecting = kind == BRONZE and min(p[2] for p in q) < 0
            for x, y, z in reversed(q):
                depth = z + 16 if projecting else z
                u, v = (depth if axis == 0 else x), (depth if axis == 1 else 16-y)
                data.extend(struct.pack(">hhhHH", *(round(a*1024) for a in (16-x, y, z)),
                                        *(round(max(0,min(16,a))*1024) for a in (u,v))))
    # The reviewed OIK1 payload covers coordinates, material, winding and UVs
    # after clipping, mitres, rail selection and icon scaling. This catches
    # accidental displacement even when an importer uses a different name.
    digest = hashlib.sha256(data).hexdigest()
    if digest != "88c8d3002d315c219cc87449f33c31f0820641fb8efc3b6713e8896d7fe105e4":
        raise ValueError(f"Unreviewed timber window surfaces ({digest}). "
                         "Check all styles, sill joints, glazing and icons before updating the geometry digest.")
    return gzip.compress(data, compresslevel=9, mtime=0)


def icons(bank):
    """A complete two-row window centred on the inventory rotation axis."""
    for style, upper, lower in [("gothic", "head", "lower_base"),
                                ("georgian", "closed_upper_single", "closed_lower_single_base")]:
        prefix = "window/" + style + "/"
        icon = []
        for name, dy in [(upper,8),(lower,0),("rail",0)]:
            for kind, face in bank[prefix+name]:
                scaled = [(4+x/2, dy+y/2, 7+z/2) for x,y,z in face]
                # The Georgian pane and uprights continue through the middle
                # of the icon. Their paired end caps are buried at this join.
                if (style == "georgian" and kind in (WOOD, PANE)
                        and all(round(y*1024) == 8*1024 for x,y,z in scaled)):
                    continue
                icon.append((kind, scaled))
        bank[prefix+"icon"] = icon


def generate(erydon, out, check=False):
    source = erydon / "src/main/resources/assets/erydon"
    bank = dict(groups(source))
    icons(bank)
    bank.update(casements(source))
    payload = pack(bank)
    lead = (source / "textures/block/lead_black.png").read_bytes()
    for path, data in ((out / "windows/meshes.bin.gz", payload), (out / "textures/block/window/lead.png", lead)):
        if check:
            # zlib versions and the gzip OS byte vary between authoring machines.
            unpack = gzip.decompress if path.suffix == ".gz" else bytes
            if not path.is_file() or unpack(path.read_bytes()) != unpack(data):
                raise ValueError(f"Stale timber window resource: {path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f'{len(bank)} shared parts, {len(payload)} bytes')


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("erydon", type=Path)
    parser.add_argument("--check", action="store_true", help="compare without writing any files")
    args = parser.parse_args()
    generate(args.erydon, OUT, args.check)
