'use strict';
// Units are sixteenths. The visible ceiling is viewed from negative Y.
// All three timbers share the same templates. Keep the coffer and its removable
// mounting blocks separate so a lighting change doesn't duplicate a ceiling.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '../../src/main/resources/assets/oikos');
const sides = ['north', 'east', 'south', 'west'];
const woods = ['oak', 'walnut', 'ebony'];
const round = (n) => Number(n.toFixed(5));
const write = (key, data) => {
  const file = path.join(root, key + '.json');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(data, null, 2) + '\n');
};

// The dimensions of the recess and the plane of the fascia are common
// to all three designs. Only surfaces visible from the room are drawn.
function model(style, part) {
  const elements = [];
  function box(from, to, directions, material = 'wood', angle = 0, cull = false) {
    const element = { from: from.map(round), to: to.map(round) };
    if (angle) {
      element.rotation = { origin: from.map((n, i) => round((n + to[i]) / 2)), axis: 'y', angle };
    }
    element.faces = Object.fromEntries(
      directions.map((face) => {
        const spec = { texture: '#' + material };
        if (cull) spec.cullface = face;
        return [face, spec];
      })
    );
    elements.push(element);
  }

  // Turn one rail to all four edges, including its visible inward face.
  function rails(x, z, X, Z, y, Y, faces, material, angle) {
    for (let i = 0; i < 4; i++) {
      box(
        [x, y, z],
        [X, Y, Z],
        faces.map((f) => (sides.includes(f) ? sides[(sides.indexOf(f) + i) % 4] : f)),
        material,
        angle
      );
      [x, z, X, Z] = [16 - Z, x, 16 - z, X];
    }
  }

  function ceiling() {
    // Exterior faces of the deck and beams share a single flat plane.
    box([0, 0, 0], [16, 16, 16], ['up', ...sides], 'wood', 0, true);
    let edge = 0,
      depth = 0;
    function step(next, rise, material) {
      // Each underside stops at the start of the adjacent mitre. Split
      // the vertical return off to avoid any faces buried in the corner.
      rails(edge, edge, 16 - next, next, depth, 3, ['down'], material);
      if (rise > depth) rails(edge, edge, 16 - next, next, depth, rise, ['south']);
      edge = next;
      depth = rise;
    }
    if (style === 'modern') {
      step(0.94, 0);
      step(1.06, 0, 'inlay');
      step(1.5, 1.05);
      step(1.92, 2.13);
      step(2.46, 2.78);
      step(2.62, 2.78, 'inlay');
      step(3, 3);
    } else if (style === 'georgian') {
      step(0.28, 0);
      step(0.4, 0, 'inlay');
      step(1.08, 0.21);
      step(1.26, 0.39);
      step(1.42, 0.9);
      step(1.54, 1.79);
      step(2.05, 2.08);
      step(2.18, 2.31);
      step(2.47, 2.76);
      step(2.72, 2.76);
      step(2.83, 2.76, 'inlay');
      step(3, 3);
      // Dentils stop short of the intersecting rail at either end.
      for (let i = 0; i < 14; i++) {
        const x = 8 + (i - 6.5) * 0.875;
        rails(x - 0.235, 1.54, x + 0.235, 2.04, 0.97, 1.79, ['west', 'east', 'south', 'down']);
      }
    } else {
      step(0.23, 0.14);
      step(1.26, 0.29);
      step(1.48, 0.93);
      step(1.71, 1.2);
      step(1.97, 1.98);
      step(2.28, 2.34);
      step(2.49, 2.72);
      step(2.66, 2.72, 'inlay');
      step(3, 3);
      // A procession of alternating oak and walnut lozenges inset in
      // the soffit. At each corner two ribs clip the field diagonally.
      for (let i = 0; i < 9; i++) {
        const x = 8 + (i - 4) * 1.5,
          r = i % 2 ? 0.195 : 0.295;
        rails(x - r, 0.75 - r, x + r, 0.75 + r, 0.045, 0.14, ['down', ...sides], 'inlay', 45);
      }
      for (const [centre, half, d, y, mat] of [
        [2.26, 1.56, 0.18, 0.97, 'wood'],
        [2.7, 1.65, 0.09, 1.37, 'inlay'],
        [2.98, 1.71, 0.2, 1.55, 'wood'],
      ]) {
        rails(centre - half, centre - d, centre + half, centre + d, y, 3, ['down', 'north', 'south'], mat, 45);
      }
    }
    assert.equal(depth, 3);
    assert.equal(edge, 3);
    box([edge, 3, edge], [16 - edge, 16, 16 - edge], ['down']);
  }

  // A lathed mounting boss in short, cut courses. Matching offsets on
  // the two axes give a symmetrical stepped circle. Every outside return
  // is drawn exactly once. The upper end meets the underside of the deck.
  function boss(flush) {
    const radius = flush ? 4.5 : 2.25;
    const runs = style === 'gothic' ? [0.55, 0.77, 1] : [0.46, 0.72, 0.89, 1];
    function course(y, Y, r) {
      const edges = runs.map((v) => r * v);
      const strips = [0, ...edges];
      for (let i = 0; i < edges.length; i++) {
        const w = edges.at(-1 - i);
        const z = strips[i],
          Z = strips[i + 1];
        const faces = y === 0 ? ['west', 'east', 'down', 'up'] : ['west', 'east', 'down'];
        if (!i) box([8 - w, y, 8 - Z], [8 + w, Y, 8 + Z], faces);
        else {
          box([8 - w, y, 8 + z], [8 + w, Y, 8 + Z], faces);
          box([8 - w, y, 8 - Z], [8 + w, Y, 8 - z], faces);
        }
        // Side walls parallel to X. Reuse the same steps turned 90°.
        const ends = ['north', 'south'];
        if (!i) box([8 - Z, y, 8 - w], [8 + Z, Y, 8 + w], ends);
        else {
          box([8 + z, y, 8 - w], [8 + Z, Y, 8 + w], ends);
          box([8 - Z, y, 8 - w], [8 - z, Y, 8 + w], ends);
        }
      }
    }
    // A true octagonal shaft between the circular caps. Each corner
    // facet just meets its neighbours at a 22.5 degree mitre.
    function shaft(y, Y, material) {
      const r = radius * (style === 'modern' ? 0.92 : 0.86);
      const w = r * Math.tan(Math.PI / 8);
      rails(8 - w, 8 - r, 8 + w, 8, y, Y, ['north'], material);
      const c = 8 - (r - 0.1) / Math.SQRT2;
      rails(c - w, c - 0.1, c + w, c + 0.1, y, Y, ['north'], material, 45);
    }
    course(0, 0.51, radius);
    if (style === 'modern') shaft(0.51, 2.7);
    else {
      shaft(0.51, 0.74, 'inlay');
      shaft(0.74, 2.57);
    }
    course(style === 'modern' ? 2.7 : 2.57, 3, radius + (flush ? 0.25 : 0.5));
  }

  if (part === '') ceiling();
  else boss(part === '_flush');
  return elements;
}

