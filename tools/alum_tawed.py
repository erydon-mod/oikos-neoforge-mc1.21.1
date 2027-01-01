"""Native alum-tawed bindings, shelf layouts and illustrations for both woods."""
from collections import namedtuple
from types import SimpleNamespace

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from bookshelf import joint, row
from materials import BOOKS as ORIGINAL, BOOK_GILT, GOLD_LEAF, pattern, rgb
from preview import (COPPER, INK, OUT, PAPER, bank, door_wall, font, material,
                     pair, passage, put, render, resource)


# Bindings c through n span thin booklets to large folios. The original
# twelve retain their dimensions, including the slim books by a door jamb.
Size = namedtuple("Size", "width height depth")
BOOKS = ORIGINAL + (
    Size(4, 26, 19), Size(9, 27, 22), Size(3, 19, 14), Size(7, 23, 20),
    Size(5, 16, 16), Size(6, 22, 18), Size(8, 20, 18), Size(4, 23, 17),
    Size(8, 26, 21), Size(4, 14, 13), Size(6, 27, 21), Size(5, 18, 15),
)

# # gilt, + blind impression, : faded ink, * label, . untreated ground.
# Each tool is drawn at its intended size on the 64x grid.
DESIGNS = (
    ("Annals", "e9dfca", (2, 10, 16, 21),
     ((4, "****/*##*/****/####/****"), (19, "####")),
     ((12, ".#./.#./.#."), (12, "#.#/#.#/#.#")),
     "..#../..#../#####/..#../..#../.###."),
    ("Laurel", "e2d6bd", (2, 9, 19),
     ((4, ":::/.../.::"), (21, "###")),
     ((11, "..#/.#./##./.#./.##/.#./#.."), (12, "+../.+./..+/.++/++.")),
     "..#.#../.#...#./#..#..#/#..#..#/.#...#./..###.."),
    ("Crown", "f1e7d4", (3, 10, 17, 21),
     ((1, "#####"), (5, "#.#.#/#.#.#/.###."), (19, "+++++")),
     ((12, "..#../.#.#./#...#/.#.#./..#.."), (12, "+...+/.+.+./..#../.+.+./+...+")),
     "...#.../#..#..#/#.#.#.#/.#####./......./.#####."),
    ("Register", "e3ddcf", (1, 7, 13, 19, 23),
     ((3, "::::/..../.::."), (15, ".++./+..+/.++.")),
     ((9, "#..#/.##./#..#"), (9, "####/..../.##.")),
     "#####/#..#./###../#..#./#...#"),
    ("Hours", "d9c7a5", (2, 8, 13),
     ((4, "##/../::"),),
     ((10, ".#/##"), (10, "++/.+")),
     "..#../.#.#./#...#/.#.#./..#.."),
    ("Canticle", "ebe0c9", (2, 11, 18),
     ((4, "***/*#*/###/***/##*/***"), (20, "###")),
     ((13, ".#./###/.#./.#."), (13, "#.#/.#./#.#")),
     ".#...#./#.#.#.#/..###../...#.../.#####./...#..."),
    ("Rosette", "e7dbc0", (2, 8, 17, 21),
     ((4, ".::::./....../.::.:."), (19, "######")),
     ((10, "..##../.#..#./#.##.#/#.##.#/.#..#./..##.."),
      (10, "#....#/.+..+./..##../..##../.+..+./#....#")),
     "...#.../.#.#.#./..###../###.###/..###../.#.#.#./...#..."),
    ("Epistles", "eee5d2", (1, 16, 19),
     ((3, "####"), (12, "++++")),
     ((5, ".::./..../::::/..../.::."), (6, "+..+/.##./+..+")),
     "#######/#.....#/.#...#./..#.#../...#..."),
    ("Lily", "e5d3b2", (2, 9, 16),
     ((4, ".#./###/#.#/.#."),),
     ((11, ".:./.:./.:."), (12, ":::/.../::.")),
     "...#.../..###../#..#..#/.#####./...#.../..###.."),
    ("Atlas", "ddcfb4", (2, 10, 19, 23),
     ((4, "*****/#*##*/*****/####*/*****/**#**"), (21, "#####")),
     ((12, "..#../.#+#./#+.+#/.#+#./..#.."),
      (12, "..+../..#../+###+/..#../..+..")),
     "...#.../.#####./#..#..#/#######/#..#..#/.#####./...#..."),
    ("Index", "f0e8d6", (3, 14, 19),
     ((5, "::/../.:"), (17, "##")),
     ((10, ".#/#."), (10, "++")),
     "#####/..#../..#../..#../#####"),
    ("Vespers", "dcd1bc", (1, 6, 12, 15),
     ((3, ".##./#..#"),),
     ((8, ".::./..../.::."), (8, ".##./#..#/.##.")),
     "...#./.##../#..../#..../.##../...#."),
    ("Psalter", "e9dac1", (1, 22),
     ((3, "##/../##"), (10, ".#/#+/.#/../+./.#/+."),
      (19, "++")),
     ((7, "::"), (17, ".:/:.")),
     "#...#/.#.#./..#../.#.#./#...#"),
    ("Folio", "d6c19c", (2, 8, 21, 24),
     ((4, ".:::::./......./.:.::.."),
      (10, "...#.../..#+#../.#...#./+.....+/.#...#./..#+#../...#..."),
      (23, "#######")),
     ((18, "*****/#*##*/*****"), (18, "*****/##*##/*****")),
     "....#..../...###.../..#...#../.#..#..#./#..###..#/.#..#..#./..#...#../...###.../....#...."),
    ("Letters", "f0ebdc", (),
     ((2, "+/:/./:"), (15, "###")),
     ((9, "#/#"), (12, ":")),
     "...#.../..#.#../.#...#./#.....#/.#####."),
    ("Gospels", "ebdcc7", (2, 18),
     ((1, "#####"), (6, "..#../..#../#####/..#../..#../..#../.###."),
      (20, "#####")),
     ((14, ":.:.:/...../.:::."), (14, ".:::./...../..:..")),
     "..###../...#.../#..#..#/#######/#..#..#/...#.../...#.../..###.."),
    ("Ledger", "cdbb9c", (1, 12),
     ((7, "***/*#*/***"), (14, ":::")),
     ((3, ".:./.:./.:."), (3, ":.:/:.:/:.:")),
     "#..#./#..#./####./#..#./#..#."),
    ("Herbal", "e5ddc9", (3, 17),
     ((1, "++++"), (19, ".::.")),
     ((5, "...#/..#./.##./..#./..##/..#./##../.#../.#../.##./.#.."),
      (5, "+.../.+../.++./.+../##../.#../..##/..#./..#./.++./..+.")),
     "...#.../..##.../##.#.../.###.##/...###./.###.../##.#.../...#..."),
    ("Antiphons", "eee2ca", (1, 6, 16),
     ((3, "+.++.+"), (8, "******/*####*/******/*#*#**/******"),
      (18, "######")),
     ((13, ".#..#./..##.."), (13, ".####./......")),
     "#...#/#.#.#/.###./..#../.###."),
    ("Sermons", "dbd1bd", (5, 18),
     ((1, ":./.:/::"), (20, "##")),
     ((10, ".#/#./##"), (14, "++/../::")),
     "###../#..../###../..#../###.."),
    ("Missal", "dfccaa", (2, 9, 16, 22),
     ((1, "######"), (4, "+....+/.+..+./..##.."),
      (11, "..##../.#++#./#....#/.#++#./..##.."), (24, "######")),
     ((18, ".::::./....../..::.."), (18, "#.##.#/....../.####.")),
     "#..#..#/.#.#.#./..###../###.###/..###../.#.#.#./#..#..#"),
    ("Notes", "e9e4d5", (),
     ((1, "++"), (10, "##")),
     ((4, ".:/::/../:."), (5, "::/../.:")),
     "..#../.#.#./#...#/.###."),
    ("Chronicle", "f0e5d0", (3, 11, 15, 20, 23),
     ((1, "####"), (5, "+..+/..../+..+"), (13, "####"),
      (25, "****")),
     ((17, ":.:./..../.::."), (17, "::::/..../.:..")),
     "..###../.#...#./#....../#....../#....../.#...#./..###.."),
    ("Canon", "dad1c1", (4, 12),
     ((1, "###"), (6, ".+./+#+/.+."), (14, ":::")),
     ((10, ":.:"), (10, ".:.")),
     "##.##/#...#/.###./..#../..#.."),
)

