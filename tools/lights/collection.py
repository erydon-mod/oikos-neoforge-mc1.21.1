"""Light materials and simplified JSON silhouettes for non-mesh resource viewers."""
from math import cos, pi, sin
from pathlib import Path
from random import Random
from PIL import Image

from bookshelf import box

# The originals use flat albedo. Raised rims, twists and leaf are all mesh geometry.
# LabPBR channels: smoothness, F0 / metal, porosity / scattering, emission (255 disables emission).
METALS = {
    "bronze": ((229, 160, 29), (255, 255, 0, 255)),
    "brass": ((241, 187, 76), (250, 255, 0, 255)),
    "dark": ((94, 66, 49), (222, 255, 0, 255)),
    "antique": ((167, 106, 45), (211, 255, 0, 255)),
    "iron": ((60, 54, 50), (165, 230, 0, 255)),
}
MATERIALS = {
    **METALS,
    # Match the albedo and LabPBR of ERYDON's three gloss covers.
    "silver": ((206, 206, 206), (255, 255, 0, 255)),
    "black_gloss": ((0, 0, 0), (255, 90, 0, 255)),
    "white_gloss": ((255, 255, 255), (255, 90, 0, 255)),
    "black": ((43, 39, 34), (97, 11, 0, 255)),
    "wax": ((249, 224, 167), (69, 9, 192, 255)),
    "wick": ((42, 29, 19), (41, 7, 0, 255)),
    "silk_warm_grey": ((91, 79, 74), (65, 9, 0, 255)),
    # Light the fabric with a neutral lift. The bulb and the shader already
    # supply the amber tint, so adding it here a second time turns silk pink.
    "silk_warm_grey_lit": ((119, 116, 112), (65, 9, 0, 67)),
    "silk_duck_egg": ((139, 176, 173), (65, 9, 0, 255)),
    "silk_duck_egg_lit": ((127, 195, 199), (65, 9, 0, 80)),
    "silk_ivory": ((236, 223, 196), (65, 9, 0, 255)),
    "silk_ivory_lit": ((245, 238, 217), (65, 9, 0, 94)),
    "bulb": ((223, 211, 190), (74, 10, 0, 255)),
    "bulb_lit": ((255, 226, 173), (74, 10, 0, 178)),
    "glass": ((228, 222, 206), (133, 12, 0, 255)),
    "glass_lit": ((251, 221, 173), (133, 12, 0, 124)),
    # The lining and both bound edges are separate surfaces. The thicker
    # folded edge transmits less of the bulb's light than the open weave.
    "porcelain": ((255, 248, 233), (39, 8, 0, 255)),
    "porcelain_lit": ((255, 233, 195), (39, 8, 0, 98)),
    "oyster": ((227, 207, 178), (27, 8, 0, 255)),
    "oyster_lit": ((246, 212, 165), (27, 8, 0, 77)),
    "binding": ((223, 207, 183), (48, 8, 0, 255)),
    "binding_lit": ((231, 198, 157), (48, 8, 0, 46)),
}

TYPES = ("picture_light", "desk_lamp", "wall_sconce", "flush_ceiling_light", "pendant_light")
LIGHTS = {style+"_"+kind: (style, kind) for style in ("modern", "georgian", "gothic")
          for kind in (TYPES if style != "gothic" else ("desk_lamp", "wall_sconce", "pendant_light"))}
for style in ("modern", "georgian", "gothic"):
    LIGHTS[style + "_table_lamp"] = (style, "table_lamp")


# One cutout sprite selects the upright, left or right 3D flame. Its
# lower-right quadrant stays opaque for inventory and fallback models.
FIRE = {
    "flame": ([(255, 169, 52), (249, 126, 34), (255, 149, 42)], (4, 1, 0, 222)),
    "heart": ([(255, 242, 182), (255, 213, 126), (255, 232, 161)], (4, 1, 0, 254)),
}


def animation_metadata():
    for phase in range(4):
        rng = Random(137 + phase)
        frames = [{"index": rng.choice((1, 2)) if i % 2 else 0,
                   "time": rng.randint(1, 3) if i % 2 else rng.randint(2, 6)} for i in range(32)]
        for name in FIRE:
            yield name + str(phase or ""), {"animation": {"frames": frames}}


