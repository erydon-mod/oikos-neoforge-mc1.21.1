"""Offline proofs of the packed fittings, including the atlas poses and item cameras."""
from ast import literal_eval
from functools import cache
from pathlib import Path
import json
import re
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS, COPPER, INK, OUT, camera, font, fragments, groups, page, put


source = Path(__file__).with_name("fixtures.cjs").read_text(encoding="utf-8")
names = literal_eval(re.search(r"const materials = (\[.*?\]);", source, re.S)[1])


@cache
def maps(name):
    root = ASSETS / "textures/block" / ("silk" if name.startswith("silk/") else "lights")
    name = name.removeprefix("silk/")
    return tuple(np.asarray(Image.open(root / (name + s + ".png")).convert("RGBA"))
                 for s in ("", "_s"))


def textile(key, name, dye="ivory"):
    """Map the stored shade and binding tags to the same textiles as LightFixtureModel."""
    if key.endswith("_table_lamp"):
        material = name.removesuffix("_lit")
        if material == "binding":
            return "silk/" + dye + "_border"
        if material in ("oyster", "silk_ivory") or material == "porcelain" and key == "georgian_table_lamp":
            return "silk/" + dye
    return name


def render(key, variant, height, frame=None, *, heading=None, dye="ivory"):
    """Sample each solid-colour face at its UV centre. All three tips share a single camera."""
    candle = frame is not None
    icon = variant == "/icon"
    spot = key.endswith("_spotlight")
    if icon:
        kinds, vertices = groups("fixtures")[key + variant]
        path = ASSETS / "models/item" / (key + ".json")
        gui = json.loads(path.read_text(encoding="utf-8"))["display"]["gui"]
        pitch, yaw, _ = gui["rotation"]
        view = camera(180-yaw, pitch)
        width, centre, span = height, 32, 64/gui["scale"][0]
    else:
        first, second = groups("fixtures")[key], groups("fixtures")[key + variant]
        kinds, vertices = (np.concatenate(pair) for pair in zip(first, second))
        if spot:
            view = camera(-8, -51 if variant == "/off" else -77)
            width, centre, span = height, 63.68, 8.85
        elif key.endswith("_light_switch"):
            view = camera(0, 0)
            width, centre, span = height, 27, 32
        elif key.endswith("_table_lamp") and heading is None:
            view = camera(10, 9)
            width, centre, span = round(height * .69), 26.25 if key == "georgian_table_lamp" else 21.5, 57
        elif heading is not None:
            view = camera(heading, 18)
            width, centre, span = height, 22, 51
        else:
            view = camera(0, 5) if candle else camera(10, 9)
            width, centre, span = (height, 36.7, 6) if candle else (round(height * .69), 21.5, 45)
    light, rim = camera(-32, 32)[2], camera(51, 15)[2]
    if spot:
        light, rim = camera(-48, -23)[2], camera(105, -14)[2]
    points = vertices[:, :, :3]
    normals = np.cross(points[:, 2] - points[:, 0], points[:, 3] - points[:, 1])
    normals /= np.linalg.norm(normals, axis=1)[:, None]
    projected = (points - [32, centre, 32]) @ view.T
    width, h = width * 2, height * 2
    projected *= h / span
    projected += [width / 2, h * (.78 if candle else .50), 0]
    if icon:
        projected[:, :, 1] -= gui.get("translation", [0, 0, 0])[1] * h / 16
    visible = ((normals @ view[2] > 0) & (projected[:, :, 1].min(axis=1) < h))
    depth = np.full((h, width), -np.inf)
    pixels = np.zeros((h, width, 4), dtype=np.uint8)
    for i in np.flatnonzero(visible):
        name = names[kinds[i] - 5]
        albedo, spec = maps(textile(key, name, dye))
        scale = albedo.shape[1] / 16
        u, v = (vertices[i, :, 3:].mean(axis=0) * scale).astype(int)
        offset = (frame or 0) * 16 if len(albedo) > albedo.shape[1] else 0
        sample = albedo[v + offset, u]
        if sample[3] == 0:
            continue
        n = normals[i]
        reflection = 2 * (n @ view[2]) * n - view[2]
        gloss, metal = spec[v, u, :2] / 255
        shine = .65 * max(0., reflection @ light)**14 + max(0., reflection @ rim)**30
        diffuse = .54 + .48 * max(0., n @ light) + .10 * max(0., n @ view[2])
        if spot:
            # Put the light sources below the soffit for this camera.
            diffuse = .50 + .54 * max(0., n @ light) + .16 * max(0., n @ view[2])
            if variant == "/on":
                diffuse *= .86
            if metal < 1:
                diffuse += .07
        if name.endswith("_lit"):
            diffuse = .84 + .18 * max(0., n @ light)
        if name.startswith(("flame", "heart")):
            diffuse = 1.
        rgb = np.clip(sample[:3] * diffuse + 255 * gloss * metal * shine, 0, 255)
        for y, x, z, weights, indices in fragments(projected[i]):
            inside = (x >= 0) & (x < width) & (y >= 0) & (y < h)
            y, x, z = y[inside], x[inside], z[inside]
            take = z > depth[y, x]
            y, x = y[take], x[take]
            depth[y, x] = z[take]
            if name == "selenephos_lit":
                uv = weights[inside][take] @ vertices[i, indices, 3:] * scale
                u, v = uv.astype(int).T
                rgb = np.clip(albedo[v, u, :3] * diffuse + 255 * gloss * metal * shine, 0, 255)
            colour = rgb
            if spot and gloss > .96:
                # Reflection of a long softbox in the polished, flat bezel.
                # Use the same panel and camera for all four finishes.
                t = (x - width/2 + .52 * (y - h/2)) / h + .8 * reflection[0]
                band = np.exp(-((t + .13)/.12)**2) + .5 * np.exp(-((t-.36)/.08)**2)
                colour = np.clip(rgb + (band[:, None] - .18*metal) * gloss * metal * 114, 0, 255)
            if spot and name.endswith("_lit"):
                colour = np.clip(rgb * [1.25, 1.28, 1.32], 0, 255)
            pixels[y, x, :3], pixels[y, x, 3] = colour, 255
    return Image.fromarray(pixels).resize((width // 2, height), Image.Resampling.LANCZOS)


def spotlights():
    """Compare the lip and lens of the same four packed meshes, off and on."""
    image, d = page("Recessed spotlights", 1720, 1050)
    d.text((1662, 116), "12 cm diameter    /    2 cm rim    /    20° beam",
           font=font(23), fill=COPPER, anchor="rs")
    d.line((58, 157, 1662, 157), fill="#cebfaf", width=2)
    d.rectangle((58, 601, 1662, 984), fill="#232626")
    for i, (finish, title) in enumerate([("brass", "Brass"), ("silver", "Silver"),
                                         ("black", "Gloss black"), ("white", "Gloss white")]):
        x = 260 + i * 400
        key = finish + "_spotlight"
        d.text((x, 194), title, font=font(30, True), fill=INK, anchor="mt")
        put(image, render(key, "/off", 364), x, 226)
        put(image, render(key, "/on", 364), x, 611)
    d.text((860, 1012), "Above, unlit from the side. Below, the lit lens viewed from underneath.",
           font=font(21), fill=COPPER, anchor="mm")
    image.save(OUT / "spotlights.png")


def plaques():
    """Packed plate and mechanism with sample inscriptions in place of the in-game font."""
    image, d = page("Named switches", 1680, 1190)
    d.text((1622, 116), "Bronze nameplates    /    One to four circuits",
           font=font(23), fill=COPPER, anchor="rs")
    d.line((58, 157, 1622, 157), fill="#cebfaf", width=2)
    d.rectangle((58, 656, 1622, 1116), fill="#272525")
    for index, (style, labels) in enumerate([
            ("Georgian", ["Lanterns", "Wine racks"]),
            ("Gothic", ["Pendants", "Gallery", "Blinds"]),
            ("Modern", ["Hall", "Desk", "Reading", "Blinds"])]):
        centre = 320 + index * 520
        key = style.lower() + "_light_switch"
        def mount(x, y, height, title, pressed=False):
            unit = height / 32
            put(image, render(key, "/pressed" if pressed else "/idle", height), x, round(y - 11*unit))
            size = round(4.05 * unit)
            while d.textlength(title, font=font(size, True)) > 18*unit:
                size -= 1
            d.text((x, round(y + 12.5 * unit)), title, font=font(size, True), fill="#28180e", anchor="mm")
        d.text((centre, 193), style, font=font(32, True), anchor="mt", fill=INK)
        mount(centre, 369, 416, ["Cellar", "Library", "Studio"][index])
        for number, title in enumerate(labels):
            x = 0 if number == 2 and len(labels) == 3 else 15 if number % 2 else -15
            y = 0 if len(labels) < 3 else 17 if number < 2 else -12
            mount(centre + 7*x, 886 - 7*y, 224, title, number == 1)
    d.text((840, 1143), "Sneak and right-click a fitted switch with another of the same style to add a circuit.",
           font=font(22), anchor="mt", fill=COPPER)
    image.save(OUT / "switch-plaques.png")


def proof():
    image, d = page("Gothic lighting", 1740, 1100)
    d.text((1682, 116), "Pleated silk    /    Off and lit", font=font(23), fill=COPPER, anchor="rs")
    d.line((58, 157, 1682, 157), fill="#cebfaf", width=2)
    for x, cloth, title in [(318, "light_grey", "Light grey"), (870, "duck_egg", "Duck egg"),
                            (1422, "ivory", "Ivory")]:
        for dx, pose in [(-128, "/off"), (128, "/on")]:
            put(image, render("gothic_table_lamp", pose, 356, dye=cloth), x + dx, 193)
        d.text((x, 570), title, font=font(30, True), anchor="mt", fill=INK)
    d.rectangle((58, 646, 1682, 1004), fill="#292529")
    for x, frame in [(318, 2), (870, 0), (1422, 1)]:
        put(image, render("gothic_desk_lamp", "/on", 346, frame), x, 659)
    d.text((870, 1039), "Three flame positions on one wick. The timing varies from candle to candle.",
           font=font(22), anchor="mt", fill=COPPER)
    image.save(OUT / "gothic-lighting.png")


def orientations():
    image, d = page("Lighting", 1760, 1352)
    d.text((1702, 116), "Flush ceiling lights    /    Inventory view", font=font(23), fill=COPPER, anchor="rs")
    d.rectangle((58, 157, 1702, 500), fill="#292529")
    for x, style in [(470, "georgian"), (1290, "modern")]:
        put(image, render(style + "_flush_ceiling_light", "/icon", 340), x, 157)
        d.text((x, 524), style.title(), font=font(30, True), anchor="mt", fill=INK)
    d.line((58, 594, 1702, 594), fill="#cebfaf", width=2)
    d.text((58, 658), "Desk lamps", font=font(34, True), fill=INK, anchor="ls")
    d.text((1702, 658), "Eight directions    /    45° per click with the debug stick", font=font(23), fill=COPPER, anchor="rs")
    for i, name in enumerate(("N", "NE", "E", "SE", "S", "SW", "W", "NW")):
        x = 166 + 204*i
        d.text((x, 700), name, font=font(21), fill=COPPER, anchor="mt")
        for y, style in [(730, "georgian"), (921, "modern"), (1112, "gothic")]:
            key = style + "_desk_lamp" + ("/large" if style == "gothic" else "")
            put(image, render(key, "/on", 190, heading=i*45), x, y)
    image.save(OUT / "lamp-directions.png")


def flicker():
    # Play a five-second extract from the actual sprite tracks at 20 ticks/s.
    tracks = []
    for suffix in ("", "1", "2"):
        meta = ASSETS / "textures/block/lights" / f"flame{suffix}.png.mcmeta"
        data = json.loads(meta.read_text(encoding="utf-8"))["animation"]["frames"]
        tracks.append([step["index"] for step in data for _ in range(step["time"])])
    tips = [render("gothic_desk_lamp", "/on", 278, i) for i in range(3)]
    paper, draw = page("Candlelight", 1000, 503)
    draw.text((942, 116), "Gothic desk candles", font=font(23), fill=COPPER, anchor="rs")
    draw.rectangle((58, 157, 942, 444), fill="#292529")
    frames = []
    for tick in range(100):
        image = paper.copy()
        for x, track in zip((207, 500, 793), tracks):
            put(image, tips[track[tick % len(track)]], x, 166)
        frames.append(image)
    palette = frames[0].quantize(colors=256)
    frames = [frame.quantize(palette=palette, dither=Image.Dither.NONE) for frame in frames]
    frames[0].save(OUT / "candlelight.gif", save_all=True, append_images=frames[1:], duration=50, loop=0)


if __name__ == "__main__":
    if "--spotlights" in sys.argv:
        spotlights()
    elif "--plaques" in sys.argv:
        plaques()
    elif "--flicker" in sys.argv:
        flicker()
    elif "--directions" in sys.argv:
        orientations()
    else:
        proof()