# Twelve layout slots still yield 72 arrangements. Mix single volumes and
# longer sets. Keep standing volumes at both ends, even beside a stack.
ROWS = (
    ("33hnedj8f1",  "00[6h4]mcej"),
    ("bc666fig",    "iee5k48g3h"),
    ("jkk72aeml1",  "an2ccbj78ml"),
    ("0[362]lhj9",  "bf4h133keg"),
    ("djjjj8i4mm",  "h1111aflm2"),
    ("mgf2e11kc4",  "j90a[7nl]k3"),
    ("h7c9gff0b",   "aa87i1jjd2"),
    ("8ddc52hj4",   "ee7771kklb"),
    ("5a001lgdm7",  "6hhjnfje4ca"),
    ("eeef2mmg9d",  "clemm9n2ih"),
    ("jba6kn11l9",  "4eh[8bl]55af"),
    ("6ch3n98eka",  "clll8i223n"),
)

# Six-pixel spines wrap around each join. Add the catalog length to
# select a companion. Each neighbour draws exactly half the same book.
JOINTS = (
    (17, 27), (46, 0), (11, 41), (24, 31), (7, 22), (3, 35),
    (41, 7), (35, 46), (22, 17), (0, 11), (31, 24), (27, 3),
)
GOLD = GOLD_LEAF


