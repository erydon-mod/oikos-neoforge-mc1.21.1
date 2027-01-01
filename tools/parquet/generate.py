"""Lay parquet on a continuous 6 × 6 Synapheia sheet before cutting the tiles."""
from functools import cache
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from materials import N, ebony_finish, rgb, veneer

TEXTURES = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oikos/textures/block"
PATTERNS = ("oak_herringbone", "walnut_herringbone", "basketweave", "oak_floorboards", "walnut_floorboards",
            "ebony_herringbone", "ebony_floorboards")


@cache
def stock(wood, flush=False):
    """Albedo, smoothness and fine grain relief from the furniture timber."""
    maps = veneer(wood, stock=True)
    colour = np.asarray(maps[""], dtype=float)
    relief = (np.asarray(maps["_n"])[:, :, :2] if flush
              else colour[:, :, 0] - colour[:, :, 0].mean())
    return np.dstack((colour, np.asarray(maps["_s"])[:, :, 0], relief))


def cut(wood, origin_x, origin_y, along, across, seed, variation=1, *, flush=False):
    # A stave can straddle either wrap seam. Choose its stock and colour by
    # the position of its first corner on the torus, never by the block tile.
    rng = np.random.default_rng(seed)
    corner = origin_y % N, origin_x % N
    u = along + rng.integers(N, size=(N, N))[corner]
    v = across + rng.integers(N, size=(N, N))[corner]
    # All cuts follow the pixel grid, including the quarter-turned staves.
    sample = stock(wood, flush)[v % N, u % N]
    tone = (rng.random((N, N))[corner] - .5) * variation
    hue = rng.random((N, N))[corner] - .5
    spread = {"oak": (35, 30, 22), "walnut": (24, 17, 12), "ebony": (13, 10, 8)}[wood]
    sample[:, :, :3] += tone[:, :, None] * spread + hue[:, :, None] * (3, 0, -5)
    # Cap lighter staves at the stock sheen on a flush-polished floor.
    sample[:, :, 3] += 10*(np.minimum(tone, 0) if flush else tone)
    return sample


def finish(boards, joint, *, grain_normal=None, joint_height=255):
    # Only the filler darkens the albedo. The shader lights the polished
    # edges from the normals. Compute slopes before cutting, including wrap.
    diffuse = boards[:, :, :3] * (1 - .24*joint[:, :, None])
    spec = np.full((N, N, 4), (198, 10, 4, 255), dtype=float)
    spec[:, :, 0] = boards[:, :, 3] - 70*joint
    normal = np.full((N, N, 4), (128, 128, 255, 255), dtype=float)
    normal[joint, 3] = joint_height
    if grain_normal is not None:
        normal[:, :, :2] = grain_normal
    else:
        height = .11*boards[:, :, 4] - 21*joint
        for channel, axis in enumerate((1, 0)):
            normal[:, :, channel] += np.roll(height, 1, axis) - np.roll(height, -1, axis)
    return {"": rgb(diffuse), "_s": rgb(spec), "_n": rgb(normal)}


def herringbone(wood):
    # Alternate 48 × 12 and 12 × 48 staves. Each one ends against the
    # side of the next. Only the line of elbows travels diagonally.
    y, x = np.mgrid[:N, :N]
    pitch = 12
    diagonal = x//pitch + y//pitch
    horizontal = diagonal//4 % 2 == 0
    offset = diagonal % 4 * pitch
    u = x % pitch + offset*horizontal
    v = y % pitch + offset*~horizontal
    along, across = np.where(horizontal, u, v), np.where(horizontal, v, u)
    flush = wood == "ebony"
    boards = cut(wood, x-u, y-v, along, across, 1910, flush=flush)
    grain_normal = None
    if flush:
        # Follow the same axis swap as the grain. Keep the dark, matt joint
        # without carving a reflective bevel across each end of the stave.
        xy = boards[:, :, 4:6]
        grain_normal = np.where(horizontal[:, :, None], xy, xy[:, :, ::-1])
    # LabPBR height 251 gives roughly 0.3 texel of relief in Complementary
    # at depth 1.95. Only the existing one-texel filler sits below the polish.
    return finish(boards, (along == 0) | (across == 0), grain_normal=grain_normal, joint_height=251)


def basketweave():
    # A 32px repeat alternates horizontal and vertical oak ribbons. The 8px
    # key at each crossing leaves 24px for two oak strips and a walnut centre.
    y, x = np.mgrid[:N, :N] + 20
    u, v = x % 32, y % 32
    key = (u < 8) & (v < 8)
    even = (x//32 + y//32) % 2 == 0
    horizontal = (even | (u < 8)) & (v >= 8)
    length, width = np.where(horizontal, u, v), np.where(horizontal, v, u)
    # The last 8 pixels continue into the next square.
    length += 32 * ((length < 8) & (horizontal ^ even))
    centre = (width >= 17) & (width < 23)
    start = np.where(width < 17, 8, np.where(centre, 17, 23))
    along, across = np.where(key, u, length), np.where(key, v, width-start)
    left = x - np.where(horizontal, along, across)
    top = y - np.where(horizontal, across, along)

    oak = cut("oak", left, top, along, across, 1201, .78)
    walnut = cut("walnut", left, top, along, across, 3103, .78)
    dark = np.where(key, abs(u-4) + abs(v-4) > 2, centre)
    boards = np.where(dark[:, :, None], walnut, oak)
    joint = (along == 0) | (across == 0)
    # Centre the filler on the joint where the two species meet.
    for axis in (0, 1):
        edge = (dark != np.roll(dark, 1, axis)) & joint
        boards[edge] = .5 * (boards[edge] + np.roll(boards, 1, axis)[edge])
    return finish(boards, joint)


def floorboards(wood):
    # Eighteen courses of three 2 m boards. Place joints at floor(i*64/3)
    # so each metre has three rows (21, 21, 22 pixels) with no drift.
    # Stagger the butt joints by at least half a metre between courses,
    # including the last and first courses across the atlas boundary.
    y, x = np.mgrid[:N, :N]
    offsets = np.array([20, 96, 60, 124, 32, 100, 52, 8, 76, 112, 44, 4, 68, 24, 92, 48, 120, 72])
    course = (3*y + 2) // 64
    along = (x - offsets[course % len(offsets)]) % 128
    across = y - course*64//3
    boards = cut(wood, x-along, y-across, along, across, 2553 if wood == "oak" else 2554, .8)
    return finish(boards, (along == 0) | (across == 0))


def lay(pattern):
    if pattern.endswith("_floorboards"):
        return floorboards(pattern.removesuffix("_floorboards"))
    return basketweave() if pattern == "basketweave" else herringbone(pattern.removesuffix("_herringbone"))


def sheets(pattern):
    maps = lay(pattern)
    if pattern.startswith("ebony_"):
        maps[""] = rgb(ebony_finish(np.asarray(maps[""])))
    return maps


if __name__ == "__main__":
    for pattern in PATTERNS:
        folder = TEXTURES / pattern
        folder.mkdir(parents=True, exist_ok=True)
        for suffix, image in sheets(pattern).items():
            for tile in range(36):
                x, y = tile % 6 * 64, tile // 6 * 64
                image.crop((x, y, x+64, y+64)).save(folder / f"{tile}{suffix}.png")
