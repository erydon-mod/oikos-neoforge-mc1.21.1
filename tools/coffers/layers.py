"""Compare the undersides of three coffered ceilings from the Indigo test output.

After CofferModelTest, run python tools/coffers/layers.py build/test-runtime/coffer-layers.json.
"""
import json
from pathlib import Path
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, camera, font, page, put, render_mesh


def underside(wood, faces):
    data = np.asarray(faces)
    vertices = data[:, 2:].reshape(-1, 4, 5)
    # Match the studio's X axis and turn the underside towards its overhead light.
    # The two axis reversals preserve winding. Show the ceiling upright afterwards.
    vertices[:, :, :2] *= -1
    mesh = data[:, 0].astype(int), vertices, data[:, 1].astype(int)
    yaw, pitch = 30, 50
    # render_mesh fits the longest projected axis. Keep the same pixels per block
    # even when the ceiling grows taller than its projected width.
    projected = vertices[:, :, :3] @ camera(yaw, pitch).T
    size = round(292 * np.ptp(projected, axis=(0, 1))[:2].max())
    return render_mesh(wood, mesh, yaw, pitch, size).transpose(Image.Transpose.FLIP_TOP_BOTTOM)


def proof(scenes):
    sheet, draw = page('Coffered ceiling layers', 1710, 1610)
    draw.text((1652, 116), 'One block square    /    View from below', font=font(23), fill=COPPER, anchor='rs')
    draw.line((58, 151, 1652, 151), fill='#cebfaf', width=2)
    columns = ((442, 'walnut', 'georgian'), (915, 'oak', 'gothic'), (1388, 'ebony', 'modern'))
    for x, wood, style in columns:
        draw.text((x, 184), f'{style.title()} {wood}', font=font(32, True), fill=INK, anchor='mt')
    for depth, y in ((1, 415), (3, 828), (8, 1324)):
        draw.text((120, y), f'{depth}/8', font=font(38, True), fill=COPPER, anchor='mm')
        draw.text((120, y+45), '1 layer' if depth == 1 else f'{depth} layers',
                  font=font(22), fill=INK, anchor='mm')
        for x, wood, style in columns:
            view = underside(wood, scenes[f'{wood}_{style}_coffered_ceiling/{depth}'])
            put(sheet, view, x, y - view.height//2)
    for y in (610, 1045):
        draw.line((58, y, 1652, y), fill='#ded3c5', width=1)
    return sheet


if __name__ == '__main__':
    proof(json.loads(Path(sys.argv[1]).read_text(encoding='utf8'))).save(OUT/'coffer-layers.png')