def binding(index, companion):
    book = BOOKS[index]
    w, h, d = book.width, book.height, book.depth
    name, shade, cords, tools, variants, device = DESIGNS[index]
    rng = np.random.default_rng(2370 + 2*index + companion)
    ground = np.array(tuple(bytes.fromhex(shade)), dtype=float)
    if companion:
        ground += (-4, -5, -7) if index % 2 == 0 else (5, 6, 8)
    # Soft, cloudy wear with cleaner centres. Leave headroom for pale ribs.
    y, x = np.mgrid[:64, :64]
    grain = rng.normal(0, 3.4, x.shape)
    age = 3*np.sin(x*.6+y*.9+index) + 4*np.sin(y*.35-x*.5+companion)
    age -= 12*np.maximum(0, rng.normal(0, 1, x.shape)-1.35)
    color = ground + (grain+age)[:, :, None]*(.72, .9, 1.18)
    spec = np.full((64, 64, 4), (102, 9, 14, 255), dtype=float)
    spec[:, :, 0] += 2*grain
    normal = np.full_like(spec, (128, 128, 255, 255))
    normal[:, :, :2] += rng.normal(0, 1.0, (64, 64, 2))
    ink = np.full(x.shape, ".", dtype="U1")
    spine = color[:h, :w]
    u = np.linspace(0, 1, w)
    spine *= (.74 + .31*np.sin(np.pi*u)**.5 - .085*u)[None, :, None]
    spine[0] *= .88
    spine[-1] *= .70
    normal[:h, :w, 0] += (u-.5)*83
    for band in cords:
        spine[band] *= 1.045
        spine[band+1] *= .81
        normal[band-1, :w, 1] -= 19
        normal[band+1, :w, 1] += 19

    for start, stamp in (*tools, variants[companion]):
        mask = pattern(stamp)
        rows, cols = mask.shape
        assert start+rows <= h and cols <= w, name
        left = (w-cols)//2
        ink[start:start+rows, left:left+cols] = mask

    # A gilt centrepiece inside a ruled or blind-tooled leather board.
    cover = color[:h, 16:16+d]
    cover[:, 1] *= .70
    cover[:, 2] *= 1.025
    cover[[0, -1]] *= .8
    cover[:, -1] *= .8
    panel = ink[:h, 16:16+d]
    border = "#" if index in (0, 2, 6, 9, 13, 15, 20) else "+"
    panel[[2, -3], 3:-2] = border
    panel[2:-2, [3, -3]] = border
    panel[[4, -5], 5] = panel[[4, -5], -5] = "#"
    mark = pattern(device)
    rows, cols = mark.shape
    top, left = (h-rows)//2, (d-cols)//2+1
    panel[top:top+rows, left:left+cols] = mark

    label = (120, 84, 50) if index == 9 else (90, 62, 42)
    for symbol, pigment in ((":", (104, 78, 51)), ("*", label)):
        use = ink == symbol
        color[use] = pigment + grain[use, None]
    color[ink == "+"] *= .75
    foil = ink == "#"
    color[foil] = GOLD
    spec[foil] = BOOK_GILT
    spec[ink == ":", 0] = 56
    relief = foil.astype(float) - (ink == "+")*.8
    for channel, axis in enumerate((1, 0)):
        normal[:, :, channel] += 6*(np.roll(relief, 1, axis) - np.roll(relief, -1, axis))

    # Matte page edges lie inside the slightly projecting boards.
    page = np.s_[33:31+d, 1:w-1]
    color[page] = (196, 168, 127) + rng.normal(0, 9, (1, w-2, 1))
    color[page][[0, -1]] *= .8
    spec[page] = (38, 6, 36, 255)
    normal[page] = (128, 128, 255, 255)
    for layer in (color, spec, normal):
        for a, b, width, height in ((0, 0, w, h), (16, 0, d, h), (0, 32, w, d)):
            layer[b:b+height, a+width:a+width+4] = layer[b:b+height, a+width-1:a+width]
            layer[b+height:b+height+4, a:a+width+4] = layer[b+height-1:b+height, a:a+width+4]
    return color, spec, normal


