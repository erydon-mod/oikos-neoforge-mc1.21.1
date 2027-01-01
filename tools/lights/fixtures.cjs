'use strict';
const path = require('node:path');
const write = require('../mesh-writer.cjs');
const modern = require('./modern.cjs');
const georgian = require('./georgian.cjs');
const gothic = require('./gothic.cjs');
const tableLamp = require('./table.cjs');
const drawSwitch = require('./switches.cjs');
const spotlight = require('./spotlight.cjs');

// 0..4 are reserved for standard FurnitureMeshes materials. Order matches LightFixtureModel.
const materials = [
  'dark',
  'bronze',
  'antique',
  'black',
  'iron',
  'wax',
  'wick',
  'brass',
  'glass',
  'bulb',
  'selenephos',
  'glass_lit',
  'bulb_lit',
  'selenephos_lit',
  'flame',
  'heart',
  'porcelain',
  'oyster',
  'binding',
  'porcelain_lit',
  'oyster_lit',
  'binding_lit',
  'silk_ivory', 'silk_ivory_lit', 'silk_duck_egg', 'silk_duck_egg_lit', 'silk_warm_grey', 'silk_warm_grey_lit',
  'flame1', 'heart1', 'flame2', 'heart2', 'flame3', 'heart3',
  'silver', 'black_gloss', 'white_gloss',
];
const diffusers = new Set(['glass', 'bulb', 'selenephos', 'porcelain', 'oyster', 'binding', 'silk_ivory', 'silk_duck_egg', 'silk_warm_grey']);
const names = {
  picture: 'picture_light',
  desk: 'desk_lamp',
  table: 'table_lamp',
  wall: 'wall_sconce',
  flush: 'flush_ceiling_light',
  spot: 'spotlight',
  pendant: 'pendant_light',
};
const groups = new Map();
// Three sixteenths from the soffit to the flat field, in model units.
const rise = 12;
// Each shallower coffer raises the rose another eighth. One and two
// layers share a deck height because the single layer has a finer carving.
const higher = [20, 28, 36, 44, 52, 60];
const lift = ([x, y, z]) => [x, y + rise, z];

function addGroup(id, y0, z0) {
  return function group(suffix, faces, lit = false, transform = (p) => p) {
    groups.set(
      id + suffix,
      faces.map(({ kind, pts, pose = 3 }) => {
        // +Z in the study points into the room. Reflect it for a north-facing
        // Minecraft block and restore winding before encoding the triangles.
        const vertices = pts.map(([x, y, z]) => [32 + x, y0 + y, z0 - z]).reverse();
        if (vertices.length === 3) vertices.push(vertices[2]);
        const texel = suffix.startsWith('/large') ? 8 : 4;
        const uv =
          kind === 'selenephos'
            ? vertices.map(([x, y, z]) => [8 + (x - 32) / texel, 8 + (z0 - z) / texel])
            : [
                [1, 1],
                [15, 1],
                [15, 15],
                [1, 15],
              ];
        // Pose 3 is the always-visible inventory silhouette. Keep UVs
        // several texels away from neighbouring cutouts in every frame.
        if (kind.startsWith('flame')) {
          for (const point of uv) {
            point[0] = (pose % 2) * 8 + (point[0] < 8 ? 3 : 5);
            point[1] = (pose >> 1) * 8 + (point[1] < 8 ? 3 : 5);
          }
        }
        const index = materials.indexOf(
          kind + (lit && diffusers.has(kind) ? '_lit' : '')
        );
        if (index < 0 || vertices.length !== 4) throw new Error(id + ': ' + kind);
        return { pts: vertices.map(transform), kind: index + 5, uv };
      })
    );
  };
}

