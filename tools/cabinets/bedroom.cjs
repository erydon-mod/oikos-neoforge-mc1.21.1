// All dimensions are in texels. Cloth, enamel and braid use flat swatches.
// The two shelf origins are Y=0 and Y=28.
module.exports = function bedroom(variant, box) {
  if (variant === 0 || variant === 2) require('../frozen-geometry.cjs')('cabinets');
  const linen = '#f0dfbd',
    milk = '#fff2d9',
    honey = '#deb77b',
    straw = '#e7c27e',
    celadon = '#91b2a4',
    sea = '#406d70',
    moss = '#60764f',
    lake = '#32435a',
    wine = '#813745',
    rose = '#c77d77',
    ribbon = '#a64b55',
    pink = '#e6a69a',
    mauve = '#9e8394',
    gilt = 'brass',
    pearl = 'silver',
    black = '#252a32';
  const at = (cx, y, z, w, h, d, m, opt) => box(cx - w / 2, y, z, w, h, d, m, opt);
  const tag = (cx, y, z, w, h, m, opt) => at(cx, y, z - 0.45, w, h, 0.45, m, opt);
  const tilt = (angle, pivot) => ({ rot: [0, 0, angle], pivot });
  // Turn a radial profile on the Y axis. r and t are the lower and upper radii.
  function ring(x, y, z, r, t, h, m, ratio = 1, opt = {}, sides = 16) {
    const a = Math.max(r, t),
      b = a * ratio;
    at(x, y, z - b, 2 * a, h, 2 * b, m, { turn: [r, t, r * ratio, t * ratio, sides], ...opt });
  }
  function turned(x, y, z, profile, ratio = 1, opt = {}) {
    for (const [r, t, h, m] of profile) {
      ring(x, y, z, r, t, h, m, ratio, opt);
      y += h;
    }
  }
  function bow(cx, y, z, m) {
    // Two ribbon loops folded at an angle, with the tails splayed below.
    for (const s of [-1, 1]) {
      at(cx + s * 1.72, y + 0.26, z - 0.83, 2.9, 1.04, 1.23, m, tilt(s * 24));
      at(cx + s * 1.84, y - 0.39, z - 0.87, 2.88, 0.87, 1.25, m, tilt(-s * 7));
      at(cx + s * 3.02, y - 0.56, z - 0.82, 0.7, 2.12, 1.2, m, tilt(-s * 7));
      at(cx + s * 0.58, y - 3.7, z - 0.58, 1.15, 3.62, 0.64, m, tilt(s * 24, [cx, y, z]));
    }
    at(cx, y - 0.85, z - 1.32, 1.65, 1.9, 1.4, m, tilt(6));
  }
  function fold(cx, y, z, w, h, m, trim, yaw = 0) {
    // Each layer has its own grain direction. Two 45-degree folds return to
    // the square section, giving a small bevel where the cloth turns back.
    const pivot = [cx, y + h / 2, z + 7.75],
      roll = { rot: [0, yaw, 0], pivot };
    at(cx, y, z, w - 2, h, 15.5, m, roll);
    for (const s of [-1, 1]) {
      at(cx + (s * (w - 1)) / 2, y + 1, z, 1, h - 2, 15.5, m, roll);
      for (const j of [-1, 1]) {
        const x = cx + s * (w / 2 - 1.01),
          v = y + h / 2 + j * (h / 2 - 1);
        // Apply the bevel first, then yaw the entire fold about its centre.
        const rad = Math.PI / 180,
          a = yaw * rad,
          S = Math.sin(a),
          C = Math.cos(a);
        const rot = [Math.atan2(S / Math.SQRT2, C), Math.asin(S / Math.SQRT2), Math.atan2(1, C)].map(
          (t) => t / rad,
        );
        at(cx + (x - cx) * C, v - 0.705, z + 0.028 - (x - cx) * S, 1.41, 1.41, 15.444, m, { rot });
      }
      if (trim) {
        tag(cx + s * (w / 2 - 3.9), y, z, 1.25, h, trim, roll);
        tag(cx + s * (w / 2 - 5.65), y, z, 0.6, h, trim, roll);
      }
    }
  }
  function segment(x, y, x1, y1, z, width, depth, m) {
    const a = (Math.atan2(y1 - y, x1 - x) * 180) / Math.PI;
    at((x + x1) / 2, (y + y1 - width) / 2, z, Math.hypot(y1 - y, x1 - x) + 0.08, width, depth, m, tilt(a));
  }
  function roll(x, y, z, m, band) {
    // Roll axis points into the cupboard. The spiral is an embroidered hem.
    const cy = y + 3.31;
    ring(x, cy - 6.5, z + 6.5, 3.32, 3.32, 13, m, 1, { rot: [90, 0, 0] });
    let p;
    for (let i = 0; i <= 14; i++) {
      const a = (i * Math.PI) / 6,
        r = 0.46 + i * 0.141;
      const q = [x + r * Math.cos(a), cy + r * Math.sin(a)];
      if (p) segment(...p, ...q, z - 0.25 - i * 0.001, 0.49, 0.31, band);
      p = q;
    }
  }
  if (variant === 0) {
    fold(15, 0, 3.4, 26, 5, linen, wine, 3);
    fold(14.3, 5, 3, 24, 4.5, milk, ribbon, -4);
    fold(15.1, 9.5, 3.7, 25, 4.5, linen, wine, 2);
    fold(15.4, 14, 3.25, 22, 4, milk, ribbon, -5);
    fold(41.2, 0, 3.6, 21, 5, sea, linen, -5);
    fold(40.8, 5, 3, 20, 5, celadon, sea, 2);
    fold(41.6, 10, 3.6, 19.5, 4, linen, sea, -6);
    fold(41.7, 14, 3, 18, 4, celadon, null);
    at(41, 18, 2.4, 9.5, 0.7, 16.2, milk);
    at(41, 14.4, 2.4, 9.5, 3.6, 0.6, milk);
    for (let x = 37; x <= 45; x += 1.3) tag(x, 13.2, 3, 0.72, 1.25, linen, tilt((x - 41) * 3));
    tag(41, 15.3, 2.4, 9.5, 0.6, sea);
    // Wicker hamper supporting a triangular pile of fresh towels.
    const reed = '#b88449',
      willow = '#d4a865';
    at(12.7, 28, 3.25, 20, 1.2, 15.5, reed);
    at(12.7, 29.2, 3.1, 21, 5.6, 15.9, willow);
    for (let j = 0; j < 3; j++)
      for (let i = 0; i < 5; i++) {
        tag(4.4 + 4.1 * i, 29.6 + j * 1.7, 3.1, 3.65, 1.28, (i + j) % 2 ? straw : reed, tilt((i + j) % 2 ? 5 : -5));
      }
    at(12.7, 34.8, 2.1, 22, 1.4, 17.3, reed);
    for (let k = 0; k < 3; k++) roll(6 + 6.7 * k, 36.2, 4.8, k === 1 ? linen : milk, sea);
    roll(9.35, 41.9, 5, milk, rose);
    roll(16.05, 41.9, 5.2, linen, rose);
    fold(39, 28, 4, 25, 7.8, mauve, linen);
    fold(39, 35.8, 4, 25, 7.8, linen, mauve);
    at(39, 28, 3.3, 2.3, 15.6, 0.7, ribbon);
    at(39, 43.6, 3.3, 2.3, 0.7, 16.2, ribbon);
    at(39, 28, 19.5, 2.3, 15.6, 0.65, ribbon);
    bow(39, 37.9, 3.3, ribbon);
    return;
  }
  function perfume(cx, y, z, w, h, m) {
    const r = w * 0.5,
      cz = z + r;
    turned(cx, y, cz, [
      [r - 0.55, r - 0.18, 0.8, pearl],
      [r - 0.18, r, 0.78, m],
      [r, r, h - 7.1, m],
      [r, 1.06, 1.55, m],
      [1.06, 1.02, 1.24, 'glassware'],
      [1.29, 1.29, 0.69, gilt],
      [0.98, 1.92, 0.95, milk],
      [1.92, 1.05, 1.09, milk],
    ]);
    tag(cx, y + 2.1, z + 0.46, w - 2.4, 2.8, linen);
    tag(cx, y + 2.76, z + 0.01, 1.46, 1.46, gilt, tilt(45));
  }
  function powder(cx, y, z, w, h, m, trim) {
    const r = w / 2,
      d = w * 0.85;
    turned(
      cx,
      y,
      z + d / 2,
      [
        [r - 0.8, r, 1.1, trim],
        [r, r, h, m],
        [r + 0.35, r + 0.35, 1.1, trim],
        [r, r - 0.87, 0.76, m],
        [r - 0.87, 1.32, 0.89, m],
        [0.93, 1.44, 0.79, gilt],
        [1.44, 0.81, 0.77, gilt],
      ],
      0.85,
    );
    tag(cx, y + h / 2 + 0.37, z + 0.19, 1.88, 1.88, trim, tilt(45));
    for (const s of [-1, 1]) tag(cx + s * 1.72, y + h / 2 + 0.86, z + 0.43, 0.97, 0.97, trim, tilt(45));
  }
  if (variant === 1) {
    // A lacquered jewel chest with swinging brass drop pulls.
    const lacquer = '#2b5552',
      teal = '#467d74';
    for (const x of [4.8, 26.2]) for (const z of [5.6, 18]) ring(x, 0, z, 1.06, 1.64, 2, gilt);
    at(15.5, 2, 3.2, 27, 1.4, 17.4, teal);
    at(15.5, 3.4, 3.8, 25, 13, 16, lacquer);
    for (const y of [4, 10.3]) {
      at(15.5, y, 3, 23, 5.6, 0.8, teal);
      for (const x of [9.3, 21.7]) {
        tag(x, y + 3, 3, 2.82, 0.95, gilt);
        for (let i = 0; i < 8; i++) {
          const a = (i * Math.PI) / 4;
          at(
            x + 1.21 * Math.cos(a),
            y + 2.27 + 1.19 * Math.sin(a),
            2.05,
            1.07,
            0.49,
            0.61,
            gilt,
            tilt(90 + i * 45),
          );
        }
      }
    }
    at(15.5, 16.4, 3.4, 26, 0.7, 17, gilt);
    at(15.5, 17.1, 3.05, 27, 1.8, 17.7, lacquer);
    at(15.5, 18.9, 4, 25, 1, 15.8, teal);
    powder(41.6, 0, 13.3, 16.8, 12.5, celadon, linen);
    powder(37, 0, 2.3, 11, 5.6, milk, sea);
    perfume(48, 0, 3, 6.7, 12.6, pink);
    // Cheval mirror. The nested ellipses share one pivot through the trunnions.
    perfume(5.8, 28, 4.1, 7.6, 14.7, celadon);
    perfume(14.3, 28, 8.8, 7, 19.3, rose);
    perfume(12.7, 28, 1.85, 5.4, 10.6, '#88b5bf');
    const cx = 28.9;
    turned(
      cx,
      28,
      10,
      [
        [10.46, 10.46, 1.2, gilt],
        [10.46, 8.72, 1.19, 'wood'],
      ],
      0.53,
    );
    for (const s of [-1, 1]) {
      turned(cx + s * 9.36, 29.2, 10, [
        [1.21, 0.94, 1.55, gilt],
        [0.73, 0.58, 9.37, gilt],
        [1.05, 1.05, 1.44, gilt],
        [0.64, 0.51, 1.44, gilt],
        [0.51, 1.06, 1.02, gilt],
        [1.06, 0.33, 1.1, gilt],
      ]);
      at(cx + s * 8.55, 40, 9.3, 2.11, 1.26, 1.43, gilt);
    }
    const hinge = { rot: [101, 0, 0], pivot: [cx, 40.6, 10] };
    turned(
      cx,
      39.08,
      10,
      [
        [6.86, 6.86, 0.13, 'mirror'],
        [7.02, 7.86, 0.62, gilt],
        [7.86, 7.86, 1.28, gilt],
        [7.86, 7.28, 0.61, 'wood'],
      ],
      1.246,
      hinge,
    );
    // Ivory taper and turned brass drip tray.
    turned(46.4, 28, 8.26, [
      [4.81, 4.81, 0.84, gilt],
      [4.81, 2.04, 1.49, gilt],
      [2.04, 1.03, 1.22, gilt],
      [0.96, 0.83, 3.6, gilt],
      [1.11, 3.6, 0.96, gilt],
      [3.6, 3.6, 0.51, gilt],
      [1.74, 2.03, 1.82, gilt],
      [1.53, 1.31, 10.17, milk],
    ]);
    at(46.4, 48.5, 8, 0.47, 1.42, 0.49, black, tilt(-12));
    return;
  }
  function bandbox(cx, y, z, w, h, d, m, trim, striped) {
    const r = w / 2,
      b = d / 2,
      cz = z + b;
    ring(cx, y, cz, r, r, h, m, d / w, {}, 24);
    ring(cx, y + h, cz, r + 0.5, r + 0.5, 1.9, trim, (d + 1) / (w + 1), {}, 24);
    if (striped) {
      // Each stripe is a separate tangent strip on a curved box.
      for (let i = 0; i < 24; i++) {
        const a = (i * Math.PI) / 12,
          x = cx + r * Math.sin(a),
          v = cz - b * Math.cos(a);
        const yaw = (-Math.atan2(b * Math.sin(a), r * Math.cos(a)) * 180) / Math.PI;
        at(x, y, v - 0.19, 0.81, h, 0.38, linen, { rot: [0, yaw, 0] });
      }
    }
    const edge = z + (striped ? -0.15 : 0.2);
    tag(cx, y + h / 2 - 1.6, edge, 6.3, 3.2, gilt);
    tag(cx, y + h / 2 - 1, edge - 0.45, 5.1, 2, milk);
  }
  bandbox(14.3, 0, 3.2, 24.6, 16.7, 17, sea, celadon, true);
  bandbox(40.3, 0, 3, 22, 8.6, 16.5, wine, rose, false);
  bandbox(40.3, 10.5, 4.1, 19, 7.8, 14.5, straw, linen, true);
  // A straw hat resting at an angle on a spindle, trimmed with a silk rose.
  turned(
    15.7,
    28,
    12.5,
    [
      [6.5, 5.94, 1.42, gilt],
      [2.41, 1.61, 3.85, 'wood'],
    ],
    0.84,
  );
  const hat = tilt(8, [15.7, 33.3, 12.5]);
  turned(
    15.7,
    32.9,
    12.5,
    [
      [14.4, 14.4, 1.1, honey],
      [14.4, 9.1, 1.1, straw],
      [9.1, 8.81, 3.28, ribbon],
      [8.55, 8.12, 4.32, straw],
      [8.12, 6.41, 1.98, straw],
      [6.41, 3.92, 0.64, straw],
    ],
    0.79,
    hat,
  );
  for (const s of [-1, 1]) {
    at(11.25 + s * 2.85, 37.12, 4.88, 4.29, 1.55, 2.77, moss, tilt(8 + s * 34));
    at(11.25 + s * 1.98, 38.75, 4.48, 3.27, 1.35, 2.22, celadon, tilt(8 + s * 54));
  }
  for (let i = 0; i < 5; i++) {
    const a = (i * 2 * Math.PI) / 5;
    at(
      11.25 + 1.36 * Math.cos(a),
      36.76 + 1.36 * Math.sin(a),
      3.47 - 0.03 * i,
      2.11,
      1.93,
      2.43,
      i % 2 ? rose : pink,
      tilt(i * 72),
    );
  }
  at(11.25, 36.56, 2.76, 2.29, 2.26, 1.1, wine, tilt(19));
  // Top hat with a flared silk crown and a sage grosgrain band.
  turned(
    42.4,
    28,
    12.5,
    [
      [6.22, 5.81, 1.2, 'wood'],
      [2.1, 1.7, 1.8, gilt],
      [10.53, 10.53, 1.13, black],
      [10.53, 8.12, 0.6, black],
      [8.12, 7.7, 3.3, celadon],
      [7.55, 7.11, 4.84, black],
      [7.11, 8.46, 8.13, black],
      [8.46, 8.54, 0.94, lake],
      [8.54, 8.02, 0.65, black],
    ],
    0.807,
  );
  bow(42.4, 35.86, 6.1, sea);
};
module.exports.names = ['House linen', 'The dressing table', 'The milliner'];
