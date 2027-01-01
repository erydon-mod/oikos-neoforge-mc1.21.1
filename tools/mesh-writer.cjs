'use strict';
const fs = require('node:fs');
const zlib = require('node:zlib');
const path = require('node:path');
const checkExport = require('./frozen-geometry.cjs');

module.exports = function writeMeshes(directory, groups, material, overhang = 0, floatBoards = false) {
  checkExport(path.basename(path.resolve(directory)).toLowerCase());
  // OIK1 is big-endian. Each named group holds a count followed by quads
  // (one material byte and 4 XYZUV tuples, fixed-point precision 8 and 10).
  const header = Buffer.alloc(6);
  // OIK2 stores XYZ as floats in block units for rotated, projected wood.
  // The reader remains compatible with previously packed models.
  header.write(floatBoards ? 'OIK2' : 'OIK1');
  header.writeUInt16BE(groups.size, 4);
  const parts = [header];
  for (const [name, quads] of groups) {
    const buf = Buffer.alloc(4 + name.length + (floatBoards ? 49 : 41) * quads.length);
    let p = buf.writeUInt16BE(name.length);
    p += buf.write(name, p, 'ascii');
    p = buf.writeUInt16BE(quads.length, p);
    for (const quad of quads) {
      const { kind, uv } = material(quad);
      p = buf.writeUInt8(kind, p);
      for (let i = 0; i < 4; i++) {
        for (const xyz of quad.pts[i]) {
          if (!(xyz >= -overhang && xyz <= 64 + overhang)) throw Error('Outside ' + name + ': ' + quad.pts[i]);
          p = floatBoards ? buf.writeFloatBE(xyz/64, p) : buf.writeInt16BE(Math.round(xyz * 256), p);
        }
        if (floatBoards) {
          if (kind > 1) throw Error('Only projected wood is supported in ' + name);
          continue;
        }
        for (const coord of uv[i]) {
          if (!(coord >= 0 && coord <= 16)) throw Error('Bad UV ' + name + ': ' + uv[i]);
          p = buf.writeUInt16BE(Math.round(coord * 1024), p);
        }
      }
    }
    console.log(name, quads.length, 'quads');
    parts.push(buf);
  }
  const data = Buffer.concat(parts);
  // A changed wall source can move a face without an explicit offset key.
  // Check the emitted floats after rotation, clipping and tile splits.
  if (groups.has('wall/icon')) {
    const digest = require('node:crypto').createHash('sha256').update(data).digest('hex');
    if (digest !== 'eaa35cc8aeb972c0f24a2492e5520717fcc18d2299f41a420ea8271e55a8a5ab') {
      throw Error('Unreviewed Georgian wall geometry (' + digest +
        '). Check the landing halves, inclined joins, board seams and icon before updating the digest.');
    }
  }
  fs.mkdirSync(directory, { recursive: true });
  const compressed = zlib.gzipSync(data, { level: 9 });
  fs.writeFileSync(directory + '/meshes.bin.gz', compressed);
};
