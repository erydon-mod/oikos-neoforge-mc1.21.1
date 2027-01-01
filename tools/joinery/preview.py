"""Render the packed Oikos joinery in the same three-block runs as the tests."""
import gzip
import json
from pathlib import Path
import struct
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS, OUT, COPPER, INK, font, page, put, render_mesh


def read_bank(path):
    groups = {}
    with gzip.open(path) as stream:
        assert stream.read(4) == b'OIK2'
        def count():
            return struct.unpack('>H', stream.read(2))[0]
        dtype = np.dtype([('kind', 'u1'), ('pos', '>f4', (4, 3))])
        for _ in range(count()):
            name = stream.read(count()).decode()
            groups[name] = np.frombuffer(stream.read(count()*dtype.itemsize), dtype=dtype)
        assert not stream.read()
    return groups


def read(*, fitted=False):
    directory = ASSETS/'joinery'
    groups = read_bank(directory/'meshes.bin.gz')
    with gzip.open(directory/'sections.json.gz') as file:
        designs = json.load(file)
    if fitted:
        groups.update(read_bank(directory/'gothic_alcove.bin.gz'))
        for index, section in enumerate(designs['gothic_alcove']['sections']):
            section['meshes'] = [f'alcove_gothic/{index}']
    return groups, designs


def assembly(groups, design, width, height):
    parts = []
    limit = design['limit']
    for x in range(width):
        for row in range(height):
            slot = (((width-1)*limit+height-1)*limit+x)*limit+row
            index = design['lookup'][slot*2]
            for name in design['sections'][index]['meshes']:
                source = groups[name]
                xyz = source['pos'].astype(float)
                y = height-1-row
                normals = np.cross(xyz[:, 2]-xyz[:, 0], xyz[:, 3]-xyz[:, 1])
                normals[:, 0] *= -1
                axis = np.argmax(abs(normals), axis=1)[:, None]
                coords = xyz.copy()
                coords[:, :, 0] = 1-coords[:, :, 0]
                offset = np.floor(coords.mean(axis=1)).astype(int)
                a, b, c = (coords-offset[:, None, :]).transpose(2, 0, 1)
                east, north, up = normals[:, :1] > 0, normals[:, 2:] < 0, normals[:, 1:2] > 0
                u = np.where(axis == 0, np.where(east, 1-c, c),
                             np.where((axis == 2) & north, 1-a, a))
                v = np.where(axis == 1, np.where(up, c, 1-c), 1-b)
                tx, ty, tz = (offset+[-1-x, y, 0]).T[:, :, None]
                col = np.where(axis == 0, np.where(east, -tz-1, tz),
                               np.where((axis == 2) & north, -tx-1, tx))
                line = np.where(axis == 1, np.where(up, tz, -tz-1), -ty)
                tile = (line % 6 * 6 + col % 6).ravel()
                points = np.concatenate(((xyz+[x,y,0])*64, u[:,:,None]*16, v[:,:,None]*16), axis=2)
                parts.append((source['kind'], points, tile))
    return tuple(np.concatenate(v) for v in zip(*parts))


def proof():
    groups, designs = read(fitted=True)
    image, draw = page('Arches, surrounds and alcoves', 2650, 1660)
    draw.text((2592, 116), 'Walnut and oak    /    Three blocks wide', font=font(24), fill=COPPER, anchor='rs')
    draw.line((58, 155, 2592, 155), fill='#cebfaf', width=2)
    for i, style in enumerate(['modern', 'georgian', 'gothic']):
        x = 482 + i*844
        draw.text((x, 181), style.title(), font=font(35, True), anchor='mt', fill=INK)
        for j, form in enumerate(['arch', 'surround', 'alcove']):
            shape = assembly(groups, designs[style+'_'+form], 3, 3)
            for dx, wood, yaw in [(-201,'walnut',12), (201,'oak',-10)]:
                view = render_mesh(wood, shape, yaw, 5, 376)
                put(image, view, x+dx, 252+j*461 + (378-view.height)//2)
            draw.text((x, 645+j*461), form.title(), font=font(23), fill=COPPER, anchor='mt')
    image.save(OUT/'joinery.png')


def gothic_detail():
    # Look up at the two-wide head in a run of the matching full-depth panels.
    from panelling.preview import wall
    frames, designs = read()
    arch = assembly(frames, designs['gothic_arch'], 2, 3)
    sides = []
    for offset in (-64,128):
        panel = wall('gothic', 8, 1)
        panel[1][:,:,0] += offset
        panel[1][:,:,2] -= 4
        sides.append(panel)
    scene = tuple(np.concatenate(p) for p in zip(arch,*sides))
    image, draw = page('Gothic arch', 1660, 903)
    draw.text((1601,116),'Oak    /    Walnut inlay', font=font(23), fill=COPPER, anchor='rs')
    draw.line((58,151,1602,151),fill='#cebfaf',width=2)
    put(image, render_mesh('oak', scene, 2, -5, 1540), 830, 188)
    image.save(OUT/'gothic-arch.png')


if __name__ == '__main__':
    proof()
    gothic_detail()
