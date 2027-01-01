"""Compile collision-only shapes from the frozen Oikos design banks.

Run from the project with Python 3.11+ and NumPy 2.x. Never modifies a mesh,
a shadow or the original shape tables. Use --check to check reproducibility.
"""
import argparse
import gzip
import json
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/oikos"
BUDGET = 50


def raster(boxes):
    """Occupancy on exact authored planes, in model units."""
    b = np.array(boxes)
    planes = [np.unique(b[:, [i, i+3]]) for i in range(3)]
    grid = np.zeros([len(p)-1 for p in planes], dtype=bool)
    for x,y,z,X,Y,Z in np.column_stack([np.searchsorted(planes[i%3], b[:,i]) for i in range(6)]):
        grid[x:X,y:Y,z:Z] = True
    return planes, grid


def count(grid):
    """Minecraft merges along Z, then X, then Y. Stop as soon as over budget."""
    nx, ny, _ = grid.shape
    # A bit per Z interval keeps the same search inexpensive in Python.
    rows = [[int.from_bytes(col, 'little') for col in row]
            for row in np.packbits(grid.transpose(1,0,2), axis=2, bitorder='little')]
    n = 0
    for y,row in enumerate(rows):
        for x in range(nx):
            while row[x]:
                n += 1
                if n > BUDGET:
                    return n
                start = row[x] & -row[x]
                mask = row[x] & ~(row[x] + start)
                X = x
                while X < nx and row[X] & mask == mask:
                    row[X] ^= mask
                    X += 1
                for Y in range(y+1,ny):
                    if not all(v & mask == mask for v in rows[Y][x:X]):
                        break
                    for i in range(x,X):
                        rows[Y][i] ^= mask
    return n


def within(grid):
    return all(count(np.rot90(grid, i, (0,2))) <= BUDGET for i in range(4))


def merge_cost(axes, grid, axis, approx):
    """Cost of fusing each pair of neighbouring slabs, weighted by volume."""
    i,j = (axis+1)%3, (axis+2)%3
    g = grid.transpose(axis,i,j)
    widths = np.diff(axes[axis]).astype(np.float32)
    area = np.outer(np.diff(axes[i]), np.diff(axes[j])).astype(np.float32)
    def weighted(diff):
        return np.einsum('ijk,jk->i', diff, area)
    if approx:
        # Decide on a merged slab by minimizing the volume of changed cells.
        left = g[:-1] * widths[:-1,None,None]
        right = g[1:] * widths[1:,None,None]
        return weighted(np.abs(left) + np.abs(right) - np.abs(left+right))
    return (weighted(g[1:] & ~g[:-1]) * widths[:-1]
            + weighted(g[:-1] & ~g[1:]) * widths[1:])


def occupied(grid):
    filled = grid >= 0
    # Keep the extrema of fine overhangs. A narrow scroll on a top corner can
    # cover less than half of its slab and would otherwise disappear entirely.
    for i in range(3):
        for face in (0, -1):
            side = filled.swapaxes(0, i)[face]
            if not side.any():
                weight = grid.swapaxes(0, i)[face]
                side[np.unravel_index(weight.argmax(), weight.shape)] = True
    return filled


def compact(boxes, keep_y=False, approx=False):
    axes,grid = raster(boxes)
    if grid.size < 100000 and within(grid):
        return None
    if approx:
        # On a crest the carving may contain narrow ribs on both sides of a
        # gap. Rounding every rib outwards can more than double the volume.
        # Keep cells at 40% coverage on crests. Require 70% on stair treads
        # to keep the centre post from expanding into walking headroom.
        grid = grid.astype(np.float32) - (0.70 if keep_y else 0.40)
    while grid.size > 24000 or not within(occupied(grid) if approx else grid):
        costs = [(merge_cost(axes,grid,i,approx), i) for i in range(3)
                 if len(axes[i])>2 and not (keep_y and i==1)]
        cost,i = min(costs, key=lambda e: e[0].min())
        # Batch the cheapest cuts on very dense carvings.
        n = max(1,len(cost)//6) if grid.size>100000 else 1
        cuts = cost.argsort(kind='stable')[:n] + 1
        planes = np.delete(np.arange(len(axes[i])),cuts)
        if approx:
            g = np.moveaxis(grid, i,0)
            sums = np.add.reduceat(g*np.diff(axes[i]).astype(np.float32)[:,None,None],planes[:-1],axis=0)
            grid = np.moveaxis(sums/np.diff(axes[i][planes]).astype(np.float32)[:,None,None],0,i)
        else:
            grid = np.logical_or.reduceat(grid,planes[:-1],axis=i)
        axes[i] = axes[i][planes]
    if approx:
        grid = occupied(grid)
    return [a.tolist() for a in axes], grid


def extract(axes,grid):
    """Disjoint boxes for the compact grid."""
    g = grid.copy()
    result=[]
    for y,x,z in zip(*np.nonzero(g.transpose(1,0,2))):
        if not g[x,y,z]:
            continue
        X,Y,Z=x+1,y+1,z+1
        while Z<g.shape[2] and g[x,y,Z]: Z+=1
        while X<g.shape[0] and g[X,y,z:Z].all(): X+=1
        while Y<g.shape[1] and g[x:X,Y,z:Z].all(): Y+=1
        g[x:X,y:Y,z:Z]=False
        result.append([axes[i%3][v] for i,v in enumerate((x,y,z,X,Y,Z))])
    return result

def compile_fits():
    def read(path):
        with gzip.open(ROOT / path) as stream:
            return json.load(stream)

    fits = {}

    def fit(key, boxes, **options):
        if not boxes:
            return
        result = compact(boxes, **options)
        if result is None:
            return
        fitted = extract(*result)
        def bounds(parts):
            data = np.asarray(parts)
            return np.r_[data.min(0)[:3], data.max(0)[3:]]
        if not np.array_equal(bounds(boxes), bounds(fitted)):
            raise ValueError(f"Changed bounds for {key}")
        if not within(raster(fitted)[1]):
            raise ValueError(f"Above budget for {key}")
        fits[key] = fitted

    for design, data in read("joinery/sections.json.gz").items():
        for index, part in enumerate(data["sections"]):
            fit(f"{design}/{index}", part["collision"], approx=design.endswith("_alcove"))

    # Preserve all tread heights and leave walking clearance. Only the
    # wireframes of the selection shapes change, their hit tests stay exact.
    stair = read("spiral/shapes.json.gz")
    fit("spiral/flight", stair["collision"], keep_y=True, approx=True)
    fit("spiral/landing", stair["collision"] + stair["top"], keep_y=True, approx=True)
    fit("spiral/outline", stair["flight"])
    fit("spiral/upper", stair["capped"])
    return json.dumps(fits, sort_keys=True, separators=(",", ":")).encode()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    output = ROOT.parents[1] / "oikos_interaction_boxes.json.gz"
    payload = compile_fits()
    if args.check:
        if gzip.decompress(output.read_bytes()) != payload:
            raise SystemExit("Oikos interaction boxes are stale")
        print("Verified Oikos interaction boxes")
    else:
        output.write_bytes(gzip.compress(payload, compresslevel=9, mtime=0))
