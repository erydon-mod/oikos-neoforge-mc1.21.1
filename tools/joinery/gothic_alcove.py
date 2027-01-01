"""Export only the fitted timber niches from the ERYDON spandrel compiler.

python -B tools/joinery/gothic_alcove.py <ERYDON checkout> [--check]
Requires Shapely 2.1.2. No imports from the frozen legacy exporter, no edits
to its joinery bank, collision boxes or section table. Standalone at runtime.
"""
import argparse
import gzip
import json
from pathlib import Path
import struct
import sys

ROOT = Path(__file__).resolve().parents[2]
ASSET = ROOT / "src/main/resources/assets/oikos/joinery"


def packed(cells):
    with gzip.open(ASSET / "sections.json.gz") as f:
        layout = json.load(f)["gothic_alcove"]
    groups = {"gothic_alcove/icon":cells["icon"]}
    for index, section in enumerate(layout["sections"]):
        # Original selection is back + sides + optional crown. The last
        # reference identifies the complete carved section for these cells.
        suffix = section["meshes"][-1].removeprefix("alcove_gothic/").removeprefix("single_")
        groups[f"alcove_gothic/{index}"] = cells[suffix]
    assert len(groups) == len(cells) == 13
    result = bytearray(struct.pack(">4sH", b"OIK2", len(groups)))
    for key, part in groups.items():
        result += struct.pack(">H",len(key)) + key.encode("ascii") + struct.pack(">H",len(part))
        for kind, face in part:
            # OIK2 is north-facing. Reverse each polygon when reflecting Z.
            points = [(x/16,y/16,1-z/16) for x,y,z in reversed(face)]
            if len(points) == 3:
                points.append(points[-1])
            result += struct.pack(">B12f",kind,*(c for p in points for c in p))
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("erydon",type=Path)
    parser.add_argument("--check",action="store_true")
    args = parser.parse_args()
    sys.path.insert(0,str(args.erydon.resolve() / "tools"))
    import generate_gothic_relief as relief

    master = relief.extract(ROOT)
    if relief.encode(master) != relief.encode(json.loads(relief.SOURCE.read_bytes())):
        raise ValueError("The carving no longer matches the original Gothic timber arch.")
    cells = relief.alcoves(master)
    stone = json.loads((relief.OUTPUT / "alcove.json").read_bytes())["cells"]
    for name, part in cells.items():
        if relief.encode([q for kind,q in part]) != relief.encode(stone[name]):
            raise ValueError("The stone and timber profiles disagree at "+name)
    data = packed(cells)
    path = ASSET / "gothic_alcove.bin.gz"
    if args.check:
        if not path.exists() or gzip.decompress(path.read_bytes()) != data:
            raise ValueError("Stale fitted Gothic niches")
    else:
        path.write_bytes(gzip.compress(data, compresslevel=9, mtime=0))
    print(f"{len(cells)} Gothic alcove groups, {len(data)} bytes uncompressed")


if __name__ == "__main__":
    main()
