'use strict';
// Native 64ths, seen from the room. The cross-section is (height, projection
// from the wall, finish). Z=64 touches the wall, Y=64 meets the ceiling.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const write = require('../mesh-writer.cjs');
const assets = path.resolve(__dirname, '../../src/main/resources/assets/oikos');
const groups = new Map();

const profiles = {
  modern: [
    [48, 0],
    [48, 2.75],
    [48.25, 3],
    [52, 3],
    [52, 5.75],
    [52.25, 6],
    [56, 6],
    [56, 8.75],
    [56.25, 9],
    [60, 9],
    [60, 11.75],
    [60.25, 12],
    [61.25, 12],
    [61.875, 12, 1],
    [64, 12],
    [64, 0],
  ],
  georgian: [
    [48, 0],
    [48, 1.5],
    [48.5, 2],
    [50, 2],
    [50, 2.75],
    [50.5, 3.25],
    [51.25, 3.25],
    [51.75, 2.75],
    [52.125, 2.75],
    [52.125, 3.5],
    [56, 3.5],
    [56, 7.25],
    [56.75, 7.25],
    [56.75, 6.75],
    [57.25, 6.75],
    [58.25, 7],
    [59.5, 7.625],
    [60.5, 8.75],
    [61, 10],
    [61, 11.625],
    [61.375, 12],
    [62.5, 12],
    [62.875, 12, 1],
    [64, 12],
    [64, 0],
  ],
  gothic: [
    [48, 0],
    [48, 1.75],
    [48.5, 2.25],
    [49.25, 2.25],
    [50.5, 6.75],
    [51, 7.25],
    [51.5, 7.25],
    [51.5, 6.75],
    [59.5, 6.75],
    [59.5, 7.5],
    [60.125, 8.125],
    [60.5, 7.75],
    [62, 10.5],
    [62, 11.5],
    [62.5, 12],
    [63.25, 12],
    [64, 11.625],
    [64, 0],
  ],
};

function group(name) {
  const faces = [];
  groups.set(name, faces);
  return (pts, kind = 0) => faces.push({ pts, kind });
}

// The ends of both corner types follow exactly the same diagonal.
// The inside turn keeps the long half, the outside turn the short return.
function moulding(style, part) {
  const section = profiles[style];
  const emit = group(style + '/' + part);
  const inside = part === 'inner',
    outside = part === 'outer';
  const width = part === 'extension' ? 8 : 64;
  function face(pts, kind) {
    emit(pts, kind);
    if (inside || outside) emit(pts.map(([x, y, z]) => [z, y, x]).reverse(), kind);
  }
  const start = (d) => (outside ? width - d : 0);
  const end = (d) => (inside ? width - d : width);
  for (let i = 1; i < section.length; i++) {
    const [y, d] = section[i - 1],
      [Y, D, kind] = section[i];
    const z = 64 - d,
      Z = 64 - D;
    if (outside && (!d || !D)) {
      // The paired triangles on the top and underside form one square.
      const m = Math.min(z, Z);
      const square = [[m, y, m], [64, y, m], [64, y, 64], [m, y, 64]];
      emit(d ? square.reverse() : square);
    } else if (style === 'gothic' && y === 51.5 && Y === 59.5) {
      const bays = outside ? 0 : inside ? 7 : width / 8;
      for (let j = 0; j < bays; j++) lancet(face, j * 8);
      const x = outside ? start(d) : bays * 8;
      if (outside) {
        lozenge(face, (x + 64) / 2, [[x, y, z], [x, 53.25, z], [x, 56.75, z], [(x + 64) / 2, 58.75, z]]);
        face([[x, 56.75, z], [x, Y, z], [(x + 64) / 2, Y, z], [(x + 64) / 2, 58.75, z]]);
        face([[(x + 64) / 2, 58.75, z], [(x + 64) / 2, Y, z], [64, Y, z], [64, 56.75, z]]);
      } else if (inside)
        face([[x, y, z], [x, Y, z], [end(d), Y, z], [end(d), y, z]]);
    } else {
      face(
        [[start(d), y, z], [start(D), Y, Z], [end(D), Y, Z], [end(d), y, z]],
        kind
      );
    }
  }
  if (!outside)
    face([[0, 64, 64], [0, 48, 64], [width, 48, 64], [width, 64, 64]]);
  if (style === 'georgian' && !outside) {
    const count = inside ? 7 : width / 8;
    for (let j = 0; j < count; j++) modillion(face, j * 8 + 4);
  }
}

