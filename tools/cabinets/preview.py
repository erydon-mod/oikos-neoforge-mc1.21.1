"""Orthographic proofs rendered from the same packed faces as FurnitureMeshes."""
from functools import cache
import gzip
from math import cos, radians, sin
from pathlib import Path
import struct
import sys

import numpy as np
from PIL import Image, ImageColor, ImageDraw

# Share the existing shelf proof's palette, typography and paths.
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from preview import ASSETS, OUT, COPPER, PAPER, INK, font, put


@cache
def groups(family='cabinets'):
    face = np.dtype([('kind', 'u1'), ('vertices', '>i2', (4, 5))])
    result = {}
    with gzip.open(ASSETS/family/'meshes.bin.gz') as stream:
        if stream.read(4) != b'OIK1':
            raise ValueError("Unknown furniture layout")
        def count():
            return struct.unpack('>H', stream.read(2))[0]
        for _ in range(count()):
            key = stream.read(count()).decode('ascii')
            data = np.frombuffer(stream.read(count()*face.itemsize), dtype=face)
            result[key] = (data['kind'], data['vertices']/np.array([256, 256, 256, 1024, 1024]))
        assert not stream.read()
    return result


def project_wood(vertices, material, level, world_x=-1):
    """Synapheia GRID projection at (world_x, level, 0), facing north, before swinging."""
    wood = material < 2
    result = np.zeros(len(material), dtype=int)
    if not wood.any():
        return result
    p = vertices[wood, :, :3]/64
    n = np.cross(p[:, 2]-p[:, 0], p[:, 3]-p[:, 1])
    # X increases to the left in the world, to the right in the study.
    x, y, z = 1-p[:, :, 0], p[:, :, 1], p[:, :, 2]
    n[:, 0] *= -1
    axis = np.argmax(abs(n), axis=1)[:, None]
    u = np.where(axis == 0, z, x)
    u = np.where(((axis == 2) & (n[:, 2:] < 0)) | ((axis == 0) & (n[:, :1] > 0)), 1-u, u)
    v = np.where(axis == 1, np.where(n[:, 1:2] > 0, z, 1-z), 1-y)
    vertices[wood, :, 3] = u*16
    vertices[wood, :, 4] = v*16
    col = np.where((axis == 2) & (n[:, 2:] < 0), -world_x-1, world_x)
    col = np.where(axis == 0, np.where(n[:, :1] < 0, 0, -1), col)
    row = np.where(axis == 1, np.where(n[:, 1:2] > 0, 0, -1), -level)
    result[wood] = (6*(row % 6)+col % 6).ravel()
    return result


def model(style, display, angle, segments):
    """Assemble the two leaves about their pivots in model coordinates."""
    kinds, vertices, tiles = [], [], []
    order = (0, 1, 2, 9, 3, 4, 5, 6, 7, 8)
    for level, segment in enumerate(segments):
        def piece(key):
            material, coords = groups()[key]
            kinds.append(material)
            v = coords.copy()
            vertices.append(v)
            tiles.append(project_wood(v, material, level))
            v[:, :, 1] += level*64
            return v
        case = 'top' if segment == 'crown' else segment
        doors = 'single' if segment in ('base', 'extra') else segment
        piece(f'{style}/{case}/case')
        if angle or style == 'glazed':
            piece(('detail/' if angle else 'display/')+str(display))
            i = order.index(display)
            display = order[{3: 0, 6: 4, 9: 7}.get(i, i+1)]
        for name, pivot, direction in [('left', 3.8, 1), ('right', 60.2, -1)]:
            a = radians(angle*direction)
            v = piece(f'{style}/{doors}/{name}')
            x, z = v[:, :, 0]-pivot, v[:, :, 2]-2
            v[:, :, 0] = pivot + x*cos(a) + z*sin(a)
            v[:, :, 2] = 2 - x*sin(a) + z*cos(a)
    return np.concatenate(kinds), np.concatenate(vertices), np.concatenate(tiles)


def camera(yaw, pitch):
    a, b = radians(yaw), radians(pitch)
    return np.array([[cos(a), 0, sin(a)],
                     [sin(a)*sin(b), -cos(b), -cos(a)*sin(b)],
                     [sin(a)*cos(b), sin(b), -cos(a)*cos(b)]])


