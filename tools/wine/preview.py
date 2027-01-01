"""Orthographic views of the packed half-depth racks and hinged bronze doors."""
from pathlib import Path
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, PAPER, camera, font, groups, page, project_wood, put, render_mesh
from preview import pair
from wine.glazing import leaves

BAND = '#292724'


def parts(width, height, z, angle, lit=False, first=0):
    light = "on" if lit else "off"
    geometry = []
    for y in range(first, height):
        layer = ('lower', 'display', 'upper')[min(y, 2)]
        for x in range(width):
            mask = (x > 0) + 2*(x+1 < width) + 4*(y > 0) + 8*(y+1 < height)
            layout = pair(-x-1, y, z)[0]
            variant = 3*(layout//6) + layout%3
            for kinds, vertices in (groups('wine')[f'{layer}/case/{mask}'],
                                    groups('wine')[f'{layer}/wine/{variant}'],
                                    groups('wine/strips')[f'{light}/{mask}'], leaves(mask, angle)):
                v = vertices.copy()
                tiles = project_wood(v, kinds, y, -x-1)
                v[:, :, :3] += [64*x, 64*y, 0]
                geometry.append((kinds, v, tiles))
    return tuple(map(np.concatenate, zip(*geometry)))


def render(wood, model, yaw, pitch, size, background=PAPER):
    return render_mesh(wood, model, yaw, pitch, size, 'wine/palette',
                       materials={3: 'wine/glass', 5: 'lights/bulb', 6: 'lights/bulb_lit'},
                       background=background, emissive=(6,))


def proof():
    image, draw = page('Wine racks', 2260, 1820)
    draw.text((2202, 116), 'Diamond bins    /    Presentation shelves    /    Square cubbies',
              font=font(23), fill=COPPER, anchor='rs')
    draw.line((58, 158, 2202, 158), fill='#cebfaf', width=2)
    draw.rectangle((58, 1170, 2202, 1762), fill=BAND)
    for i, wood in enumerate(('walnut', 'oak', 'ebony')):
        x = 414 + 716*i
        pose = ('closed', 'half open', 'fully open')[i]
        rack = render(wood, parts(2, 3, i, 45*i, lit=i>0), (10, 9, -8)[i], 4, 855)
        put(image, rack, x, 200)
        draw.text((x, 1090), f'{wood.title()}    /    {pose}', font=font(30, True), fill=INK, anchor='mt')
    for x, title, model, angle, tilt, size in [
        (414, 'Bronze and crystal', parts(1, 1, 2, 0), 24, 10, 470),
        (1130, 'Presentation at 45°', parts(1, 2, 2, 90, lit=True, first=1), 11, 10, 470),
        (1846, 'Rear doors', parts(1, 1, 0, 62, lit=True), 152, 13, 470),
    ]:
        sample = render('oak', model, angle, tilt, size, BAND)
        put(image, sample, x, 1432-sample.height//2)
        draw.text((x, 1697), title, font=font(25), fill=PAPER, anchor='mt')
    image.save(OUT/'wine-racks.png')


def swing():
    # Same seven-tick smoothstep as HingeMotion. Keep camera and scale fixed.
    frames = []
    yaw, pitch = 26, 13
    basis = camera(yaw, pitch)
    for phase in np.linspace(0, 1, 11):
        angle = 90 * phase**2 * (3 - 2*phase)
        geometry = parts(1, 2, 1, angle, lit=True, first=1)
        points = geometry[1][:, :, :3] @ basis.T
        extent = np.ptp(points, axis=(0, 1))
        view = render('walnut', geometry, yaw, pitch, round(6.9*extent[:2].max()))
        frame = Image.new('RGB', (716, 610), PAPER)
        put(frame, view, 358, (610 - view.height)//2)
        frames.append(frame)
    frames[0].save(OUT/'wine-rack-swing.gif', save_all=True, loop=0,
                   append_images=frames[1:]+frames[-2:0:-1], duration=([980]+[40]*9)*2)


if __name__ == '__main__':
    proof()
    swing()
