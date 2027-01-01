"""Generate the shared 16x silk sprites from SilkColour's sRGB palette."""
from pathlib import Path
import re

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "src/main/java/com/oliver/oikos/SilkColour.java"
TARGET = ROOT / "src/main/resources/assets/oikos/textures/block/silk"


def generate():
    rows = re.findall(r"^    ([A-Z_]+)\s*\(0x([a-f0-9]{6}), 0x([a-f0-9]{6}), 0x[a-f0-9]{6}\)",
                      SOURCE.read_text(encoding="utf-8"), re.MULTILINE)
    if len(rows) != 7:
        raise ValueError("Expected the seven SilkColour dyes")
    TARGET.mkdir(exist_ok=True, parents=True)
    for name, dye, trim in rows:
        for suffix, colour in [("", dye), ("_border", trim)]:
            stem = name.lower() + suffix
            # Keep the cloth matte in other packs. Complementary supplies
            # directional, tinted highlights from the third palette column.
            for tail, mode, pixel in [("", "RGB", "#" + colour),
                                      ("_n", "RGBA", (128, 128, 255, 255)),
                                      ("_s", "RGBA", (42, 8, 0, 255))]:
                Image.new(mode, (16, 16), pixel).save(TARGET / (stem + tail + ".png"))


if __name__ == "__main__":
    generate()
