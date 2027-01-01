"""Compare emitted Indigo timber arches across three wall depths.

After JoineryModelTest, run python tools/joinery/layers.py build/test-runtime/arch-layers.json.
"""
import json
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, page, put, render_mesh


def proof(scenes):
    sheet, draw = page('Arch layers', 1710, 1610)
    draw.text((1652, 116), 'Two blocks wide    /    Three blocks high', font=font(23), fill=COPPER, anchor='rs')
    draw.line((58, 151, 1652, 151), fill='#cebfaf', width=2)
    for i, (wood, style) in enumerate((('walnut', 'georgian'), ('oak', 'gothic'), ('ebony', 'modern'))):
        x = 442 + i*473
        draw.text((x, 184), f'{style.title()} {wood}', font=font(32, True), fill=INK, anchor='mt')
        for j, depth in enumerate((1, 3, 8)):
            y = 447 + 446*j
            if i == 0:
                draw.text((120, y), f'{depth}/8', font=font(38, True), fill=COPPER, anchor='mm')
                draw.text((120, y+45), '1 layer' if depth == 1 else f'{depth} layers',
                          font=font(22), fill=INK, anchor='mm')
                if j < 2:
                    draw.line((58, y+223, 1652, y+223), fill='#ded3c5', width=1)
            data = np.asarray(scenes[f'{wood}_{style}_arch_layer/{depth}'])
            # The cabinet studio looks along the opposite X axis from Indigo.
            vertices = data[:, 2:].reshape(-1, 4, 5)[:, ::-1]
            vertices[:, :, 0] *= -1
            mesh = data[:, 0].astype(int), vertices, data[:, 1].astype(int)
            view = render_mesh(wood, mesh, 32, 8, 388)
            put(sheet, view, x, y - view.height//2)
    return sheet


if __name__ == '__main__':
    proof(json.loads(Path(sys.argv[1]).read_text(encoding='utf8'))).save(OUT/'arch-layers.png')
