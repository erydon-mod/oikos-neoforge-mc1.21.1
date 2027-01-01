"""Check the Gothic head and packed Georgian fanlights with ERYDON's model auditor.

python -B tools/windows/check_gothic_head.py <erydon-checkout> [--preview]
"""

import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
import sys

import numpy as np
from shapely.geometry import Polygon
from shapely.ops import unary_union

from georgian import fixed_member, georgian_head
from gothic_head import FRONT, BACK, gothic_head, profiles, _mitred

HEAD = "src/main/resources/assets/erydon/models/block/window/gothic/window_gothic_head.json"
FANLIGHTS = ("closed_upper_single", "open_upper_single_lh", "open_upper_single_rh", "open_upper_single_mid",
             "open_upper_single_edge_lh", "open_upper_single_edge_rh")


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def check_overlaps(audit, name, quads):
    # Give each face a separate element. The audit skips self-pairs.
    probe = {"elements": [{"from": [0, 0, 0], "to": [16, 16, 16],
                           "faces": {"north": {"texture": "#stone", "erydon_vertices": [list(p) for p in q]}}}
                          for q in quads]}
    result = audit.scan_model_document(probe, relative_path=name+".json", raw_authoring=True,
                                       enable_raw_transforms=True,
                                       source_sha256=hashlib.sha256(json.dumps(probe).encode()).hexdigest())
    require(result["status"] == "scanned" and not result["unsupported"] and not result["findings"],
            f"{name} failed the ERYDON overlap audit")


def shell_metrics(quads, audit):
    check_overlaps(audit, "timber_head", quads)
    edges = Counter()
    volume = 0.
    caps = defaultdict(list)
    for quad in quads:
        face = quad[:-1] if quad[2] == quad[3] else quad
        edges.update(zip(face, face[1:] + face[:1]))
        points = np.asarray(face)
        require(points.min() >= 0 and points.max() <= 16, "Vertex outside the block")
        for a, b, c in zip(points, np.roll(points, -1, axis=0), np.roll(points, -2, axis=0)):
            require(np.linalg.norm(np.cross(b-a, c-a)) > 1e-8, "Collapsed triangle")
        for b, c in zip(points[1:], points[2:]):
            volume += np.dot(points[0], np.cross(b, c)) / 6
        if all(p[2] == face[0][2] for p in face):
            caps[round(face[0][2], 6)].append(Polygon(points[:, :2]))
    require(all(n == 1 and edges[q, p] == 1 for (p, q), n in edges.items()),
            "Open edge, T-junction or reversed face")

    return len(edges)//2, volume, caps


def check(model, quads, audit):
    paired, volume, caps = shell_metrics(quads, audit)
    source, silhouette = profiles(model)
    frame, full = _mitred(source), _mitred(silhouette)
    require(set(caps) == {0, FRONT, BACK, 4}, "Unexpected surface depth")
    for z, parts in caps.items():
        target = frame if z in (0, 4) else full - frame
        union = unary_union(parts)
        require(abs(sum(p.area for p in parts) - union.area) < 1e-7, "Overlapping timber faces")
        require(target.symmetric_difference(union).area < .00005, "Uncovered timber")
    expected = 4*frame.area + (BACK-FRONT)*(full.area-frame.area)
    require(abs(volume - expected) < .0002, "Volume or winding mismatch")
    require(len(full.interiors) == 3, "Missing lancet or upper light")
    require(full.boundary.hausdorff_distance(silhouette.boundary) < .023, "Aperture moved")
    require(frame.boundary.hausdorff_distance(source.boundary) < .032, "Tracery moved")
    materials = Counter(f["texture"] for e in model["elements"] for f in e["faces"].values())
    require(materials == {"#stone": 98, "#pane": 2, "#lead": 16}, "Recheck the source face budget")
    require(len(quads) <= materials["#stone"], "Increased timber face count")
    print(f"Head   {materials['#stone']} to {len(quads)} frame faces, {len(caps)//2} depths on each side")
    print(f"Shell  {paired} paired edges, {len(full.interiors)} openings, no overlaps")
    print(f"Change in projected area   {full.symmetric_difference(silhouette).area:.6f} / 256 square units")


