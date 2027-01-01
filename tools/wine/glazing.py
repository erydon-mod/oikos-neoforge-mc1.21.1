"""Rotate the four cast bronze leaves about the game's jamb pivots."""
from math import cos, radians, sin

import numpy as np
from cabinets.preview import groups


def leaves(mask, angle=0):
    data = []
    for index in range(4):
        kinds, base = groups('wine/glazing')[f'leaf/{mask}/{index}']
        right, rear = bool(index & 1), bool(index & 2)
        jamb = .75 if mask & (2 if right else 1) else 2.4
        x, z = (64 - jamb if right else jamb), (64 if rear else 32)
        a = radians(-angle if right != rear else angle)
        v = base.copy()
        dx, dz = v[:, :, 0]-x, v[:, :, 2]-z
        v[:, :, 0] = x + dx*cos(a) + dz*sin(a)
        v[:, :, 2] = z + dz*cos(a) - dx*sin(a)
        data.append((kinds, v))
    return tuple(map(np.concatenate, zip(*data)))
