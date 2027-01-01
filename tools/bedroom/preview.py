"""Dressing tables and lamps assembled directly from the two packed mesh sets."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, groups, page, project_wood, put, render_mesh
from lights.preview import names, textile


# Keep the bedroom shade separate from the lamp materials with the same tag.
def lamp_finishes(style):
    result = {}
    for i, name in enumerate(names, 5):
        surface = textile(style + '_table_lamp', name)
        result[64+i] = surface if surface.startswith('silk/') else 'lights/' + name
    return result


def dresser(style, joined):
    pieces = []
    for cell, role in enumerate(('left', 'middle', 'right') if joined else ('single',)):
        kinds, vertices = groups('bedroom')[f'{style}/vanity/{role}']
        v = vertices.copy()
        tiles = project_wood(v, kinds, 0, -1-cell)
        assert v[:, :, 1].max() == 64
        v[:, :, 0] += cell*64
        pieces.append((kinds, v, tiles))
    if joined:
        lamp = style + '_table_lamp'
        for key in (lamp, lamp + '/off'):
            kinds, vertices = groups('fixtures')[key]
            v = vertices.copy()
            if key == lamp:
                assert v[:, :, 1].min() == 0
            v[:, :, 1] += 64
            pieces.append((kinds + 64, v, np.zeros(len(kinds), dtype=int)))
    return tuple(np.concatenate(a) for a in zip(*pieces))


def collection():
    image, draw = page('Dressing tables', 2220, 1350)
    draw.text((2162, 116), 'One metre high    /    Walnut singles and joined oak tables',
              font=font(22), fill=COPPER, anchor='rs')
    draw.line((58, 157, 2162, 157), fill='#cebfaf', width=2)
    for i, style in enumerate(('modern', 'georgian', 'gothic')):
        x = 414 + 696*i
        for joined, wood, yaw, pitch, size, bottom in ((False, 'walnut', 23, 14, 492, 696),
                                                      (True, 'oak', 12, 9, 655, 1292)):
            view = render_mesh(wood, dresser(style, joined), yaw, pitch, size,
                               palette_name='bedroom/shade', materials=lamp_finishes(style))
            put(image, view, x, bottom-view.height)
        draw.text((x, 748), style.title(), font=font(35, True), fill=INK, anchor='mt')
    image.save(OUT/'dressing-tables.png')


if __name__ == '__main__':
    collection()
