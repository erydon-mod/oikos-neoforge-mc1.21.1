"""Design proofs of the shipped Minecraft elements, including the hinged leaves."""
from functools import cache
from math import cos, radians, sin
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from materials import BOOKS, WOODS
from bookshelf import DOOR_BOOK_SCALE, DOOR_DEPTH

ASSETS = Path(__file__).resolve().parents[1]/"src/main/resources/assets/oikos"
OUT = Path(__file__).resolve().parents[1]/"docs"
PAPER, INK, COPPER = "#f6f2e9", "#302a24", "#885c36"


@cache
def resource(key):
    return json.loads((ASSETS/"models/block"/(key+".json")).read_text(encoding="utf8"))


def texture(key):
    return np.array(Image.open(ASSETS/"textures/block"/(key+".png")), dtype=float)


@cache
def material(key):
    return tuple(texture(key+suffix) for suffix in ("", "_s", "_n"))


def studio(maps, face, tx, ty, lx, ly, lz, light):
    """Softbox study using the shipped material channels, independent of a shader preset."""
    address = ty.astype(int).clip(0, 63), tx.astype(int).clip(0, 63)
    color, spec, normal = (image[address] for image in maps)
    gloss = spec[:, 0] / 255
    # Leave LabPBR metal reflections on leaf and brass to the in-game shader.
    tint = np.array((1., .96, .87))
    fresnel = np.where(spec[:, 1] >= 230, 0., spec[:, 1] / 255)
    nx, ny = (normal[:, :2].T-128) / 128
    # A long rectangular window reflected in the upper left of the case.
    location = {"up": (lx-.63*lz+5)/64, "west": (lz+.25*ly-9)/64,
                "north": (lx+.44*ly-31)/64}[face]
    spread = .07 + .52*(1-gloss)
    falloff = np.exp(-((location+1.8*nx-.75*ny)/spread)**2)
    energy = {"north": .65, "up": 2.25, "west": 1.05}[face]
    shine = np.sqrt(fresnel)*gloss*energy*(.07+.52*falloff)
    return (color+190*tint*shine[:, None])*np.asarray(light).reshape(-1, 1)


