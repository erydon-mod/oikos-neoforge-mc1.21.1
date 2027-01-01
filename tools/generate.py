"""Rebuild the small Oikos resource set from the authored shelves and materials."""
import json
import catalogue
from pathlib import Path

from PIL import Image

from alum_tawed import collection as alum_tawed
from bookshelf import (DIRECTIONS, JOINTS, ROWS, bindings, box, cabinet, door_inventory, doorway, end_books,
                       joint, layout, pull, reverse)
from bedroom import resources as bedroom
from silk.generate import generate as generate_silks
from lights.collection import LIGHTS, materials as light_materials, silhouette
from lights.fixture import diffuser, elements as light_elements
from panelling import inventory as panel_icons
from polished import inlaid_models, polished_models, verify_legacy_borders
from materials import BOOKS, WOODS, brass, gilt, leather, rgb, veneer

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = ROOT / "assets/oikos"
PANEL_STYLES = ("modern", "gothic", "georgian")
TABLE_STYLES = ("modern", "georgian", "gothic")
DEFAULT_SILK = {"modern": "moss", "georgian": "dark_blue", "gothic": "burgundy"}
CHAIR_STYLES = {"klismos": "greek", "thronos": "greek", "georgian": "georgian", "gothic": "gothic",
                "shell": "modern"}


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf8", newline="\n") as out:
        json.dump(obj, out, indent=2, ensure_ascii=False)
        out.write("\n")


def art(folder, index, maps):
    directory = ASSETS / "textures/block" / folder
    directory.mkdir(parents=True, exist_ok=True)
    for suffix, image in maps.items():
        image.save(directory / f"{index}{suffix}.png")


def model(name, parent, textures, elements=None):
    obj = {"parent": parent, "textures": textures}
    if elements is not None:
        obj["elements"] = elements
    write(ASSETS / "models" / (name + ".json"), obj)


def register(name, variants, layered=False, lower_only=False, table=False, drop_if=None):
    write(ASSETS / "blockstates" / (name+".json"), {"variants": variants})
    return write_loot(name, layered, lower_only, table, drop_if)


def write_loot(name, layered=False, lower_only=False, table=False, drop_if=None):
    bid = f"oikos:{name}"
    entry = {"type": "minecraft:item", "name": bid}
    if isinstance(drop_if, tuple):
        entry["conditions"] = [{"condition": "minecraft:any_of", "terms": [
            {"condition": "minecraft:block_state_property", "block": bid, "properties": condition}
            for condition in drop_if]}]
    elif lower_only or drop_if:
        entry["conditions"] = [{"condition": "minecraft:block_state_property",
                                "block": bid, "properties": drop_if or {"half": "lower"}}]
    if table:
        entry["functions"] = [
            {"function": "minecraft:set_count", "count": 2,
             "conditions": [{"condition": "minecraft:block_state_property", "block": bid,
                             "properties": {"height": "full"}}]}]
    if layered:
        # One item per layer deposited. A single layer uses the default count.
        entry["functions"] = [
            {"function": "minecraft:set_count", "count": layers,
             "conditions": [{"condition": "minecraft:block_state_property", "block": bid,
                             "properties": {"layers": str(layers)}}]}
            for layers in range(2, 9)]
    write(ROOT / "data/oikos/loot_table/blocks" / (name+".json"), {
        "type": "minecraft:block", "pools": [{
            "rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
            "entries": [entry]
        }]
    })
    return bid


def book_models(material, layouts, joints):
    # Keep the original model locations stable for existing resource packs.
    prefix = "block/" if material == "leather" else f"block/{material}/"

    def bank(path, books):
        textures = bindings(books, material)
        textures["particle"] = next(iter(textures.values()))
        model(prefix + path, "minecraft:block/block", textures, books)

    for i, books in enumerate(layouts):
        bank(f"books/{i}", books)
    for (i, side), books in joints.items():
        bank(f"join/{i}_{side}", books)
    for side in ("left", "right"):
        bank(f"join/edge_{side}", end_books(side))

    item = cabinet(placed=False) + layouts[0] + list(reverse(layouts[1]))
    textures = {"particle": "#wood", **bindings(item, material)}
    model(f"block/{material}_bookshelf_inventory", "minecraft:block/block", textures, item)
    door_item(material, layouts[0])


def door_item(material, books):
    model(f"block/{material}_bookshelf_door_inventory", "minecraft:block/block",
          {"particle": "#wood", **bindings(books, material), "pull": "oikos:block/door_pull"},
          door_inventory(books))


def register_cases(material, ids, doors):
    for wood in WOODS:
        name = f"{wood}_{material}_bookshelf"
        texture = {"wood": f"oikos:block/{wood}/0"}
        model("block/" + name, "oikos:block/bookshelf", texture)
        model("item/" + name, f"oikos:block/{material}_bookshelf_inventory", texture)
        variants = {"facing="+side: {"model": "oikos:block/"+name, "y": i*90}
                    for i, side in enumerate(DIRECTIONS)}
        ids.append(register(name, variants))
        door = name + "_door"
        model("block/" + door, "oikos:block/door_case", texture)
        model("block/" + door + "_open", "oikos:block/door_frame", texture)
        model("item/" + door, f"oikos:block/{material}_bookshelf_door_inventory", texture)
        states = {}
        for facing, case in variants.items():
            for swing in ("false", "true"):
                states[f"{facing},open=false,swing_back={swing}"] = {
                    "model": case["model"]+"_door", "y": case["y"]}
                states[f"{facing},open=true,swing_back={swing}"] = {
                    "model": case["model"]+"_door_open",
                    "y": (case["y"] + (180 if swing == "true" else 0)) % 360}
        doors.append(register(door, states))


