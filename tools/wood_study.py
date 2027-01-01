"""Concept sheet only. This script writes no game assets or block registrations."""

import numpy as np
from PIL import Image

from cabinets.preview import OUT, COPPER, INK, font, model, page, put, render_mesh
from materials import study_grain, veneer

# Compare each proposal with the existing veneers at a consistent exposure.
SAMPLES = (
    ('Sycamore', 'Pale ripple', (220, 198, 162)),
    ('Satinwood', 'Golden figure', (207, 152, 63)),
    ('Oak', 'Current timber', None),
    ('Pearwood', 'Soft rose', (183, 119, 95)),
    ('Smoked ash', 'Silver grey', (118, 109, 98)),
    ('Mahogany', 'Red ribbon', (117, 47, 30)),
    ('Walnut', 'Current timber', None),
    ('Macassar ebony', 'Dark stripes', (40, 30, 26)),
)


def sample(index):
    name, _, base = SAMPLES[index]
    if base is None:
        maps = veneer(name.lower())
        return np.concatenate([np.asarray(maps[k].convert('RGBA')) for k in ('', '_s', '_n')],axis=2)
    colour, _, _ = study_grain(name, base, 1071 + index)
    size = len(colour)
    tile = np.empty((size,size,12),dtype=np.uint8)
    tile[:,:,:3] = colour
    tile[:,:,3:] = (255,198,10,4,255,128,128,255,255)
    return tile


def study():
    img, draw = page('Timber studies', 1960, 1520)
    draw.text((1900,115),'Six proposals    /    Oak and walnut for comparison',font=font(25),fill=COPPER,anchor='rs')
    draw.line((58,155,1902,155),fill='#cebfaf',width=2)
    # Use the same panel, handles, grain phase and camera for every timber.
    cupboard = model('modern',0,0,('single',))
    for i,(name,label,_) in enumerate(SAMPLES):
        board = sample(i)
        tiles = board.reshape(6,64,6,64,12).transpose(0,2,1,3,4).reshape(36,64,64,12)
        view = render_mesh('oak',cupboard,16,9,388,wood_tiles=tiles)
        x, y = 275+(i%4)*470, 195+(i//4)*655
        put(img,view,x,y)
        strip = Image.fromarray(board[:36,:194,:3]).resize((388,72),Image.Resampling.NEAREST)
        img.paste(strip,(x-194,y+404))
        draw.text((x,y+499),name,font=font(34,True),fill=INK,anchor='mt')
        draw.text((x,y+551),label,font=font(24),fill=COPPER,anchor='mt')
    img.save(OUT/'timber-studies.png')


if __name__ == '__main__':
    study()
