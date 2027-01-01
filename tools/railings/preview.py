"""Studio elevations from the shipped OIK1 rails and their two metal swatches."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, PAPER, font, groups, page, put, render_mesh


def run(style, nodes, height=1, spacing=0):
    """Install one upright at each node and a pair of matching half-runs between them."""
    vertices = []
    nodes = np.array(nodes, float)*64
    for tier in range(height):
        for i, origin in enumerate(nodes):
            def piece(role, direction=None):
                for part in ('base' if not tier else 'lower', 'body', 'head' if tier+1 == height else 'upper'):
                    kinds, raw = groups('railings')[f'{style}/{role}/{part}']
                    assert not kinds.any()
                    v = raw.copy()
                    xyz = v[:, :, :3]
                    xyz -= [32, 0, 32]
                    if direction is not None:
                        x, y, z = direction
                        xyz[:] = xyz @ np.array([[-z, 0, x], [0, 1, 0], [-x, -y, -z]])
                    xyz += origin + [0, tier*64, 0]
                    vertices.append(v)
            pier = i in (0, len(nodes)-1) or spacing and i % spacing == 0
            piece('post' if pier else 'baluster')
            for j in (i-1, i+1):
                if j < 0 or j >= len(nodes):
                    continue
                delta = nodes[j]-origin
                length = np.hypot(delta[0], delta[2])
                role = {64:'arm', 91:'diagonal', 143:'oblique'}[round(length)]
                piece(role, delta/length)
    v = np.concatenate(vertices)
    tags = np.zeros(len(v), int)
    return tags, v, tags


def proof():
    image, d = page('Architectural railings', 2160, 1320)
    d.text((2102, 116), 'Forged iron above    /    Polished bronze below', font=font(23), fill=COPPER, anchor='rs')
    d.line((58, 158, 2102, 158), fill='#cebfaf', width=2)
    d.rectangle((58, 678, 2102, 1260), fill='#272528')
    styles = ('modern', 'georgian', 'gothic')
    flat = [(0, 0, 0), (1, 0, 0), (2, 0, 0)]
    details = [
        ('Stair flight', [(0, 0, 0), (1, .5, 0), (2, 1, 0)], 1, 13, 7),
        ('Oblique return', [(0, 0, 0), (2, 0, -1), (2, 0, -2)], 1, -48, 23),
        ('Two tiers', flat, 2, 16, 8)]
    for i, style in enumerate(styles):
        x = 404 + 676*i
        d.text((x, 203), style.title(), font=font(36, True), fill=INK, anchor='mt')
        model = render_mesh(None, run(style, flat), 12, 6, 593, materials={0:'lights/iron'})
        put(image, model, x, 452-model.height//2)
        name, path, height, yaw, pitch = details[i]
        detail = render_mesh(None, run(style, path, height), yaw, pitch, 553 if i==1 else 444,
                             materials={0:'cabinet/brass'})
        put(image, detail, x, 937-detail.height//2)
        d.text((x, 1195), name, font=font(25), fill=PAPER, anchor='mt')
    image.save(OUT/'railings.png')


def layered(style, layers, spacing):
    """Draw a graduated run, including one step onto the next course."""
    tags, rail, tiles = run(style, [(i, n/8, 0) for i, n in enumerate(layers)], spacing=spacing)
    faces, grain = [], []
    for i, n in enumerate(layers):
        x = i*64-32
        for base in range(0,n*8,64):
            y = min(base+64,n*8)
            points = [[x,base,-32], [x+64,base,-32], [x+64,y,-32], [x,y,-32],
                      [x,base,32], [x+64,base,32], [x+64,y,32], [x,y,32]]
            for face, ids in enumerate(((0,3,2,1), (3,7,6,2), (0,4,7,3), (1,2,6,5))):
                quad = np.array([points[k] for k in ids])
                u = (quad[:, 0]-x if face < 2 else quad[:, 2]+32)/4
                v = (quad[:, 2]+32 if face == 1 else 64+base-quad[:, 1])/4
                faces.append(np.column_stack([quad, u, v]))
                grain.append(6*((-base//64)%6) + i % 6)
    return np.r_[tags+1, np.zeros(len(faces),int)], np.concatenate([rail,faces]), np.r_[tiles,grain]


def layer_proof():
    image, d = page('Railing heights', 1900, 1230)
    d.text((1842, 116), 'One to eight layers    /    Forged iron on polished oak',
           font=font(23), fill=COPPER, anchor='rs')
    d.line((58,158,1842,158), fill='#cebfaf', width=2)
    for i,(style,spacing) in enumerate((('modern',2), ('gothic',4))):
        levels = list(range(1,10))
        if i:
            levels.reverse()
        model = render_mesh('oak', layered(style, levels, spacing), 10, 9, 1620, materials={1:'lights/iron'})
        y = 184 + i*511
        put(image, model, 950, y + (498-model.height)//2)
        x = 140 if not i else 1760
        d.text((x, y+28), style.title(), font=font(36,True), fill=INK, anchor='lt' if not i else 'rt')
        d.text((x, y+82), f'Piers every {spacing} blocks', font=font(24), fill=COPPER, anchor='lt' if not i else 'rt')
    image.save(OUT/'railing-layers.png')


if __name__ == '__main__':
    proof()
    layer_proof()
