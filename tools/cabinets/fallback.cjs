'use strict';
// Positionless item views and clients without Fabric mesh support can still
// use the cabinet blocks with conventional Java Edition cuboids.
const fs = require('node:fs');
const { texture } = require('./materials.cjs');
const casework = require('./casework.cjs');

module.exports = function fallback(assets) {
  require('../frozen-geometry.cjs')('cabinets');
  const root = assets + '/models/block';
  fs.mkdirSync(root + '/cabinet', { recursive: true });
  function write(key, data) {
    fs.writeFileSync(root + '/' + key + '.json', JSON.stringify(data, null, 2) + '\n');
  }
  for (const style of ['modern', 'gothic', 'georgian', 'glazed']) {
    const elements = [];
    const unit = (t) => Math.round(t * 256) / 1024;
    function box(x, y, z, w, h, d, m, angle) {
      const from = [64 - x - w, y, z].map(unit),
        to = [64 - x, y + h, z + d].map(unit);
      const timber = m === 'wood' || m === 'vertical' || m === 'inlay';
      const faces = {};
      for (const side of ['north', 'south', 'east', 'west', 'up', 'down']) {
        const face = { texture: timber ? (m === 'inlay' ? '#inlay' : '#wood') : '#palette' };
        if (!timber) face.uv = texture(m);
        else if (m === 'vertical' && side !== 'up' && side !== 'down') face.rotation = 90;
        faces[side] = face;
      }
      const element = { from, to, faces };
      if (angle)
        element.rotation = { angle: -angle, axis: 'z', origin: [64 - x - w / 2, y + h / 2, z + d / 2].map(unit) };
      elements.push(element);
    }
    for (const p of casework(style, 'single', true)) {
      // Vanilla item rendering cannot assign the panes their own translucent pass.
      if (p.m === 'glass') continue;
      if (p.turn || p.points || p.rot || p.m === 'inlay' || p.m === 'brass' || p.m.startsWith('#')) continue;
      box(p.x, p.y, p.z, p.w, p.h, p.d, p.m);
    }
    for (const side of [-1, 1]) {
      if (style === 'gothic') {
        // Four 22.5-degree strips approximate the two mitres on each
        // side of the lozenge. Frozen until these points have fitted mitres.
        const cx = 32 + side * 14.2;
        for (const horizontal of [-1, 1]) {
          for (const vertical of [-1, 1]) {
            const x = cx + horizontal * 2.82;
            const y = 33 + vertical * 6.81;
            const slope = horizontal * vertical;
            box(x - 0.56, y - 7.55, 2.15 + slope * 0.03, 1.12, 15.1, 1.34, 'inlay', slope * 22.5);
          }
        }
        box(cx - 1.24, 31.76, 3.29, 2.48, 2.48, 0.14, 'inlay', 45);
        const pull = 32 + side * 2.13;
        box(pull - 1, 43.6, 1.39, 2, 2, 0.66, 'brass', 45);
        box(pull - 0.44, 38.3, 0.56, 0.88, 6.55, 1.18, 'brass');
        box(pull - 0.81, 37.63, 0.21, 1.62, 1.62, 1.58, 'brass', 45);
      } else if (style === 'georgian') {
        const cx = 32 + side * 14.34;
        const cy = 43.3;
        box(cx - 7, 12, 2.7, 14, 31, 2.15, 'vertical');
        for (const s of [-1, 1]) {
          box(cx + s * 7 - 0.5, 12, 1.87, 1, 31, 2.98, 'vertical');
          box(cx + s * 4 - 4, cy + 2.7, 1.86, 8, 1, 2.99, 'wood', -s * 45);
        }
        box(cx - 2, cy + 5, 1.86, 4, 1, 2.99, 'wood');
        box(cx - 7.5, 12, 1.86, 15, 1, 2.99, 'wood');
        for (const angle of [0, 45]) {
          box(cx - 0.47, 24, angle ? 2.43 : 2.5, 1, 8, 0.2, 'inlay', angle);
          box(cx - 4, 27.53, angle ? 2.395 : 2.465, 8, 1, 0.2, 'inlay', angle);
        }
        const knob = 32 + side * 3.35;
        box(knob - 0.8, 44.8, 0.86, 1.6, 3.4, 1.14, 'brass');
        for (const s of [-1, 1]) {
          box(knob + s * 1.8 - 0.42, 41, 0.16, 0.84, 4, 1, 'brass');
          box(knob - 1.8, 43 + s * 1.96 - 0.44, 0.16, 3.6, 0.88, 1, 'brass');
        }
      } else {
        const x = 32 + side * 2.32;
        box(x - 0.57, 42, 0.2, 1.14, 9.5, 1.23, 'brass');
        for (const y of [42, 50.3]) box(x - 0.78, y, 0.36, 1.56, 1.36, 1.64, 'brass');
      }
    }
    if (style === 'glazed') {
      for (const x of [11, 39])
        for (let i = 0; i < 3; i++) {
          box(x, 5 + 3 * i, 12, 14, 2.3, 13, '#f0e8d5');
          box(x - 0.5, 7.3 + 3 * i, 11.5, 15, 0.7, 14, '#274f86');
        }
      for (const x of [10, 38]) {
        box(x, 33, 12, 15, 10, 13, '#f0e8d5');
        box(x, 43, 12, 15, 1, 13, '#274f86');
        box(x + 2, 44, 14, 11, 1.5, 9, '#f0e8d5');
        box(x + 6, 45.5, 17, 3, 2, 3, '#274f86');
      }
    }
    write('cabinet/' + style, {
      parent: 'minecraft:block/block',
      textures: { particle: '#wood', palette: 'oikos:block/cabinet/palette' },
      elements,
    });
    for (const wood of ['walnut', 'oak', 'ebony']) {
      const inlay = wood === 'oak' ? 'walnut' : 'oak';
      write(wood + '_' + style + '_cabinet', {
        parent: 'oikos:block/cabinet/' + style,
        textures: {
          wood: 'oikos:block/' + wood + '/0',
          inlay: 'oikos:block/' + inlay + '/0',
        },
      });
    }
  }
};