def render(wood, layout, size, yaw=24, pitch=15, position=(0, 0, 0), joins=0, reverse=False, lower=None,
           *, narrow=0, opening=False, closed=False, handle=False, hinge=None, study=None):
    """Depth-test the three visible orientations using their actual UV rectangles."""
    cabinet = resource("door_case" if closed or hinge is not None else "bookshelf")
    def volumes(number):
        return resource(f"books/{number}")["elements"] if study is None else study.layouts[number]
    upper_books = volumes(layout)
    lower_books = volumes(layout if lower is None else lower)
    x, y, z = position
    phases = {"north": (x if reverse else -x-1, -y), "up": (x, z), "west": (z, -y), "east": (-z-1, -y)}
    boards = {f: material(f"{wood}/{(v%6)*6+u%6}") for f, (u, v) in phases.items()}
    art = {f"#b{i}": material(f"leather/{i}") for i in range(len(BOOKS))} if study is None else dict(study.art)
    if handle:
        art["#pull"] = material("door_pull")
    lo, hi = (0 if joins & 1 else 3), (64 if joins & 2 else 61)
    a, b = radians(yaw), radians(pitch)
    ca, sa, cb, sb = cos(a), sin(a), cos(b), sin(b)
    basis = np.array([[ca, 0, sa], [sa*sb, -cb, -ca*sb], [sa*cb, sb, -ca*cb]])
    w, h = np.ceil(size*np.sum(abs(basis[:2]), axis=1)).astype(int)+2
    if hinge is not None:
        right_leaf, span, eye_height = hinge
        # At 90 degrees the camera looks at the polished back of the left leaf.
        # Use its local coordinates, with the free edge on the left.
        width = 58 if reverse else 61
        yaw = -90 if reverse else (-60 if right_leaf else 60)
        ca, sa = cos(radians(yaw)), sin(radians(yaw))
        basis = np.array([[ca, 0, sa], [0, -1, 0], [sa, 0, -ca]])
        pivot = 3 if reverse else (61 - ca*width if right_leaf else 3) - sa*16
        w = h = 2*size+2
        # Perspective projected onto the plane of the shelf fronts.
        focus = 1+size//2 + size*np.array([1-span/2 if right_leaf else span/2, 1-eye_height])
        camera = 5.0*size
        zoff = ca*16 + (width*abs(sa) if right_leaf or reverse else 0)
        hi = width - 3
    pixels = np.zeros((h, w, 4), dtype=np.uint8)
    depth = np.full((h, w), -np.inf)
    if opening:
        elements = list(resource("door_frame")["elements"])
    else:
        elements = list(cabinet["elements"])
        if not (reverse and hinge is not None):
            elements.extend(e for e in upper_books if e["from"][1] > 8)
            elements.extend(e for e in lower_books if e["from"][1] < 8)
        for flag, end in ((1, "left"), (2, "right")):
            if joins & flag:
                lesser = x - int((end == "right") != reverse)
                variant = "edge" if narrow & flag else pair(lesser, y ^ 0x7813, z)[int(reverse)]
                if study is not None and (variant, end) in study.joints:
                    elements.extend(study.joints[variant, end])
                else:
                    elements.extend(resource(f"join/{variant}_{end}")["elements"])
    if handle:
        elements.extend(resource("door_pull")["elements"])
    top = 63 if joins & 4 else 61
    bottom_board = 1 if joins & 8 else 3
    edges = {3: bottom_board, 61: top}
    for e in elements:
        x0, y0, z0 = np.array(e["from"])*4
        x1, y1, z1 = np.array(e["to"])*4
        left, right = 64-x1, 64-x0
        first = next(iter(e["faces"].values()))
        # The polished case is already at its finished depth. The book bank
        # and the paired recessed pulls use different depth scales.
        if hinge is not None or closed:
            if first["texture"] != "#wood":
                factor = DOOR_DEPTH/64 if first["texture"] == "#pull" else DOOR_BOOK_SCALE
                z0, z1 = z0*factor, z1*factor
            elif reverse:
                z0, z1 = DOOR_DEPTH-z1, DOOR_DEPTH-z0
        if hinge is not None:
            if first["texture"] == "#wood":
                left = left if left <= 32 else left-64+width
                right = right if right <= 32 else right-64+width
            elif first["texture"] == "#pull":
                if right_leaf or reverse:
                    left, right = 64-right, 64-left
                else:
                    left, right = left-64+width, right-64+width
            else:
                factor = (width-6)/58
                left = 3 + (left-3)*factor
                right = 3 + (right-3)*factor
        if opening and first.get("tintindex") in (1, 2):
            y0, y1 = (0 if joins & 8 else 3), (64 if joins & 4 else 61)
        elif not opening and first["texture"] == "#wood":
            y0, y1 = edges.get(y0, y0), edges.get(y1, y1)
        elif y1 <= 31:
            y0, y1 = y0+bottom_board-3, y1+bottom_board-3
        for face, data in e["faces"].items():
            if data.get("tintindex", 0) & joins:
                continue
            if face == "north":
                start = (left, y1, z0)
                axes = ((right-left, 0, 0), (0, y0-y1, 0))
            elif face == "west" and yaw > 0:
                start = (right, y1, z0)
                axes = ((0, 0, z1-z0), (0, y0-y1, 0))
            elif face == "east" and yaw < 0:
                start = (left, y1, z1)
                axes = ((0, 0, z0-z1), (0, y0-y1, 0))
            elif face == "up" and (pitch or (hinge is not None and y1 < 64*eye_height)):
                if y1 == 64 and joins & 4:
                    continue
                start = (right, y1, z0)
                axes = ((left-right, 0, 0), (0, 0, z1-z0))
            elif face == "down" and hinge is not None and y0 > 64*eye_height:
                if y0 == 0 and joins & 8:
                    continue
                start = (right, y0, z1)
                axes = ((left-right, 0, 0), (0, 0, z0-z1))
            else:
                continue
            if hinge is None:
                origin = basis @ (np.array(start)-32) * size/64 + (w/2, h/2, 0)
            else:
                origin = basis @ np.array(start) * size/64 + (1+size//2+pivot*size/64, 1+size*1.5, zoff*size/64)
            u, v = np.array(axes) @ basis.T * size/64
            corners = np.array([origin, origin+u, origin+v, origin+u+v])
            if hinge is not None:
                corners[:, :2] = focus + (corners[:, :2]-focus)/(1-corners[:, 2:]/camera)
            l, t = np.floor(corners.min(axis=0)[:2]).astype(int)
            r, bottom = np.ceil(corners.max(axis=0)[:2]).astype(int)
            j, i = np.mgrid[t:bottom, l:r] + .5
            if hinge is None:
                inv = np.linalg.inv(np.column_stack((u[:2], v[:2])))
                s = inv[0, 0]*(i-origin[0])+inv[0, 1]*(j-origin[1])
                q = inv[1, 0]*(i-origin[0])+inv[1, 1]*(j-origin[1])
            else:
                dx, dy = (i-focus[0])/camera, (j-focus[1])/camera
                ux, uy = u[0]+dx*u[2], u[1]+dy*u[2]
                vx, vy = v[0]+dx*v[2], v[1]+dy*v[2]
                rx, ry = i-origin[0]-dx*origin[2], j-origin[1]-dy*origin[2]
                det = ux*vy-uy*vx
                s, q = (rx*vy-ry*vx)/det, (ry*ux-rx*uy)/det
            d = origin[2]+s*u[2]+q*v[2]
            visible = (s>=0)&(s<1)&(q>=0)&(q<1)&(d>depth[t:bottom, l:r])
            if not np.any(visible):
                continue
            depth[t:bottom, l:r][visible] = d[visible]
            s, q = s[visible], q[visible]
            lx, ly, lz = [start[k]+s*axes[0][k]+q*axes[1][k] for k in range(3)]
            is_wood = data["texture"] == "#wood"
            if is_wood:
                tex = boards["up" if face == "down" else face]
                tx, ty = {"north": (lx if hinge is None else lx+64-width, 64-ly),
                          "west": (lz, 64-ly), "east": (64-lz, 64-ly), "up": (64-lx, lz),
                          "down": (width-lx if hinge is not None else 64-lx, 64-lz)}[face]
            else:
                tex = art[data["texture"]]
                for _ in range(data.get("rotation", 0)//90):
                    s, q = q, 1-s
                p0, p1, p2, p3 = np.array(data["uv"])*4
                tx, ty = p0+(p2-p0)*s, p1+(p3-p1)*q
            light = {"north": 1.09, "west": .84, "east": .84, "up": 1.21, "down": .66}[face]
            inside = not is_wood or (face=="up" and y1<64) or (face=="west" and right<64) or (face=="north" and z0>0)
            if hinge is not None:
                inside = not is_wood or (face=="west" and right<width) or (face=="east" and left>0) or (face=="north" and z0>0)
                light *= 1.04 if face == "north" else 1.19
            if data["texture"] == "#pull":
                light = 1.05
            elif inside:
                ceiling = np.where(ly>32, top, 31)
                cut = ceiling-ly
                if lo:
                    cut = np.minimum(cut, lx-lo)
                if hi < 64:
                    cut = np.minimum(cut, hi-lx)
                cut = cut.clip(0)
                light = light*(1-.47*np.exp(-cut/2.3))*np.exp(-.026*(lz-4))
                if is_wood and face == "north":
                    light *= .55
            elif face == "north":
                edge = np.minimum(abs(ly-31), abs(ly-top))
                if not joins & 4:
                    edge = np.minimum(edge, 64-ly)
                if not joins & 8:
                    edge = np.minimum(edge, ly)
                if lo:
                    edge = np.minimum(edge, lx)
                if hi < 64:
                    edge = np.minimum(edge, 64-lx)
                light = light + .18*np.exp(-edge/.42)
            target = pixels[t:bottom, l:r]
            if (pitch or yaw) and hinge is None:
                color = studio(tex, face, tx, ty, lx, ly, lz, light)
            else:
                color = tex[0][ty.astype(int).clip(0, 63), tx.astype(int).clip(0, 63)]*np.asarray(light).reshape(-1, 1)
            target[visible, :3] = np.clip(color, 0, 255)
            target[visible, 3] = 255
    return Image.fromarray(pixels)


def font(size, serif=False):
    names = ("georgia.ttf", "DejaVuSerif.ttf") if serif else ("segoeui.ttf", "DejaVuSans.ttf")
    for name in names:
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            pass
    return ImageFont.load_default(size=size)


def put(canvas, image, x, y):
    canvas.paste(image, (x-image.width//2, y), image)


def proof():
    page = Image.new("RGB", (1680, 1110), PAPER)
    draw = ImageDraw.Draw(page)
    draw.text((70, 36), "E R Y D O N    /    O I K O S", fill=COPPER, font=font(23))
    draw.text((67, 75), "The leather-bound bookshelf", fill=INK, font=font(53, True))
    draw.text((1608, 115), "64×     /     Double-sided     /     Design study", fill=COPPER, font=font(23), anchor="rs")
    draw.line((70, 162, 1610, 162), fill="#cdbba6", width=2)
    for i, wood in enumerate(WOODS):
        x = round((i + .5)*1560/len(WOODS)) + 60
        layer = Image.new("L", page.size)
        ImageDraw.Draw(layer).ellipse((x-240, 630, x+230, 733), 92)
        page.paste("#593825", mask=layer.filter(ImageFilter.GaussianBlur(25)))
        view = render(wood, (0, 10, 4)[i], 742, 23, 16)
        put(page, view.resize((view.width//2, view.height//2), Image.Resampling.LANCZOS), x, 191)
        draw.text((x, 767), "Polished "+wood, fill=INK, font=font(31, True), anchor="mt")
    draw.line((70, 831, 1610, 831), fill="#cdbba6", width=2)
    for i, book in enumerate(BOOKS):
        x = 133 + i*128
        sheet = material(f"leather/{i}")[0].astype(np.uint8)
        for offset, u in enumerate((0, 48)):
            spine = Image.fromarray(sheet[:book.height, u:u+book.width])
            spine = spine.resize((book.width*6, book.height*6), Image.Resampling.NEAREST)
            page.paste(spine, (x+3 if offset else x-3-spine.width, 1020-spine.height))
        draw.text((x, 1040), book.name, fill=INK, font=font(21), anchor="mt")
    page.save(OUT/"bookshelf.png")


def selections():
    page = Image.new("RGB", (1520, 1222), PAPER)
    draw = ImageDraw.Draw(page)
    draw.text((58, 36), "Oikos    /    Twelve of the 72 shelf arrangements", font=font(39, True), fill=INK)
    for i in range(12):
        x, y = 220 + (i % 4)*360, 121 + (i//4)*362
        view = render("walnut", i, 616, 0, 0, (i%4, 2-i//4, 0))
        put(page, view.resize((309, 309), Image.Resampling.LANCZOS), x, y)
        draw.text((x, y+319), f"{i+1:02d}", fill=COPPER, font=font(19), anchor="mt")
    page.save(OUT/"arrangements.png")


def pair(x, y, z):
    # Mirror Synapheia.books with Java's unsigned 32-bit operations.
    bits = 0xffffffff
    n = (x*0x8da6b343 ^ y*0xd8163841 ^ z*0xcb1ab31f) & bits
    n = (n ^ (n >> 16))*0x7feb352d & bits
    n = (n ^ (n >> 15))*0x846ca68b & bits
    slot = (n ^ (n >> 16)) % 30
    base = ((x ^ y ^ z) & 1)*6
    return base + slot%6, base + (slot%6 + 1 + slot//6)%6


def bank(wood, width, height, reverse=False, *, study=None):
    """North-facing blocks at X 11 onward, Y 64 upward, Z 3. Look from either side."""
    panel = Image.new("RGB", (width*256, height*256))
    for column in range(width):
        for row in range(height):
            x = 11+column if reverse else 10+width-column
            y, z = 63+height-row, 3
            design = pair(x, y, z)[int(reverse)]
            lower = design//6*6 + (design+x+2*y+z) % 6
            joins = (column>0) + 2*(column+1<width) + 4*(row>0) + 8*(row+1<height)
            view = render(wood, design, 256, 0, 0, (x, y, z), joins, reverse, lower, study=study)
            tile = view.crop((1, 1, 257, 257))
            assert tile.getchannel("A").getextrema() == (255, 255)
            panel.paste(tile, (column*256, row*256))
    return panel


def wall():
    assert pair(4, -12, 7) == (9, 8)
    assert pair(-17, 64, -1) == (5, 4)
    page = Image.new("RGB", (1700, 794), PAPER)
    draw = ImageDraw.Draw(page)
    draw.text((60, 44), "Oikos    /    A walnut library divider", font=font(44, True), fill=INK)
    draw.text((1638, 81), "Six blocks     /     Two views", fill=COPPER, font=font(24), anchor="rs")
    for side, label in enumerate(("Front", "Reverse")):
        left = 58+816*side
        draw.text((left, 132), label, font=font(27, True), fill=COPPER)
        page.paste(bank("walnut", 3, 2, bool(side)), (left, 194))
    page.save(OUT/"library.png")
    page = Image.new("RGB", (1664, 978), PAPER)
    draw = ImageDraw.Draw(page)
    draw.text((64, 44), "Oikos    /    The walnut library", font=font(44, True), fill=INK)
    draw.text((1600, 81), "Six blocks wide     /     Three high", fill=COPPER, font=font(24), anchor="rs")
    page.paste(bank("walnut", 6, 3), (64, 146))
    page.save(OUT/"bookwall.png")


def door_wall(wood, width, height, span, rise, opened, scale, *, study=None):
    """Show the same north-facing wall before and after the door swings open."""
    page = Image.new("RGBA", (width*scale, height*scale+scale//3))
    first, start = (width-span)//2, height-rise

    def door(i, j):
        return first <= i < first+span and start <= j < height

    for i in range(width):
        for j in range(height):
            x, y, z = 10+width-i, 63+height-j, 3
            a = pair(x, y, z)[0]
            b = a//6*6 + (a+x+2*y+z) % 6
            panel = door(i, j)
            opening = panel and opened
            joins = narrow = 0
            for dx, dy, bit in ((-1, 0, 1), (1, 0, 2), (0, -1, 4), (0, 1, 8)):
                if not (0 <= i+dx < width and 0 <= j+dy < height):
                    continue
                other = door(i+dx, j+dy)
                if panel and not other and (dx or opening):
                    continue
                if dx and not panel and other:
                    narrow |= bit
                joins |= bit
            pull = panel and not opened and i == first+span-1 and j == height-1
            view = render(wood, a, scale, 0, 0, (x, y, z), joins, False, b,
                          narrow=narrow, opening=opening, closed=panel and not opened, handle=pull, study=study)
            page.paste(view.crop((1, 1, scale+1, scale+1)), (i*scale, j*scale))
    if opened:
        # Draw the sections furthest from eye level first, so the near stile
        # covers the far edge of the next shelf at the horizontal join.
        eye = 1.19
        sections = sorted(range(start, height), key=lambda j: -abs(height-j-.5-eye))
        for right in ((False,) if span == 1 else (False, True)):
            i = first+span-1 if right else first
            reverse = span == 1
            for j in sections:
                x, y, z = 10+width-i, 63+height-j, 3
                a = pair(x, y, z)[int(reverse)]
                b = a//6*6 + (a+x+2*y+z) % 6
                joins = 4*(j>start) + 8*(j+1<height)
                leaf = render(wood, a, scale, 0, 0, (x, y, z), joins, reverse, b, handle=j == height-1,
                              hinge=(right, span, eye-(height-j-1)), study=study)
                page.alpha_composite(leaf, (i*scale-scale//2-1, j*scale-scale//2-1))
    return page


def passage(wood, width, height, scale):
    """Look through the shallow wooden frame at a wall one block behind the front."""
    nx, ny = width*scale, height*scale
    y, x = np.mgrid[:ny, :nx]
    # Use the same camera as the hinged leaves. Intersect a ray through each
    # pixel with the jambs, the floor/ceiling or the wall across the passage.
    eye, camera, rim = height-1.19, 5, 3/64
    dx, dy = (x+.5)/scale-width/2, (y+.5)/scale-eye
    tx = np.abs(dx)/(width/2-rim)
    ty = dy/np.where(dy < 0, rim-eye, height-rim-eye)
    depth = camera*(1/np.maximum(tx, ty).clip(.01)-1)
    frame = depth < .25
    depth = np.where(frame, depth, camera*(1/ty.clip(.01)-1))
    horizontal = np.where(frame, ty >= tx, depth <= 1)
    depth = depth.clip(0, 1)
    u = width/2 + dx*(1+depth/camera)
    v = eye + dy*(1+depth/camera)
    u = np.where(frame & ~horizontal, depth, u)
    v = np.where(horizontal, depth, v)
    grain = material(f"{wood}/0")[0][(64*v).astype(int)%64, (64*u).astype(int)%64]
    # Stagger the courses of the far wall. Only the top and bottom planes
    # continue beyond the wood return, leaving the passage open at its ends.
    v = np.where(horizontal, v, v*2)
    row = np.floor(v)
    u += .5*(row%2)
    flecks = np.random.default_rng(20).normal(0, 5, (128, 128))
    stone = 90 + 7*np.sin(37*np.floor(u)+11*row)
    stone += flecks[(32*v).astype(int)%128, (64*u).astype(int)%128]
    stone *= np.where(v%1 < .0625, 1.2, 1)
    stone *= np.where((u%1 < 1/64) | (v%1 < 1/32), .55, 1)
    stone = stone[..., None]*np.array([1.07, .95, .80])
    light = np.where(horizontal, np.where(dy > 0, 1.05, .36), .64)
    light *= (1-.45*tx**2)*(1-.25*ty**2)
    rgb = np.where(frame[..., None], grain, stone)*light[..., None]
    return Image.fromarray(rgb.clip(0, 255).astype(np.uint8))


def passage_plan(page, x, y, span, size, opened):
    """Horizontal section of the alternative installation with flush 2/8 panels."""
    draw = ImageDraw.Draw(page)
    width, centre = span+2, 1+span/2
    jamb, depth = 3/64, .25
    side, door, route = "#c49e7c", "#533826", "#685830"

    def point(u, v):
        return round(x+u*size), round(y+v*size)

    def strip(left, top, right, base, colour):
        draw.rectangle((*point(left, top), *point(right, base)), fill=colour)

    strip(0, -.12, width, 0, "#bcb1a1")
    strip(0, 0, width, 1-depth, "#ece3cf")
    strip(0, 1-depth, 1, 1, side)
    strip(width-1, 1-depth, width, 1, side)
    if opened:
        # Match the in-game hinge axes and the two widths of DoorSwing.
        strip(1, 1-depth, 1+jamb, 1, door)
        strip(width-1-jamb, 1-depth, width-1, 1, door)
        angle = radians(90 if span == 1 else 60)
        reach = 1-(2 if span == 1 else 1)*jamb
        for sign in ((1,) if span == 1 else (1, -1)):
            pivot = 1+jamb if sign == 1 else width-1-jamb
            draw.polygon([point(pivot+sign*(s*cos(angle)-t*sin(angle)), 1+s*sin(angle)+t*cos(angle))
                          for s, t in ((0, 0), (reach, 0), (reach, depth), (0, depth))], fill=door)
        draw.line((point(centre, 1.85), point(centre, .375)), fill=route, width=4)
        for sign in (-1, 1):
            tip = .1 if sign == -1 else width-.1
            draw.line((point(centre, .375), point(tip, .375)), fill=route, width=4)
            draw.polygon([point(tip, .375), point(tip-sign*.11, .315), point(tip-sign*.11, .435)], fill=route)
    else:
        strip(1, 1-depth, width-1, 1, door)
        draw.text(point(centre, .875), "Door", font=font(21), fill=PAPER, anchor="mm")
        for position in (.5, width-.5):
            draw.text(point(position, .875), "Panelling", font=font(21), fill=INK, anchor="mm")
        # Dimension the depth perpendicular to the travel arrows on the right.
        line = centre-.52
        draw.line((point(line, 0), point(line, 1-depth)), fill=route, width=3)
        for edge in (0, 1-depth):
            draw.line((point(line-.05, edge), point(line+.05, edge)), fill=route, width=3)
        draw.text(point(line+.14, .375), "3/4 block clear", font=font(22), fill=route, anchor="lm")
        draw.text(point(0, 1.28), "Place 2/8 panelling flush with the door.", font=font(23), fill=INK)
        draw.text(point(0, 1.52), "The gap behind stays clear when it closes.", font=font(23), fill=INK)


def secret(span=2):
    scale = 192
    panel_width = (span+2)*scale
    page = Image.new("RGB", (164+2*panel_width, 1480), PAPER)
    draw = ImageDraw.Draw(page)
    draw.text((58, 34), "E R Y D O N    /    O I K O S", font=font(21), fill=COPPER)
    draw.text((56, 73), "The hidden bookshelf door", font=font(46, True), fill=INK)
    draw.text((page.width-58, 110), f"Polished walnut     /     {span} × 2 doorway", fill=COPPER, font=font(23), anchor="rs")
    draw.line((58, 149, page.width-58, 149), fill="#cdbba6", width=2)
    draw.line((58, 942, page.width-58, 942), fill="#cdbba6", width=2)
    draw.text((56, 965), "A passage behind the wall", font=font(35, True), fill=INK)
    draw.text((page.width-58, 1000), "Plan view     /     Shallow side panels", font=font(22), fill=COPPER, anchor="rs")
    for i, title in enumerate(("Closed", "Open")):
        left, top = 58+i*(panel_width+48), 230
        draw.text((left, 170), title, fill=INK, font=font(29, True))
        panel = door_wall("walnut", span+2, 3, span, 2, bool(i), scale*2)
        panel = panel.resize((panel.width//2, panel.height//2), Image.Resampling.LANCZOS)
        if i:
            page.paste(passage("walnut", span, 2, scale), (left+scale, top+scale))
        page.paste(panel, (left, top), panel)
        hint = "Right-click to open from either side."
        if i:
            hint = "A 90° swing leaves 91 cm clear." if span == 1 else "Both handles swing with the bookcases."
        draw.text((left, 876), hint, font=font(22), fill=COPPER)
        passage_plan(page, left, 1060, span, scale, bool(i))
    page.save(OUT/("single-door.png" if span == 1 else "hidden-door.png"))


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True)
    proof()
    selections()
    wall()
    secret(1)
    secret()