function fitting(style, build, type) {
  const plate = type === 'switch';
  const id = style + '_' + (plate ? 'light_switch' : names[type]);
  const wall = plate || type === 'picture' || type === 'wall';
  const y0 = plate ? 32 : wall ? (type === 'wall' && style !== 'modern' ? 42 : 46) : type === 'desk' || type === 'table' ? 0 : 64;
  const z0 = wall ? 64 : 32;
  const group = addGroup(id, y0, z0);

  // A metal spigot seats the plate in the carved field. Its rear ring is
  // moved to the timber at render time; the face of the lamp stays put.
  if (wall && !plate) {
    const radius = { modern: 2.35, georgian: 4.1, gothic: 2.21 }[style];
    const ring = Array.from({ length: 16 }, (_, i) => {
      const angle = (i * Math.PI) / 8;
      return [radius * Math.cos(angle), radius * Math.sin(angle)];
    });
    group(
      '/spigot',
      ring.map((p, i) => {
        const q = ring[(i + 1) % ring.length];
        return {
          kind: style === 'gothic' ? 'iron' : 'antique',
          pts: [
            [...p, -1],
            [...q, -1],
            [...q, 0.1],
            [...p, 0.1],
          ],
        };
      })
    );
  }

  if (plate) return drawSwitch(style, id, group);

  // Share fittings between lit/unlit states and, for the urn, all silk colours.
  const profiles = type === 'spot' ? [''] : type === 'table' && style === 'modern'
    ? ['', '/round', '/large', '/large/round'] : ['', '/large'];
  if (style === 'gothic' && type === 'desk') profiles.push('/grand');
  for (const prefix of profiles) {
    const large = prefix.startsWith('/large');
    const body = [],
      shades = [],
      flames = [];
    // Share shades, candles, bowls and rims. Only the suspension above
    // them changes length when a rose moves into a coffer.
    const stays = type === 'pendant' ? [] : null;
    for (const face of build(type, 'body', false, large, { stays, round: prefix.endsWith('/round'),
      grand: prefix === '/grand' })) {
      if (face.kind === 'flame' || face.kind === 'heart') flames.push(face);
      else if (diffusers.has(face.kind)) shades.push(face);
      else body.push(face);
    }
    group(prefix, body);
    if (flames.length) {
      // Only the tiny flame meshes vary. Stagger adjacent candles around a
      // wheel, and choose the starting phase from the placed block position.
      group(prefix + '/off', []);
      for (let i = 0; i < 4; ++i) {
        group(prefix + '/on' + (i || ''), flames.map(({pts, kind, phase, pose}) => ({
          pts, pose, kind: kind + (((phase+i) & 3) || '')
        })));
      }
    } else {
      group(prefix + '/off', shades);
      group(prefix + '/on', shades, true);
      if (style === 'gothic' && type === 'table') {
        for (const colour of ['duck_egg', 'warm_grey']) {
          const cloth = shades.map(f => f.kind === 'silk_ivory' ? {...f, kind: 'silk_'+colour} : f);
          group(prefix + '/' + colour + '/off', cloth);
          group(prefix + '/' + colour + '/on', cloth, true);
        }
      }
    }
    if (stays) {
      group(prefix + '/stays', stays);
      const longer = [];
      build(type, 'body', false, large, { rise, stays: longer });
      group(prefix + '/raised_stays', longer);
      for (const h of higher) {
        const extended = [];
        build(type, 'body', false, large, { rise: h, stays: extended });
        group(prefix + '/raised_stays_' + h, extended);
      }
    } else if (type === 'flush' && !large) {
      group('/raised', body, false, lift);
      group('/raised/off', shades, false, lift);
      group('/raised/on', shades, true, lift);
    }
  }

  // A lighter mesh for the item, with fewer radial segments and simpler
  // chains. Fit even the 112-texel crossbar inside the inventory frame.
  const icon = build(type, 'body', true);
  if (type === 'pendant') icon.push(...build(type, 'canopy', true));
  const min = [Infinity, Infinity, Infinity],
    max = min.map(() => -Infinity);
  for (const { pts } of icon)
    for (const p of pts)
      p.forEach((v, i) => {
        min[i] = Math.min(min[i], v);
        max[i] = Math.max(max[i], v);
      });
  const centre = min.map((v, i) => (v + max[i]) / 2);
  const scale = 57.6 / Math.max(...max.map((v, i) => v - min[i]));
  group('/icon', icon, true, ([x, y, z]) => [
    32 + (x - 32 - centre[0]) * scale,
    32 + (y - y0 - centre[1]) * scale,
    32 + (z - z0 + centre[2]) * scale,
  ]);

  if (type === 'pendant') {
    group('/canopy', build(type, 'canopy'));
    group('/raised_canopy', build(type, 'canopy', false, false, { rise }), false, lift);
    group('/bottom', build(type, 'bottom'));
    for (const part of ['top', 'rod']) {
      const first = part === 'rod' ? 0 : style === 'gothic' ? 2 : 1;
      const metal = style === 'gothic' ? 'iron' : 'bronze';
      if (part === 'top') {
        for (const h of [rise, ...higher]) {
          group(
            h === rise ? '/raised_top' : '/raised_top_' + h,
            style === 'modern'
              ? build(type, part, false, false, { rise: h })
              : gothic('chain', { first: first - h / 4, metal })
          );
        }
      }
      group(
        '/' + part,
        style === 'modern'
          ? build(type, part)
          : gothic('chain', { first, metal })
      );
    }
  }
}

for (const type of ['picture', 'desk', 'wall', 'flush', 'pendant']) fitting('modern', modern, type);
for (const type of ['desk', 'wall', 'flush', 'pendant']) fitting('georgian', georgian, type);
for (const type of ['desk', 'wall', 'pendant']) fitting('gothic', gothic, type);

// A pleated silk shade over the fluted, turned brass urn.
fitting('gothic', (_, part, icon, large) => georgian('urn', part, icon, large), 'table');
for (const style of ['georgian', 'modern']) {
  fitting(style, (_, part, icon, large, {round} = {}) => tableLamp(style, icon, round, large), 'table');
}
for (const style of ['georgian', 'gothic', 'modern']) fitting(style, null, 'switch');
addGroup('spotlight', 64, 32)('/back', spotlight.back());
for (const rim of ['brass', 'silver', 'black', 'white']) {
  fitting(rim, (_, part, icon) => spotlight(rim, icon), 'spot');
}

// The sixteen-light wheel and its drip trays span just over two blocks.
// Extended stays reach almost a block above the owning cell.
write(path.join(__dirname, '../../src/main/resources/assets/oikos/fixtures'), groups, (quad) => quad, 60);
