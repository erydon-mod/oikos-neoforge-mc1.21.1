"""Render the packed windows, closed from outside and open from inside."""

from argparse import ArgumentParser
from pathlib import Path
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS, COPPER, INK, OUT, font, groups, page, project_wood, put, render_mesh, swatch

BACKDROP = "#c6d3d1"


def assembly(style, opened):
    middle = []
    if style == "gothic":
        top = ["head", "top_rail_lh"] if opened else ["head"]
        base = ["single_lh_base", "sill_lh_single"] if opened else ["lower_base", "rail"]
    elif style == "georgian":
        top = ["open_upper_single_lh"] if opened else ["closed_upper_single"]
        base = ["open_lower_single_lh_base", "sill_lh_single"] if opened else ["closed_lower_single_base", "rail"]
    else:
        def panel(name):
            return [name, name + "_cap_left", name + "_cap_right"]
        top = panel("head") + (["rail_lh"] if opened else [])
        base = (["bottom_lh"] if opened else panel("bottom")) + panel("sill")
        if style == "byzantine":
            middle.append(["middle_lh"] if opened else panel("middle"))
    model = []
    for y, row in enumerate((base, *middle, top)):
        for name in row:
            kinds, source = groups("windows")[f"window/{style}/{name}"]
            # OIK1 on disk already has the studio's X axis and winding.
            vertices = source.copy()
            tiles = project_wood(vertices, kinds, y)
            vertices[:, :, 1] += 64*y
            # The lead has a plain base texture. Use an extra opaque studio
            # swatch with its own UVs and no invented LabPBR highlights.
            tiles[kinds == 4] = 36
            model.append((np.where(kinds == 4, 0, kinds), vertices, tiles))
    return tuple(map(np.concatenate, zip(*model)))


def proof(styles=("georgian", "gothic"), destination=OUT/"timber-windows.png"):
    lead = np.asarray(Image.open(ASSETS/"textures/block/window/lead.png").convert("RGBA"))
    matte = np.concatenate((lead, np.zeros_like(lead)), axis=2)
    image, draw = page("Timber windows", 2460, 268 + 706 * len(styles))
    draw.text((2402, 116), "Closed from outside    /    Open from inside", font=font(24), fill=COPPER, anchor="rs")
    for y in (151, *(208 + 706 * i for i in range(1, len(styles) + 1))):
        draw.line((58, y, 2402, y), fill="#cebfaf", width=2)
    for i, wood in enumerate(("oak", "walnut", "ebony")):
        palette = [swatch(f"{wood}/{tile}") for tile in range(36)] + [matte]
        x = 450 + 780*i
        draw.text((x, 189), wood.title(), font=font(36, True), fill=INK, anchor="mt")
        for row, style in enumerate(styles):
            y = 269 + 706*row
            draw.rectangle((x-377, y-21, x+377, y+566), fill=BACKDROP)
            for dx, opened, yaw, pitch in ((-197, False, -20, -4), (150, True, 138, 9)):
                view = render_mesh(wood, assembly(style, opened), yaw, pitch, 546,
                                   materials={3: "wine/glass", 5: "lights/bronze"}, wood_tiles=palette, background=BACKDROP)
                put(image, view, x+dx, y)
            title = "French Georgian" if style == "georgian" else style.title()
            draw.text((x, y+591), title, font=font(27), fill=COPPER, anchor="mm")
    image.save(destination)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--casements", type=Path, help="render the three matching ERYDON casements to a PNG")
    args = parser.parse_args()
    if args.casements:
        proof(("modern", "romanesque", "byzantine"), args.casements)
    else:
        proof()
