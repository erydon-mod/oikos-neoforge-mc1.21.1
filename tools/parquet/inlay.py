"""Connected timber borders over the separate 6 × 6 floor textures."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from materials import WOODS, ebony_finish, rgb, veneer

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oikos/textures/block/inlay"

# Erydon Synapheia connectedTileIndex, inverted so each entry names a PNG.
# Bits 0..7 run W, SW, S, SE, E, NE, N, NW in texture space. A diagonal
# counts only with both adjoining edges. Tile 26 has no visible perimeter.
MASKS = (
    0, 16, 17, 1, 20, 5, 84, 21, 117, 93, 215, 245,
    4, 28, 31, 7, 80, 65, 81, 69, 213, 87, 95, 125,
    68, 124, 255, 199, 92, 23, 116, 29, 247, 253, 119, 221,
    64, 112, 241, 193, 113, 197, 209, 71, 223, 127, 85,
)

# Draw a NW quadrant in the same 64ths as the panelling. Two samples per
# texel resolve the stringing. The timber itself keeps its native 64× scale.
Y, X = (np.mgrid[:64, :64] + .5) / 2


def path(*points, width):
    line = np.zeros_like(X, bool)
    for (a, b), (c, d) in zip(points, points[1:]):
        dx, dy = c-a, d-b
        t = np.clip(((X-a)*dx + (Y-b)*dy) / (dx*dx + dy*dy), 0, 1)
        line |= (X-a-dx*t)**2 + (Y-b-dy*t)**2 <= (width/2)**2
    return line


def diamond(cx, cy, rx, ry, thickness=0):
    d = abs(X-cx)/rx + abs(Y-cy)/ry
    if thickness:
        return (d <= 1) & (d >= 1 - thickness*np.hypot(1/rx, 1/ry))
    return d <= 1


def georgian():
    """A bowed return round the eight unequal rays of the cabinet star."""
    outer = path((4.75, 33), (4.75, 4.75), (33, 4.75), width=1.6)
    arc = np.linspace(0, np.pi / 2, 25)
    outer |= path((10, 33), *zip(10 + 15*np.sin(arc), 10 + 15*np.cos(arc)), (33, 10), width=1.05)
    x, y = (X-13.4)/7.35, (Y-13.4)/7.35
    for i in range(8):
        c, s = np.cos(i*np.pi/4), np.sin(i*np.pi/4)
        u, v = x*c + y*s, abs(y*c - x*s)
        length = .74 if i % 2 else 1
        outer |= (u > .117 + 1.34*v) & (u <= length - (length-.356)*v/.15)
    outer |= diamond(13.4, 13.4, .96, .96)
    inner = path((-1, 4.75), (3, 4.75), (4.75, 3), (4.75, -1), width=1.6)
    inner |= path((-1, 10), (6, 10), (10, 6), (10, -1), width=1.05)
    edge = (abs(Y-4.75) <= .8) | (abs(Y-10) <= .525)
    bead = diamond(32, 7.375, 3.55, 1.28)
    return outer | bead | bead.T, inner, edge | bead


def quatrefoil(centre, radius, width):
    a, b = abs(X-centre), abs(Y-centre)
    d = np.hypot(np.maximum(a, b)-.485*radius, np.minimum(a, b))
    return abs(d-.515*radius) <= width/2


def gothic():
    """Lozenge chains between a full corner foil and a smaller inside foil."""
    outer = path((1.8, 33), (1.8, 6), (6, 1.8), (33, 1.8), width=1.1)
    outer |= path((14, 33), (14, 25), (18, 24), (24, 18), (25, 14), (33, 14), width=1.1)
    outer |= abs(np.hypot(X-13, Y-13)-9.625) <= .575
    outer |= quatrefoil(13, 7.35, 1.6) | diamond(13, 13, 2.5, 2.5)
    link = diamond(27, 8, 5.4, 4.45, 1.25) | diamond(27, 8, 1.55, 1.55)
    outer |= link | link.T
    inner = path((-1, 1.8), (1.8, 1.8), (1.8, -1), width=1.1)
    inner |= path((-1, 14), (7, 14), (14, 7), (14, -1), width=1.1)
    inner |= quatrefoil(6.8, 4, 1.15) | diamond(6.8, 6.8, 1.25, 1.25)
    tip = diamond(0, 8, 1.2, .36)
    inner |= tip | tip.T
    edge = (abs(Y-1.8) <= .55) | (abs(Y-14) <= .55)
    for cx in (8, 24):
        edge |= diamond(cx, 8, 8.25, 4.9, 1.45) | diamond(cx, 8, 2.8, 1.88)
    return outer, inner, edge


def modern():
    """A square key stops the broad band and its fine companion."""
    def bands(t):
        return ((t >= 3) & (t < 7)) | ((t >= 11) & (t < 12))

    lo, hi = np.minimum(X, Y), np.maximum(X, Y)
    outer = (lo >= 3) & (hi < 16) & ((lo < 5) | (hi >= 14))
    outer |= (lo >= 7) & (hi < 12)
    arm = (X >= 18) & bands(Y)
    return outer | arm | arm.T, bands(hi), bands(Y)


def corners(design):
    # Codes 0..4 are clear, horizontal ground and inlay, vertical ground
    # and inlay. Mitre the grain where two strips turn through a right angle.
    def piece(rail, inlay, vertical):
        assert not (inlay & ~rail).any()
        return np.where(rail, 1 + inlay + 2*vertical, 0)

    outer, inner, edge = design()
    return {
        "outside": piece((X < 20) | (Y < 20) | (X+Y < 44), outer, X < Y),
        "inside": piece((X < 20) & (Y < 20), inner, X > Y),
        "top": piece(Y < 20, edge, False),
        "left": piece(X < 20, edge.T, True),
        "clear": np.zeros_like(X, int),
    }


def pattern(parts, mask):
    def corner(side, end, diagonal):
        if mask & side and mask & end:
            return parts["clear" if mask & diagonal else "inside"]
        if mask & side:
            return parts["top"]
        return parts["left" if mask & end else "outside"]

    return np.block([[corner(1, 64, 128), corner(16, 64, 32)[:, ::-1]],
                     [corner(1, 4, 2)[::-1, :], corner(16, 4, 8)[::-1, ::-1]]])


def timber(wood):
    """Make a one-block repeat from Oikos veneer for the narrow border only."""
    stock = veneer(wood, stock=True)
    # Pick a representative length of each timber with fairly even figure
    # at the mitres. Blend the continuation into the start over eight texels.
    u, v = (80, 224) if wood == "oak" else (128, 208)
    grain = np.dstack((stock[""], stock["_s"])).astype(float)
    strip = grain[v:v+64, u:u+64].copy()
    mix = np.arange(8)[:, None] / 8
    strip[:, :8] = strip[:, :8]*mix + grain[v:v+64, u+63:u+71]*(1-mix)
    strip[-1, (0, -1)] = strip[0, 0]
    # Use each timber's own grain variation, never the colour difference
    # at a contrasting joint, to determine its fine surface relief.
    height = .11*(strip[:, :, 0] - grain[:, :, 0].mean())
    if wood == "ebony":
        strip[:, :, :3] = ebony_finish(strip[:, :, :3])
    return np.dstack((strip, height)).repeat(2, axis=0).repeat(2, axis=1)


def artwork(tile, base, contrast):
    visible = tile != 0
    inlay = (tile == 2) | (tile == 4)
    horizontal = np.where(inlay[:, :, None], contrast, base)
    vertical = np.where(inlay[:, :, None], contrast.transpose(1, 0, 2), base.transpose(1, 0, 2))
    wood = np.where((tile >= 3)[:, :, None], vertical, horizontal)
    colour = np.dstack((wood[:, :, :3], 255*visible))
    colour[~visible] = 0

    # Only the albedo uses opacity. LabPBR alpha carries flat height in
    # normals and the non-emissive 255 sentinel in specular maps.
    spec = wood[:, :, 3:7].copy()
    spec[~visible] = (198, 10, 4, 255)
    normal = np.full(colour.shape, (128, 128, 255, 255), dtype=float)
    # A shallow cut in the polish picks out the stringing in reflected light.
    relief = np.where(visible, wood[:, :, 7] - 5*inlay, -5)
    for channel, axis in enumerate((1, 0)):
        slope = np.gradient(relief, axis=axis)
        # At shared edges the tangent is common to every compatible return.
        # A one-sided difference along the run would reveal the tile seam.
        slope.swapaxes(axis, 0)[[0, -1]] = 0
        normal[:, :, channel] -= np.where(visible, 2*slope, 0)
    return {"": rgb(colour), "_s": rgb(spec), "_n": rgb(normal)}


def generate():
    stocks = {wood: timber(wood) for wood in WOODS}
    for design in (georgian, gothic, modern):
        parts = corners(design)
        tiles = [pattern(parts, mask) for mask in MASKS]
        for wood, base in stocks.items():
            contrast = stocks["walnut" if wood == "oak" else "oak"]
            folder = OUT / f"{wood}_{design.__name__}"
            folder.mkdir(parents=True, exist_ok=True)
            for index, tile in enumerate(tiles):
                for suffix, image in artwork(tile, base, contrast).items():
                    image.save(folder / f"{index}{suffix}.png")


if __name__ == "__main__":
    generate()