def register_wine_racks():
    # Keep openings in the JSON fallback too. The renderer uses the shared case and bottle meshes.
    ids = []
    frame = []
    for x, y, w, h in ((0,0,16,1),(0,15,16,1),(0,1,1,14),(15,1,1,14),
                       (1,7.75,14,.5),(7.75,1,.5,6.75),(7.75,8.25,.5,6.75)):
        frame.append({"from":[x,y,8], "to":[x+w,y+h,16],
                      "faces":{s:{"texture":"#wood"} for s in (*DIRECTIONS,"up","down")}})
    for wood in WOODS:
        name = f"{wood}_wine_rack"
        parent = "oikos:block/" + name
        model("block/" + name, "minecraft:block/block",
              {"particle":"#wood", "wood":f"oikos:block/{wood}/0"}, frame)
        write(ASSETS / f"models/item/{name}.json", {"parent":parent, "display":{
              "gui":{"rotation":[20,155,0],"translation":[-1.1,-.8,0],"scale":[.76,.76,.76]}}})
        ids.append(register(name, {f"facing={side},lit={lit},open={opened}": {"model":parent, "y":i*90}
                                  for i,side in enumerate(DIRECTIONS) for lit in ("false", "true")
                                  for opened in ("false", "true")}))
    return ids


def register_cabinets():
    cabinets = []
    for wood in WOODS:
        for style in ("modern", "georgian", "gothic", "glazed"):
            name = f"{wood}_{style}_cabinet"
            model("item/" + name, f"oikos:block/{name}", {})
            variants = {"facing="+side: {"model": "oikos:block/"+name, "y": i*90}
                        for i, side in enumerate(DIRECTIONS)}
            cabinets.append(register(name, variants))
    for kind in ("item", "block"):
        write(ROOT / f"data/oikos/tags/{kind}/cabinets.json",
              {"replace": False, "values": cabinets})
    return cabinets


RAIL_METALS = {"bronze":"cabinet/brass", "iron":"lights/iron"}


def register_railings():
    """World and inventory rendering share the installed metal sprites."""
    ids = []
    for style in PANEL_STYLES:
        for metal, sprite in RAIL_METALS.items():
            name = f"{metal}_{style}_railing"
            # Keep a recognisable fallback silhouette for vanilla-only model previews.
            pieces = []
            def bar(x,y,w,h,d):
                pieces.append({"from":[x,y,8-d/2], "to":[x+w,y+h,8+d/2],
                               "faces":{side:{"texture":"#metal"} for side in (*DIRECTIONS,"up","down")}})
            bar(7,0,2,15,2)
            bar(6.5,14.875,3,1.125,3)
            for x in (1.5,4.5,10.5,13.5):
                bar(x,2,1,11,1)
            for x in (0,9):
                for y in (1,13):
                    bar(x,y,7,1,1.5)
            model("block/"+name, "minecraft:block/block", {"particle":"#metal","metal":"oikos:block/"+sprite}, pieces)
            write(ASSETS / f"models/item/{name}.json", {"parent":"oikos:block/"+name,
                  "display":{"gui":{"rotation":[18,195,0],"scale":[.84,.84,.84]}}})
            ids.append(register(name, {"":{"model":"oikos:block/"+name}}))
    return ids


def register_timber_walls():
    ids = []
    for wood in WOODS:
        name = wood + "_georgian_wall"
        parent = "oikos:block/" + name
        geometry = []
        for x,y,z,w,h,d in ((5,0,0,6,14,3),(5,0,13,6,14,3),(6,10,3,4,2,10),
                            (6,1,3,4,2,10),(7,3,5,2,7,2),(7,3,9,2,7,2)):
            geometry.append({"from":[x,y,z],"to":[x+w,y+h,z+d],
                             "faces":{s:{"texture":"#wood"} for s in (*DIRECTIONS,"up","down")}})
        model("block/"+name, "minecraft:block/block", {"wood":"oikos:block/"+wood+"/0","particle":"#wood"}, geometry)
        write(ASSETS/f"models/item/{name}.json", {"parent":parent,
              "display":{"gui":{"rotation":[20,45,0],"translation":[0,2.5,0]}}})
        ids.append(register(name, {"":{"model":parent}}))
    return ids


def register_panel_doors():
    ids = []
    for style in PANEL_STYLES:
        # A compact two-storey elevation of the finished leaf for the inventory.
        shapes = []
        def box(x,y,z,w,h,d,material,angle=0):
            piece = {"from":[x,y,z], "to":[x+w,y+h,z+d],
                     "faces":{s:{"texture":"#"+material} for s in (*DIRECTIONS,"up","down")}}
            if angle:
                piece["rotation"] = {"origin":[x+w/2,y+h/2,z+d/2], "axis":"z", "angle":angle}
            shapes.append(piece)
        def board(x,y,w,h,depth=1,angle=0,material="wood"):
            box(x,y,8-depth,w,h,depth*2,material,angle)
        def fitting(x,y,z,w,h,d,angle=0):
            box(x,y,z,w,h,d,"brass",angle)
        stile = 2 if style == "modern" else 2.25
        opening = 16-2*stile
        for x in (0,16-stile):
            board(x,0,stile,16)
        for y,h in ((0,1.25),(5.625,2.375),(15.125,.875)):
            board(stile,y,opening,h)
        for y,h in ((1.25,4.375),(8,7.125)):
            board(stile,y,opening,h,.4)
        if style != "modern":
            fitting(.85,6.3,5.9,1.2,1.4,1.9)
        if style == "modern":
            for y in (3.125,11.3):
                board(stile,y,opening,.5)
            # Match the square rose, neck and level lever in panelling/doors.cjs.
            # Keep the spindle at (5.5/64, 53/128) and enlarge the grip for small icons.
            fitting(.75,6,6.75,1.25,1.25,.25)
            fitting(1.125,6.4375,6,.5,.375,.75)
            fitting(1.0625,6.4375,5.625,3.25,.375,.375)
        elif style == "georgian":
            for y,h in ((1.25,4.375),(8,7.125)):
                board(7.375,y,1.25,h)
            for x in (stile,8.625):
                board(x,12.5,5.125,.688)
                for y,h in ((1.6,3.625),(8.375,3.75),(13.5,1.3)):
                    board(x+.5,y,4.125,h,.8)
            board(7.42,6.18,1.16,1.16,1.04,45,"inlay")
            fitting(.83,6.3,5,1.25,1.25,1.1)
            fitting(.84,6.31,5.02,1.23,1.23,1.06,45)
        else:
            for x in (4.5,8,11.5):
                board(x-1.3,1.625,2.6,3.625,.8)
            for x in (5.25,10.75):
                for sign in (-1,1):
                    board(x+2.15*sign-.25,8.375,.5,4.125,.87)
                    board(x+1.08*sign-.25,12,.5,3.125,.87,sign*45)
                board(x-2.4,8.25,4.8,.4,.87)
                board(x-.48,11.3,.96,.96,.75,45,"inlay")
            for x in (6.6,8,9.4):
                board(x-.34,6.42,.68,.68,1.04,45,"inlay")
            for x,y,angle in ((.73,6.24,45),(1.73,6.24,-45),(.73,5.23,-45),(1.73,5.23,45)):
                fitting(x,y,5.42,.42,1.65,.51,angle)
        parent = "block/panel_door/" + style
        model(parent, "minecraft:block/block", {"particle":"#wood", "brass":"oikos:block/cabinet/brass"}, shapes)
        for wood in WOODS:
            name = f"{wood}_{style}_panel_door"
            other = "walnut" if wood == "oak" else "oak"
            model("block/" + name, "oikos:" + parent, {"wood": f"oikos:block/{wood}/0",
                                                       "inlay": f"oikos:block/{other}/0"})
            write(ASSETS / f"models/item/{name}.json", {"parent":"oikos:block/"+name,
                  "display":{"gui":{"rotation":[12,205,0],"scale":[.53,.9,.8]}}})
            ids.append(register(name, {f"facing={side},open={opened},offset={offset}":
                        {"model":"oikos:block/"+name,"y":i*90}
                        for i,side in enumerate(DIRECTIONS) for opened in ("true","false")
                        for offset in ("centre","front","back","arch","reveal","arch_centre")}))
    return ids