// Eight teeth on the same pitch as the wall layer increment. Their sloping
// heels run into the bed, with a small chamfer beneath each projecting nose.
function modillion(face, centre) {
  const to = centre + 2.125,
    from = centre - 2.125;
  const section = [[52.5, 3.5], [54, 6.75], [54.375, 7.125], [56, 7.125]];
  for (let i = 1; i < section.length; i++) {
    const [y, d] = section[i - 1],
      [Y, D] = section[i];
    face([[from, y, 64 - d], [from, Y, 64 - D], [to, Y, 64 - D], [to, y, 64 - d]]);
  }
  for (const x of [from, to]) {
    const cheek = [[x, 52.5, 60.5], [x, 54.375, 60.5], [x, 54.375, 56.875], [x, 54, 57.25]];
    const tip = [[x, 54.375, 60.5], [x, 56, 60.5], [x, 56, 56.875], [x, 54.375, 56.875]];
    face(x === from ? cheek : cheek.reverse());
    face(x === from ? tip : tip.reverse());
  }
}

// Fill the lancet around a diamond of the other timber. All four inlay
// edges belong to the cut itself so a grazing view cannot reveal a gap.
function lozenge(face, c, bed) {
  const mirror = (p) => [2 * c - p[0], p[1], p[2]];
  const z = bed[0][2];
  const inlay = [[c, bed[0][1], z], [c, 53.25, z], [c - 0.875, 55, z], [c, 56.75, z]];
  for (let i = 1; i < bed.length; i++) {
    const strip = [bed[i - 1], bed[i], inlay[i], inlay[i - 1]];
    face(strip);
    face(strip.map(mirror).reverse());
  }
  face([inlay[2], inlay[3], mirror(inlay[2]), inlay[1]], 1);
}

// Mill a blind lancet through the frieze. A smaller, similar arch behind
// the chamfer keeps all the angled facets planar, even at the pointed head.
function lancet(face, x) {
  const c = x + 4;
  const z = 57.25;
  const rim = [[x + 0.625, 51.5, z], [x + 0.625, 53.75, z], [x + 1.625, 56.875, z], [c, 58.875, z]];
  const bed = rim.map(([u, v]) => [c + (u - c) * 0.75, 55 + (v - 55) * 0.75, 59.125]);
  const other = (p) => [2 * c - p[0], p[1], p[2]];
  function pair(points) {
    face(points);
    face(points.map(other).reverse());
  }
  pair([[x, 51.5, z], [x, 59.5, z], [rim[0][0], 59.5, z], rim[0]]);
  for (let i = 1; i < rim.length; i++) {
    const a = rim[i - 1],
      b = rim[i];
    if (i > 1) pair([a, [a[0], 59.5, z], [b[0], 59.5, z], b]);
    pair([a, b, bed[i], bed[i - 1]]);
  }
  face([rim[0], bed[0], other(bed[0]), other(rim[0])]);
  lozenge(face, c, bed);
}

function caps(style) {
  const section = profiles[style];
  const left = group(style + '/left'),
    right = group(style + '/right');
  for (let i = 1; i < section.length; i++) {
    const [y, d] = section[i - 1],
      [Y, D] = section[i];
    if (Y === y) continue;
    const pts = [[0, y, 64], [0, Y, 64], [0, Y, 64 - D], [0, y, 64 - d]];
    left(pts);
    right(pts.map(([, v, z]) => [64, v, z]).reverse());
  }
}

// The fitter scales the tongue into the recesses of the wall carving.
// Flat walls need none of these faces.
function keys() {
  for (const width of [64, 8]) {
    const add = group(width === 64 ? 'key' : 'key_extension');
    add([[0, 48, 64], [width, 48, 64], [width, 48, 73], [0, 48, 73]]);
    add([[0, 64, 64], [0, 64, 73], [width, 64, 73], [width, 64, 64]]);
  }
  group('key_left')([[0, 48, 73], [0, 64, 73], [0, 64, 64], [0, 48, 64]]);
  group('key_right')([[64, 48, 64], [64, 64, 64], [64, 64, 73], [64, 48, 73]]);
}

for (const style of Object.keys(profiles)) {
  for (const part of ['straight', 'inner', 'outer', 'extension']) moulding(style, part);
  caps(style);
}
keys();

