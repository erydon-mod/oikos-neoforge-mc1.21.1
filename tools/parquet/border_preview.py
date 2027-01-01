"""Render the inlay study from the emitted Oikos terrain quads and atlas UVs."""
from functools import cache
import json
from pathlib import Path
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS, COPPER, INK, OUT, camera, font, fragments, page, project, put


@cache
def sprite(name):
    path = ASSETS/'textures'/(name + '.png')
    with Image.open(path) as tile:
        return np.asarray(tile.convert('RGBA'))


def view(quads, size, yaw=0, pitch=90):
    """Depth-test the substrate and the independent cutout, using the exported UVs unchanged."""
    names, vertices = zip(*quads)
    points = np.asarray(vertices, dtype=float)
    xyz, uv = points[:, :, :3], points[:, :, 3:]
    normals = np.cross(xyz[:, 2]-xyz[:, 0], xyz[:, 3]-xyz[:, 1])
    normals /= np.linalg.norm(normals, axis=1)[:, None]
    # Look from the south (+Z), with the high landing at the top of the sheet.
    basis = camera(yaw, pitch) * [1, 1, -1]
    screen, bounds = project(xyz, basis, size*2)
    depth = np.full((int(bounds[1]), int(bounds[0])), -np.inf)
    image = np.zeros((*depth.shape, 4), dtype=np.uint8)
    for i in np.flatnonzero(normals @ basis[2] > 1e-6):
        tile = sprite(names[i])
        light = .58 + .42*normals[i, 1] + .18*normals[i, 2]
        for y, x, z, weights, tri in fragments(screen[i]):
            texels = weights @ uv[i, tri] * tile.shape[1::-1]
            u, v = np.clip(texels.astype(int), 0, np.array(tile.shape[1::-1])-1).T
            rgba = tile[v, u]
            show = (z > depth[y, x]) & (rgba[:, 3] >= 128)
            dst = y[show], x[show]
            depth[dst] = z[show]
            image[dst] = rgba[show] * [light, light, light, 1]
    return Image.fromarray(image).resize((round(bounds[0]/2), round(bounds[1]/2)), Image.Resampling.LANCZOS)


def proof(scenes):
    sheet, draw = page('Inlaid stairs and floors', 2752, 1600)
    draw.text((2694, 116), 'Connected borders    /    47 inlay tiles    /    6 × 6 timber repeat',
              font=font(23), fill=COPPER, anchor='rs')
    for y in (151, 1512):
        draw.line((58, y, 2694, y), fill='#cebfaf', width=2)
    draw.line((1452, 190, 1452, 1474), fill='#cebfaf', width=2)
    views = [(302, 'gothic', 'Gothic', 'Angled view', -16, 61),
             (702, 'gothic', 'Gothic', 'Plan view', 0, 90),
             (986, 'georgian', 'Georgian', 'Plan view', 0, 90),
             (1270, 'modern', 'Modern', 'Plan view', 0, 90),
             (2100, 'frame', 'Oak herringbone', 'Gothic inlay over continuous parquet', 0, 90)]
    for x, name, title, label, yaw, pitch in views:
        draw.text((x, 189), title, font=font(34, True), anchor='mt', fill=INK)
        draw.text((x, 239), label, font=font(22), anchor='mt', fill=COPPER)
        put(sheet, view(scenes[name], 1180, yaw, pitch), x, 292)
    draw.text((58, 1553), 'Each flight joins two landings with three stair blocks. The risers stay plain.',
              font=font(23), fill=INK, anchor='lm')
    draw.text((1509, 1553), 'A polished oak rim now matches a floor laid entirely with inlaid herringbone.',
              font=font(23), fill=INK, anchor='lm')
    return sheet


if __name__ == '__main__':
    proof(json.loads(Path(sys.argv[1]).read_text(encoding='utf8'))).save(OUT/'inlay-stairs.png')