def register_panelling():
    panels = []
    for style in PANEL_STYLES:
        parent = "block/panelling/" + style
        if style not in panel_icons.FROZEN:
            model(parent, "minecraft:block/block", {"particle": "#wood"}, panel_icons.inventory(style))
        for wood in WOODS:
            name = f"{wood}_{style}_panelling"
            other = "walnut" if wood == "oak" else "oak"
            model("block/" + name, "oikos:" + parent, {"wood": f"oikos:block/{wood}/0",
                                                       "inlay": f"oikos:block/{other}/0"})
            write(ASSETS / "models/item" / (name + ".json"), {
                "parent": "oikos:block/" + name,
                "display": {"gui": {"rotation": [15, 200, 0], "translation": [1.7, -1.3, 0],
                                    "scale": [.84, .84, .84]}}})
            variants = {"facing="+side: {"model": "oikos:block/"+name, "y": i*90}
                        for i, side in enumerate(DIRECTIONS)}
            panels.append(register(name, variants, layered=True))
    for kind in ("item", "block"):
        write(ROOT / f"data/oikos/tags/{kind}/panelling.json",
              {"replace": False, "values": panels})
    return panels


def chair_parts(design, half=None, tucked=False):
    # Vanilla inventory silhouettes in 64ths. The placed models use the shared mesh library.
    faces = {side: {"texture": "#wood"} for side in (*DIRECTIONS, "up", "down")}
    parts = []

    def board(x, y, z, w, h, d):
        parts.append(box(x, y, z, w, h, d, faces))

    def angled(x, y, z, w, h, d, axis, angle):
        # Tilt about the lower end of the stock.
        board(x-w/2, y, z-d/2, w, h, d)
        parts[-1]["rotation"] = {"origin": [(64-x)/4, y/4, z/4], "axis": axis, "angle": angle}

    if design == "klismos":
        board(14, 26, 12, 36, 4, 34)
        board(18, 23, 13, 28, 3, 3)
        board(13, 52, 50, 38, 10, 5)
        board(24, 62, 51, 16, 1.5, 4)
        for x in (17, 47):
            for y, z, angle in ((.625, 5.6, 22.5), (.625, 54, -22.5), (29, 43, 22.5)):
                angled(x, y, z, 3.5, 28.5, 3.25, "x", angle)
    elif design == "thronos":
        board(12.5, 27, 14, 39, 3, 36)
        board(17, 22, 15, 30, 5, 3)
        for x in (15, 49):
            for z in (16.5, 47.5):
                board(x-2.5, 0, z-2.5, 5, 3, 5)
                board(x-1.75, 3, z-1.75, 3.5, 24, 3.5)
            board(x-1.5, 30, 17, 3, 9, 3)
            board(x-2.25, 39, 14, 4.5, 3, 32)
            board(x-2, 30, 46, 4, 27, 4)
            board(x-1.5, 60, 48, 3, 3.5, 3)
        board(17, 32, 46.75, 30, 3, 2.5)
        for sign in (-1, 1):
            angled(32+sign*2.5, 34, 48, 3, 17, 2, "z", sign*22.5)
        board(30.5, 35, 47, 3, 14, 2)
        board(17, 49, 46, 30, 8, 4)
        board(11.5, 57, 46, 41, 3, 6)
    elif design == "georgian":
        board(14.5, 27, 13, 35, 3, 32)
        board(19, 23, 14, 26, 4, 3)
        for x in (17.5, 46.5):
            board(x-1.75, 0, 12, 3.5, 2, 4.5)
            board(x-1.25, 2, 14, 2.5, 15, 3)
            board(x-2, 17, 12, 4, 10, 5)
            board(x-1.5, 0, 43, 3, 27, 3)
            board(x-1.5, 30, 43, 3, 27, 3)
        # Pierced vase splat and arched top rail.
        board(28, 30, 43, 8, 9, 2.5)
        for x in (25, 35):
            board(x, 39, 43, 4, 11, 2.5)
        board(27, 50, 43, 10, 7, 2.5)
        board(15, 57, 42.5, 34, 4, 4)
        board(25, 61, 42.5, 14, 2.5, 4)
    elif design == "gothic":
        board(14.5, 27, 13, 35, 3, 32)
        board(19, 23, 14, 26, 4, 3)
        for sign in (-1, 1):
            x = 32+sign*14.5
            for z in (15.5, 43):
                board(x-1.75, 0, z-1.75, 3.5, 5, 3.5)
                board(x-1.5, 5, z-1.5, 3, 22, 3)
            board(x-1, 3.5, 17, 2, 2, 24.5)
            board(x-1.5, 30, 42, 3, 17, 3)
            angled(x, 46, 43, 3, 12, 2.5, "z", -sign*22.5)
            angled(32+sign*5.5, 58, 43, 13, 2.5, 3, "z", sign*22.5)
        board(19, 32, 42, 26, 2.5, 2)
        board(31, 34.5, 42, 2, 11.5, 2)
        board(19, 46, 42, 26, 2, 2)
        for x in (26, 35):
            board(x, 48, 42, 3, 8, 2)
        board(26, 56, 42, 12, 2, 2)
        board(30, 59, 41.25, 4, 4.5, 3.5)
    elif design == "shell":
        # Final 64ths. Splayed legs support a shallow seat, with the two
        # ears of the backrest turned forward around the centre panel.
        board(9, 36, 9, 46, 3, 38)
        board(6, 38, 2, 52, 3, 10)
        for side in (-1, 1):
            board(28+side*26, 37.5, 8.5, 8, 3, 31.5)
            x = 32+side*24
            angled(x, 1.25, 5, 4, 37, 6, "x", 22.5)
            angled(x, 1.25, 54, 4, 35, 6, "x", -22.5)
            angled(x, 54, 49, 8, 22, 3, "x", 22.5)
        board(6, 33, 11, 52, 4, 9)
        board(6, 31, 33, 52, 4, 9)
        board(27, 34, 12, 10, 3, 38)
        angled(32, 35, 49, 9, 12, 3, "x", 22.5)
        board(27, 43, 52, 10, 17, 4)
        angled(32, 50, 50, 40, 31, 3, "x", 22.5)
    if half is None and design != "shell":
        return parts

    # The vanilla fallback uses the same split as the detailed mesh.
    # Keep the inventory silhouette whole and in its original GUI frame.
    depth = {"klismos": 1.125, "thronos": 1.4375}.get(design, 1.5)
    offset = 16 if half == "upper" else 0

    travel = (1.25 if design == "thronos" else 6.5) if tucked else 0

    def scale(point):
        x, y, z = point
        if design == "shell":
            x = 8 + (x-8)*.875
            if half is None:
                return [round(v, 5) for v in (8+(x-8)/1.5, y/1.5, 8+(z-8)/1.5)]
            return [x, y-offset, z-travel]
        height = 1.5*y if y <= 7.5 else 11.25+(y-7.5)*12.75/(15.875-7.5)
        return [8+(x-8)*1.5, round(height-offset, 5), 8+(z-8)*depth-travel]

    boards = []
    for part in parts:
        start, end = scale(part["from"]), scale(part["to"])
        if start[1] >= 16 or end[1] <= 0:
            continue
        start[1] = max(0, start[1])
        end[1] = min(16, end[1])
        part["from"], part["to"] = start, end
        if tucked:
            # Preserve the original grain when the geometry crosses the
            # front of the block. Implicit UVs would sample other sprites.
            x, y, z = start
            X, Y, Z = end
            z, Z = z + travel, Z + travel
            uv = {"up": [x, z, X, Z], "down": [x, 16-Z, X, 16-z],
                  "west": [z, 16-Y, Z, 16-y], "east": [16-Z, 16-Y, 16-z, 16-y]}
            part["faces"] = {side: dict(face, uv=uv[side]) if side in uv else face
                             for side, face in part["faces"].items()}
        if "rotation" in part:
            part["rotation"]["origin"] = scale(part["rotation"]["origin"])
        boards.append(part)
    return boards