def project(points, basis, pixels):
    xyz = points @ basis.T
    lo, hi = xyz.min(axis=(0, 1)), xyz.max(axis=(0, 1))
    scale = pixels/max((hi-lo)[:2])
    xyz = (xyz-lo)*scale + 1
    return xyz, (hi-lo)*scale + 3


def fragments(p):
    """Interpolate both triangles of a quad, including sloped UV islands."""
    for indices in ([0, 1, 2], [0, 2, 3]):
        a, b, c = p[indices]
        bx, by, bz = b-a
        cx, cy, cz = c-a
        det = bx*cy - by*cx
        if abs(det) < 1e-8:
            continue
        x, y = np.meshgrid(np.arange(int(min(a[0], b[0], c[0])), int(max(a[0], b[0], c[0]))+1),
                           np.arange(int(min(a[1], b[1], c[1])), int(max(a[1], b[1], c[1]))+1))
        u = ((x-a[0])*cy - (y-a[1])*cx)/det
        v = ((y-a[1])*bx - (x-a[0])*by)/det
        valid = (u >= 0) & (v >= 0) & (u+v <= 1.00000001)
        if valid.any():
            u, v = u[valid], v[valid]
            yield y[valid], x[valid], a[2]+bz*u+cz*v, np.array([1-u-v, u, v]).T, indices


@cache
def swatch(name):
    return np.concatenate([np.array(Image.open(ASSETS/'textures/block'/(name+s+'.png')).convert('RGBA'))
                           for s in ('', '_s', '_n')], axis=2)


def render(wood, style, display=0, angle=0, yaw=12, pitch=8, size=500, height=1):
    if height > 2:
        segments = ('base',) + ('extra',) * (height-3) + ('middle', 'crown')
    else:
        segments = ('single',) if height == 1 else ('bottom', 'top')
    return render_mesh(wood, model(style, display, angle, segments), yaw, pitch, size)


def render_mesh(wood, geometry, yaw, pitch, size, palette_name='cabinet/palette', *,
                materials=None, wood_tiles=None, background=None, emissive=(), backdrop=None):
    kinds, v, tiles = geometry
    pts, uv = v[:, :, :3], v[:, :, 3:]
    normals = np.cross(pts[:, 2]-pts[:, 0], pts[:, 3]-pts[:, 1])
    normals /= np.linalg.norm(normals, axis=1)[:, None]
    camera_space = camera(yaw, pitch)
    light = camera(-27, 26)
    shadow, bounds = project(pts, light, size)
    depth = np.full((int(bounds[1]), int(bounds[0])), -np.inf)
    for i in np.flatnonzero((normals @ light[2] > 0) & (kinds != 3)):
        for y, x, z, _, _ in fragments(shadow[i]):
            depth[y, x] = np.maximum(z, depth[y, x])
    screen, bounds = project(pts, camera_space, size*1.5)
    pixels = np.zeros((int(bounds[1]), int(bounds[0]), 4))
    if backdrop is not None:
        pixels[:, :, :3] = np.asarray(backdrop)/255
    elif background is not None:
        # Open-backed glazing transmits the page behind it. Leave untouched
        # pixels transparent so the study can still be placed on the page.
        pixels[:, :, :3] = np.asarray(ImageColor.getrgb(background))/255
    front = np.full(pixels.shape[:2], -np.inf)
    timber = (wood, 'walnut' if wood == 'oak' else 'oak')
    palette = swatch(palette_name) if np.any(kinds >= 2) else None
    eye = camera_space[2]
    # Sort transparent facets back-to-front after the opaque pass.
    for i in np.lexsort((screen[:, :, 2].mean(axis=1), kinds == 3)):
        n, k = normals[i], kinds[i]
        if n @ eye <= 0:
            continue
        reflected = 2*(n @ eye)*n-eye
        specular = (.10 + .47*max(0., reflected @ light[2])**7
                    + .88*max(0., reflected @ camera(43, 11)[2])**38)
        if materials and k in materials:
            tex = swatch(materials[k])
        elif k == 0 and wood_tiles is not None:
            tex = wood_tiles[tiles[i]]
        elif k == 4:
            tex = swatch('cabinet/brass')
        else:
            tex = palette if k >= 2 else swatch(f'{timber[k]}/{tiles[i]}')
        for y, x, z, weights, tri in fragments(screen[i]):
            visible = z > front[y, x]
            if not visible.any():
                continue
            y, x, z, weights = (a[visible] for a in (y, x, z, weights))
            front[y, x] = z
            tx, ty = (weights @ uv[i, tri] * (len(tex)/16)).astype(int).clip(0, len(tex)-1).T
            surface = tex[ty, tx]/255
            base, alpha, gloss, metal = surface[:, :3], surface[:, 3], surface[:, 4], surface[:, 5]
            sx, sy, sz = (weights @ shadow[i, tri]).T
            sun = sz >= depth[np.rint(sy).astype(int), np.rint(sx).astype(int)] - 1.5
            lit = .52 + .17*max(0, n @ eye) + .17*max(0, n[1]) + .44*max(0, n @ light[2])*sun
            if k in emissive:
                rgb = base
            elif backdrop is not None:
                # Preserve highlight detail on large white or metal surfaces.
                rgb = base*(.87*lit[:, None]) + (.07+.41*metal[:, None])*gloss[:, None]*specular
            else:
                rgb = base*lit[:, None] + (.04 + .65*metal[:, None])*gloss[:, None]*specular
            if k == 3:
                # The palette stores tint and opacity. Studio lights are evaluated
                # per view, including grazing reflections on the cut stemware.
                mix = alpha[:, None]
                rgb = base*mix + (1-mix)*pixels[y, x, :3]
                fresnel = (1-n @ eye)**5
                window = max(0, 1-abs(abs(reflected[0])-.78)*6)
                highlight = (.08+fresnel*.5)*specular + (.78*specular*mix)
                highlight += mix*(window*.81 + .28*abs(reflected[1]))
                rgb += highlight if backdrop is None else .26*highlight*(1-rgb)
            pixels[y, x, :3] = rgb
            pixels[y, x, 3] = 1.
    image = Image.fromarray(np.clip(pixels*255, 0, 255).astype('uint8'))
    return image.resize((round(image.width/1.5), round(image.height/1.5)), Image.Resampling.LANCZOS)


