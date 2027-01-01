"""Flat textile swatches, Silver Gloss and fallback silhouettes for model viewers."""
from PIL import Image

from bookshelf import box

PIECES = ("four_poster_bed", "bedside_table", "dressing_table", "mirror")
DROPS = {"four_poster_bed": {"part": "head", "section": "0"}}

def finishes():
    palette = {
        "linen": "efe6d6", "piping": "b29a81", "stitch": "e0c18b", "shade": "201610",
        "modern_cloth": "476a5b", "modern_border": "899989",
        "georgian_cloth": "44667d", "georgian_border": "7391a2",
        "gothic_cloth": "772b30", "gothic_border": "995750",
        "ivory_cloth": "e4d6be", "ivory_border": "b9a58b",
        "duck_egg_cloth": "95b9b3", "duck_egg_border": "557b7c",
        "charcoal_cloth": "444345", "charcoal_border": "716a68",
        "blush_cloth": "bb8782", "blush_border": "e2b9ab",
        "ochre_cloth": "b6833d", "ochre_border": "dfb86c",
        "silver": "cecece",
    }
    for name, colour in palette.items():
        spec = (255, 255, 0, 255) if name == "silver" else (42, 8, 0, 255)
        yield name, {"": Image.new("RGB", (16, 16), "#" + colour),
                     "_n": Image.new("RGBA", (16, 16), (128, 128, 255, 255)),
                     "_s": Image.new("RGBA", (16, 16), spec)}


def silhouette(piece):
    def board(*dimensions, material="wood"):
        return box(*dimensions, {side: {"texture": "#" + material}
                   for side in ("north", "east", "south", "west", "up", "down")})

    if piece == "mirror":
        return [board(2, 2, 62, 60, 60, 2), board(8, 8, 61, 48, 48, 1, material="silver")]
    if piece == "four_poster_bed":
        return [board(20, 10, 7, 24, 5, 50), board(21, 15, 8, 22, 5, 48, material="cloth"),
                board(19, 56, 6, 26, 3, 52),
                *(board(x, 1, z, 2, 55, 2) for x in (19, 43) for z in (6, 56))]
    if piece == "dressing_table":
        return [board(1, 57, 7, 62, 7, 50),
                *(board(x, 0, z, 4, 57, 4) for x in (1, 59) for z in (11, 49))]
    return [board(11, 37, 14, 42, 3, 36), board(12, 18, 15, 40, 19, 34),
            *(board(x, 0, z, 3, 18, 3) for x in (13, 48) for z in (16, 45))]