// Check the empty field against the square envelope of the widest lamp boss.
// Diagonal ribs need their own axes as well as the two sides of the field.
function outsideField({ from, to, rotation }) {
  const u = (to[0] - from[0]) / 2,
    v = (to[2] - from[2]) / 2;
  const x = from[0] + u - 8,
    z = from[2] + v - 8;
  const half = 4.75;
  if (!rotation) return Math.abs(x) >= half + u || Math.abs(z) >= half + v;
  const reach = half + (u + v) / Math.SQRT2;
  return (
    Math.abs(x) >= reach ||
    Math.abs(z) >= reach ||
    Math.abs(x - z) >= 2 * half + Math.SQRT2 * u ||
    Math.abs(x + z) >= 2 * half + Math.SQRT2 * v
  );
}

function checkFit(elements, part) {
  if (!part) {
    // The single culled shell has no underside and does not intrude into the field.
    const rails = elements.filter((e) => !e.faces.up && e.from[1] < 3);
    assert.ok(rails.every(outsideField));
    return;
  }
  const contact = elements.filter((e) => e.faces.down && e.from[1] === 0);
  const width = part === '_flush' ? 9 : 4.5;
  for (const axis of [0, 2]) {
    assert.equal(Math.min(...contact.map((e) => e.from[axis])), 8 - width / 2);
    assert.equal(Math.max(...contact.map((e) => e.to[axis])), 8 + width / 2);
  }
  assert.equal(Math.max(...elements.map((e) => e.to[1])), 3);
}

for (const style of ['modern', 'georgian', 'gothic']) {
  for (const part of ['', '_flush', '_pendant']) {
    const elements = model(style, part);
    checkFit(elements, part);
    let faces = 0;
    for (const { from, to, rotation, faces: surface } of elements) {
      faces += Object.keys(surface).length;
      assert.ok(from.every((n, i) => n >= 0 && n < to[i] && to[i] <= 16));
      if (part) assert.ok(to[1] <= 3);
      if (rotation) {
        assert.equal(rotation.angle, 45);
        const half = (to[0] - from[0] + (to[2] - from[2])) / Math.sqrt(8);
        for (const i of [0, 2]) assert.ok(rotation.origin[i] >= half && rotation.origin[i] <= 16 - half);
      }
    }
    const template = 'block/coffers/' + style + part;
    write('models/' + template, { parent: 'minecraft:block/block', textures: { particle: '#wood' }, elements });
    console.log(style + part, faces, 'quads');
    for (const wood of woods) {
      const id = wood + '_' + style + '_coffered_ceiling';
      const grain = (w) => 'oikos:block/' + w + '/0';
      const textures = { wood: grain(wood), inlay: grain(wood === 'oak' ? 'walnut' : 'oak') };
      write('models/block/' + id + part, { parent: 'oikos:' + template, textures });
      if (!part) {
        const parent = 'oikos:block/' + id;
        write('blockstates/' + id, { variants: { '': { model: parent } } });
        write('models/item/' + id, {
          parent,
          display: { gui: { rotation: [-67, 24, 0], translation: [0, 0, 0], scale: [0.615, 0.615, 0.615] } },
        });
      }
    }
  }
}