def register_joinery():
    ids = []
    faces = {side: {"texture": "#wood"} for side in (*DIRECTIONS, "up", "down")}
    # All arch layers use the same thin fallback. The placed Synapheia model
    # follows the arch section, carving and layer count of the saved state.
    def strip(x, y, width, height, omit):
        return box(x, y, 56, width, height, 8, {s:f for s,f in faces.items() if s not in omit})
    model("block/arch_layer", "minecraft:block/block", {"particle":"#wood"}, [
        strip(0, 0, 7, 55, ("up",)), strip(57, 0, 7, 55, ("up",)),
        strip(0, 55, 7, 9, ("down", "west")), strip(57, 55, 7, 9, ("down", "east")),
        strip(7, 55, 50, 9, ("east", "west"))])
    for wood in WOODS:
        for part in ["blinds"] + [style+"_"+form for style in PANEL_STYLES for form in ("arch","alcove","surround")]:
            name = wood + "_" + part
            depth = 12 if part.endswith("surround") else 64
            geometry = ([box(0, y, 55, 64, 4, 8, faces) for y in range(2, 64, 8)]
                        if part == "blinds" else
                        [box(0, 55, 64-depth, 64, 9, depth, faces),
                         *(box(x, 0, 64-depth, 7, 55, depth, faces) for x in (0,57))])
            if part.endswith("alcove"):
                geometry.append(box(7, 0, 60, 50, 55, 4, faces))
            model("block/"+name, "minecraft:block/block", {"wood": f"oikos:block/{wood}/0", "particle":"#wood"}, geometry)
            write(ASSETS/f"models/item/{name}.json", {"parent":"oikos:block/"+name,
                  "display":{"gui":{"rotation":[15,205,0],"scale":[.75]*3}}})
            ids.append(register(name, {f"facing={side}":{"model":"oikos:block/"+name,"y":i*90}
                                       for i, side in enumerate(DIRECTIONS)}))
            if part.endswith("_arch"):
                layer = name + "_layer"
                model("block/" + layer, "oikos:block/arch_layer", {"wood": f"oikos:block/{wood}/0"})
                write(ASSETS/f"models/item/{layer}.json", {"parent":"oikos:block/"+layer,
                      "display":{"gui":{"rotation":[15,215,0],"scale":[.75]*3}}})
                ids.append(register(layer, {f"facing={side}":{"model":"oikos:block/"+layer,"y":i*90}
                                            for i, side in enumerate(DIRECTIONS)}, layered=True))
    return ids


