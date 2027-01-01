"""Uncarved Oikos joinery. The placed renderer uses the same 6x6 tiles as the panelling."""
from bookshelf import DIRECTIONS

STAIR_SHAPES = ("straight", "inner_left", "inner_right", "outer_left", "outer_right")
LAYERS = ("layer", "layer_vertical", "slice_vertical")
FLOOR_SHAPES = ("block", "layer", "stairs")


def board(start, end):
    return {"from": start, "to": end,
            "faces": {face: {"texture": "#wood"} for face in (*DIRECTIONS, "up", "down")}}


def verify_legacy_borders(woods, styles):
    """Keep the old cutout renderer restricted to the original floors."""
    for values, known in ((woods, {"oak", "walnut", "ebony"}),
                          (styles, {"modern", "gothic", "georgian"}),
                          (FLOOR_SHAPES, {"stairs", "block", "layer"})):
        new = set(values) - known
        if new:
            raise ValueError(f"Unsupported cutout floor inlay {sorted(new)}. Fit the border to the grain first.")


def inlaid_models(woods, styles, floor_states, register, model):
    """The renderer adds the border, so reuse the plain floor geometry."""
    verify_legacy_borders(woods, styles)
    by_style = {style: [] for style in styles}
    for style, ids in by_style.items():
        for wood in woods:
            for pattern in ("polished", "herringbone", "basketweave", "floorboards"):
                # All border woods share the same two-tone basketweave centre.
                field = "basketweave" if pattern == "basketweave" else f"{wood}_{pattern}"
                for shape in FLOOR_SHAPES:
                    plain = f"{field}_{shape}"
                    name = f"{wood}_{pattern}_{style}_{shape}"
                    model("item/" + name, "oikos:item/" + plain, {})
                    ids.append(register(name, floor_states[plain], layered=shape == "layer"))
    return by_style


def polished_models(wood, register, model, floor_states, *, parquet=False):
    result = []
    root = wood + ("_" if parquet else "_polished_")
    grain = f"oikos:block/{wood}/0"
    textures = {"particle": "#wood", "wood": grain}

    def variant(name, turn=0, flip=False):
        return {"model": "oikos:block/" + name, "y": turn % 360, "x": 180 if flip else 0, "uvlock": True}

    def finish(name, variants, layered=False):
        if name.removeprefix(root) in FLOOR_SHAPES:
            floor_states[name] = variants
        model("item/" + name, "oikos:block/" + name, {})
        result.append(register(name, variants, layered=layered))

    name = root + "block"
    model("block/" + name, "minecraft:block/cube_all", {"all": grain})
    finish(name, {"": variant(name)})
    for kind in (("layer",) if parquet else LAYERS):
        name = root + kind
        variants = {}
        for n in range(1, 9):
            size = 2*n
            shape = (size if kind == "slice_vertical" else 16, size if kind == "layer" else 16,
                     16 if kind == "layer" else size)
            part = name if n == 1 else name + "_" + str(n)
            model("block/" + part, "minecraft:block/block", textures, [board((0, 0, 0), shape)])
            if kind == "layer":
                variants[f"layers={n},top=false"] = variant(part)
                variants[f"layers={n},top=true"] = variant(part, flip=True)
            else:
                for i, side in enumerate(DIRECTIONS):
                    variants[f"facing={side},layers={n}"] = variant(part, i*90)
        finish(name, variants, True)

    name = root + "stairs"
    for suffix, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
        model("block/" + name + suffix, "minecraft:block/" + parent,
              {"bottom": grain, "top": grain, "side": grain})
    variants = {}
    for half in ("top", "bottom"):
        for i, side in enumerate(DIRECTIONS):
            for shape in STAIR_SHAPES:
                turn = 90*(i-1)
                suffix = ""
                if shape != "straight":
                    suffix = "_" + shape.split("_")[0]
                    turn += (90 if half == "top" else 0) - (90 if shape.endswith("left") else 0)
                variants[f"facing={side},half={half},shape={shape}"] = variant(name + suffix, turn, half == "top")
    finish(name, variants)

    if parquet:
        return result

    # JSON-only viewers get stepped silhouettes. In game the mesh follows the
    # diagonal underside, including inside and outside turns of the stair.
    for half in ("bottom", "top"):
        name = root + "stairs_shallow_" + half
        base = 8 if half == "top" else 0
        variants = {}
        for shape in STAIR_SHAPES:
            part = name if shape == "straight" else name + "_" + shape
            elements = []
            for x in (0, 8):
                for z in (0, 8):
                    run = 12 - z
                    if shape != "straight":
                        cross = 12 - x if shape.endswith("left") else x + 4
                        run = (max if shape.startswith("inner") else min)(run, cross)
                    y = base + (8 if run > 8 else 4)
                    elements.append(board((x, base - 8 + run//2, z), (x+8, y, z+8)))
            model("block/" + part, "minecraft:block/block", textures, elements)
            for i, side in enumerate(DIRECTIONS):
                variants[f"facing={side},shape={shape}"] = variant(part, i*90)
        finish(name, variants)
    return result
