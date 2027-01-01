"""Compare the approved grain with the shipped finish and check connected shelves."""
import numpy as np
from PIL import Image

from alum_tawed import packaged
from cabinets.preview import OUT, COPPER, INK, font, model, page, put, render, render_mesh, swatch
from preview import bank, door_wall, passage
from wood_study import sample


def proof():
    canvas, draw = page('Macassar ebony', 1744, 1590)
    draw.text((1686, 114), 'Polished timber    /    Oak inlay', anchor='rs', fill=COPPER, font=font(26))
    draw.line((58, 155, 1686, 155), fill='#cebfaf', width=2)
    cupboard = model('modern', 0, 0, ('single',))
    original = sample(7).reshape(6, 64, 6, 64, 12).transpose(0, 2, 1, 3, 4).reshape(36, 64, 64, 12)
    ebony = np.stack([swatch(f'ebony/{i}') for i in range(36)])
    previous = ebony.copy()
    previous[..., :3] = np.rint(np.rint(original[..., :3] * .8) * .8)
    np.testing.assert_array_equal(ebony[..., :3], np.rint(previous[..., :3].astype(float) * 7 / 10))
    for i, label in enumerate(('Ebony 1.0.42', '30% darker', 'Georgian', 'Gothic')):
        x = 258 + 409 * i
        if i < 2:
            view = render_mesh('ebony', cupboard, 16, 9, 368, wood_tiles=(previous, ebony)[i])
        else:
            view = render('ebony', label.lower(), yaw=16, pitch=9, size=368)
        put(canvas, view, x, 182)
        draw.text((x, 580), label, fill=INK, font=font(32, True), anchor='mt')
    for i, (books, binding) in enumerate(((None, 'Leather'), (packaged(), 'Alum-tawed'))):
        left = 62 + 828 * i
        draw.text((left, 670), binding, fill=INK, font=font(34, True))
        draw.text((left + 792, 705), 'Connected shelves', fill=COPPER, anchor='rs', font=font(22))
        row = bank('ebony', 4, 2, study=books)
        canvas.paste(row.resize((792, 396), Image.Resampling.LANCZOS), (left, 726))
        for opened in (False, True):
            wall = door_wall('ebony', 4, 3, 2, 2, opened, 192, study=books)
            wall = wall.resize((384, 320), Image.Resampling.LANCZOS)
            x = left + 408 * opened
            canvas.paste(wall, (x, 1172), wall)
            if opened:
                canvas.paste(passage('ebony', 2, 2, 96), (x + 96, 1268))
            draw.text((x + 192, 1502), 'Door open' if opened else 'Door closed',
                      fill=COPPER, font=font(24), anchor='mt')
    canvas.save(OUT/'ebony.png')


if __name__ == '__main__':
    proof()
