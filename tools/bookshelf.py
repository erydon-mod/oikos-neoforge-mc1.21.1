"""Author Oikos shelf geometry in texels. Origin is the bottom left as seen from north."""
from materials import BOOKS

# Two rows per selection, top first. Runs of volumes and small horizontal stacks
# are intentional. No runtime layout generation or random blockstate variants.
ROWS = (
    ("0031a52948",    "7484611a23"),
    ("3a6073b22",     "8548[920]11"),
    ("[9364]26745",   "78601111a9"),
    ("48b8251661",    "1a0021a935"),
    ("941700725",     "4422[9301]a5"),
    ("a14b728803",    "6918b6305"),
    ("5bb3160842",    "47[6028]61a"),
    ("97604211a5",    "3304121a24"),
    ("89337[325]",    "2a1bb12864"),
    ("121294741b",    "597aaa8360"),
    ("6a37448265",    "[967]a80b44"),
    ("2b41167345",    "45a3338972"),
)
DOOR_DEPTH = 16  # DoorSwing.DEPTH, in 64ths of a block
DOOR_BOOK_SCALE = .5  # The deepest volume ends at 13.5, just clear of the back at 14.
DIRECTIONS = ("north", "east", "south", "west")

# One continuous volume across the former end panels. Upper and lower
# bindings deliberately differ in pattern, height and distance to the front.
# Indices 12..23 are alternate treatments on the same twelve texture sheets.
JOINTS = (
    (7, 14), (13, 0), (11, 15), (21, 17), (2, 19), (12, 6),
    (3, 20), (23, 9), (8, 18), (5, 13), (18, 7), (14, 23),
)


def units(values):
    return [v/4 for v in values]


def box(x, y, z, w, h, d, faces):
    return {"from": units((64-x-w, y, z)), "to": units((64-x, y+h, z+d)), "faces": faces}


def cabinet(placed=True, *, door=False):
    def wood(x, y, z, w, h, d, faces, outer="", end=0):
        return box(x, y, z, w, h, d, {
            face: {"texture": "#wood", **({"cullface": face} if face in outer.split() else {}),
                   **({"tintindex": end} if placed and end else {})}
            for face in faces.split()
        })

    # Boards span the entire run. The model loader consumes the two tint
    # indices as end-panel identifiers before the renderer sees the quads.
    depth = DOOR_DEPTH if door else 64
    # A door has a solid rear board just behind the single row of books.
    # The paired brass grip sits in the recess between the board and rim.
    back, thickness = (14, 1.5) if door else (30, 4)
    rim = "north" if door else "north south"
    elements = [
        wood(0, 0, 0, 64, 64, depth, "up down", "up down"),
        wood(0, 0, 0, 64, 3, depth, "north south up", rim),
        wood(0, 31, 0, 64, 2, depth, "north south up down", rim),
        wood(0, 61, 0, 64, 3, depth, "north south down", rim),
        wood(0, 1, back, 64, 62, thickness, "north south"),
    ]
    for x, end, outer, inner in ((0, 1, "east", "west"), (61, 2, "west", "east")):
        elements.append(wood(x, 0, 0, 3, 64, depth, outer, outer, end))
        for y in (3, 33):
            elements.append(wood(x, y, 0, 3, 28, depth, f"north south {inner}", rim, end))
    return elements


def bindings(elements, material="leather"):
    used = {int(f["texture"][2:]) for e in elements for f in e["faces"].values()
            if f["texture"].startswith("#b")}
    return {f"b{i}": f"oikos:block/{material}/{i}" for i in sorted(used)}


