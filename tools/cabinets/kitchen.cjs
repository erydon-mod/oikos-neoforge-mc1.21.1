'use strict';

// Two shelf surfaces at y=0 and y=28. Each change in profile is part of the
// ceramic or metal body. Fine bands use the same polygons as the vessel.
module.exports = function kitchen(variant, box) {
  const ivory = '#eee1c4',
    china = '#f0e8d5',
    blue = '#274f86',
    indigo = '#193d70';
  const brass = 'brass',
    tin = 'silver',
    copper = 'copper',
    iron = '#383635';
  const oak = 'wood',
    cork = '#b87e46',
    sage = '#49633e',
    red = '#94372b';
  const block = (x, y, z, w, h, d, m, opts) => box(x - w / 2, y, z - d / 2, w, h, d, m, opts);
  const deg = 180 / Math.PI;
  function lathe(x, y, z, base, sections, n = 16) {
    for (const [h, top, m] of sections) {
      const d = 2 * Math.max(base, top);
      block(x, y, z, d, h, d, m, { turn: [base, top, base, top, n] });
      y += h;
      base = top;
    }
  }
  // A segment follows its end points. Mild joint overlap closes the mitres.
  function stem(x, y, x2, y2, z, r, r2, m, round = true) {
    const h = Math.hypot(x2 - x, y2 - y) + 0.11,
      d = 2 * Math.max(r, r2);
    const opts = { rot: [0, 0, Math.atan2(x - x2, y2 - y) * deg] };
    if (round) opts.turn = [r, r2, r, r2, 8];
    block((x + x2) / 2, (y + y2 - h) / 2, z, d, h, d, m, opts);
  }
  function path(z, r, m, pts, round = true) {
    for (let i = 1; i < pts.length; i++) stem(...pts[i - 1], ...pts[i], z, r, r, m, round);
  }
  function ear(x, y, z, s, w, h, r, m) {
    path(
      z,
      r,
      m,
      [
        [0, 0],
        [0.51, 0.07],
        [0.88, 0.31],
        [1, 0.65],
        [0.89, 0.88],
        [0.62, 1],
        [-0.03, 0.93],
      ].map(([u, v]) => [x + s * u * w, y + h * v]),
    );
  }
  function spout(x, y, z, m, edge) {
    stem(x, y, x + 3.3, y + 2.3, z, 2.38, 1.82, m);
    stem(x + 3.1, y + 2, x + 5.4, y + 7.1, z, 1.87, 1.22, m);
    stem(x + 5.2, y + 6.8, x + 6.82, y + 8.12, z, 1.24, 1.54, m);
    stem(x + 6.76, y + 8.06, x + 7.19, y + 8.48, z, 1.62, 1.69, edge);
  }
  // Four narrow petal inserts with a porcelain centre.
  function rosette(x, y, z, m) {
    for (let k = 0; k < 4; k++) {
      const a = (k * Math.PI) / 2;
      block(x + 1.03 * Math.sin(a), y + 1.03 * Math.cos(a) - 0.51, z, 1.02, 1.02, 0.51, m, { rot: [0, 0, 45] });
    }
    block(x, y - 0.28, z, 0.56, 0.56, 0.48, m);
  }
  if (variant === 0) {
    // Blue willow teapot. The shoulder swells gently above a tall foot.
    lathe(13.25, 28, 12, 4.85, [
      [0.85, 5, indigo],
      [0.47, 4.64, china],
      [2.5, 7.2, china],
      [2.1, 8.17, china],
      [3.46, 8.17, china],
      [1.85, 7.66, china],
      [0.85, 7.19, blue],
      [2.24, 5.22, china],
      [0.42, 5.52, indigo],
      [0.58, 5.55, blue],
      [0.27, 5.3, china],
      [1.54, 2.2, china],
      [0.4, 1.15, blue],
      [0.78, 0.81, indigo],
      [1.13, 1.7, blue],
      [0.64, 1.37, indigo],
    ]);
    ear(6.8, 33.5, 12, -1, 5.1, 8.4, 0.79, blue);
    spout(20.12, 34.2, 12, china, blue);
    rosette(13.25, 34.65, 3.92, indigo);
    for (const s of [-1, 1]) {
      block(13.25 + s * 3.08, 34.28, 4.36, 1.03, 1.03, 0.54, blue, { rot: [0, -22.5 * s, 45] });
    }
    // Opposed handles allow two saucer-and-cup sets to stack neatly.
    for (let i = 0; i < 2; i++) {
      const x = 40,
        y = 28 + 10 * i,
        s = i === 0 ? 1 : -1;
      lathe(x, y, 11, 5.92, [
        [0.49, 6.33, china],
        [1.05, 9.21, china],
        [0.46, 9.26, blue],
        [0.71, 3.49, china],
        [1.1, 4.96, china],
        [1.92, 6.2, china],
        [3.42, 6.89, china],
        [0.58, 7.05, blue],
        [0.24, 6.88, indigo],
      ]);
      lathe(x, y + 9.97, 11, 6.18, [[0.03, 6.18, china]]);
      ear(x + s * 5.65, y + 5.02, 11, s, 4.12, 3.88, 0.58, blue);
      rosette(x, y + 7.33, 4.54, blue);
    }
    for (let i = 0; i < 4; i++) {
      lathe(13.5 + (i % 2) * 0.35, i * 2.7, 12, 6.87, [
        [0.64, 6.87, china],
        [0.42, 8.9, china],
        [1.03, 10.55, china],
        [0.61, 10.55, blue],
      ]);
    }
    lathe(13.5, 10.8, 12, 5.22, [
      [0.8, 5.56, blue],
      [1.25, 6.66, china],
      [2.06, 8.76, china],
      [3.1, 9.57, china],
      [1, 9.97, china],
      [0.36, 10, indigo],
      [0.55, 10.01, blue],
    ]);
    lathe(13.5, 19.92, 12, 9.23, [[0.04, 9.23, china]]);
    rosette(13.5, 17.3, 2.6, blue);
    for (const s of [-1, 1]) {
      block(13.5 + s * 3.6, 16.78, 3.24, 1.5, 1.5, 0.55, blue, { rot: [0, -22.5 * s, 45] });
    }
    // Tilt the whole porcelain charger, including its willow landscape, back
    // against the easel. Local offsets are measured from the plate centre.
    const cx = 39.55,
      cy = 11.55,
      cz = 8.1,
      pivot = [cx, cy, cz];
    function plate(r, front, depth, m) {
      block(cx, cy + front, cz, 2 * r, depth, 2 * r, m, { turn: [r, r, r, r, 16], pivot, rot: [98, 0, 0] });
    }
    block(cx, 0, 8.4, 15, 1, 9, oak);
    stem(cx, 1, cx, 13, 10.3, 1, 1, oak, false);
    plate(10.61, -0.65, 1.3, indigo);
    plate(9.89, -0.94, 0.29, china);
    plate(8.69, -1.13, 0.19, blue);
    plate(7.82, -1.32, 0.19, china);
    for (const dx of [-5.6, 5.6]) block(cx + dx, 1, 5.1, 1.4, 2.65, 2.2, oak, { rot: [8, 0, 0] });
    function mark(x, y, w, h, a = 0, m = blue) {
      const t = 8 / deg;
      // Aligned strokes are fitted to the sloping plate face.
      const yy = cy + y * Math.cos(t) + 1.42 * Math.sin(t),
        zz = cz + y * Math.sin(t) - 1.42 * Math.cos(t);
      if (!a) block(cx + x, yy - h / 2, zz, w, h, 0.24, m, { rot: [8, 0, 0] });
      else block(cx + x, yy - h / 2, zz, w, h, 0.31, m, { rot: [8, 0, a] });
    }
    mark(0, -4.83, 8, 0.49);
    mark(-1.1, -3.82, 6.7, 0.51);
    mark(-1.1, -0.48, 0.84, 6, -10, indigo);
    mark(-0.44, 1.87, 0.55, 3.8, -43, indigo);
    mark(0, 3.42, 7.23, 0.84);
    mark(0.2, 4.27, 4.42, 0.86);
    for (const [x, h] of [
      [-3.34, 2.89],
      [-2.38, 2.13],
      [2.21, 2.5],
      [3.34, 3.68],
    ])
      mark(x, 3 - h / 2, 0.45, h);
    mark(3.62, -2.91, 2.62, 0.5);
    mark(4.66, -1.95, 1.52, 0.39);
    return;
  }
  if (variant === 1) {
    // Preserves in fluted fabric covers, tied just below the neck.
    function jam(x, h, m, cloth) {
      lathe(x, 28, 9, 4.3, [
        [0.83, 5, m],
        [h - 6, 5, m],
        [1.18, 4.31, m],
        [0.55, 4.31, m],
        [0.32, 5.47, cloth],
        [1.46, 4.38, cloth],
        [0.65, 4.55, red],
        [1.01, 4.56, cloth],
      ]);
      block(x, 30, 4.04, 5.07, 4.6, 0.75, ivory);
      block(x, 31, 3.63, 2, 1.67, 0.26, m, { rot: [0, 0, 12] });
      block(x + 0.54, 32.78, 3.68, 1.07, 0.45, 0.25, sage, { rot: [0, 0, 30] });
      for (const s of [-1, 1])
        stem(x + s * 0.15, 28 + h - 1.37, x + s * 1.34, 28 + h - 3.23, 4.19, 0.21, 0.22, red);
    }
    jam(8, 14, '#742837', '#ebc7a0');
    jam(20, 16, '#bb5a22', ivory);
    function bottle(x, h, m) {
      lathe(x, 28, 9, 3.8, [
        [0.79, 4.51, m],
        [h - 10.79, 4.51, m],
        [1.55, 3.85, m],
        [1.56, 1.93, m],
        [0.81, 1.56, m],
        [3.03, 1.56, m],
        [0.35, 1.92, m],
        [0.94, 1.92, m],
        [0.01, 1.13, m],
        [1.75, 1.32, cork],
      ]);
      block(x, 31, 4.57, 4.33, 5.8, 0.6, ivory);
      block(x, 32, 4.17, 3.44, 0.4, 0.23, m);
      block(x, 34, 4.16, 1.81, 1.81, 0.26, m, { rot: [0, 0, 45] });
    }
    bottle(34.5, 23, '#405c39');
    bottle(46, 20, '#73452b');
    // Fruit crate, with small diamond-headed pins.
    box(2, 0, 3, 22, 1, 15, oak);
    for (const x of [2, 22]) for (const z of [3, 16]) box(x, 1, z, 2, 8, 2, oak);
    for (const y of [1.5, 5.5]) {
      for (const z of [2, 18]) box(2, y, z, 22, 2.75, 1, oak);
      for (const x of [2, 23]) box(x, y, 5, 1, 2.75, 11, oak);
      for (const x of [2.6, 22.6]) box(x, y + 0.75, 1.5, 0.8, 0.8, 0.5, brass, { rot: [0, 0, 45] });
    }
    function apple(x, y, z, m, s) {
      lathe(
        x,
        y,
        z,
        1.14,
        [
          [1.49, 2.61, m],
          [2.28, 3, m],
          [1.12, 2.79, m],
          [1.03, 1.55, m],
        ],
        12,
      );
      if (y === 5) return;
      stem(x, y + 5.68, x + 0.73 * s, y + 7.82, z, 0.34, 0.26, oak);
      stem(x + 0.44 * s, y + 6.77, x + 2.61 * s, y + 7.6, z, 0.74, 0.18, sage);
    }
    box(4, 1, 5, 18, 4, 10, oak);
    apple(7, 5, 8, '#af3929', 1);
    apple(13, 5, 8, '#c99c3e', -1);
    apple(19, 5, 8, red, 1);
    apple(10, 10.28, 8, '#b63b2e', -1);
    apple(16, 10.28, 8, '#829145', 1);
    for (const [x, h] of [
      [34, 22],
      [46, 17],
    ]) {
      const slip = '#87452a';
      lathe(x, 0, 9, 4.43, [
        [0.88, 4.89, slip],
        [1.23, 5.49, ivory],
        [0.69, 5.49, slip],
        [h - 10, 5.49, ivory],
        [0.78, 5.49, slip],
        [1.42, 4.94, ivory],
        [1, 4.19, ivory],
        [1, 5.2, slip],
        [1, 1.43, slip],
        [0.83, 0.91, slip],
        [0.78, 1.6, slip],
        [0.39, 1.44, slip],
      ]);
      rosette(x, 2.8 + (h - 10) / 2, 3.55, slip);
    }
    return;
  }
  // Copper kettle with a swinging iron bail and turned wooden grip.
  lathe(14, 28, 12, 6.58, [
    [0.8, 7.28, iron],
    [1.45, 8.78, copper],
    [1.65, 9.08, copper],
    [5.2, 9.08, copper],
    [2.31, 6.87, copper],
    [0.56, 5.75, copper],
    [0.53, 5.77, brass],
    [1.27, 1.56, copper],
    [0.89, 1.07, brass],
    [0.76, 1.97, brass],
  ]);
  for (const s of [-1, 1]) {
    path(12, 0.76, iron, [
      [14 + s * 9, 35.6],
      [14 + s * 9.42, 42.55],
      [14 + s * 7.16, 47.21],
      [14 + s * 4.41, 49.48],
    ]);
    block(14 + s * 9, 35.75, 10.96, 1.61, 1.61, 0.8, brass, { rot: [0, 0, 45] });
    stem(14 + s * 4.84, 49.48, 14 + s * 4.04, 49.48, 12, 1.12, 1.08, brass);
  }
  stem(9.91, 49.48, 18.09, 49.48, 12, 1.31, 1.31, iron);
  spout(21.96, 33, 12, copper, brass);
  lathe(41, 28, 11, 5.87, [
    [0.83, 6.2, tin],
    [1.04, 4.94, tin],
    [2.77, 6.53, tin],
    [3.14, 7.1, tin],
    [4.23, 6.71, tin],
    [2.87, 4.87, tin],
    [3.94, 4.92, tin],
    [1.27, 6.02, tin],
    [0.59, 6.05, tin],
  ]);
  ear(46.07, 35.52, 11, 1, 6.06, 10, 0.82, brass);
  stem(36, 46.6, 33.21, 48.13, 11, 1.25, 0.67, tin);
  lathe(15, 0, 12, 8.27, [
    [1, 9.11, iron],
    [1, 9.56, copper],
    [12, 9.56, copper],
    [0.93, 10, tin],
    [0.8, 10.37, copper],
    [0.44, 9.38, copper],
    [1.73, 3.96, copper],
    [0.39, 1.49, iron],
    [1.37, 1.33, iron],
    [0.85, 2.6, iron],
  ]);
  for (const s of [-1, 1]) ear(15 + s * 9.17, 8, 12, s, 3.85, 4.93, 0.68, brass);
  // Brass ferrules and rising grips on the nested pans.
  for (let j = 0; j < 2; j++) {
    const y = 8 * j,
      x = 37 + j,
      r = 7.5 - j;
    lathe(x, y, 11, r - 1.12, [
      [0.8, r - 0.56, iron],
      [1.36, r, copper],
      [5.12, r, copper],
      [0.72, r + 0.1, tin],
    ]);
    stem(43.89, y + 4.08, 46.55, y + 4.89, 11, 1.46, 1.32, brass);
    stem(46.45, y + 4.85, 53.03, y + 6.87, 11, 0.95, 1.04, iron);
    for (const dx of [-1.25, 1.25]) block(x + dx, y + 4, 11 - r + 0.08, 1, 1, 0.59, brass, { rot: [0, 0, 45] });
  }
};
module.exports.names = ['Blue willow', 'The larder', 'Copper & pewter'];
