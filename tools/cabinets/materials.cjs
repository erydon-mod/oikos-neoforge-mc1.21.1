'use strict';
const fs = require('node:fs');
const zlib = require('node:zlib');

// LabPBR swatches. Brass follows tools/materials.py, and the clear pane
// uses Erydon glazing_crystal's tint. Minecraft 1.20.1 discards moving
// translucent entity pixels below 0.1 alpha, so use the minimum 26/255
// for both poses to keep the panes consistent through the swing.
const swatches = {
  brass: ['#e5a01d', 255, 255, 255],
  copper: ['#b06742', 255, 172, 255],
  silver: ['#b7bcbb', 255, 167, 255],
  mirror: ['#dddfdd', 255, 243, 255],
  glass: ['#a0bed2', 26, 255, 0],
  glassware: ['#a0bed2', 85, 245, 10],
  jade: ['#63a99a', 123, 245, 10],
};
const cells = Object.keys(swatches);
function texture(m) {
  let i = cells.indexOf(m);
  if (i < 0) {
    if (!/^#[\da-f]{6}$/i.test(m) || cells.length >= 64) throw Error('Unrecognised material or full palette: ' + m);
    i = cells.push(m) - 1;
  }
  // A full mip level 4 texel per colour. Stay clear of the swatch borders.
  const u = (i % 8) * 2 + 0.625,
    v = Math.floor(i / 8) * 2 + 0.625;
  return [u, v, u + 0.75, v + 0.75];
}

function uv({ pts, unit, m }) {
  // The inventory still uses the palette. Give terrain fittings a separate
  // sprite so ERYDON's bronze profile cannot pick up the silver or copper.
  if (m === 'brass') return {kind: 4, uv: [[2,2],[14,2],[14,14],[2,14]]};
  if (m !== 'wood' && m !== 'vertical' && m !== 'inlay') {
    const [x, y, u, v] = texture(m);
    return {
      kind: (swatches[m]?.[1] ?? 255) < 255 ? 3 : 2,
      uv: [
        [x, y],
        [u, y],
        [u, v],
        [x, v],
      ],
    };
  }
  const axes = unit.map(Math.abs);
  const axis = axes.indexOf(Math.max(...axes));
  const vertical = axis !== 1 && m === 'vertical';
  const scale = (t) => 0.015625 + t * (15.96875 / 64);
  const uv = pts.map(([x, y, z]) => {
    const u = axis === 0 ? z : x,
      v = axis === 1 ? z : 64 - y;
    return (vertical ? [v, u] : [u, v]).map(scale);
  });
  return { kind: m === 'inlay' ? 1 : 0, uv };
}

// Keep the palette generator dependency free. Every PNG is an RGBA image
// consisting of 8x8 swatches, each exactly one 16x16 mip-aligned square.
function chunk(name, data) {
  const buf = Buffer.alloc(data.length + 12);
  buf.writeUInt32BE(data.length);
  buf.write(name, 4, 4, 'ascii');
  data.copy(buf, 8);
  let crc = -1;
  for (const byte of buf.subarray(4, -4)) {
    crc ^= byte;
    for (let k = 0; k < 8; k++) crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0);
  }
  buf.writeUInt32BE(~crc >>> 0, buf.length - 4);
  return buf;
}
function save(dir) {
  fs.mkdirSync(dir, { recursive: true });
  const header = Buffer.from([0, 0, 0, 128, 0, 0, 0, 128, 8, 6, 0, 0, 0]);
  const maps = cells.map((m) => {
    const [hex, a, r, g] = swatches[m] || [m, 255, 73, 9];
    return [
      [...Buffer.from(hex.slice(1), 'hex'), a],
      [128, 128, 255, 255],
      [r, g, 0, 255],
    ];
  });
  for (const [n, suffix] of ['', '_n', '_s'].entries()) {
    const pixels = Buffer.alloc(128 * 513);
    for (let y = 0; y < 128; y++)
      for (let x = 0; x < 128; x++) {
        const cell = maps[(x >> 4) + 8 * (y >> 4)] || maps[0];
        pixels.set(cell[n], y * 513 + 1 + x * 4);
      }
    fs.writeFileSync(
      dir + '/palette' + suffix + '.png',
      Buffer.concat([
        Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
        chunk('IHDR', header),
        chunk('IDAT', zlib.deflateSync(pixels, { level: 9 })),
        chunk('IEND', Buffer.alloc(0)),
      ]),
    );
  }
}
module.exports = { uv, save, texture };