def volume(index, x, y, z, flat=False, alternate=False, *, catalog=BOOKS):
    b = catalog[index]
    w, h, d = b.width, b.height, b.depth

    def face(a, c, width, height, angle=0):
        if alternate:
            if a >= 16:
                c += 32   # second cover
            else:
                a += 48   # second spine or page edges
        f = {"texture": f"#b{index}", "uv": units((a, c, a+width, c+height))}
        if angle:
            f["rotation"] = angle
        return f

    cover = face(16, 0, d, h)
    # Leaf ends and covers have separate UVs. The spine is facing the reader.
    # Neither the standing volumes' feet nor the backs can be seen.
    if not flat:
        return box(x, y, z, w, h, d, {
            "north": face(0, 0, w, h), "up": face(0, 32, w, d),
            "east": face(16+d, 0, -d, h), "west": cover,
        })
    return box(x, y, z, h, w, d, {
        "north": face(0, 0, w, h, 90), "up": face(16, 0, d, h, 90),
        "east": face(0, 32, w, d, 270), "west": face(0, 32, w, d, 90),
    })


def joint(number, side, *, catalog=BOOKS, joints=JOINTS):
    """Keep both halves inside their cells. The UV cut is shared exactly."""
    left = side == "left"
    books = []
    for treatment, y in zip(joints[number], (33, 3)):
        index = treatment % len(catalog)
        book = catalog[index]
        z = 24 + (number+y) % 3 - book.depth
        faces = volume(index, 0, y, z, alternate=treatment >= len(catalog), catalog=catalog)["faces"]
        # At the left edge of the block we see the right half of the
        # spine. The texture axis on the head of the book runs in reverse.
        del faces["east" if left else "west"]
        for face, half in (("north", left), ("up", not left)):
            uv = faces[face]["uv"]
            uv[0 if half else 2] = (uv[0] + uv[2])/2
        books.append(box(0 if left else 61, y, z, 3, book.height, book.depth, faces))
    return books


def end_books(side):
    """A slim whole volume finishes a regular shelf against a door jamb."""
    left = side == "left"
    result = []
    for index, y in zip((4, 10) if left else (10, 4), (33, 3)):
        b = BOOKS[index]
        faces = volume(index, 0, y, 0, alternate=left)["faces"]
        del faces["east" if left else "west"]
        result.append(box(0 if left else 61, y, 24-b.depth, 3, b.height, b.depth, faces))
    return result


def door_inventory(books):
    """Centre the shallow leaf. The front bank gets twice the depth of the grips."""
    offset = (64-DOOR_DEPTH)/8
    result = []
    for batch, scale in ((cabinet(placed=False, door=True), 1), (books, DOOR_BOOK_SCALE), (pull(), DOOR_DEPTH/64)):
        for e in batch:
            def point(p):
                return [p[0], p[1], offset + p[2]*scale]
            faces = {side: {k: v for k, v in face.items() if k != "cullface"}
                     for side, face in e["faces"].items()}
            result.append({"from": point(e["from"]), "to": point(e["to"]), "faces": faces})
    return result


def doorway():
    """Open case. The renderer selects only the exposed perimeter pieces."""
    def rail(x, y, width, height, marker):
        return box(x, y, 0, width, height, DOOR_DEPTH, {
            face: {"texture": "#wood", "tintindex": marker}
            for face in ("north", "south", "east", "west", "up", "down")
        })
    return [rail(0, 3, 3, 58, 1), rail(61, 3, 3, 58, 2),
            rail(0, 61, 64, 3, 4), rail(0, 0, 64, 3, 8)]


def pull():
    """One small recessed bail on each face, both on the same physical stile."""
    elements = []
    for z, front in ((.25, "north"), (62.25, "south")):
        # The feet touch the inside of the casing. The grip clears the books.
        for y, w, h, v, end in ((49, 2.5, 1.5, 12, "down"),
                                (50.5, 1.25, 7.5, 3, None),
                                (58, 2.5, 1.5, 0, "up")):
            def panel(u, width):
                return {"texture": "#pull", "uv": units((u, v, u+width, v+round(h)))}
            faces = {front: panel(0, 3 if end else 2),
                     "south" if front == "north" else "north": panel(4, 2),
                     "east": panel(4, 2)}
            if end:
                faces[end] = panel(4, 2)
                faces["up" if end == "down" else "down"] = panel(4, 2)
            else:
                faces["west"] = panel(4, 2)
            elements.append(box(58.5, y, z, w, h, 1.5, faces))
    return elements


