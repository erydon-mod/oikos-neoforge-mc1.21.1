'use strict';

// Offset a clockwise polygon using the intersections of adjacent normals.
function inset(edge, amount, z) {
  const normals = edge.map(([x, y], i) => {
    const [u, v] = edge[(i + 1) % edge.length],
      len = Math.hypot(u - x, v - y);
    return [(v - y) / len, (x - u) / len];
  });
  return edge.map(([x, y], i) => {
    const [u, v] = normals[(i + edge.length - 1) % edge.length],
      [s, t] = normals[i];
    const scale = amount / (1 + u * s + v * t);
    return [x + scale * (u + s), y + scale * (v + t), z];
  });
}

// The wall and the two moving leaves use identical mitres in elevation.
// The emitter sets the depth of the relief and cuts it to fit its backing.
function sweep(body, fit) {
  return function mould(edge, profile, inlay = false) {
    let outer;
    for (const [r, z] of profile) {
      const ring = inset(edge, r, z);
      if (fit) fit(ring);
      if (outer)
        for (let i = 0; i < ring.length; i++) {
          const j = (i + 1) % ring.length;
          body([outer[i], outer[j], ring[j], ring[i]], inlay);
        }
      outer = ring;
    }
    return outer;
  };
}

// Stretch a section across a whole bay and close its two exposed ends.
function rail(path, back, front, ends) {
  for (let i = 1; i < path.length; i++) {
    const [y, z] = path[i - 1],
      [v, t] = path[i];
    front([
      [0, v, t],
      [64, v, t],
      [64, y, z],
      [0, y, z],
    ]);
    if (y !== v) {
      ends('left', [
        [0, v, back],
        [0, v, t],
        [0, y, z],
        [0, y, back],
      ]);
      ends('right', [
        [64, v, t],
        [64, v, back],
        [64, y, back],
        [64, y, z],
      ]);
    }
  }
}

// Both sides of a cabinet join use the same profile as a panel chair rail.
// End the bevel at the block edge so clipping leaves no sliver below it.
function chairRail(y) {
  return [
    [-4, 4],
    [-2.92, 4],
    [-1.8, 2.78],
    [-1.8, 2.1],
    [-0.78, 2.1],
    [-0.78, 1.1],
    [0, 0.48],
    [1.53, 0.48],
    [2.22, 1.23],
    [2.22, 2.09],
    [3.25, 2.09],
    [3.25, 4],
    [4, 4],
  ].map(([v, z]) => [y + v, z]);
}

module.exports = { inset, sweep, rail, chairRail };
