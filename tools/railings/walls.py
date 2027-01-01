"""Studio study from the projected timber wall components used by the game."""
import gzip
from pathlib import Path
import struct
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS, OUT, COPPER, INK, font, page, put, render_mesh


def read():
    groups = {}
    with gzip.open(ASSETS/'railings/wall/meshes.bin.gz') as stream:
        assert stream.read(4) == b'OIK2'

        def count():
            return struct.unpack('>H', stream.read(2))[0]
        dtype = np.dtype([('kind', 'u1'), ('pos', '>f4', (4, 3))])
        for _ in range(count()):
            name = stream.read(count()).decode().removeprefix('wall/')
            groups[name] = np.frombuffer(stream.read(count()*dtype.itemsize), dtype=dtype)['pos'].astype(float)
        assert not stream.read()
    return groups


def assemble(groups, pieces):
    chunks = []
    for name, turn, x, y, z in pieces:
        p = groups[name].copy()
        for _ in range(turn):
            p[:, :, 0], p[:, :, 2] = p[:, :, 2].copy(), 1-p[:, :, 0]
        # Project after rotation. A face that extends outside its block
        # selects the texture tile on its own side of the seam.
        normal = np.cross(p[:, 2]-p[:, 0], p[:, 3]-p[:, 1])
        axis = np.argmax(abs(normal), axis=1)[:, None]
        q = p.copy()
        q[:, :, 0] = 1-q[:, :, 0]
        offset = np.floor(q.mean(axis=1)).astype(int)
        a, b, c = (q-offset[:, None, :]).transpose(2, 0, 1)
        east, north, up = normal[:, :1] < 0, normal[:, 2:] < 0, normal[:, 1:2] > 0
        u = np.where(axis == 0, np.where(east, 1-c, c), np.where((axis == 2) & north, 1-a, a))
        v = np.where(axis == 1, np.where(up, c, 1-c), 1-b)
        tx, ty, tz = (offset+[-1-x, y, z]).T[:, :, None]
        col = np.where(axis == 0, np.where(east, -tz-1, tz), np.where((axis == 2) & north, -tx-1, tx))
        row = np.where(axis == 1, np.where(up, tz, -tz-1), -ty)
        tile = (6*(row % 6)+col % 6).ravel()
        vertices = np.concatenate(((p+[x,y,z])*64, u[:, :, None]*16, v[:, :, None]*16), axis=2)
        chunks.append((np.zeros(len(p), dtype=int), vertices, tile))
    return tuple(np.concatenate(a) for a in zip(*chunks))


def proof():
    groups = read()
    image, draw = page('Georgian walls', 2220, 1390)
    draw.text((2162, 116), 'Timber balustrades    /    Four-block post spacing',
              font=font(23), fill=COPPER, anchor='rs')
    draw.line((58, 157, 2162, 157), fill='#cebfaf', width=2)
    run = [('pier',0,0,0,0),('stub',3,0,0,0),('pier',0,4,0,0),('stub',1,4,0,0)]
    run += [('side',turn,x,0,0) for x in range(1,4) for turn in (1,3)]
    oblique = [('post',0,0,0,0),('right',3,0,0,0),('right',1,2,0,-1),('post',0,2,0,-1)]
    flight = [('45_onramp',3,0,0,0),('45',3,1,1,0),('45_offramp',3,2,2,0)]
    for i, (wood, label, detail, yaw, size) in enumerate([
            ('walnut','Pier and turned balusters', [('pier',0,0,0,0),('stub',3,0,0,0),
                                                     ('side',1,1,0,0),('post',0,1,0,0)],20,550),
            ('oak','Stair flight',flight,14,625),
            ('ebony','Two along and one across',oblique,-9,589)]):
        x = 414 + i*696
        draw.text((x, 205), wood.title(), font=font(36, True), fill=INK, anchor='mt')
        full = render_mesh(wood, assemble(groups,run), 12, 9, 654)
        put(image,full,x,411-full.height//2)
        view = render_mesh(wood, assemble(groups,detail), yaw, 8, size)
        put(image,view,x,922-view.height//2)
        draw.text((x,1298),label,font=font(25),fill=COPPER,anchor='mt')
    image.save(OUT/'georgian-walls.png')


if __name__ == '__main__':
    proof()
