"""Proof of a two-by-two blind, using the packed headrail and extension meshes."""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from joinery.preview import read
from cabinets.preview import COPPER, INK, OUT, font, page, project_wood, put, render_mesh


def panel(groups, position):
    parts = []
    for x in range(2):
        for y in range(2):
            source = groups[f'blind/{position}{y}']
            if not len(source):
                continue
            xyzuv = np.zeros((len(source), 4, 5))
            xyzuv[:, :, :3] = source['pos'] * 64
            grain = project_wood(xyzuv, source['kind'], y, -1-x)
            xyzuv[:, :, :2] += [x*64, y*64]
            parts.append((source['kind'], xyzuv, grain))
    return tuple(np.concatenate(v) for v in zip(*parts))


def proof():
    groups, _ = read()
    image, draw = page('Window blinds', 1640, 1220)
    draw.text((1582, 116), 'Walnut above    /    Oak below', font=font(24), fill=COPPER, anchor='rs')
    draw.line((58, 155, 1582, 155), fill='#cebfaf', width=2)
    for i, (position, label) in enumerate([('raised', 'Raised'), ('tilted', 'Lowered and open'),
                                           ('closed', 'Lowered and closed')]):
        x = 316 + i*504
        draw.text((x, 181), label, font=font(30, True), anchor='mt', fill=INK)
        for j, wood in enumerate(['walnut', 'oak']):
            view = render_mesh(wood, panel(groups, position), 6, 3, 432)
            y = 244 + j*480
            draw.rectangle((x-221, y-4, x+221, y+438), fill='#e7e2d6')
            put(image, view, x, y)
    image.save(OUT/'blinds.png')


if __name__ == '__main__':
    proof()
