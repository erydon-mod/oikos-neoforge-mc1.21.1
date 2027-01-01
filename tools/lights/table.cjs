'use strict';
// Lamp study in 64ths of a metre. The shade is an open shell so its
// interior, bound rings, struts, socket and bulb can be seen from below.
const geometry = require('../bedroom/geometry.cjs');
module.exports = function lamp(style, icon, round, large) {
  const faces = [];
  // No cut-outs or triangulation needed for the lamp's turned solids.
  const { face, box, lathe: turn, rod: stay } = geometry((kind, pts) => faces.push({ kind, pts }));
  const lathe = (m, x, z, profile, count) => turn(m, x, z, profile, icon ? 8 : count);
  const rod = (m, a, b, r, count) => stay(m, a, b, r, icon ? 4 : count);
  const geo = style === 'georgian',
    M = geo ? 'brass' : 'bronze',
    square = !geo && !round,
    n = square ? 4 : icon ? 12 : 40;
  const tau = Math.PI * 2;
  const base = geo ? 39.6 : large ? 31.7 : 23.7,
    top = geo ? (large ? 62 : 52.5) : (large ? 60 : 42.5);
  const span = large ? 2 : 1;
  const r0 = span * (geo ? 8.87 : square ? 13.54 : 15.33),
    r1 = span * (geo ? 7.95 : square ? 11.6 : 13.14);
  const shade = geo ? 'porcelain' : 'oyster';
  const polar = (y, r, i) =>
    square
      ? [
          [-r, y, r],
          [r, y, r],
          [r, y, -r],
          [-r, y, -r],
        ][i % 4]
      : [Math.sin((i * tau) / n) * r, y, Math.cos((i * tau) / n) * r];
  // Fold the cloth over the wires. Both sides of the liner face outwards.
  const rings = [
    [base, r0 - 0.22],
    [base, r0],
    [base + 0.09, r0 + 0.025],
    [base + 0.32, r0 - 0.02],
    [base + 0.34, r0 - 0.08],
    [top - 0.35, r1 + 0.012],
    [top - 0.33, r1 + 0.08],
    [top - 0.09, r1 + 0.072],
    [top, r1 - 0.02],
    [top, r1 - 0.22],
    [top - 0.3, r1 - 0.24],
    [base + 0.26, r0 - 0.265],
  ];
  for (let i = 0; i < n; i++)
    for (let j = 0; j < rings.length; j++) {
      const a = rings[j],
        b = rings[(j + 1) % rings.length];
      const mat = j === 4 ? shade : j === 10 ? 'porcelain' : geo ? 'porcelain' : 'binding';
      face(mat, polar(...a, i), polar(...a, i + 1), polar(...b, i + 1), polar(...b, i));
    }
  const foot = faces.length;
  if (geo) {
    // Low weighted circular foot, a turned knuckle and a long brass stem.
    lathe(
      'black',
      0,
      0,
      [
        [0, 4.5],
        [0.15, 4.51],
      ],
      32
    );
    lathe(
      M,
      0,
      0,
      [
        [0.11, 4.71],
        [0.21, 4.88],
        [1.29, 4.88],
        [1.44, 4.76],
        [1.53, 4.57],
        [1.53, 2.7],
        [1.65, 2.51],
        [1.83, 2.49],
        [2.11, 2.18],
        [2.72, 2.1],
        [3.23, 2.01],
        [3.59, 1.72],
        [3.85, 1.28],
        [3.99, 1.23],
        [4.16, 1.36],
        [4.35, 1.29],
        [4.45, 0.89],
        [4.8, 0.88],
        [5.22, 0.69],
        [5.34, 0.68],
      ],
      24
    );
    lathe(
      'antique',
      0,
      0,
      [
        [4.77, 0.91],
        [4.9, 0.91],
      ],
      20
    );
    lathe(
      M,
      0,
      0,
      [
        [5.13, 0.71],
        [5.65, 0.72],
        [5.83, 0.47],
        [36.55, 0.47],
        [36.71, 0.69],
        [37.07, 0.69],
        [37.18, 0.52],
        [38.52, 0.55],
        [38.67, 0.91],
        [38.93, 0.91],
        [39.18, 0.68],
        [39.93, 0.71],
      ],
      16
    );
    // A horizontal bat toggle extends just past the rim on the right.
    lathe(
      'antique',
      3.14,
      1.33,
      [
        [1.49, 0.66],
        [1.68, 0.66],
        [1.77, 0.48],
        [1.97, 0.42],
      ],
      14
    );
    rod(M, [3.09, 1.91, 1.31], [5.48, 1.64, 2.06], 0.165, 10);
    rod(M, [5.03, 1.7, 1.92], [5.57, 1.63, 2.09], 0.28, 12);
    rod('antique', [5.55, 1.63, 2.09], [5.75, 1.6, 2.15], 0.22, 12);
  } else {
    // A 16-unit cube of Erydon polished bronze on a recessed 0.38-unit foot.
    // Each face has a constant finish. The highlight on the arris is geometry.
    const section = (y, w, d, q) => [
      [-w + q, y, d],
      [w - q, y, d],
      [w, y, d - q],
      [w, y, -d + q],
      [w - q, y, -d],
      [-w + q, y, -d],
      [-w, y, -d + q],
      [-w, y, d - q],
    ];
    // Step the bronze cube up to 24/64 without inflating the bevel.
    const w = large ? 12 : 8;
    const rings = [
      section(0.38, w-.19, w-.19, 0.1),
      section(0.57, w, w, 0.19),
      section(w*2+.19, w, w, 0.19),
      section(w*2+.38, w-.19, w-.19, 0.1),
    ];
    box('black', 0, 0.2, 0, w*2-.92, 0.4, w*2-.92);
    for (let i = 0; i < 8; i++)
      for (let j = 0; j < 3; j++) {
        const a = rings[j],
          b = rings[j + 1],
          k = (i + 1) % 8;
        face(M, a[i], a[k], b[k], b[i]);
      }
    for (const q of [rings[0].slice().reverse(), rings.at(-1)])
      for (let j = 1; j < 7; j += 2) face(M, q[0], q[j], q[j + 1], q[j + 2]);
    box(M, 0, 2*w+.56, 0, 3.1, 0.38, 3.1);
    box(M, 0, 2*w+4.33, 0, 1.44, 7.2, 1.44);
  }
  if (large && geo) for (const f of faces.slice(foot)) {
    f.pts = f.pts.map(([x,y,z]) => [1.5*x,y,1.5*z]);
  }
  // Bulb and internal carrier. No painted shine or shadows on the base.
  lathe(
    M,
    0,
    0,
    [
      [base - 0.05, 1.14],
      [base + 0.65, 1.14],
      [base + 0.78, 1.38],
      [base + 1.06, 1.38],
      [base + 1.15, 1.23],
      [base + 2.44, 1.23],
      [base + 2.56, 1.36],
      [base + 2.75, 1.36],
    ],
    16
  );
  if (square) {
    for (let i = 0; i < 4; i++) rod(M, [0, base + 0.84, 0], polar(base + 0.21, r0 - 0.16, i), 0.082, 5);
  } else
    for (let i = 0; i < 3; i++)
      rod(M, [0, base + 0.84, 0], polar(base + 0.21, r0 - 0.16, (n * i) / 3), 0.082, 5);
  lathe(
    'bulb',
    0,
    0,
    [
      [base + 2.72, 1],
      [base + 3.44, 1.15],
      [base + 4.5, 1.86],
      [base + 5.24, 2.02],
      [base + 6, 1.84],
      [base + 6.7, 1.24],
      [base + 7.1, 0.59],
      [base + 7.18, 0.15],
    ],
    14
  );
  return faces;
};
