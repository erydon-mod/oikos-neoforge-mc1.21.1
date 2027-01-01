"""Render the actual Indigo vertices, grain tiles and UVs from SpiralStairModelTest."""
import json
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, page, put, render_mesh


def proof(scenes):
    sheet, draw = page('Spiral stairs', 2668, 1388)
    draw.text((2610, 116), 'Four sections    /    One full turn', font=font(23), fill=COPPER, anchor='rs')
    for y in (151, 1300):
        draw.line((58, y, 2610, y), fill='#cebfaf', width=2)
    for i, wood in enumerate(('oak', 'walnut', 'ebony')):
        x = 476 + 858*i
        draw.text((x, 188), wood.title(), font=font(34, True), anchor='mt', fill=INK)
        data = np.asarray(scenes[wood])
        # The cabinet studio's X axis and winding run opposite to Indigo.
        vertices = data[:, 2:].reshape(-1, 4, 5)[:, ::-1]
        vertices[:, :, 0] *= -1
        mesh = data[:, 0].astype(int), vertices, data[:, 1].astype(int)
        view = render_mesh(wood, mesh, -27, 23, 948)
        put(sheet, view, x, 254 + (986-view.height)//2)
    draw.text((1334, 1342), 'Stack the central posts. Each section adds four steps and the highest one carries the landing.',
              font=font(23), fill=INK, anchor='mm')
    return sheet


if __name__ == '__main__':
    proof(json.loads(Path(sys.argv[1]).read_text(encoding='utf8'))).save(OUT/'spiral-stairs.png')