CASEMENTS = ("modern", "romanesque", "byzantine")


def register_windows():
    ids = []
    for wood in WOODS:
        for profile in ("french_georgian", "gothic", *CASEMENTS):
            name = f"{wood}_window_{profile}"
            parent = "oikos:block/" + name
            frame = [{"from":[x,y,0], "to":[x+w,y+h,4],
                      "faces":{s:{"texture":"#wood"} for s in (*DIRECTIONS,"up","down")}}
                     for x,y,w,h in [(0,0,16,1.5),(0,14.5,16,1.5),(0,1.5,1.5,13),(14.5,1.5,1.5,13)]]
            model("block/"+name, "minecraft:block/block",
                  {"wood":f"oikos:block/{wood}/0","particle":"#wood"}, frame)
            write(ASSETS/f"models/item/{name}.json", {"parent":parent,
                  "display":{"gui":{"rotation":[12,201,0],"scale":[.91]*3}}})
            ids.append(register(name, {f"facing={side}":{"model":parent,"y":i*90}
                                       for i,side in enumerate(DIRECTIONS)}))
    return ids


def register_bedroom():
    for name, maps in bedroom.finishes():
        art("bedroom", name, maps)
    ids, beds = [], []
    for style in PANEL_STYLES:
        for wood in WOODS:
            for piece in bedroom.PIECES:
                name = f"{wood}_{style}_{piece}"
                textures = {"wood": f"oikos:block/{wood}/0", "particle": "#wood"}
                if piece == "mirror":
                    textures["silver"] = "oikos:block/bedroom/silver"
                if piece == "four_poster_bed":
                    textures["cloth"] = "oikos:block/silk/" + DEFAULT_SILK[style]
                    beds.append("oikos:" + name)
                model("block/" + name, "minecraft:block/block", textures, bedroom.silhouette(piece))
                angle = [8, 195, 0] if piece == "mirror" else [20, 215, 0]
                write(ASSETS / f"models/item/{name}.json", {
                    "parent": "oikos:block/" + name, "display": {"gui": {"rotation": angle, "scale": [.85]*3}}})
                variants = {f"facing={side}": {"model": f"oikos:block/{name}", "y": i*90}
                            for i, side in enumerate(DIRECTIONS)}
                ids.append(register(name, variants, drop_if=bedroom.DROPS.get(piece)))
    for kind in ("block", "item"):
        write(ROOT / f"data/minecraft/tags/{kind}/beds.json", {"replace": False, "values": beds})
        write(ROOT / f"data/oikos/tags/{kind}/bedroom.json", {"replace": False, "values": ids})
    return ids


def register_chairs():
    chairs = []
    halves = ("lower", "upper")
    for design in CHAIR_STYLES:
        parent = f"block/{design}_chair"
        model(parent, "minecraft:block/block", {"particle": "#wood"}, chair_parts(design))
        for half in halves:
            for tucked in (False, True):
                suffix = "_" + half + ("_tucked" if tucked else "")
                model(parent + suffix, "minecraft:block/block", {"particle": "#wood"}, chair_parts(design, half, tucked))
        for wood in WOODS:
            name = f"{wood}_{design}_chair"
            for suffix in ("", "_lower", "_upper", "_lower_tucked", "_upper_tucked"):
                model("block/" + name + suffix, "oikos:" + parent + suffix, {"wood": f"oikos:block/{wood}/0"})
            write(ASSETS / "models/item" / (name + ".json"), {
                "parent": "oikos:block/" + name,
                "display": {"gui": {"rotation": [20, 215, 0], "scale": [.85, .85, .85]}}})
            variants = {}
            for i, side in enumerate(DIRECTIONS):
                for half in halves:
                    for tucked, suffix in (("false", ""), ("true", "_tucked")):
                        key = f"facing={side},half={half},tucked={tucked}"
                        variants[key] = {"model": f"oikos:block/{name}_{half}{suffix}", "y": i*90}
            chairs.append(register(name, variants, lower_only=True))
    for kind in ("item", "block"):
        write(ROOT / f"data/oikos/tags/{kind}/chairs.json", {"replace": False, "values": chairs})
    return chairs


def register_sofas():
    # A compact vanilla silhouette for the particle sprite and external previews.
    # The client supplies the fitted ends, centre sections and fabric normals.
    ids = []
    for style in TABLE_STYLES:
        parts = []

        def piece(x, y, z, w, h, d, surface, omit=()):
            faces = {side: {"texture": "#" + surface} for side in (*DIRECTIONS, "up", "down") if side not in omit}
            parts.append(box(x, y, z, w, h, d, faces))

        gothic = style == "gothic"
        arm = {"modern": 10, "georgian": 19, "gothic": 16}[style]
        base = {"modern": 12, "georgian": 8, "gothic": 17}[style]
        seat = 30 if style == "georgian" else 35
        top = {"modern": 66, "georgian": 57, "gothic": 79}[style]
        for x in (5, 53):
            for z in (6, 51):
                piece(x, 0, z, 6, base, 6, "wood", ("up",))
        piece(2, base, 2, 60, 5, 60, "wood", ("up",))
        piece(2, base+5, 2, 60, seat-base-5, 60, "cloth", ("down",))
        piece(2, seat, 42, 60, top-seat, 20, "cloth", ("down",))
        for x in (2, 62-arm):
            piece(x, seat, 3, arm, (57 if style == "georgian" else 53)-seat, 39,
                  "wood" if gothic else "cloth", ("down", "south"))
        if gothic:
            piece(2, top, 49, 60, 9, 10, "wood", ("down",))
            piece(9, 88, 49, 46, 8, 10, "wood", ("down",))
        for wood in WOODS:
            name = f"{wood}_{style}_sofa"
            model("block/" + name, "minecraft:block/block", {
                "wood": f"oikos:block/{wood}/0", "particle": "#wood",
                "cloth": "oikos:block/silk/" + DEFAULT_SILK[style]}, parts)
            write(ASSETS / f"models/item/{name}.json", {
                "parent": "oikos:block/" + name,
                "display": {"gui": {"rotation": [20, 215, 0], "scale": [.62 if gothic else .74]*3,
                                    "translation": [0, -2 if gothic else 0, 0]}}})
            ids.append(register(name, {f"facing={side}": {"model": "oikos:block/" + name, "y": i*90}
                                       for i, side in enumerate(DIRECTIONS)}))
    for kind in ("item", "block"):
        write(ROOT / f"data/oikos/tags/{kind}/sofas.json", {"replace": False, "values": ids})
    return ids