def sheet(index):
    maps = binding(index, 0)
    for main, companion in zip(maps, binding(index, 1)):
        main[:, 48:] = companion[:, :16]
        main[32:, 16:48] = companion[:32, 16:48]
    color, spec, normals = (np.array(rgb(layer), dtype=float) for layer in maps)
    gold = spec[:, :, 1] == BOOK_GILT[1]
    assert gold.any() and np.all(color[gold] == GOLD)
    assert np.all(spec[gold] == BOOK_GILT)
    return color, spec, normals


def collection():
    assert len(ROWS) == len(JOINTS) == 12
    assert len(BOOKS) == len(DESIGNS) == 24
    layouts = [row(top, 33, 3*i, catalog=BOOKS) + row(bottom, 3, 3*i+1, catalog=BOOKS)
               for i, (top, bottom) in enumerate(ROWS)]
    joints = {(i, end): joint(i, end, catalog=BOOKS, joints=JOINTS)
              for i in range(len(JOINTS)) for end in ("left", "right")}
    return SimpleNamespace(layouts=layouts, joints=joints,
                           art={f"#b{i}": sheet(i) for i in range(len(BOOKS))})


def packaged():
    """Render the same model files and material layers shipped in the mod."""
    layouts = [resource(f"alum_tawed/books/{i}")["elements"] for i in range(len(ROWS))]
    joints = {(i, end): resource(f"alum_tawed/join/{i}_{end}")["elements"]
              for i in (*range(len(JOINTS)), "edge") for end in ("left", "right")}
    return SimpleNamespace(layouts=layouts, joints=joints,
                           art={f"#b{i}": material(f"alum_tawed/{i}") for i in range(len(BOOKS))})


