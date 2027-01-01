"""Offline colour check of the shipped bed and table lamp meshes. No shader simulation."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, groups, page, project_wood, put, render_mesh, swatch
from lights.preview import render


def bed(style, wood, dye):
    pieces = []
    for z, end in enumerate(("foot", "head")):
        for y in range(3):
            kinds, coords = groups("bedroom")[f"{style}/bed/single/{end}/{y}"]
            if not len(kinds):
                continue
            vertices = coords.copy()
            tiles = project_wood(vertices, kinds, y)
            vertices[:, :, :3] += [0, 64*y, 64*z]
            pieces.append((kinds, vertices, tiles))
    geometry = tuple(np.concatenate(a) for a in zip(*pieces))
    materials = {5: "bedroom/linen", 6: "bedroom/piping", 7: "bedroom/stitch", 8: "bedroom/shade",
                 10: "lights/bronze"}
    for index in (11, 13, 15):
        materials[index] = "silk/" + dye
        materials[index+1] = "silk/" + dye + "_border"
    return render_mesh(wood, geometry, 40, 26, 390, materials=materials)


def proof():
    image, draw = page("Silk bedding and shades", 1650, 1050)
    draw.text((1590, 114), "Same dye on each pair    /    Without shaders", font=font(21),
              fill=COPPER, anchor="rs")
    draw.line((58, 155, 1590, 155), fill="#cebfaf", width=2)
    for i, (style, wood, dye) in enumerate((("modern", "oak", "moss"), ("georgian", "walnut", "dark_blue"),
                                            ("gothic", "ebony", "burgundy"))):
        x = 305 + i * 520
        draw.text((x, 198), style.title(), font=font(30, True), fill=INK, anchor="mm")
        view = bed(style, wood, dye)
        put(image, view, x, 240)
        for dx, pose in ((-86, "/off"), (86, "/on")):
            put(image, render(style + "_table_lamp", pose, 206, dye=dye), x + dx, 649)
    for i, name in enumerate(("duck_egg", "burgundy", "ivory", "white", "light_grey", "dark_blue", "moss")):
        x = 165 + i * 220
        rgb = tuple(map(int, swatch("silk/" + name)[0, 0, :3]))
        draw.rectangle((x-98, 890, x+98, 945), fill=rgb, outline="#d6cabc")
        draw.text((x, 980), name.replace("_", " ").capitalize(), font=font(22), fill=INK, anchor="mm")
    image.save(OUT / "silks.png")


if __name__ == "__main__":
    proof()
