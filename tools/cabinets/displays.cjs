'use strict';

// Keep the arrangement IDs stable. The additional glassware preset is the
// fourth kitchen slot and follows the original nine presets in the file.
const rooms = [require('./kitchen.cjs'), require('./office.cjs'), require('./bedroom.cjs')];
const glassware = require('./glassware.cjs');

function objects(id) {
  const list = [];
  function put(x, y, z, w, h, d, m, properties) {
    const pivot = properties?.pivot;
    list.push({
      x: x + 5,
      y: y + 5,
      z: z + 9,
      w,
      h,
      d,
      m,
      ...properties,
      pivot: pivot ? [pivot[0] + 5, pivot[1] + 5, pivot[2] + 9] : null,
    });
  }
  if (id === 9) glassware(put);
  else rooms[Math.floor(id / 3)](id % 3, put);
  return list;
}

function axis(p) {
  return [p.x + p.w / 2, p.z + p.d / 2, ...(p.rot || [0, 0, 0]), ...(p.rot ? p.pivot || [] : [])]
    .map((x) => Math.round(x * 256))
    .join('/');
}

function profiles(items) {
  const turns = items.filter((p) => p.turn);
  const axes = new Map();
  for (const p of turns) {
    const key = axis(p);
    const group = axes.get(key) || [];
    group.push(p);
    axes.set(key, group);
  }
  for (const group of axes.values()) {
    const max = Math.max(...group.map((o) => Math.max(...o.turn.slice(0, 4))));
    const segments = max >= 6 ? 12 : max >= 2 ? 8 : 6;
    for (const p of group) {
      const [r, t, u, v] = p.turn;
      const above = group.find((o) => p !== o && Math.abs(o.y - p.y - p.h) < 0.001);
      const below = group.find((o) => p !== o && Math.abs(p.y - o.y - o.h) < 0.001);
      p.top = p.caps !== false && (!above || t > above.turn[0] + 0.015 || v > above.turn[2] + 0.015);
      p.bottom = p.caps !== false && (!below || r > below.turn[1] + 0.015 || u > below.turn[3] + 0.015);
    }
    for (const p of group) {
      const n = p.turn[4],
        count = Math.min(n, segments);
      p.turn[4] = count;
      if (p.rim) p.rim = Array.from({ length: count }, (_, i) => p.rim[Math.round((i * n) / count) % n]);
    }
  }
  return items;
}
module.exports = { objects, profiles };