def page(height, note):
    sheet = Image.new("RGB", (1664, height), PAPER)
    draw = ImageDraw.Draw(sheet)
    draw.text((64, 36), "E R Y D O N    /    O I K O S", fill=COPPER, font=font(22))
    draw.text((61, 73), "Alum-Tawed Bookshelf", fill=INK, font=font(51, True))
    draw.text((1600, 115), note, font=font(23), fill=COPPER, anchor="rs")
    draw.line((64, 154, 1600, 154), fill="#cdbba6", width=2)
    return sheet, draw


def study(books):
    canvas, draw = page(1380, "64×     /     Design study")
    for i, wood in enumerate(("walnut", "oak")):
        x = 435 + i*794
        shadow = Image.new("L", canvas.size)
        ImageDraw.Draw(shadow).ellipse((x-244, 628, x+240, 729), 94)
        canvas.paste("#593825", mask=shadow.filter(ImageFilter.GaussianBlur(24)))
        position = ((0, 64, 4), (4, 63, 6))[i]
        upper = pair(*position)[0]
        lower = upper//6*6 + (upper+sum(position)+position[1]) % 6
        model = render(wood, upper, 820, 21, 15, position, lower=lower, study=books)
        put(canvas, model.resize((model.width//2, model.height//2), Image.Resampling.LANCZOS), x, 190)
        draw.text((x, 753), "Polished "+wood, fill=INK, font=font(31, True), anchor="mt")
    draw.line((64, 813, 1600, 813), fill="#cdbba6", width=2)
    draw.text((64, 841), "24 BINDINGS", fill=COPPER, font=font(19))
    draw.text((1600, 841), "Companion volumes shown together", fill=COPPER, font=font(19), anchor="rt")
    for i, book in enumerate(BOOKS):
        x = 128+(i % 12)*128
        baseline = 1057 + (i//12)*243
        image = books.art[f"#b{i}"][0]
        for u in (0, 48):
            spine = rgb(image[:book.height, u:u+book.width])
            spine = spine.resize((book.width*6, book.height*6), Image.Resampling.NEAREST)
            canvas.paste(spine, (x+2 if u else x-2-spine.width, baseline-spine.height))
        draw.text((x, baseline+16), DESIGNS[i][0], fill=INK, font=font(21), anchor="mt")
    canvas.save(OUT/"alum-tawed.png")


def library(books):
    canvas, draw = page(1406, "Six blocks wide     /     Two blocks high")
    for reverse, wood in enumerate(("walnut", "oak")):
        y = 184+reverse*602
        draw.text((64, y), "Polished "+wood, fill=INK, font=font(31, True))
        draw.text((1600, y+31), "Reverse" if reverse else "Front",
                  fill=COPPER, font=font(22), anchor="rs")
        canvas.paste(bank(wood, 6, 2, bool(reverse), study=books), (64, y+53))
    canvas.save(OUT/"alum-tawed-library.png")


def doors(books):
    canvas, draw = page(1570, "Hidden doors     /     Closed and open")
    scale = 184
    for n, (wood, span) in enumerate((("walnut", 2), ("oak", 1))):
        y = 188 + 690*n
        width = span+2
        draw.text((64, y), "Polished "+wood, fill=INK, font=font(31, True))
        draw.text((1600, y+31), f"{span} × 2 doorway", fill=COPPER, font=font(22), anchor="rs")
        for opened in (False, True):
            left, top = 432 + 800*opened - width*scale//2, y+58
            wall = door_wall(wood, width, 3, span, 2, opened, 2*scale, study=books)
            wall = wall.resize((wall.width//2, wall.height//2), Image.Resampling.LANCZOS)
            if opened:
                canvas.paste(passage(wood, span, 2, scale), (left+scale, top+scale))
            canvas.paste(wall, (left, top), wall)
    canvas.save(OUT/"alum-tawed-doors.png")


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True)
    books = packaged()
    study(books)
    library(books)
    doors(books)