def table_parts(style, low=False):
    # A freestanding bay for vanilla renderers. The connected mesh is selected in world.
    parts = []

    def board(x, y, z, w, h, d, *, bevel=False, ends=("up", "down")):
        faces = {side: {"texture": "#wood"} for side in (*DIRECTIONS, *ends)}
        part = box(x, y, z, w, h, d, faces)
        if bevel:
            part["rotation"] = {"origin": [(64-x-w/2)/4, y/4, (z+d/2)/4], "axis": "y", "angle": 45}
        parts.append(part)

    underside, edge_y = (29, 21.5) if low else (60, 50)
    board(0, underside, 0, 64, 3 if low else 4, 64)
    if style != "modern":
        for edge in (4, 57):
            board(4, edge_y, edge, 56, underside-edge_y, 3, ends=("down",))
            board(edge, edge_y, 7, 3, underside-edge_y, 50, ends=("down",))

    for x in (3, 61):
        for z in (3, 61):
            if style == "modern":
                # Step the taper in three sections, leaving the underside open between legs.
                sections = ((0, 9, 3.5), (9, 10, 4.2), (19, 10, 5)) if low else (
                    (0, 20, 2.5), (20, 20, 3), (40, 20, 3.5))
                for y, h, w in sections:
                    board(x-w/2, y, z-w/2, w, h, w, ends=("down",))
            elif style == "georgian":
                # A turned foot, slender shaft and two collars below the square head.
                sections = ((0, 2, 4.5), (2, 2, 3.4), (4, 9, 3.6), (13, 2, 4.2), (15, 4, 3.6),
                            (19, 2, 4.8), (21, 8, 5.3)) if low else (
                    (0, 3, 3), (3, 4, 2.5), (7, 26, 2.8), (33, 3, 3.5), (36, 9, 3),
                    (45, 2, 4), (47, 13, 5))
                for y, h, w in sections:
                    board(x-w/2, y, z-w/2, w, h, w, ends=("down",) if y+h == underside else ("up", "down"))
            elif low:
                board(x-2.25, 0, z-2.25, 4.5, 3, 4.5)
                board(x-2.6, 18, z-2.6, 5.2, 11, 5.2, ends=("down",))
                board(x-1.65, 3, z-1.65, 3.3, 15, 3.3, bevel=True, ends=())
            else:
                board(x-1.75, 0, z-1.75, 3.5, 6, 3.5)
                board(x-2.5, 46, z-2.5, 5, 14, 5, ends=("down",))
                board(x-1.18, 6, z-1.18, 2.36, 40, 2.36, bevel=True, ends=())
    return parts


def register_tables():
    tables = []
    for style in TABLE_STYLES:
        parent = f"block/{style}_table"
        model(parent, "minecraft:block/block", {"particle": "#wood"}, table_parts(style))
        model(parent + "_low", "minecraft:block/block", {"particle": "#wood"}, table_parts(style, low=True))
        for wood in WOODS:
            name = f"{wood}_{style}_table"
            for suffix in ("", "_low"):
                model("block/" + name + suffix, "oikos:" + parent + suffix, {"wood": f"oikos:block/{wood}/0"})
            write(ASSETS / "models/item" / (name + ".json"), {
                "parent": "oikos:block/" + name,
                "display": {"gui": {"rotation": [20, 225, 0], "scale": [.67, .67, .67]}}})
            tables.append(register(name, {
                "height=full": {"model": "oikos:block/" + name},
                "height=low": {"model": "oikos:block/" + name + "_low"}
            }, table=True))
    for kind in ("item", "block"):
        write(ROOT / f"data/oikos/tags/{kind}/tables.json", {"replace": False, "values": tables})
    return tables


FIXTURES = ("shower_cubicle", "bath", "sink", "toilet", "bidet")


