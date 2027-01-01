'use strict';
const cornice = require('../cornice.cjs');
const gothic = require('../gothic.cjs');
const { sweep, rail: drawRail, chairRail } = require('../moulding.cjs');

// A bay of the Oikos panelling studies. X reads left to right, Y runs up,
// Z goes into the wall. Only draw surfaces visible on the finished carving.
module.exports = function design(style, levels) {
  if (style === 'gothic' || style === 'georgian') require('../frozen-geometry.cjs')('panelling');
  const pieces = { body: [], left: [], right: [], join_left: [], join_right: [] };
  const modern = style === 'modern',
    georgian = style === 'georgian';
  const H = levels * 64;
  const crown = cornice(H, georgian);
  const insetX = georgian ? 4.35 : modern ? 3.82 : 3.59;
  const body = (points, inlay = false) => pieces.body.push({ points, inlay });

  // The profile also describes each exposed end, right back to the wall.
  function ends(y, z, v, t) {
    pieces.left.push({
      points: [
        [0, v, 16],
        [0, v, t],
        [0, y, z],
        [0, y, 16],
      ],
    });
    pieces.right.push({
      points: [
        [64, v, t],
        [64, v, 16],
        [64, y, 16],
        [64, y, z],
      ],
    });
  }
  function rail(path) {
    drawRail(path, 16, body, (side, points) => pieces[side].push({ points }));
  }
  function rect(x, y, w, h, z) {
    return [
      [x, y + h, z],
      [x + w, y + h, z],
      [x + w, y, z],
      [x, y, z],
    ];
  }
  function ornaments(piece, cx, y, h) {
    // Pegs, flutes and stop blocks have a bevel around the front and no
    // hidden rear face. A shared stile centres these on the cut itself.
    function bevel(x, b, z, w, height, r) {
      const face = rect(x - w / 2 + r, b + r, w - 2 * r, height - 2 * r, z);
      const base = rect(x - w / 2, b, w, height, 4);
      pieces[piece].push({ points: face });
      for (let i = 0; i < 4; i++) {
        const j = (i + 1) % 4;
        pieces[piece].push({ points: [base[i], base[j], face[j], face[i]] });
      }
    }
    if (modern) {
      for (const t of [y + 2.75, y + h - 2.75]) bevel(cx, t - 0.79, 3.59, 1.58, 1.58, 0.21);
    }
    if (style === 'gothic') {
      bevel(cx, y+.04, 2.97, 1.96, h-.08, .55);
    }
    if (georgian) {
      for (let j = -1; j <= 1; j++) bevel(cx + j * 1.12, y + 4.44, 3.06, 0.7, h - 8.88, 0.26);
      for (const t of [y, y + h - 4.48]) bevel(cx, t, 2.63, 3.46, 4.48, 0.54);
    }
  }

  // In a deep mitre a short segment of the arch can shrink past zero.
  // Stop at a fine flat, projecting the cut along the neighbouring bevel.
  // This prevents the original study's inner shoulders folding over.
  function trimArch(ring) {
    const [a, b, c, , , f, g] = ring;
    if (a[0] >= b[0]) {
      const dx = a[0] + 0.08 - b[0];
      b[1] += (dx * (c[1] - b[1])) / (c[0] - b[0]);
      a[1] = b[1];
      b[0] += dx;
    }
    if (g[0] <= f[0]) {
      const corner = f[0] + g[1] - f[1];
      f[0] = corner - 0.04;
      f[1] = g[1] - 0.04;
      g[0] = f[0] + 0.04 / Math.tan(Math.PI / 8);
    }
    for (let i = 0; i < 7; i++) ring[13 - i] = [64 - ring[i][0], ring[i][1], ring[i][2]];
  }

  const mould = sweep(body, georgian ? (ring) => {
    if (ring.length === 16) trimArch(ring);
  } : null);

  const diamond = (x, y, w, h, z) => [
    [x - w, y, z],
    [x, y + h, z],
    [x + w, y, z],
    [x, y - h, z],
  ];
  function veneer(mid, tall) {
    const rim = diamond(32, mid, tall ? 12.7 : 10.5, tall ? 26.9 : 13);
    mould(
      rim,
      [
        [0, 3.976],
        [0.37, 3.976],
      ],
      true,
    );
    const r = tall ? 7.55 : 5.75;
    for (let i = 0; i < 8; i++) {
      const t = (i * Math.PI) / 4,
        u = Math.cos(t),
        v = Math.sin(t);
      const point = (a, b) => [32 + r * (a * u - b * v), mid + r * (a * v + b * u), 3.97];
      body([point(0.137, 0), point(0.345, 0.135), point(i % 2 ? 0.735 : 1, 0), point(0.345, -0.135)], true);
    }
    body(diamond(32, mid, r * 0.108, r * 0.108, 3.97), true);
    if (tall)
      for (const sign of [-1, 1]) {
        body(diamond(32, mid + sign * 16.45, 1.21, 3.65, 3.97), true);
        body(diamond(32, mid + sign * 11.32, 0.69, 0.79, 3.97), true);
      }
  }

  function arch(edge, x, y, w, h) {
    const tall = h > 68,
      headY = y + h - 1.7,
      hr = tall ? 11.7 : 7.2;
    const lengths = [tall ? 4.1 : 3.6, hr * 0.34, hr * 0.37, hr * 0.49, hr * 0.37, hr * 0.34];
    const angles = [0, 22.5, 45, 67.5, 45, 22.5].map((a) => (a * Math.PI) / 180);
    const rise = lengths.reduce((tot, l, i) => tot + l * Math.sin(angles[i]), 0);
    const left = [[x + 1.7, headY - rise]];
    for (let i = 0; i < lengths.length; i++) {
      const [a, b] = left.at(-1);
      left.push([a + lengths[i] * Math.cos(angles[i]), b + lengths[i] * Math.sin(angles[i])]);
    }
    const outline = [
      ...left,
      ...left
        .slice()
        .reverse()
        .map(([u, v]) => [64 - u, v]),
      [x + w - 1.7, y + 1.7],
      [x + 1.7, y + 1.7],
    ];
    body(
      mould(edge, [
        [0, 4],
        [0.54, 4],
        [1.1, 4.7],
        [1.1, 6.6],
      ]),
    );
    const field = mould(outline, [
      [0, 6.6],
      [0, 3.8],
      [0.55, 2.75],
      [1.3, 2.75],
      [1.78, 3.45],
      [1.78, 4.75],
      [2.48, 4.75],
      [2.94, 5.27],
      [2.94, 6.1],
      [3.35, 6.1],
      [5.38, 4.07],
      [5.38, 3.67],
      [5.89, 3.67],
      [6.23, 4.03],
    ]);
    // The head is symmetrical. Pair equal-height vertices into horizontal
    // trapezoids so only one uninterrupted field spans the block boundary.
    body([field[0], field[13], field[14], field[15]]);
    for (let i = 1; i < 6; i++) {
      body([field[i + 1], field[12 - i], field[13 - i], field[i]]);
    }
    for (const sign of [-1, 1]) {
      const a = 32 + sign * (w / 2 - (tall ? 5.3 : 4.65)),
        b = headY - (tall ? 3.5 : 2.15),
        r = tall ? 2.23 : 1.55;
      body(
        mould(diamond(a, b, r, r), [
          [0, 6.6],
          [0, 4.9],
          [r * 0.37, 3.5],
        ]),
      );
    }
    veneer(y + h * 0.5 - (tall ? 2 : 0), tall);
  }

  function panel(y, t, upper) {
    const x = insetX,
      w = 64 - 2 * x,
      h = t - y;
    body(rect(0, y, x, h, 4));
    body(rect(64 - x, y, x, h, 4));
    ends(y, 4, t, 4);
    ornaments('left', x / 2, y, h);
    ornaments('right', 64 - x / 2, y, h);
    ornaments('join_left', 0, y, h);
    ornaments('join_right', 64, y, h);

    const edge = rect(x, y, w, h);
    if (modern) {
      body(
        mould(edge, [
          [0, 4],
          [0.98, 5.03],
          [0.98, 6.29],
          [1.61, 6.29],
          [2.13, 6.8],
          [2.13, 8.2],
        ]),
      );
    } else if (style === 'gothic') {
      body(mould(edge, [[0,4],[.62,4],[1.32,5.09],[1.32,gothic.bed]]));
      gothic.tracery(y, t, upper, mould, body);
    } else if (upper) {
      arch(edge, x, y, w, h);
    } else {
      const rise = 2.4;
      body(
        mould(edge, [
          [0, 4],
          [0, 3.2],
          [0.61, 2.46],
          [1.67, 2.46],
          [2.34, 3.14],
          [2.34, 4.31],
          [3.07, 4.31],
          [3.74, 5.37],
          [3.74, 7.92],
          [4.67, 7.92],
          [4.67 + rise, 4.54],
          [4.67 + rise, 3.98],
          [5.28 + rise, 3.98],
          [5.54 + rise, 4.25],
        ]),
      );
    }
  }

  // The backing extends to 16 units. The front of the skirting and all
  // carved profiles retain the depths of the original 12-unit study.
  body(rect(0, 0, 64, H, 16).reverse());
  rail([
    [0, 16],
    [0, 1.08],
    [4.22, 1.08],
    [4.84, 1.7],
    [4.84, 2.38],
    [5.58, 2.38],
    [6.52, 3.34],
    [6.52, 4],
    [7.5, 4],
  ]);
  crown.draw(body, (side, points) => pieces[side].push({ points }), 4, 16);
  let start = 7.5;
  for (let k = 1; k <= levels - 2; k++) {
    panel(start, k * 64 - 4, false);
    rail(chairRail(k * 64));
    start = k * 64 + 4;
  }
  if (modern && levels > 1) {
    const y = H - 64;
    panel(start, y - 3, true);
    rail([
      [y - 3, 4],
      [y + 3, 4],
    ]);
    start = y + 3;
  }
  panel(start, crown.bottom, true);
  return pieces;
};
