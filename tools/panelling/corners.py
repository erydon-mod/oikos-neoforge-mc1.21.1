"""Render panelling-corners.json from PanellingModelTest with the cabinet studio."""
import json
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, page, put, render_mesh


def proof(scenes):
    sheet, draw = page('Panelling around a corner', 2272, 1570)
    draw.text((2214, 116), 'One layer deep    /    Two blocks high',
              font=font(23), fill=COPPER, anchor='rs')
    for y in (151, 945, 1474):
        draw.line((58, y, 2214, y), fill='#cebfaf', width=2)
    for i, (name, rows) in enumerate(scenes.items()):
        wood, style = name.split('/')
        x = 412 + 724*i
        draw.text((x, 189), style.title(), font=font(34, True), anchor='mt', fill=INK)
        draw.text((x, 240), wood.title(), font=font(23), anchor='mt', fill=COPPER)
        data = np.asarray(rows)
        # In the studio, X increases to the right. Reflect the winding too.
        vertices = data[:, 2:].reshape(-1, 4, 5)[:, ::-1]
        vertices[:, :, 0] *= -1
        geometry = data[:, 0].astype(int), vertices, data[:, 1].astype(int)
        put(sheet, render_mesh(wood, geometry, -41, 16, 680), x, 301)
        # Rotate the assembled run, keeping the UVs and studio lights fixed.
        vertices[:, :, [0, 2]] *= -1
        put(sheet, render_mesh(wood, geometry, -41, 17, 478), x, 985)
    draw.text((1136, 1520), 'The same corner seen from inside and outside. Each return joins a straight panel.',
              font=font(23), fill=INK, anchor='mm')
    return sheet


if __name__ == '__main__':
    proof(json.loads(Path(sys.argv[1]).read_text(encoding='utf8'))).save(OUT/'panelling-corners.png')