def register_bathrooms():
    # Four 16px bands allow up to four mip levels without crossing materials.
    colour = Image.new("RGBA", (64, 64))
    specular = Image.new("RGBA", (64, 64))
    for i, (rgba, gloss) in enumerate([((245, 245, 240, 255), 217), ((162, 211, 224, 48), 244),
                                       ((62, 174, 211, 164), 237), ((128, 211, 234, 103), 206)]):
        bounds = (16*i, 0, 16*i+16, 64)
        colour.paste(rgba, bounds)
        specular.paste((gloss, 12, 0, 255), bounds)
    art("bathroom", "palette", {"": colour, "_s": specular,
                                "_n": Image.new("RGBA", (64, 64), (128, 128, 255, 255))})
    fixtures = []
    # Distinct model ids ensure valve, pedestal and finish changes invalidate the chunk mesh.
    for finish in ("ceramic", "ceramic_counter", "ceramic_large", "ceramic_large_counter", "bronze"):
        particle = "oikos:block/cabinet/brass" if finish == "bronze" else "minecraft:block/white_concrete"
        for state in ("off", "on"):
            model(f"block/bathroom/{finish}_{state}", "minecraft:block/block", {"particle": particle}, [])
    for style in TABLE_STYLES:
        for fixture in FIXTURES:
            name = f"{style}_{fixture}"
            paired = fixture in ("shower_cubicle", "bath")
            finishes = (("", "ceramic"),)
            if fixture == "sink":
                finishes = tuple(
                    (f"large={large},pedestal={pedestal}", "ceramic" + size + mount)
                    for large, size in (("false", ""), ("true", "_large"))
                    for pedestal, mount in (("true", ""), ("false", "_counter")))
            elif name == "georgian_bath":
                finishes = (("bronze=false", "ceramic"), ("bronze=true", "bronze"))
            variants = {}
            for angle, facing in enumerate(("north", "east", "south", "west")):
                for value, state in (("true", "on"), ("false", "off")):
                    for prop, finish in finishes:
                        props = [f"facing={facing}", f"on={value}"]
                        if prop:
                            props.extend(prop.split(","))
                        key = ",".join(sorted(props))
                        variants[key] = {"model": f"oikos:block/bathroom/{finish}_{state}", "y": 90*angle}
            scale = .83 if fixture in ("shower_cubicle", "bath") else .76
            write(ASSETS / "models/item" / (name + ".json"), {
                "parent": "oikos:block/bathroom/ceramic_off",
                "display": {"gui": {"rotation": [26, 215, 0], "scale": [scale]*3}}})
            # Only the tray owns the original two blocks. Each paid vertical
            # extension also returns its own item, even when it is a middle.
            drop = {"secondary": "false"} if paired else None
            if fixture == "shower_cubicle":
                drop = (drop, {"extension": "true"})
            fixtures.append(register(name, variants, drop_if=drop))
    for kind in ("item", "block"):
        write(ROOT / f"data/oikos/tags/{kind}/bathrooms.json", {"replace": False, "values": fixtures})
    return fixtures


SPOTLIGHT_RIMS = {"brass": "brass", "silver": "silver", "black": "black_gloss", "white": "white_gloss"}


def register_spotlights():
    """Static fallback rings and icons use the same planes as the turned spotlight mesh."""
    lights = []
    for finish, material in SPOTLIGHT_RIMS.items():
        name = finish + "_spotlight"
        variants = {}
        for lit in (False, True):
            path = "block/" + name + ("_lit" if lit else "")
            textures = {"rim": "oikos:block/lights/" + material, "particle": "#rim",
                        "lens": "oikos:block/lights/bulb" + ("_lit" if lit else "")}

            def piece(x, z, w, d, drop, texture="rim"):
                faces = {side: {"texture": "#" + texture, "uv": [0, 0, 16, 16]}
                         for side in ("north", "east", "south", "west", "up", "down")}
                return box(32+x, 64-drop, 32+z, w, drop, d, faces)

            rim = [piece(-2.56, z, 5.12, 1.28, .64) for z in (-3.84, 2.56)]
            rim += [piece(x, -2.56, 1.28, 5.12, .64) for x in (-3.84, 2.56)]
            model(path, "minecraft:block/block", textures, rim + [piece(-2.56, -2.56, 5.12, 5.12, .5, "lens")])
            variants["lit=" + str(lit).lower()] = {"model": "oikos:" + path}
        write(ASSETS / "models/item" / (name + ".json"), {
            "parent": "oikos:block/" + name,
            "display": {"gui": {"rotation": [-52, 225, 0], "scale": [1, 1, 1]}}})
        lights.append(register(name, variants))
    return lights


def register_picture_light():
    name = "georgian_picture_light"
    variants = {}
    for lit in (False, True):
        suffix = "_lit" if lit else ""
        art("light", "diffuser" + suffix, diffuser(lit))
        path = "block/" + name + suffix
        model(path, "minecraft:block/block", {
            "particle": "#bronze", "bronze": "oikos:block/cabinet/brass",
            "diffuser": "oikos:block/light/diffuser" + suffix
        }, light_elements())
        for i, side in enumerate(DIRECTIONS):
            variants[f"facing={side},lit={str(lit).lower()}"] = {"model": "oikos:" + path, "y": i * 90}
    model("item/" + name, "oikos:block/" + name, {})
    lights = [register(name, variants)]
    for material, maps in light_materials():
        art("lights", material, maps)
    from lights.collection import animation_metadata
    for sprite, meta in animation_metadata():
        write(ASSETS / "textures/block/lights" / (sprite + ".png.mcmeta"), meta)
    for name, (style, kind) in LIGHTS.items():
        if name == "georgian_picture_light":
            continue
        variants = {}
        hanging = kind == "pendant_light"
        for part in (("single", "top", "rod", "bottom") if hanging else ("single",)):
            for lit in (False, True):
                section = "" if part == "single" else "_"+part
                suffix = "_lit" if lit and part in ("single", "bottom") else ""
                path = "block/"+name+section+suffix
                if not lit or suffix:
                    textures, elements = silhouette(style, kind, lit, part)
                    model(path, "minecraft:block/block", textures, elements)
                for i, side in enumerate(DIRECTIONS):
                    key = f"facing={side},lit={str(lit).lower()}" + (",part="+part if hanging else "")
                    variants[key] = {"model": "oikos:"+path, "y": i*90}
        if kind == "flush_ceiling_light":
            # Look up at the bowl or opal diffuser, leaving held and placed orientations untouched.
            gui = {"rotation": [-40, 225, 0], "scale": [1, 1, 1]}
            if style == "georgian":
                gui["translation"] = [0, -1.75, 0]  # Centre the deep bowl below the mounting plate.
            write(ASSETS / "models/item" / (name + ".json"), {
                "parent": "oikos:block/" + name, "display": {"gui": gui}})
        else:
            model("item/"+name, "oikos:block/"+name, {})
        lights.append(register(name, variants))
    lights.extend(register_spotlights())
    lights.extend(f"oikos:{style}_light_switch" for style in PANEL_STYLES)
    return lights


