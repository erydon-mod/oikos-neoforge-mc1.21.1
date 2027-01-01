'use strict';
// A stemware service and the sideboard below it. Radii describe ground profiles,
// including the returns inside each open lip. No highlight textures are used.
module.exports = function glassware(box) {
  const clear = 'glassware',
    green = 'jade',
    gold = 'brass';
  function lathe(x, y, z, r, parts, sides = 16, rotation = 0) {
    for (const [h, R, m = clear, flute = 1, n = sides, cap = false] of parts) {
      let d = 2 * Math.max(r, R);
      box(x - d / 2, y, z - d / 2, d, h, d, m, { turn: [r, R, r, R, n], caps: cap, flute, rot: [0, rotation, 0] });
      y += h;
      r = R;
    }
  }
  function foot(x, z, y, height, tint) {
    lathe(x, y, z, 3.82, [
      [0.32, 3.9],
      [0.44, 3.35],
      [0.36, 1.64],
      [0.66, 0.72],
      [0.8, 0.5],
      [height, 0.5],
      [0.73, 1.23, tint],
      [0.61, 1.39, tint],
      [0.6, 0.9, tint],
      [0.6, 1.15],
    ]);
  }
  // Two matching pairs. Lighter coupes and taller tulip bowls share a cut stem.
  for (let [i, x] of [7.62, 19.13, 34.87, 46.38].entries()) {
    const tall = i === 0 || i === 3,
      z = tall ? 13.4 : 10.35;
    const shaft = tall ? 5.05 : 4.05;
    foot(x, z, 28, shaft, green);
    const y = 28 + 5.12 + shaft;
    const tint = tall ? clear : green;
    if (tall) {
      lathe(x, y, z, 1.15, [
        [0.84, 2.86],
        [1.82, 4.4],
        [2.13, 5.21],
        [2.78, 5.31],
        [3.69, 4.59],
        [0.29, 4.72],
        [0.23, 4.66, gold],
        [0.12, 4.36],
      ]);
      lathe(x, y + 10.48, z, 4.18, [[1.42, 4.36]]);
    } else {
      lathe(x, y, z, 1.15, [
        [1.2, 3.54, tint],
        [1.77, 4.99, tint],
        [1.78, 5.54, tint],
        [2.28, 5.61, tint],
        [0.28, 5.76, tint],
        [0.25, 5.73, gold],
        [0.14, 5.41, tint],
      ]);
      lathe(x, y + 6.2, z, 5.3, [[1.5, 5.41, tint]]);
    }
  }
  // Wide fluted crystal decanter, faceted lozenge stopper and metal collar.
  function decanter(x, z, Y, size, tint) {
    const P = [
      [0.5, 5.05],
      [0.56, 5.78],
      [0.42, 5.43],
      [1.13, 6.26, tint, 0.94],
      [7.13, 6.26, tint, 0.94],
      [1.33, 5.65, tint, 0.94],
      [1.65, 2.4, tint],
      [0.66, 1.66],
      [1.9, 1.56],
      [0.41, 1.93, gold],
      [0.7, 1.93],
      [0.44, 2.29],
      [0.42, 2.29, gold],
      [0.23, 1.08],
      [0.8, 1.08],
      [1.66, 2.9, clear, 1, 8],
      [0.64, 2.91, clear, 1, 8],
      [1.7, 1.16, clear, 1, 8, true],
    ];
    lathe(
      x,
      Y,
      z,
      4.56 * size,
      P.map(([h, r, ...opt]) => [h * size, r * size, ...opt]),
      24,
      7.5,
    );
  }
  decanter(8.57, 12, 0, 1.02, green);
  decanter(20.5, 10.2, 0, 0.8, clear);
  // Low tumblers sit on an oval salver with a raised brass gallery.
  function tray(y, h, rx, rz, mat) {
    box(40.88 - rx, y, 10.6 - rz, 2 * rx, h, 2 * rz, mat, { turn: [rx, rx, rz, rz, 20] });
  }
  tray(0, 0.52, 12.94, 8.8, gold);
  tray(0.52, 0.32, 12.5, 8.38, 'wood');
  function tumbler(x, z, scale) {
    let pieces = [
      [0.44, 4.22],
      [0.58, 4.49],
      [0.38, 4.4],
      [0.48, 4.69],
      [5.05, 4.98, clear, 0.947],
      [2.33, 5.08],
      [0.23, 5.19, gold],
      [0.14, 4.88],
    ];
    lathe(
      x,
      0.84,
      z,
      3.83 * scale,
      pieces.map(([h, r, ...opts]) => [h * scale, r * scale, ...opts]),
      24,
    );
    lathe(x, 0.84 + 7.3 * scale, z, 4.8 * scale, [[2.33 * scale, 4.88 * scale]], 24);
  }
  tumbler(35.1, 9.9, 1.025);
  tumbler(46.54, 11.2, 1.045);
};
