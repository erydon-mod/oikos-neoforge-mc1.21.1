"""Merge the Georgian fanlight and its recessed tracery before baking."""
from shapely import set_precision
from shapely.geometry import box
from shapely.ops import unary_union

from gothic_head import _outline, shell


def fixed_member(e):
    rotation = e.get("rotation", {})
    return e["to"][2] <= 4.001 and (not rotation.get("angle") or rotation["axis"] == "z")


def georgian_head(model):
    """Use the original frame profile. Remove the tiny relief steps between arc segments."""
    outer, bars = [], []
    for e in model["elements"]:
        if next(iter(e["faces"].values()))["texture"] != "#stone" or not fixed_member(e):
            continue
        outline = _outline(e)
        if e["from"][1] == 14.5:  # close the .01 end notches on the lintel
            outline = box(0, 14.5, 16, 16)
        (outer if e["from"][2] < .1 else bars).append(outline)

    frame = set_precision(unary_union(outer), .0001).simplify(.025)
    full = set_precision(unary_union([frame, *bars]), .0001).simplify(.015)
    if not full.covers(frame) or len(full.interiors) != len(frame.interiors) + 1:
        raise ValueError("Georgian tracery must divide the fanlight without changing the frame")
    return list(shell(frame, full, front=.77, back=2.23, holes=None))