def packed_checks(erydon, timber, audit):
    from cabinets.preview import groups
    bank = groups("windows")

    def decode(vertices):
        actual = vertices[:, ::-1, :3] / 4
        actual[:, :, 0] = 16 - actual[:, :, 0]
        return actual

    # Check the assembled parts too, including glass, lead and scaled icons.
    for name, (_, vertices) in bank.items():
        check_overlaps(audit, name, decode(vertices).tolist())
    print(f"Packed parts   {len(bank)} checked, no overlapping faces")

    # Parts that are individually sound can still fight where two mitres
    # meet, at a hinge, or under a fanlight. Check their actual combinations.
    count = 0
    for style in ("georgian", "gothic"):
        def join(*names):
            return np.concatenate([decode(bank[f"window/{style}/{name}"][1]) for name in names])

        def check_row(names, corner=False):
            nonlocal count
            if corner:
                arm = join(*(name + "_right" for name in names))
                arm[:, :, 0], arm[:, :, 2] = arm[:, :, 2].copy(), 16 - arm[:, :, 0]
                faces = np.concatenate([arm, join(*(name + "_left" for name in names))])
            else:
                faces = join(*names)
            check_overlaps(audit, style + "/" + "+".join(names), faces.tolist())
            count += 1

        gothic = style == "gothic"
        for ledge, foot in [("sill", "_out"), ("sill_in", "_in"), (None, "")]:
            trim = [ledge] if ledge else []
            base = "_base" if ledge else ""
            for body in (["head" + base, "lower_base"] if gothic else
                         ["closed_upper_single_base", "closed_lower_single_base"]):
                for corner in (True, False):
                    check_row([body] + (trim or ([] if body == "head" else ["rail"])), corner)
            for hand in ("lh", "rh"):
                for part in (["single", "multi"] if gothic else ["open_lower_single", "open_lower_multi",
                                                               "open_upper_single", "open_upper_single_edge"]):
                    suffix = foot or ("_single" if part.endswith("single") else "")
                    check_row([part+"_"+hand+"_base", "sill_"+hand+suffix] + trim)
            for top in (False, True):
                if gothic and top:
                    continue
                post = "post" if gothic else "open_corner_post" + ("_top" if top else "")
                pieces = (["open_upper_single_mid"] if top else []) + trim
                fixed = join(post + base, *(part+"_left" for part in pieces))
                if pieces:
                    arm = join(*(part+"_right" for part in pieces))
                    arm[:, :, 0], arm[:, :, 2] = arm[:, :, 2].copy(), 16 - arm[:, :, 0]
                    fixed = np.concatenate([fixed, arm])
                check_overlaps(audit, style + "/" + post + base, fixed.tolist())
                count += 1
    print(f"Window joints   {count} assemblies checked, no overlapping faces")

    def verify(name, faces):
        kinds, vertices = bank["window/" + name]
        actual = decode(vertices[kinds == 0])
        # Fixed frames precede the moving sash in the same component.
        actual = actual[:len(faces)]
        expected = np.array([(q + [q[-1]])[:4] for q in faces])
        require(np.array_equal(actual, np.round(expected * 1024) / 1024), f"Stale packed geometry in {name}")
        for grid in (1024, 128):
            # Exact OIK1 positions, then a lower precision rendering grid.
            packed = np.round(actual * grid) / grid
            quads = [[tuple(p) for p in q] for q in packed]
            _, volume, caps = shell_metrics(quads, audit)
            require(volume > 0 and len(caps) == 4, f"Lost a relief plane in {name}")

    verify("gothic/head", timber)
    folder = (erydon / HEAD).parents[1] / "french_georgian"
    for name in FANLIGHTS:
        model = json.loads((folder / f"window_french_georgian_{name}.json").read_text(encoding="utf8"))
        budget = sum(len(e["faces"]) for e in model["elements"]
                     if fixed_member(e) and next(iter(e["faces"].values()))["texture"] == "#stone")
        merged = georgian_head(model)
        require(len(merged) <= budget, f"Increased face count in {name}")
        verify("georgian/" + name, merged)
        print(f"{name}   {budget} to {len(merged)} fixed timber faces")
    print("Packed shells   7 matched, closed, outward and overlap-free on both grids")


