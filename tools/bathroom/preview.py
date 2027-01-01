"""Offline proofs using the shipped sections. Water swatches stand in for shader lighting."""
from itertools import product
from pathlib import Path
import sys
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import COPPER, INK, OUT, camera, font, groups, page, put, render_mesh


def geometry(style, fixture, on, bronze, width, counter, depth=1, height=2):
    library = groups('bathroom')
    pieces, materials = [], []
    if (depth != 1 or height != 2) and fixture != 'shower_cubicle':
        raise ValueError('Only showers can join front to back or extend upward')
    if height < 2:
        raise ValueError('Each shower starts with a tray and a head')

    def add(group, x=0, y=0, z=0):
        kind, coords = library[group]
        points = coords.copy()
        points[:, :, :3] += (x, y, z)
        # The offline studio has no Iris pipeline. Its water swatches
        # use the same clipping and elevations as the in-game surfaces.
        palette = np.where(kind >= 5, 3, kind)
        materials.append(np.where(palette == 2, 4, palette) if bronze else palette)
        pieces.append(points)

    root = style+'_'+fixture+'/'
    sections = ['']
    if fixture == 'shower_cubicle':
        sections += ['3'] * (height-2) + ['2']
    elif fixture == 'bath':
        sections.append('2')
        add(root+'tap', (width-1)*32, 0, 64)
        if on:
            add(root+'jet', (width-1)*32, 0, 64)
    for row, i in product(range(depth), range(width)):
        joins = int(i > 0) + 2*int(i+1 < width) + 4*int(row > 0) + 8*int(row+1 < depth)
        key = root
        if joins:
            key += f'join{joins}/'
        if counter:
            key += 'counter/'
        for level, suffix in enumerate(sections):
            for part in ['base', 'on' if on else 'off']:
                if key+part+suffix not in library:
                    continue
                add(key+part+suffix, i*64, level*64 if fixture == 'shower_cubicle' else 0,
                    row*64 + (level*64 if fixture == 'bath' else 0))
    return np.concatenate(materials), np.concatenate(pieces), None


def view(style, fixture, size, on=True, bronze=False, yaw=31, pitch=22, width=1, counter=False, depth=1, height=2):
    mesh = geometry(style, fixture, on, bronze, width, counter, depth, height)
    return render_mesh(None, mesh, yaw, pitch, size, 'bathroom/palette', backdrop=(246,242,233))


def measured(style, fixture, on, counter=False):
    """Use the same projection and scale for all three washroom fixtures."""
    mesh = geometry(style, fixture, on, False, 1, counter)
    extent = np.ptp(mesh[1][:, :, :3] @ camera(25, 24).T, axis=(0, 1))
    return render_mesh(None, mesh, 25, 24, round(3.65*max(extent[:2])),
                       'bathroom/palette', backdrop=(246,242,233))


def header(title, description, width, height):
    image, d = page(title, width, height)
    d.text((width-58, 115), description, font=font(23), fill=COPPER, anchor='rs')
    d.line((58, 158, width-58, 158), fill='#cebfaf', width=2)
    return image, d


def collection():
    width, height = 2550, 1580
    image, d = header('White ceramic and bronze', 'Bathroom collection    /    Three suites', width, height)
    for i, style in enumerate(('modern', 'georgian', 'gothic')):
        y = 205+454*i
        d.text((58,y+170), style.title(), font=font(35, True), fill=INK)
        for x, fixture in [(480,'shower_cubicle'), (980,'bath'), (1490,'sink'),
                           (1918,'toilet'), (2310,'bidet')]:
            if fixture == 'shower_cubicle':
                model = view(style, fixture, 390, yaw=28, pitch=13)
            elif fixture == 'bath':
                model = view(style, fixture, 522, yaw=57, pitch=24)
            else:
                model = measured(style, fixture, fixture != 'toilet' or i == 1)
            put(image, model, x, y+390-model.height)
            if i == 2:
                d.text((x,height-35), fixture.replace('_',' ').capitalize(), font=font(24),
                       fill=COPPER, anchor='ms')
        if i < 2:
            d.line((58,y+422,width-58,y+422), fill='#ddd1c0', width=1)
    image.save(OUT/'bathrooms.png')


