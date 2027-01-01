'use strict';
require('../frozen-geometry.cjs')('panelling');
const path = require('node:path');
const design = require('./design.cjs');
const writeMeshes = require('../mesh-writer.cjs');

// Cut the continuous mouldings, long fields, joint ornaments and inlays at
// block boundaries. No internal end faces, even at a chunk boundary.
function clip(points, axis, at, sign) {
  const result = [];
  for (let i = 0; i < points.length; i++) {
    const a = points[i],
      b = points[(i + 1) % points.length];
    const u = a[axis] - at,
      v = b[axis] - at;
    if (u * sign >= 0) result.push(a);
    if (u * v < 0) result.push(a.map((t, k) => (k === axis ? at : t + ((b[k] - t) * u) / (u - v))));
  }
  return result;
}

function cell(faces, base) {
  const result = [];
  for (const { points, inlay } of faces) {
    let p = clip(clip(points, 0, 0, 1), 0, 64, -1);
    p = clip(clip(p, 1, base, 1), 1, base + 64, -1);
    if (p.length < 3) continue;
    // The study measures Z from the most projecting point of the cornice.
    p = p.map(([x, y, z]) => [x, y - base, z + 48]);
    if (p.length === 4) result.push({ pts: p, inlay });
    else {
      // A diagonal veneer clipped at the join can have three or five sides.
      // Use a fan of true quads, keeping normals finite for shader tangents.
      const centre = [0, 1, 2].map((k) => p.reduce((sum, v) => sum + v[k], 0) / p.length);
      const mid = p.map((v, i) => v.map((t, k) => (t + p[(i + 1) % p.length][k]) / 2));
      p.forEach((v, i) => result.push({ pts: [v, mid[i], centre, mid[(i + p.length - 1) % p.length]], inlay }));
    }
  }
  return result;
}

const groups = new Map();
for (const style of ['modern', 'gothic', 'georgian']) {
  for (const parts of [['single'], ['bottom', 'top'], ['dado', 'middle', 'crown'], [null, 'extra', null, null]]) {
    // A four-level bay gives us the repeatable field between two chair rails.
    const pieces = design(style, parts.length);
    for (const [i, part] of parts.entries()) {
      if (!part) continue;
      for (const [piece, faces] of Object.entries(pieces)) {
        groups.set(style + '/' + part + '/' + piece, cell(faces, i * 64));
      }
    }
  }
}

// Synapheia projects the wood grain onto the oriented mesh at bake time.
const uv = Array(4).fill([0, 0]);
writeMeshes(path.resolve(__dirname, '../../src/main/resources/assets/oikos/panelling'), groups, ({ inlay }) => ({
  kind: inlay ? 1 : 0,
  uv,
}));