def page(title, width, height):
    img = Image.new("RGB", (width, height), PAPER)
    draw = ImageDraw.Draw(img)
    draw.text((58, 34), "E R Y D O N    /    O I K O S", font=font(21), fill=COPPER)
    draw.text((56, 73), title, font=font(46, True), fill=INK)
    return img, draw


def furniture():
    img, d = page("The cabinet collection", 2258, 1420)
    d.text((2200, 116), "Walnut above    /    Oak below", font=font(22), anchor='rs', fill=COPPER)
    for i, style in enumerate(['modern', 'gothic', 'georgian', 'glazed']):
        x = 322+538*i
        for j, wood in enumerate(['walnut', 'oak']):
            put(img, render(wood, style, 0 if j else 4, size=504), x, 185+545*j)
        d.text((x, 1320), style.title(), font=font(31, True), fill=INK, anchor='mt')
    img.save(OUT/'cabinets.png')


def displays():
    img, d = page("Cabinet interiors", 1800, 2090)
    labels = ['Blue willow', 'The larder', 'Copper & pewter', 'The writing desk', 'The map room',
              'The counting house', 'House linen', 'The dressing table', 'The milliner', 'Glassware']
    for i, (room, choices) in enumerate([('Kitchen', [0, 1, 2, 9]), ('Office', [3, 4, 5]), ('Bedroom', [6, 7, 8])]):
        y = 180+i*635
        d.text((56, y), room, fill=COPPER, font=font(28))
        for j, key in enumerate(choices):
            x = 900+(2*j+1-len(choices))*215
            put(img, render('walnut', 'modern', key, 92, yaw=0, pitch=3, size=406), x, y+68)
            d.text((x, y+516), labels[key], font=font(25, True), fill=INK, anchor='mt')
    img.save(OUT/'cabinet-displays.png')


def stacks():
    img, d = page("Tall cupboards", 3138, 1310)
    d.text((3080, 116), "Walnut, two blocks    /    Oak, three blocks", font=font(22), anchor='rs', fill=COPPER)
    for i, style in enumerate(['modern', 'gothic', 'georgian', 'glazed']):
        x = 417+i*768
        for j, wood in enumerate(['walnut', 'oak']):
            piece = render(wood, style, 9 if not j else 4, yaw=7, pitch=5, size=648+j*311, height=2+j)
            put(img, piece, x-181+j*362, 1148-piece.height)
        d.text((x, 1205), style.title(), font=font(31, True), fill=INK, anchor='mt')
    img.save(OUT/'cabinet-stacks.png')


if __name__ == '__main__':
    furniture()
    displays()
    stacks()
