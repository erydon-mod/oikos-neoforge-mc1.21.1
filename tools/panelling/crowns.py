"""Measure fitted heads from the packed arch faces, in 64ths from the top left."""
from pathlib import Path
import json
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS
from joinery.preview import assembly, read


def roman_faces(root, width, rows):
    """Romanesque is stone only. Read its authored reveals at the face of the door."""
    base = root/'src/main/resources/assets/erydon/authoring_models/block/arch/romanesque'
    sx = max(1, width/3)
    sy = 1 if rows == 1 else min(sx, rows/2)
    if width == 1:
        parts = [('corner_small', 0, 0)]
    elif width == 2:
        parts = [('corner_medium', 0, 0)]
    else:
        parts = [('top_large', 1, 0)]
        parts += [('corner_medium', 0, 0)] if rows == 1 else [
            ('corner_large_upper', 0, 0), ('corner_large_lower', 0, 1)]
    for name, col, row in parts:
        model = json.loads((base/f'arch_romanesque_{name}.json').read_text(encoding='utf8'))
        for element in model['elements']:
            for face in element['faces'].values():
                p = np.array(face['erydon_vertices'], dtype=float)*4
                p[:, 0] = (64*col + 64-p[:, 0])*sx
                p[:, 1] = (64*row + 64-p[:, 1])*sy
                yield p


def simplify(points):
    """Keep mitres. Collapse tiny deviations between overlapping authored faces."""
    if len(points) < 3:
        return points
    x, y = points[0]
    dx, dy = points[-1] - points[0]
    error = abs(dy*(points[:, 0]-x) - dx*(points[:, 1]-y))/np.hypot(dx, dy)
    k = error.argmax()
    if error[k] <= .10:
        return points[[0, -1]]
    return np.vstack((simplify(points[:k+1])[:-1], simplify(points[k:])))


def outline(faces, width, jamb, short=False, pointed=False):
    # Section through the opening just behind the front carving. The lowest
    # face at each sample is the underside, including where two mitres cross.
    x = np.arange(jamb, width*32+.01, .125)
    drop = np.full_like(x, -np.inf)
    for face in faces:
        hit = []
        for a, b in zip(face, np.roll(face, 1, axis=0)):
            if (a[2] < 2) != (b[2] < 2):
                hit.append((a + (b-a)*((2-a[2])/(b[2]-a[2])))[:2])
        if len(hit) != 2:
            continue
        (u, v), (s, t) = sorted(hit, key=lambda p: p[0])
        if s-u < .001 or s < jamb or u > x[-1]:
            continue
        span = (x >= u-.0001) & (x <= s+.0001)
        drop[span] = np.maximum(drop[span], v + (x[span]-u)*(t-v)/(s-u))
    # Lower convex envelope bridges projecting keystones and ignores block
    # seams. Mirror before fitting so a pointed apex remains a single vertex.
    half = [(u, v) for u, v in zip(x, drop) if np.isfinite(v)]
    if short:
        # The shallow arrangement pairs medium corners with an overlapping
        # large centre. Carry the door behind both joints of the centre stone.
        half.append((width*64/3, .45) if pointed else (width*18, 14))
        half.sort()
    hull = []
    for u, v in half + [(64*width-u, v) for u, v in reversed(half[:-1])]:
        while len(hull) >= 2:
            (a, b), (c, d) = hull[-2:]
            if (u-c)*(d-b) < (v-d)*(c-a)-1e-7:
                break
            hull.pop()
        hull.append((u, v))
    left = [p for p in hull if p[0] <= width*32]
    if left[-1][0] < width*32:
        left.append((width*32, left[-1][1]))
    line = simplify(np.array(left)).round(4)
    # Exclude a near-vertical jamb end. The first genuine arch facet
    # continues to the edge of the stile. Merge a flat top into one plane.
    if line[0, 1]-line[1, 1] > 8*(line[1, 0]-line[0, 0]):
        line = line[1:]
    if line[-2, 1]-line[-1, 1] < .08:
        line[-2, 1] = line[-1, 1]
    assert len(line) >= 2 and 0 < line[-1, 1] < 64
    return line.tolist()


def generate(erydon):
    groups, designs = read()
    curves = {}
    for style in ('gothic', 'modern', 'georgian', 'romanesque'):
        for w in range(1, 7):
            maximum = (w+2)//3 if style == 'georgian' else 1 if w < 3 else (2*w+2)//3
            for rows in range(1, maximum+1):
                if style == 'romanesque':
                    faces = roman_faces(erydon, w, rows)
                    jamb = [4, 11, 16][min(w, 3)-1] * max(1, w/3)
                else:
                    design = designs[style+'_arch']
                    _, mesh, _ = assembly(groups, design, w, rows)
                    faces = mesh[:, :, :3]
                    faces[:, :, 1] = rows*64 - faces[:, :, 1]
                    n = design['limit']
                    base = design['lookup'][2*(((w*n-1)*n)*n+n-1)]
                    jamb = (9 if style == 'georgian' else 4) if w == 1 else max(
                        np.ceil(4*box[3]) for box in design['sections'][base]['collision'])
                curves[f'{style}_{w}x{rows}'] = outline(faces, w, jamb,
                        w >= 3 and rows == 1 and style != 'georgian', style == 'gothic')
    target = ASSETS/'joinery/door-crowns.json'
    target.write_text('{\n' + ',\n'.join(f'  "{k}": {json.dumps(v)}' for k,v in curves.items())
                      + '\n}\n', encoding='utf8', newline='\n')
    print(f'Measured {len(curves)} fitted door outlines')


if __name__ == '__main__':
    generate(Path(sys.argv[1]))
