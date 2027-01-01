"""Two neutral alpha masks for lit falling water and horizontal ripples."""

from pathlib import Path
from math import hypot

from PIL import Image


def generate():
    texture = Image.new("RGBA", (128, 64), "white")
    for y in range(64):
        for x in range(64):
            r = hypot(x - 31.5, y - 31.5)
            # Round droplet stretched by its velocity at render time.
            drop = min(1, max(0, (27 - r) / 8))
            ripple = min(1, max(0, (3 - abs(26 - r)) / 1.7))
            texture.putpixel((x, y), (255, 255, 255, round(255 * drop)))
            texture.putpixel((x + 64, y), (255, 255, 255, round(255 * ripple)))
    folder = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oikos/textures/entity"
    folder.mkdir(parents=True, exist_ok=True)
    texture.save(folder / "running_water.png")


if __name__ == "__main__":
    generate()