def comparison(model, quads, audit):
    from PIL import Image, ImageDraw
    from cabinets.preview import OUT, INK, PAPER, COPPER, page, font, put, project_wood, render_mesh

    original = []
    for element in model["elements"]:
        transform = audit._parse_vanilla_rotation(element.get("rotation"))
        for side, data in element["faces"].items():
            if data["texture"] == "#stone":
                corners = audit._local_face_vertices(element["from"], element["to"], side)
                original.append([audit._transform_vertex(p, transform) for p in corners])

    def render(faces):
        # Reflect X and winding from block space to the studio.
        vertices = np.zeros((len(faces), 4, 5))
        vertices[:, :, :3] = np.asarray(faces)[:, ::-1] * 4
        vertices[:, :, 0] = 64 - vertices[:, :, 0]
        kinds = np.zeros(len(faces), dtype=int)
        tiles = project_wood(vertices, kinds, 0)
        return render_mesh("oak", (kinds, vertices, tiles), -39, -12, 448)

    def depth_view(faces):
        # Give each authored step an equal interval on the colour scale.
        groups = defaultdict(list)
        for face in faces:
            z = face[0][2]
            if z < 1 and all(p[2] == z for p in face):
                groups[z].append([((16-x)*100, (16-y)*100) for x, y, _ in face])
        canvas = Image.new("RGBA", (1600, 1600), PAPER)
        pen = ImageDraw.Draw(canvas)
        for i, z in enumerate(sorted(groups, reverse=True)):
            t = i / (len(groups)-1)
            colour = tuple(round((1-t)*a + t*b) for a, b in zip((26, 66, 69), (212, 156, 94)))
            for polygon in groups[z]:
                pen.polygon(polygon, fill=colour)
        return canvas.resize((400, 400), Image.Resampling.LANCZOS), len(groups)

    sheet, draw = page("The Gothic window head", 2048, 902)
    draw.text((1990, 116), "Oak    /    Frame and tracery", font=font(24), fill=COPPER, anchor="rs")
    for y in (154, 803):
        draw.line((58, y, 1990, y), fill="#cebfaf", width=2)
    draw.line((1024, 187, 1024, 758), fill="#cebfaf", width=2)
    for centre, title, faces in [(534, "Original elements", original), (1514, "Continuous mesh", quads)]:
        draw.text((centre, 193), title, font=font(36, True), fill=INK, anchor="mt")
        relief, count = depth_view(faces)
        put(sheet, render(faces), centre-224, 262)
        put(sheet, relief, centre+216, 286)
        for x, label in [(centre-224, f"{len(faces)} timber faces"), (centre+216, f"{count} surface depths")]:
            draw.text((x, 742), label, font=font(25), fill=COPPER, anchor="mm")
    draw.text((1024, 849), "Each colour on the front view marks one depth. The three openings remain clear.",
              font=font(24), fill=INK, anchor="mm")
    sheet.save(OUT/"gothic-head.png")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("erydon", type=Path)
    parser.add_argument("--preview", action="store_true")
    args = parser.parse_args()
    sys.path.insert(0, str(args.erydon/"tools"))
    import model_z_fighting_safety
    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
    source = json.loads((args.erydon/HEAD).read_text(encoding="utf-8"))
    timber = gothic_head(source)
    check(source, timber, model_z_fighting_safety)
    packed_checks(args.erydon, timber, model_z_fighting_safety)
    if args.preview:
        comparison(source, timber, model_z_fighting_safety)
