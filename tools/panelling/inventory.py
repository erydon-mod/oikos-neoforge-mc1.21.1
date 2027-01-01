"""Small, conventional inventory models for the layered wall linings."""


import hashlib
import json

# These are existing vanilla fallback elements. Their crossed ribs and inlays
# cannot be safely fitted with the former independent, rotated boxes.
FROZEN = {
    "georgian": "1529eae222b2e25d50a7e9fd30edf03f4486740b3e337667306dbcb12be432a4",
    "gothic": "237bf0062ac47c9671f304ac92a3b826078c60f5d35b997f6c65d5c2e9d11ff9",
}


def verify_frozen(assets):
    for style, expected in FROZEN.items():
        path = assets / f"models/block/panelling/{style}.json"
        elements = json.loads(path.read_bytes())["elements"]
        data = json.dumps(elements, sort_keys=True, separators=(",", ":")).encode()
        if hashlib.sha256(data).hexdigest() != expected:
            raise ValueError(f"{path}: frozen {style} inlay geometry has changed. Inspect the crossed ribs.")


def inventory(style):
    if style != "modern":
        raise ValueError(f"Frozen {style} panelling icon: fit the crossed ribs and inlays before regeneration.")
    # The single-layer item shows the decorated north face.
    elements = []

    def board(x0, y0, z0, x1, y1, z1, material="wood", turn=0):
        faces = {side: {"texture": "#" + material}
                 for side in ("north", "east", "south", "west", "up", "down")}
        element = {"from": [x0, y0, 8+z0/2], "to": [x1, y1, 8+z1/2], "faces": faces}
        if turn:
            element["rotation"] = {"origin": [(x0+x1)/2, (y0+y1)/2, 8+(z0+z1)/4],
                                   "angle": turn, "axis": "z"}
        elements.append(element)

    board(0, 0, 14, 16, 16, 16)
    board(0, 0, 12.25, 16, 1.25, 14)
    board(0, 1.25, 12.65, 16, 1.75, 14)
    board(0, 14.5, 12.5, 16, 15.25, 14)
    board(0, 15.25, 12, 16, 16, 14)
    for x in (0, 15):
        board(x, 1.75, 13, x+1, 14.5, 14)
    for x in (.25, 15.25):
        for y in (2, 13.75):
            board(x, y, 12.8, x+.5, y+.5, 13)
    return elements
