"""Orthographic proofs of the actual modules, with one projecting grain per cell."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, groups, page, project_wood, put, render_mesh


def run(style, length, *, low=False):
    pieces = []
    for cell in range(length):
        # Positive world X is left in this north-facing view.
        mask = (8 if cell else 0) | (2 if cell < length - 1 else 0)
        names = [('top/' + str(15 if style == 'modern' else mask), 0)]
        for turn, side in enumerate((4, 8, 1, 2)):
            if side & mask:
                continue
            east = not ((side * 2 % 15) & mask)
            west = not ((side * 8 % 15) & mask)
            names.append((style+'/rail'+str(int(east)+2*int(west)), turn))
            if style == 'georgian':
                names.append((style+'/ornament', turn))
            if east:
                names.append((style+'/leg', turn))
        for name, turn in names:
            kinds, vertices = groups('tables')[('coffee/' if low else '') + name]
            v = vertices.copy()
            for _ in range(turn):
                v[:, :, 0], v[:, :, 2] = v[:, :, 2].copy(), 64-v[:, :, 0]
            tiles = project_wood(v, kinds, 0, -1-cell)
            v[:, :, 0] += 64*cell
            pieces.append((kinds, v, tiles))
    return tuple(np.concatenate(a) for a in zip(*pieces))


def collection():
    image, draw = page('Coffee and dining tables', 2220, 1830)
    draw.text((2162, 116), 'Walnut dining tables    /    Oak pairs at both heights', font=font(22), fill=COPPER, anchor='rs')
    draw.line((58, 157, 2162, 157), fill='#cebfaf', width=2)
    for i, (style, detail) in enumerate([('modern', 'Splayed legs and a fine ply edge'),
                                         ('georgian', 'Turned legs and a star inlay'),
                                         ('gothic', 'Chamfered posts and open arches')]):
        x = 414+696*i
        for y, wood, length, size, pitch, low in [(198, 'walnut', 1, 536, 13, False),
                                                  (894, 'oak', 2, 659, 21, False),
                                                  (1404, 'oak', 2, 659, 21, True)]:
            view = render_mesh(wood, run(style, length, low=low), 27, pitch, size)
            put(image, view, x, y)
        draw.text((x, 766), style.title(), font=font(35, True), fill=INK, anchor='mt')
        draw.text((x, 826), detail, font=font(23), fill=COPPER, anchor='mt')
    image.save(OUT/'tables.png')


if __name__ == '__main__':
    collection()