def register_trim(profile):
    ids = [write_loot(f"{wood}_{style}_{profile}", layered=profile == "coffered_ceiling")
           for style in PANEL_STYLES for wood in WOODS]
    for kind in ("block", "item"):
        write(ROOT / f"data/oikos/tags/{kind}/{profile}s.json", {"replace": False, "values": ids})
    return ids


def style_tags(inlaid):
    # Extend the Collection's matching searches with each Oikos wood finish.
    profiles = {style: [f"{style}_panelling", f"{style}_cabinet", f"{style}_coffered_ceiling", f"{style}_cornice"]
                for style in PANEL_STYLES}
    profiles["georgian"].append("georgian_wall")
    profiles["georgian"].append("window_french_georgian")
    profiles["gothic"].append("window_gothic")
    for style in CASEMENTS:
        profiles.setdefault(style, []).append("window_" + style)
    for design, style in CHAIR_STYLES.items():
        profiles.setdefault(style, []).append(f"{design}_chair")
    for style in TABLE_STYLES:
        profiles.setdefault(style, []).extend([f"{style}_table", f"{style}_sofa"])
        profiles[style].extend(f"{style}_{form}" for form in ("arch","arch_layer","alcove","surround","panel_door"))
        profiles[style].extend(f"{style}_{piece}" for piece in bedroom.PIECES)
    for style, members in profiles.items():
        ids = [f"oikos:{wood}_{profile}" for profile in members for wood in WOODS]
        ids.extend("oikos:"+name for name, (family, _) in LIGHTS.items() if family == style)
        if style == "modern":
            ids.extend(f"oikos:{rim}_spotlight" for rim in SPOTLIGHT_RIMS)
        if style in PANEL_STYLES:
            ids.append(f"oikos:{style}_light_switch")
            ids.extend(inlaid[style])
            ids.extend(f"oikos:{metal}_{style}_railing" for metal in RAIL_METALS)
        if style in TABLE_STYLES:
            ids.extend(f"oikos:{style}_{fixture}" for fixture in FIXTURES)
        for kind in ("item", "block"):
            write(ROOT / f"data/style/tags/{kind}/{style}.json", {"replace": False, "values": ids})


def generate():
    panel_icons.verify_frozen(ASSETS)
    verify_legacy_borders(WOODS, PANEL_STYLES)
    model("block/bookshelf", "minecraft:block/block", {"particle": "#wood"}, cabinet())
    model("block/door_case", "minecraft:block/block", {"particle": "#wood"}, cabinet(door=True))
    model("block/door_frame", "minecraft:block/block", {"particle": "#wood"}, doorway())
    art("", "door_pull", brass())
    art("chair", "gilt", gilt())
    art("cabinet", "brass", gilt())
    model("block/door_pull", "minecraft:block/block",
          {"particle": "#pull", "pull": "oikos:block/door_pull"}, pull())
    for wood in WOODS:
        plank = veneer(wood)
        for i in range(36):
            x, y = i % 6 * 64, i // 6 * 64
            art(wood, i, {key: image.crop((x, y, x+64, y+64)) for key, image in plank.items()})

    for i in range(len(BOOKS)):
        art("leather", i, leather(i))
    book_models("leather", [layout(i) for i in range(len(ROWS))],
                {(i, side): joint(i, side) for i in range(len(JOINTS)) for side in ("left", "right")})

    pale = alum_tawed()
    for key, layers in pale.art.items():
        art("alum_tawed", key[2:], {suffix: rgb(layer) for suffix, layer in zip(("", "_s", "_n"), layers)})
    book_models("alum_tawed", pale.layouts, pale.joints)

    ids, doors = [], []
    for material in ("leather", "alum_tawed"):
        register_cases(material, ids, doors)
    racks = register_wine_racks()
    cabinets = register_cabinets()
    panels = register_panelling() + register_panel_doors()
    generate_silks()
    chairs = register_chairs()
    sofas = register_sofas()
    tables = register_tables()
    suites = register_bedroom()
    joinery = register_joinery() + register_timber_walls()
    joinery += register_windows() + [f"oikos:{wood}_polished_stairs_spiral_large" for wood in WOODS]
    trim = register_trim("coffered_ceiling") + register_trim("cornice")
    flooring = ("oak_herringbone", "walnut_herringbone", "basketweave", "oak_floorboards", "walnut_floorboards",
                "ebony_herringbone", "ebony_floorboards")
    floor_states = {}
    parquet = [bid for pattern in flooring
               for bid in polished_models(pattern, register, model, floor_states, parquet=True)]
    polished = [bid for wood in WOODS for bid in polished_models(wood, register, model, floor_states)]
    inlaid = inlaid_models(WOODS, PANEL_STYLES, floor_states, register, model)
    bordered = [bid for group in inlaid.values() for bid in group]
    for kind in ("block", "item"):
        write(ROOT / f"data/oikos/tags/{kind}/parquet.json", {"replace": False, "values": parquet})
        write(ROOT / f"data/oikos/tags/{kind}/inlaid_flooring.json", {"replace": False, "values": bordered})
    lights = register_picture_light()
    railings = register_railings()
    fittings = lights + railings + register_bathrooms()
    write(ROOT / "data/minecraft/tags/block/mineable/pickaxe.json", {"replace": False, "values": fittings})
    style_tags(inlaid)
    timber = ids + doors + racks + cabinets + panels + chairs + sofas + tables + suites + polished + trim + parquet + bordered + joinery
    write(ROOT / "data/minecraft/tags/block/mineable/axe.json", {"replace": False, "values": timber})
    catalogue.generate(ROOT, write, timber + fittings)
    for tag in ("oikos/tags/block/bookshelves",
                "oikos/tags/item/bookshelves"):
        write(ROOT / "data" / (tag+".json"), {"replace": False, "values": ids + doors})
    write(ROOT / "data/minecraft/tags/block/enchantment_power_provider.json",
          {"replace": False, "values": ids})


if __name__ == "__main__":
    generate()