def materials():
    for sprite, _ in animation_metadata():
        colours, spec = FIRE[sprite.rstrip("123")]
        colour = Image.new("RGBA", (16, 16 * len(colours)))
        for i, rgb in enumerate(colours):
            y = 16 * i
            if sprite.startswith("flame"):
                x0, y0 = 8 * (i % 2), y + 8 * (i // 2)
                colour.paste((*rgb, 255), (x0, y0, x0+8, y0+8))
                colour.paste((*rgb, 255), (8, y+8, 16, y+16))
            else:
                colour.paste((*rgb, 255), (0, y, 16, y+16))
        yield sprite, {"": colour, "_s": Image.new("RGBA", (16, 16), spec),
                       "_n": Image.new("RGBA", (16, 16), (128, 128, 255, 255))}
    for name, (rgb, spec) in MATERIALS.items():
        yield name, {"": Image.new("RGB", (16, 16), rgb),
                     "_s": Image.new("RGBA", (16, 16), spec),
                     "_n": Image.new("RGBA", (16, 16), (128, 128, 255, 255))}
    # ERYDON's Selenephos repeat atlas. A single projection continues over every bowl segment.
    root = Path(__file__).parent / "maps"
    albedo = Image.open(root / "selenephos.png").convert("RGB")
    spec = Image.open(root / "selenephos_s.png").convert("RGBA")
    for lit in (False, True):
        finish = spec.copy()
        if lit:
            finish.putalpha(108)
        yield "selenephos" + ("_lit" if lit else ""), {"": albedo, "_s": finish,
            "_n": Image.new("RGBA", albedo.size, (128, 128, 255, 255))}


def silhouette(style, kind, lit, part):
    """Use the same mounting plane as the meshes. Positions are centres in 64ths."""
    modern, gothic = style == "modern", style == "gothic"
    metal = "dark" if modern else "iron" if gothic else "bronze"
    if kind == "table_lamp":
        metal = "bronze" if modern else "brass"
    elif kind == "desk_lamp" and style == "georgian":
        metal = "brass"
    out = []
    textures = {"particle": "oikos:block/lights/"+metal}

    def draw(x, y, d, width, height, depth, material=metal):
        suffix = "_lit" if lit and (material == "selenephos" or material + "_lit" in MATERIALS) else ""
        if kind == "table_lamp" and material in ("oyster", "binding", "silk_ivory", "porcelain"):
            textures[material] = "oikos:block/silk/ivory" + ("_border" if material == "binding" else "")
        else:
            textures[material] = "oikos:block/lights/"+material+suffix
        uv = [10, 10, 14, 14] if material == "flame" else [0, 0, 16, 16]
        faces = {side: {"texture": "#"+material, "uv": uv}
                 for side in ("north", "south", "west", "east", "up", "down")}
        out.append(box(32+x-width/2, y, 64-d-depth/2, width, height, depth, faces))

    def candle(x, y, d, h):
        draw(x, y, d, 5, 1, 5, "bronze")
        draw(x, y+1, d, 2, h, 2, "wax")
        draw(x, y+h+1, d, .4, .9, .4, "wick")
        if lit:
            draw(x, y+h+1.9, d, 1.4, 2.3, 1.4, "flame")

    if kind == "picture_light":
        draw(0, 43, 1, 13, 6, 2)
        draw(0, 45, 12, 1.4, 1.4, 22)
        draw(0, 40, 22, 1.4, 5, 1.4)
        draw(0, 36, 22, 40, 5, 5)
        for x in (-9, 9):
            draw(x, 35.7, 21, 13, .3, 2, "bulb")
    elif kind == "table_lamp":
        if modern:
            draw(0, 0, 32, 15, .38, 15, "black")
            draw(0, .38, 32, 16, 16, 16)
            draw(0, 16.38, 32, 1.5, 7.32, 1.5)
            draw(0, 23.7, 32, 27, .4, 27, "binding")
            draw(0, 24.1, 32, 26, 9, 26, "oyster")
            draw(0, 33.1, 32, 24, 9, 24, "oyster")
            draw(0, 42.1, 32, 24.2, .4, 24.2, "binding")
        elif gothic:
            draw(0, 0, 32, 15, 2, 15)
            draw(0, 2, 32, 10, 2, 10)
            draw(0, 4, 32, 4, 22, 4)
            draw(0, 9, 32, 8, 7, 8)
            draw(0, 22, 32, 28, 1, 28)
            draw(0, 23, 32, 26, 5, 26, "silk_ivory")
            draw(0, 28, 32, 21, 5, 21, "silk_ivory")
            draw(0, 33, 32, 17, 5, 17, "silk_ivory")
            draw(0, 38, 32, 17, 1, 17)
            draw(0, 39, 32, 3, 4, 3)
        else:
            draw(0, 0, 32, 9.75, 1.5, 9.75)
            draw(0, 1.5, 32, 4.5, 2.5, 4.5)
            draw(4.4, 1.5, 33.6, 2.8, .5, .5)
            draw(0, 4, 32, 1, 35.6, 1)
            draw(0, 39.6, 32, 17.75, 6.4, 17.75, "porcelain")
            draw(0, 46, 32, 16.5, 6.5, 16.5, "porcelain")
    elif kind == "desk_lamp":
        draw(0, 0, 29, 15, 2, 13)
        if gothic:
            draw(0, 2, 32, 2, 15, 2)
            candle(0, 17, 32, 19)
        elif modern:
            draw(0, 2, 23, 1.6, 29, 1.6)
            draw(0, 30, 32, 1.6, 1.6, 19)
            draw(0, 24, 41, 2, 6, 2)
            draw(0, 18, 41, 21, 4, 18)
            draw(0, 22, 41, 14, 3, 12)
            draw(0, 17, 41, 5, 1, 5, "bulb")
        else:
            draw(0, 2, 30, 3, 17, 3)
            draw(0, 18, 33, 31, 1, 7)
            for x in (-15, 15):
                draw(x, 19, 35, 1, 10, 1)
            draw(0, 28, 35, 31, 1, 1)
            draw(0, 28, 35, 25, 6, 10)
            draw(0, 27, 35, 21, 1, 6, "bulb")
    elif kind == "wall_sconce":
        if gothic:
            draw(0, 30, 1, 3, 23, 2)
            draw(0, 36, 8, 2, 2, 14)
            draw(0, 36, 15, 24, 2, 2)
            for x in (-12, 12):
                candle(x, 38, 15, 16)
        elif modern:
            draw(0, 39, 1, 6, 14, 2)
            draw(0, 44, 6, 2, 2, 10)
            draw(0, 28, 10, 10, 16, 10)
            draw(0, 27, 10, 8, 1, 8, "glass")
        else:
            draw(0, 43, 8, 31, 3, 16)
            draw(0, 38, 7, 28, 5, 14, "selenephos")
            draw(0, 34, 5, 19, 4, 10, "selenephos")
            draw(0, 31, 2, 5, 3, 4)
    elif kind == "flush_ceiling_light":
        draw(0, 59, 32, 33, 5, 33)
        if modern:
            draw(0, 56, 32, 28, 3, 28, "glass")
        else:
            draw(0, 54, 32, 30, 5, 30, "selenephos")
            draw(0, 50, 32, 20, 4, 20, "selenephos")
            draw(0, 47, 32, 5, 3, 5)
    else:
        if part in ("top", "single"):
            draw(0, 61, 32, 71 if modern else 12, 3, 6 if modern else 12)
        if part in ("top", "rod"):
            for x in ((-32, 32) if modern else (0,)):
                draw(x, 0, 32, 1, 61 if part == "top" else 64, 1)
        elif modern:
            for x in (-32, 32):
                draw(x, 20, 32, 1, 41 if part == "single" else 44, 1)
            draw(0, 14, 32, 112, 6, 7)
            for x in (-28, 28):
                draw(x, 13, 32, 50, 1, 4, "glass")
        else:
            y, size = (8, 30) if gothic else (21, 24)
            draw(0, 57, 32, 3, 4 if part == "single" else 7, 3)
            for n in range(3):
                # Three supports spread from the same central boss as the linked chain.
                angle = (pi/2 - .151 if gothic else .34) + n*2*pi/3
                x, z = cos(angle), sin(angle)
                for i in range(9):
                    r = size*(i+1)/9/max(abs(x), abs(z))
                    draw(x*r, 57-(i+1)*(55-y)/9, 32+z*r, 3.6, (55-y)/9+.4, 3.6)
            if gothic:
                for i in (-30, 30):
                    draw(i, y, 32, 2, 3, 60)
                    draw(0, y, 32+i, 62, 3, 2)
                for i in range(8):
                    a = i*pi/4
                    r = 30/max(abs(sin(a)), abs(cos(a)))
                    candle(round(r*cos(a)), 11, 32+round(r*sin(a)), 13)
            else:
                for i in (-26, 26):
                    draw(i, y, 32, 3, 4, 49)
                    draw(0, y, 32+i, 55, 4, 3)
                draw(0, 14, 32, 51, 7, 51, "selenephos")
                draw(0, 10, 32, 36, 4, 36, "selenephos")
                draw(0, 7, 32, 6, 3, 6)
                for x in (-14, 0, 14):
                    draw(x, 21, 32, 4, 5, 4, "bulb")
    return textures, out
