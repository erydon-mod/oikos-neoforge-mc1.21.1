"""Fallback geometry for tools that only understand Minecraft JSON."""
from bookshelf import box
from PIL import Image


def diffuser(lit):
    # LabPBR reserves 255 in specular alpha for non-emissive materials.
    return {"": Image.new("RGB", (16, 16), (255, 222, 166) if lit else (225, 213, 188)),
            "_s": Image.new("RGBA", (16, 16), (74, 10, 0, 178 if lit else 255)),
            "_n": Image.new("RGBA", (16, 16), (128, 128, 255, 255))}


def elements():
    out = []

    def part(x, y, d, w, h, depth, light=False):
        faces = {face: {"texture": "#diffuser" if light else "#bronze"}
                 for face in ("north", "south", "east", "west", "up", "down")}
        out.append(box(x, y, 64-d-depth, w, h, depth, faces))

    part(27, 41, 0, 10, 10, 1.2)
    part(28, 42, 1.2, 8, 8, .8)
    part(30.5, 44.5, 2, 3, 3, 5)
    part(31.4, 45.6, 5, 1.2, 1.2, 6)
    part(31.4, 46.5, 10, 1.2, 1.2, 13)
    part(31.4, 45.6, 22, 1.2, 1.2, 6)
    part(31.4, 43, 27, 1.2, 3.4, 4)
    part(30.8, 40, 29.3, 2.4, 4, 2.4)
    # Hollow shade, central socket and two stepped candle bulbs.
    part(14, 36, 26.5, 36, 3.3, .8)
    part(14, 36, 33.7, 36, 3.3, .8)
    for x in (14, 48.7):
        part(x, 36, 27.3, 1.3, 3.3, 6.4)
    part(14, 39.3, 26.5, 36, 1, 8)
    part(31.2, 38.54, 29.7, 1.6, .76, 1.6)
    part(29, 36.54, 29.5, 6, 2, 2)
    for start, end, radius in [(3, 4.6, .72), (4.6, 9.6, 1.35), (9.6, 12, .92), (12, 14.4, .4)]:
        for x in (32 + start, 32 - end):
            part(x, 37.54 - radius, 30.5 - radius, end - start, 2 * radius, 2 * radius, True)
    return out
