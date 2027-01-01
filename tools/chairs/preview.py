"""Orthographic views of the packed chairs, using their actual material maps."""
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, font, groups, page, project_wood, put, render_mesh


def chair(design):
    kinds, vertices, tiles = [], [], []
    for level, half in enumerate(('lower', 'upper')):
        material, coords = groups('chairs')[design+'/'+half]
        kinds.append(material)
        v = coords.copy()
        tiles.append(project_wood(v, material, level))
        v[:, :, 1] += 64*level
        vertices.append(v)
    return np.concatenate(kinds), np.concatenate(vertices), np.concatenate(tiles)


def proof():
    image, draw = page('The klismos chair', 1740, 1040)
    draw.text((1682, 116), 'Greek seating    /    Solid wood', font=font(22), anchor='rs', fill=COPPER)
    draw.line((58, 157, 1682, 157), fill='#cebfaf', width=2)
    geometry = chair('klismos')
    for x, wood, yaw, pitch, label in [
        (346, 'walnut', 32, 13, 'Walnut'),
        (900, 'oak', 0, 5, 'Oak'),
        (1416, 'oak', 89, 1, 'Side profile'),
    ]:
        view = render_mesh(wood, geometry, yaw, pitch, 652)
        put(image, view, x, 207)
        draw.text((x, 904), label, font=font(31, True), fill=INK, anchor='mt')
    draw.text((870, 974), 'The rear legs sweep up into a bowed back. The seat has a shallow hollow and a bevelled edge.',
              font=font(22), fill=COPPER, anchor='mt')
    image.save(OUT/'klismos.png')


def shell():
    image, draw = page('The Shell chair', 2160, 1020)
    draw.text((2102, 116), 'Modern seating    /    Moulded wood', font=font(22), anchor='rs', fill=COPPER)
    draw.line((58, 157, 2102, 157), fill='#cebfaf', width=2)
    geometry = chair('shell')
    for x, wood, yaw, pitch, label in [
        (414, 'oak', 32, 17, 'Oak'),
        (1100, 'walnut', 90, 2, 'Side profile'),
        (1760, 'walnut', 155, 11, 'Walnut'),
    ]:
        view = render_mesh(wood, geometry, yaw, pitch, 590)
        put(image, view, x, 216)
        draw.text((x, 855), label, font=font(31, True), fill=INK, anchor='mt')
    draw.text((1080, 935), 'A fine line of walnut runs around the edge of the oak seat and back. The walnut chair has an oak core.',
              font=font(22), fill=COPPER, anchor='mt')
    image.save(OUT/'shell.png')


def collection():
    image, draw = page('Chairs in oak and walnut', 2698, 1490)
    draw.text((2640, 116), 'Walnut above    /    Oak below', font=font(22), anchor='rs', fill=COPPER)
    draw.line((58, 157, 2640, 157), fill='#cebfaf', width=2)
    for i, (design, caption) in enumerate([
        ('klismos', 'Bowed back and sabre legs'),
        ('thronos', 'Gilt meander and palmette'),
        ('georgian', 'Pierced vase splat and star'),
        ('gothic', 'Twin lancets and quatrefoil'),
        ('shell', 'Dished seat and bentwood legs'),
    ]):
        x = 312 + i*518
        geometry = chair(design)
        for wood, y, yaw, pitch in [('walnut', 201, 22, 12), ('oak', 792, 0, 6)]:
            height = 458 if design == 'shell' else 536
            put(image, render_mesh(wood, geometry, yaw, pitch, height, 'chair/gilt'), x, y+536-height)
        draw.text((x, 1370), design.title(), font=font(33, True), fill=INK, anchor='mt')
        draw.text((x, 1424), caption, font=font(22), fill=COPPER, anchor='mt')
    image.save(OUT/'chairs.png')


if __name__ == '__main__':
    proof()
    shell()
    collection()