// Validate after the mitres and all ornament have been assembled. The
// OIK1 writer quantises positions, so use exact multiples here. Both
// triangle diagonals of a face must give the same outward normal.
const dot = (a, b) => a.reduce((sum, v, i) => sum + v * b[i], 0);
const cross = ([a, b, c], [x, y, z]) => [b * z - c * y, c * x - a * z, a * y - b * x];
for (const [name, faces] of groups) {
  for (const { pts } of faces) {
    const edges = pts.map((point, i) => {
      assert.ok(
        point.every((v) => Number.isInteger(256 * v)),
        name
      );
      const [x, y, z] = point;
      assert.ok(x >= 0 && x <= 64 && y >= 48 && y <= 64 && z <= (name.startsWith('key') ? 73 : 64), name);
      assert.ok(z >= 52 || (name.endsWith('/inner') && x >= 52), name);
      return point.map((n, axis) => pts[(i + 1) % 4][axis] - n);
    });
    const normal = cross(edges[0], edges[1]);
    assert.equal(dot(normal, edges[2]), 0, name);
    assert.ok(
      edges.every((v, i) => dot(normal, cross(v, edges[(i + 1) % 4])) > 0),
      name
    );
  }
}
write(
  path.join(assets, 'cornices'),
  groups,
  (q) => ({
    kind: q.kind,
    uv: [[0, 0], [0, 0], [0, 0], [0, 0]],
  }),
  9
);

// Vanilla inventory and fallback. These compact silhouettes keep the
// steps, the eight teeth or the contrasting diamonds on the Gothic rail.
function fallback(style) {
  const boxes = [];
  function box(x, y, d, X, Y, D, material = 'wood', angle = 0) {
    const element = { from: [x / 4, y / 4, 16 - D / 4], to: [X / 4, Y / 4, 16 - d / 4] };
    if (angle) element.rotation = { origin: [(x + X) / 8, (y + Y) / 8, 16 - (d + D) / 8], axis: 'z', angle };
    const visible = ['north', 'west', 'east', 'down', 'up'];
    if (!d) visible.push('south');
    element.faces = Object.fromEntries(visible.map((side) => [side, { texture: '#' + material }]));
    boxes.push(element);
  }
  function rail(y, Y, d, material) {
    box(0, y, 0, 64, Y, d, material);
  }
  if (style === 'modern') {
    for (let i = 0; i < 3; i++) rail(48 + 4 * i, 52 + 4 * i, 3 + 3 * i);
    rail(60, 61.25, 12);
    rail(61.25, 61.875, 12, 'inlay');
    rail(61.875, 64, 12);
  } else if (style === 'georgian') {
    rail(48, 50, 2);
    rail(50, 56, 3.5);
    for (let i = 4; i < 64; i += 8) box(i - 2.125, 52.5, 3.5, i + 2.125, 56, 7.125);
    rail(56, 59, 7.25);
    rail(59, 61, 9);
    rail(61, 62.5, 12);
    rail(62.5, 62.875, 12, 'inlay');
    rail(62.875, 64, 12);
  } else {
    rail(48, 50, 2.25);
    rail(50, 51.75, 7.25);
    rail(51.75, 57.75, 4);
    for (let i = 0; i <= 64; i += 8) {
      box(Math.max(i - 0.875, 0), 51.75, 4, Math.min(i + 0.875, 64), 57.75, 6.75);
      if (i < 64) {
        box(i + 3, 53.875, 4, i + 5, 55.875, 4.25, 'inlay', 45);
        box(i + 1.5, 54.75, 4, i + 2.75, 59.25, 6.5, 'wood', -45);
        box(i + 5.25, 54.75, 4, i + 6.5, 59.25, 6.5, 'wood', 45);
      }
    }
    rail(57.75, 59.5, 6.75);
    rail(59.5, 62, 8.5);
    rail(62, 64, 12);
  }
  return boxes;
}

function json(name, data) {
  const file = path.join(assets, name + '.json');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(data, null, 2) + '\n');
}

for (const style of Object.keys(profiles)) {
  const parent = 'block/cornices/' + style;
  json('models/' + parent, {
    parent: 'minecraft:block/block',
    textures: { particle: '#wood' },
    elements: fallback(style),
  });
  for (const wood of ['oak', 'walnut', 'ebony']) {
    const id = wood + '_' + style + '_cornice';
    const grain = (w) => 'oikos:block/' + w + '/0';
    const textures = { wood: grain(wood), inlay: grain(wood === 'oak' ? 'walnut' : 'oak') };
    json('models/block/' + id, { parent: 'oikos:' + parent, textures });
    const model = 'oikos:block/' + id;
    const variants = {};
    for (const [i, side] of ['north', 'east', 'south', 'west'].entries()) {
      variants['facing=' + side] = { model, y: i * 90 };
    }
    json('blockstates/' + id, { variants });
    json('models/item/' + id, {
      parent: model,
      display: { gui: { rotation: [-18, 205, 0], translation: [2.33, -3.7, 0], scale: [0.92, 0.92, 0.92] } },
    });
  }
}