def sinks():
    image, d = header('Basins and pedestals', 'Pedestal basin rim at 1 m    /    Same scale', 2410, 1640)
    columns = [(415,'Small',False), (966,'Large',False), (1510,'Small',True), (2052,'Large',True)]
    for x, size, counter in columns:
        label = 'countertop' if counter else 'pedestal'
        d.text((x,204), size+' '+label, font=font(29,True), fill=INK, anchor='mt')
    for i, style in enumerate(('modern', 'georgian', 'gothic')):
        y=660+425*i
        d.text((58,y-167), style.title(), font=font(32,True), fill=INK)
        for x, size, counter in columns:
            fixture = 'large_sink' if size=='Large' else 'sink'
            model = measured(style, fixture, i == 1, counter)
            put(image,model,x,y-model.height)
        if i < 2:
            d.line((58,y+41,2352,y+41), fill='#ddd1c0', width=1)
    d.text((1205,1581),'Both sizes occupy one block. Centre a large sink on a block or between two blocks.',
           font=font(24),fill=COPPER,anchor='ms')
    image.save(OUT/'bathroom-sinks.png')


def suites():
    image, d = header('Joined baths and showers', 'Three-block showers    /    Two-section baths', 2380, 1560)
    for x, title in [(435,'Modern'),(1190,'Georgian'),(1945,'Gothic')]:
        style=title.lower()
        d.text((x,213),title,font=font(34,True),fill=INK,anchor='mt')
        shower=view(style,'shower_cubicle',584,True,False,29,23,2,depth=2,height=3)
        put(image,shower,x,864-shower.height)
        bath=view(style,'bath',680,True,False,15,31,2)
        put(image,bath,x,1420-bath.height)
    d.text((1190,1501),'The shower heads rise with the enclosure. The controls stay within reach. Bath taps sit in the centre.',
           font=font(25),fill=COPPER,anchor='ms')
    image.save(OUT/'bathroom-expansion.png')


def georgian():
    image, d = header('The Georgian bath', 'Slim rolled rim    /    Cross taps', 2120, 1080)
    for x, bronze in [(548,False),(1572,True)]:
        bath=view('georgian','bath',942,False,bronze,54,33)
        put(image,bath,x,922-bath.height)
        d.text((x,982),'Bronze   /   Debug stick' if bronze else 'White ceramic   /   Default',
               font=font(30,True),fill=INK,anchor='mt')
    image.save(OUT/'georgian-bath.png')


def valves():
    image, d = page('Running water', 2400, 1290)
    d.text((2342, 115), 'Right-click to switch on or off', font=font(24), fill=COPPER, anchor='rs')
    d.line((58, 158, 2342, 158), fill='#cebfaf', width=2)
    for x, style, fixture, size, yaw, pitch in [
            (330, 'georgian', 'shower_cubicle', 414, 21, 10),
            (836, 'gothic', 'bath', 555, 57, 34),
            (1351, 'modern', 'sink', 328, 30, 31),
            (1760, 'georgian', 'toilet', 355, 31, 29),
            (2162, 'gothic', 'bidet', 298, 35, 33)]:
        label = fixture.replace('_', ' ').capitalize()
        d.text((x, 203), label, font=font(29, True), fill=INK, anchor='mt')
        for on, baseline in [(False,710),(True,1210)]:
            model = view(style,fixture,size,on,False,yaw,pitch)
            put(image, model, x, baseline-model.height)
    for y, label in [(500, 'Off'), (1000, 'On')]:
        d.text((58,y), label, font=font(32,True), fill=COPPER, anchor='lm')
    d.line((58, 755, 2342, 755), fill='#cebfaf', width=2)
    image.save(OUT/'bathroom-states.png')


if __name__ == '__main__':
    collection()
    georgian()
    suites()
    sinks()
    valves()