def row(spec, y, seed, *, catalog=BOOKS):
    import re
    # One base-36 digit per binding. Brackets group volumes lying flat.
    groups = re.findall(r"\[[0-9a-z]+\]|[0-9a-z]", spec)
    assert "".join(groups) == spec
    spans = []
    for group in groups:
        spans.append(max(catalog[int(c, 36)].height for c in group[1:-1])
                     if group.startswith("[") else catalog[int(group, 36)].width)
    assert sum(spans) <= 58, (spec, sum(spans))
    # Put the available space between groups *inside* the shelf, never as
    # a systematic margin along the left and right block boundaries.
    breaks = [i for i in range(1, len(groups)) if groups[i] != groups[i-1]]
    spare = 58-sum(spans)
    split = breaks[seed % len(breaks)]
    second = breaks[(seed+len(breaks)//2) % len(breaks)]
    x = 3
    books = []
    # When shelved together, the numbered oxblood pair reads I, II.
    used = {0: False} if "00" in spec else {}

    def treatment(index):
        use = used.get(index, (seed*7 + index*3 + len(books)//2) % 5 < 2)
        used[index] = not use
        return use

    for i, group in enumerate(groups):
        if i == split:
            x += min(spare, (spare+1)//2)
        if i == second:
            x += spare//2
        offset = round(4*x)/4
        if group.startswith("["):
            bottom = y
            for j, c in enumerate(group[1:-1]):
                idx = int(c, 36)
                b = catalog[idx]
                dx = (spans[i]-b.height)/2
                # Centre the stack in both axes. Larger books support the
                # smaller ones and fully buried undersides can be discarded.
                book = volume(idx, offset+dx, bottom, 16-b.depth/2, True, treatment(idx), catalog=catalog)
                # The upper book rests on the lower one. An overhanging
                # cover needs its underside, even when the gap is tiny.
                if j:
                    book["faces"]["down"] = dict(book["faces"]["up"])
                books.append(book)
                bottom += b.width
            assert bottom-y <= 28
        else:
            idx = int(group, 36)
            z = max(3, 24 + seed % 2 - catalog[idx].depth)
            books.append(volume(idx, offset, y, z, alternate=treatment(idx), catalog=catalog))
        x += spans[i]
    assert x == 61
    # Closed joints: discard an end only if another volume covers it
    # completely. Preserve the visible sliver of every protruding cover.
    for book in books:
        a, b = book["from"], book["to"]
        # Even the two outer covers can be exposed when the end panels join.
        for other in books:
            if book is other:
                continue
            c, d = other["from"], other["to"]
            if c[2] <= a[2] and d[2] >= b[2]:
                if c[1] <= a[1] and d[1] >= b[1]:
                    if a[0] == d[0]:
                        book["faces"].pop("west", None)
                    if b[0] == c[0]:
                        book["faces"].pop("east", None)
                if c[0] <= a[0] and d[0] >= b[0]:
                    if a[1] == d[1]:
                        book["faces"].pop("down", None)
                    if b[1] == c[1]:
                        book["faces"].pop("up", None)
    return books


def layout(number):
    top, lower = ROWS[number]
    return row(top, 33, number*3) + row(lower, 3, number*3+1)


def reverse(books):
    """Rotate the far bank 180 degrees for the static inventory model."""
    for e in books:
        a, b = e["from"], e["to"]
        faces = {}
        for direction, face in e["faces"].items():
            if direction in DIRECTIONS:
                faces[DIRECTIONS[(DIRECTIONS.index(direction)+2) % 4]] = face
            else:
                faces[direction] = {**face, "rotation": (face.get("rotation", 0)+180) % 360}
        yield {"from": [16-b[0], a[1], 16-b[2]], "to": [16-a[0], b[1], 16-a[2]], "faces": faces}
