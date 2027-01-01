"""Print the three production panelling profiles in oak and walnut."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import OUT, COPPER, INK, camera, font, groups, page, project_wood, put, render_mesh


def double_sided(material, source, layers):
    """PanellingMeshes.size for a freestanding panel with both faces visible."""
    # The flat back of the authored template is replaced by a second carving.
    keep = ~np.all(source[:, :, 2] == 64, axis=1)
    v, kinds = source[keep], material[keep]
    z = v[:, :, 2]
    rear = z == 64
    carved = ~rear.any(axis=1)
    inset = z-48
    if layers < 3:
        # Preserve the crown profile and allow for veneer clearance in 64ths.
        scale = .21875 if layers == 1 else .90625
        clearance = (kinds[:, None] == 1)*(1-scale)/16
        inset = np.where(inset <= 2.5, inset, 2.5+(inset-2.5)*scale-clearance)
    z[:] = 64-layers*8+inset

    # A return is one quad spanning the two carvings. Each rear corner
    # follows the depth of its adjacent front corner on the same edge.
    for face, i in zip(*np.nonzero(rear)):
        corner = i-1 if rear[face, (i+1)%4] else (i+1)%4
        z[face, i] = 64-inset[face, corner]

    # Reflect only the carving. Reverse winding so the rear normals face out.
    back = v[carved, ::-1]
    back[:, :, 2] = 64-inset[carved, ::-1]
    return np.concatenate((kinds, kinds[carved])), np.concatenate((v, back))


def wall(style, layers, columns=2, parts=('dado', 'middle', 'crown')):
    """Place a north-facing run, starting at world X = -1 and working west."""
    pieces = groups('panelling')
    kinds, vertices, tiles = [], [], []
    for column in range(columns):
        left = 'join_left' if column else 'left'
        right = 'join_right' if column < columns-1 else 'right'
        for level, part in enumerate(parts):
            for piece in ('body', left, right):
                material, v = double_sided(*pieces[f'{style}/{part}/{piece}'], layers)
                tiles.append(project_wood(v, material, level, world_x=-1-column))
                v[:, :, 0] += 64*column
                v[:, :, 1] += 64*level
                vertices.append(v)
                kinds.append(material)
    return np.concatenate(kinds), np.concatenate(vertices), np.concatenate(tiles)


def profile(layers):
    """Use one scale for all four depths, including the full block."""
    geometry = wall('gothic', layers, 1, ('single',))
    yaw, pitch = 65, 13
    projected = geometry[1][:, :, :3] @ camera(yaw, pitch).T
    span = np.ptp(projected[:, :, :2], axis=(0, 1)).max()
    return render_mesh('oak', geometry, yaw, pitch, span*4.5)


def proof():
    image, draw = page('Wall panelling', 1800, 2570)
    draw.text((1742, 116), 'Two layers    /    Walnut from the front, oak from the back',
              font=font(22), anchor='rs', fill=COPPER)
    for i, (style, name) in enumerate([('modern', 'Modern'), ('gothic', 'Gothic'), ('georgian', 'Georgian')]):
        x = 328+572*i
        geometry = wall(style, 2)
        put(image, render_mesh('walnut', geometry, 11, 6, 800), x, 170)
        # Turn the wall around after projecting the grain. Keep the same lights.
        for axis in (0, 2):
            positions = geometry[1][:, :, axis]
            positions[:] = positions.min()+positions.max()-positions
        put(image, render_mesh('oak', geometry, 11, 6, 800), x, 1003)
        draw.text((x, 1840), name, font=font(31, True), fill=INK, anchor='mt')

    draw.line((58, 1915, 1742, 1915), fill='#cebfaf', width=2)
    draw.text((56, 1952), 'Panel depth', font=font(38, True), fill=INK)
    draw.text((1742, 1987), 'Gothic oak    /    One block high', font=font(22), anchor='rs', fill=COPPER)
    samples = [(layers, profile(layers)) for layers in (1, 2, 4, 8)]
    space = (image.width-sum(piece.width for _, piece in samples))/(len(samples)+1)
    left = space
    for layers, piece in samples:
        centre = round(left + piece.width/2)
        put(image, piece, centre, 2400-piece.height)
        draw.text((centre, 2430), f'{layers}/8', font=font(29, True), fill=INK, anchor='mt')
        left += piece.width+space
    draw.text((900, 2500), 'Both faces are carved. Right-click the front half of a cabinet’s side for a flush edge.',
              font=font(23), anchor='mt', fill=COPPER)
    image.save(OUT/'panelling.png')


if __name__ == '__main__':
    proof()
