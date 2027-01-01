'use strict';
// Gothic candle furniture. Dimensions are in 64ths of one block.
// Every iron bar, wick and lip is modelled. Switch off by hiding flame and heart.
module.exports = function gothic(type, part = 'body', icon = false, large = false,
  { rise = 0, stays, grand = false } = {}) {
  const PI = Math.PI,
    T = PI * 2,
    { sin, cos } = Math;
  const B = grand ? 'brass' : 'bronze',
    A = 'antique',
    I = 'iron',
    W = 'wax';
  const X = [1, 0, 0],
    Y = [0, 1, 0],
    Z = [0, 0, 1],
    O = [0, 0, 0],
    faces = [];
  const plus = (p, u, s = 1) => p.map((x, i) => x + s * u[i]);
  const times = (u, s) => u.map((x) => s * x);
  const cross = ([a, b, c], [x, y, z]) => [b * z - c * y, c * x - a * z, a * y - b * x];
  const unit = (u) => times(u, 1 / Math.hypot(...u));
  const span = (p, u, v) => (x, y) => plus(plus(p, u, x), v, y);
  const arr = (n, fn) => Array.from({ length: n }, (_, i) => fn(i));
  const radial = (t) => [sin(t), 0, cos(t)];
  const face = (kind, ...pts) => faces.push({ kind, pts });
  function cap(a, k) {
    for (let i = 0; i < a.length / 2 - 1; i++)
      face(k, a[i], a[i + 1], a[a.length - i - 2], a[a.length - i - 1]);
  }
  function link(a, b, k, close = true) {
    for (let i = 0; i < a.length - (close ? 0 : 1); i++) {
      const j = (i + 1) % a.length;
      face(k, a[i], a[j], b[j], b[i]);
    }
  }
  function loop(p, u, v, r, s, n = 8, start = PI / n) {
    const at = span(p, u, v);
    return arr(n, (j) => at(r * cos(start + (T * j) / n), s * sin(start + (T * j) / n)));
  }
  function turn(p, profile, k = I, n = 10, ends = 3, axis = Y, x = Z) {
    if (icon) n = n > 24 ? 16 : 4;
    let last;
    for (let [d, r, c = k, offset = 0] of profile) {
      const pts = loop(plus(plus(p, axis, d), x, offset), x, cross(axis, x), r, r, n);
      if (last) link(last, pts, c);
      else if (ends & 1) cap([...pts].reverse(), c);
      last = pts;
    }
    if (ends & 2) cap(last, profile.at(-1)[2] || k);
  }
  // Tangent sections follow a forged square bar through the scroll.
  function bar(points, u, r, k = I, n = 4, close = false, ends = true) {
    let last, first;
    for (let j = 0; j < points.length; j++) {
      const p = points[j],
        q = points[j + 1] || (close ? points[0] : p),
        a = points[j - 1] || (close ? points.at(-1) : p);
      const s = Array.isArray(r) ? r[j] : r;
      const pts = loop(p, u, unit(cross(plus(q, a, -1), u)), s, s, n);
      if (j) link(last, pts, k);
      else first = pts;
      last = pts;
    }
    if (close) link(last, first, k);
    else if (ends) {
      cap(first.reverse(), k);
      cap(last, k);
    }
  }
  function curve(p, u, v, path, r, k = I, n = 4) {
    const at = span(p, u, v);
    bar(
      path.map(([x, y]) => at(x, y)),
      cross(u, v),
      path.map((q) => q[2] || r),
      k,
      n
    );
  }
  function leaf(p, u, v, n, h, w, c = I, depth = 0.5) {
    if (cross(u, v).reduce((a, x, i) => a + x * n[i], 0) < 0) u = times(u, -1);
    const at = span(p, u, v);
    let last;
    for (let [y, r, d] of [
      [0, 0.22, 0.43],
      [0.36, 1, 1],
      [0.59, 0.8, 0.9],
      [1, 0.037, 0.035],
    ]) {
      let a = at(0, h * y);
      const row = [plus(a, u, -r * w), plus(a, n, d * depth), plus(a, u, w * r), plus(a, n, -0.28 * depth * d)];
      if (last) link(last, row, c);
      else cap([...row].reverse(), c);
      last = row;
    }
    cap(last, c);
  }
  let wickCount = 0;
  function flame(p, h, seed, width) {
    // Lean diagonally so motion reads from both the front and the side.
    const u = radial((Math.floor(seed) + .5) * PI / 2 + .15 * (seed % 1)),
      r = width,
      s = h / 3;
    if (icon)
      return turn(
        p,
        [
          [0, 0.31 * r],
          [1.3 * s, 0.87 * r],
          [3 * s, 0.05 * r],
        ],
        'flame',
        4
      );
    turn(
      p,
      [
        [-0.3 * s, 0.11 * r],
        [0.81 * s, 0.085 * r, 'wick', 0.12 * r],
      ],
      'wick',
      6,
      3,
      Y,
      u
    );
    const first = faces.length;
    // All three tips start at the very same rim. Keep one bright heart at
    // the wick and let the atlas reveal exactly one upper shell at a time.
    const rim = [1.08 * s, 0.77 * r];
    turn(
      p,
      [
        [0.23 * s, 0.19 * r],
        [0.75 * s, 0.675 * r],
        rim,
      ],
      'heart',
      6,
      1,
      Y,
      u
    );
    const poses = [[3.12, 0.08], [2.46, -0.94], [2.82, 0.88]];
    poses.forEach(([height, lean], pose) => {
      const start = faces.length;
      turn(p, [
        rim,
        [(height * .5 + .54) * s, .49 * r, undefined, lean * .35 * r],
        [height * s, .055 * r, undefined, lean * r],
      ], 'flame', 6, 2, Y, u);
      for (let i = start; i < faces.length; ++i) faces[i].pose = pose;
    });
    // CandleFlicker uses the same consecutive phases to average their light.
    const phase = wickCount++ & 3;
    for (let i = first; i < faces.length; ++i) faces[i].phase = phase;
  }
  // C is the bottom of the visible taper, where it enters the ferrule.
  function taper(c, h, r, id, simple = false) {
    const n = simple ? 8 : 10;
    turn(
      c,
      [
        [-0.18, r],
        [h * 0.88, r * 0.86],
        [h - 0.29, r * 0.84],
        [h, r * 0.72],
        [h - 0.17, r * 0.37],
      ],
      W,
      n,
      3
    );
    if (!simple && !icon)
      for (let j = 0; j < 2; j++) {
        const dir = radial(((id * 0.61) % 1) - 1.04 + j * 1.73),
          length = (0.17 + 0.115 * ((j + id) % 2)) * h;
        const top = plus(plus(c, Y, h), dir, 0.86 * r);
        turn(
          top,
          [
            [-length, 0.08 * r],
            [-length + 0.21, 0.19 * r],
            [-0.39, 0.145 * r],
            [-0.19, 0.135 * r, undefined, -0.047],
          ],
          W,
          6,
          3,
          Y,
          dir
        );
      }
    flame(plus(c, Y, h - 0.1), Math.min(3.95, 3.25 * r), r + id, Math.min(1.25, r * 0.8));
  }
  function pan(c, r, id, short = false, ends = 3) {
    let profile = short
      ? [
          [-3.85, 0.63],
          [-3, 0.95],
          [-2.05, 2.69, A],
          [-1.73, 2.69, B],
          [-2.15, 1.34, A],
          [-0.43, 1.24],
          [-0.39, 1.46, B],
          [0.08, 1.46, B],
          [0.08, 0.87, A],
        ]
      : [
          [-4.5, 0.6],
          [-4.2, 1.02, B],
          [-3.82, 0.88, A],
          [-3.5, 1.49],
          [-2.7, 2.55, A],
          [-2.13, 3.62, A],
          [-1.85, 3.59, B],
          [-1.83, 3.29, B],
          [-2.46, 1.45, A],
          [-0.57, 1.26],
          [-0.4, 1.56, B],
          [0.01, 1.56, A],
          [0.14, 1.32, B],
          [0.14, 0.88, A],
        ];
    turn(
      c,
      profile.map(([h, w, k]) => [h * r, w * r, k]),
      I,
      short ? 8 : 12,
      ends
    );
  }
  function mount() {
    turn(
      O,
      [
        [0, 2.44],
        [0.57, 2.44],
        [0.84, 2.14, A],
        [1.02, 1.78],
        [1.2, 1.15, B],
        [2, 1.12],
      ],
      I,
      10,
      3,
      Z,
      X
    );
    for (let s of [1, -1]) {
      const v = times(Y, s);
      curve(
        [0, 0, 0.76],
        X,
        v,
        [
          [0, 0.64, 1.07],
          [0, 6.84, 0.83],
          [0, 8.1, 0.54],
        ],
        1
      );
      leaf([0, 7.3 * s, 0.57], times(X, s), v, Z, 5.47, 1.5, I);
      for (let d of [-1, 1]) {
        let u = times(X, d);
        curve(
          [0, 0, 0.52],
          u,
          v,
          [
            [0.21, 6.17],
            [0.91, 7.3],
            [1.96, 7.95],
            [2.93, 8.23],
            [3.61, 7.78],
            [3.82, 6.96],
            [3.4, 6.43],
            [2.91, 6.41, 0.51],
          ],
          0.4
        );
      }
      turn(
        [0, s * 5.7, 0.98],
        [
          [0, 0.48],
          [0.25, 0.48],
          [0.55, 0.14],
        ],
        B,
        6,
        3,
        Z,
        X
      );
      turn(
        [0, s * 8.99, 0.99],
        [
          [0, 0.32],
          [0.29, 0.08],
        ],
        B,
        6,
        3,
        Z,
        X
      );
    }
  }
  function wall() {
    mount();
    for (let s of [-1, 1]) {
      // Spread the arms without stretching the cups, wax or scroll section.
      const dir = large ? [s * 26 / 17.35, 0, 16.55 / 17.35] : unit([s * 11.2, 0, 13.4]),
        a = [0, 0, 1.45];
      const at = span(a, dir, Y);
      // Reverse volute and folded foot brace. Both meet the iron wall spine.
      curve(
        a,
        dir,
        Y,
        [
          [0.1, -2.12],
          [2.5, -2.82],
          [4.4, -4.32],
          [6.3, -6.02],
          [8.7, -7.27],
          [11.3, -7.68],
          [13.61, -7.33],
          [15.52, -6.13],
          [16.71, -4.3],
          [17.32, -2.7],
        ],
        0.88
      );
      curve(
        a,
        dir,
        Y,
        [
          [-0.22, -6],
          [1.46, -7.8],
          [3.38, -9.29],
          [5.86, -9.97],
          [8.16, -9.39],
          [9.79, -8.01],
          [10.19, -6.24],
          [9.71, -4.79],
          [8.7, -4.05],
          [7.47, -4.19],
          [6.85, -5.22],
          [7.21, -5.96],
          [7.94, -5.92, 0.72],
        ],
        0.56
      );
      curve(
        a,
        dir,
        Y,
        [
          [11.3, -7.62],
          [13.06, -8.81],
          [15.11, -9.25],
          [16.81, -8.8],
          [17.72, -7.73],
          [17.68, -6.29],
          [16.91, -5.72],
          [16.29, -6.1, 0.58],
        ],
        0.48
      );
      turn(
        at(10, -7.65),
        [
          [-1.06, 0.79],
          [1.11, 0.79],
        ],
        A,
        6,
        3
      );
      const c = at(17.35, 1.04);
      pan(c, 1.07, s);
      taper(c, 12.65 + s * 0.25, 1.07, 2 + s);
    }
    if (large) {
      // The third socket sits slightly higher, on the forward return.
      curve(O, Z, Y, [[1, -3], [4, -4.5], [9, -7.2], [14, -8.6], [18, -8],
        [21.6, -6], [23.4, -3], [24, .4]], .92);
      curve(O, Z, Y, [[1, -7.3], [4.5, -9], [8, -9.5], [12, -8.3],
        [14.5, -6.2], [14.7, -4.5], [13.4, -3.6], [12, -4], [12, -5]], .56, A);
      const centre = [0, 4, 24];
      pan(centre, 1.07, 4);
      taper(centre, 13.65, 1.12, 4);
    }
  }
  function grandDesk() {
    // The three feet are splayed beneath the lowest pair of arms. The rear
    // foot keeps the two front toes clear of the centre pendant in elevation.
    for (let i = 0; i < 3; i++) {
      const dir = radial((i + .5) * T / 3), at = span(O, dir, Y);
      turn(at(12, 0), [[0, 1.88], [.5, 1.88, B], [.89, 1.61, A], [1.38, 1.04], [2.28, 1]], I, 8);
      curve(O, dir, Y, [
        [.5, 9, 1.8], [3.15, 8.78, 1.7], [5.62, 7.9, 1.46], [7.46, 6.36],
        [9.12, 3.98], [10.25, 2.9], [11.83, 2.36], [13.18, 2.56, 1],
        [14.01, 3.37, .84], [13.94, 4.31, .65], [13.29, 4.82, .5], [12.74, 4.55, .35],
      ], 1.23);
      leaf(at(1.15, 9.42), cross(Y, dir), unit(plus(dir, Y, -.6)),
        unit(plus(Y, dir, .6)), 8.3, 1.34, A, .7);
    }

    // The brass rings pick out the three springing points on the iron shaft.
    // The open neck meets the central drip tray on a shared twelve-sided rim.
    const centre = [0, 59.5, 0], crown = 1.38;
    const stem = [
      [4, .18], [5.25, 1.55, B], [5.64, 1.61, A], [6.4, 1.36],
      [7.47, 2.76], [8.8, 3.32, A], [9.42, 3.34, B], [10.2, 2.48, A],
      [10.62, 2.65, B], [11.17, 2.1], [17.5, 1.42],
    ];
    for (const h of [20, 28.5, 37]) stem.push(
      [h - 2.1, 1.64], [h - 1.73, 2.1, B], [h - .55, 2.54, A],
      [h + .55, 2.54], [h + 1.4, 1.88, A], [h + 1.78, 2, B], [h + 2, 1.4]
    );
    stem.push([45.5, 1.05], [46.12, 1.77, A], [46.6, 1.85, B], [47.55, 2.55, A],
      [48.18, 2.44, B], [49.75, 1.04, A], [centre[1] - 4.5 * crown, .6 * crown]);
    turn(O, stem, I, 12, 1);
    pan(centre, crown, 0, false, 2);
    taper(centre, 20.35, 1.48, 0);

    // Each pair has its own sweep and a smaller returning volute. Keeping the
    // cups on separate vertical axes leaves all seven flames clear of the iron.
    const arms = [
      {
        x: 13, y: 53, r: 1,
        bow: [[1.4, 37], [3.74, 36.4], [5.64, 36.46], [7.29, 37.2],
          [8.58, 38.6], [9.53, 40.6], [10.34, 43.4], [11.36, 45.66], [13, 47.2]],
        scroll: [[2.15, 36.9], [3.9, 37.71], [5.02, 39.3], [5.27, 41.11],
          [4.97, 42.45], [5.34, 43.66], [6.27, 44.16], [7.23, 43.91],
          [7.64, 43.12, .46], [7.21, 42.54, .34]],
        bud: [8.2, 38.2, .04, 3.45],
      },
      {
        x: 26.5, y: 45, r: 1.04,
        bow: [[1.4, 28.5], [4.43, 27.32], [7.34, 26.87], [10.31, 27.18],
          [13.28, 28.46], [15.64, 30.63], [17.78, 33.79], [19.65, 35.59],
          [21.95, 36.48], [24.08, 36.98], [25.55, 37.72], [26.5, 39.13]],
        scroll: [[2.09, 28.36], [4.52, 29.51], [7.16, 31.98], [9.64, 33.13],
          [11.62, 33.03], [12.81, 31.85], [12.72, 30.15], [11.6, 29.16],
          [10.22, 29.15], [9.42, 30.09, .53], [9.72, 31.08, .42], [10.66, 31.05, .31]],
        bud: [17.74, 33.65, .21, 5.43],
      },
      {
        x: 40, y: 37, r: 1.1,
        bow: [[1.5, 20], [4.16, 19.12], [8.28, 17.04], [12.19, 15.82],
          [16.23, 15.67], [20.07, 16.71], [23.11, 18.67], [26.32, 22.28],
          [29.59, 25.27], [32.43, 26.76], [35.21, 27.24], [37.36, 27.77],
          [39.12, 28.94], [40, 30.72]],
        scroll: [[2, 20], [5.95, 20.04], [9.54, 21.39], [13.57, 23.51],
          [17.19, 24.13], [19.68, 23.38], [21.07, 21.61], [21, 19.77],
          [19.72, 18.23], [17.97, 17.91], [16.37, 18.86], [16.1, 20.39],
          [16.91, 21.51], [18.05, 21.45, .52], [18.48, 20.57, .41], [17.96, 20.01, .31]],
        bud: [29.43, 25.26, .3, 6.4],
      },
    ];
    for (const [index, { x, y, r, bow, scroll, bud }] of arms.entries()) {
      for (const sign of [-1, 1]) {
        const dir = times(X, sign), cup = [x * sign, y, 0];
        const id = index * 2 + (sign < 0 ? 1 : 2);
        curve(O, dir, Y, bow, .96 + .09 * index);
        curve(O, dir, Y, scroll, .61, A);
        const axis = unit(plus(Y, dir, bud[2]));
        leaf([bud[0] * sign, bud[1], 0], cross(axis, Z), axis, Z, bud[3], .87 + .14 * index, B, .54);
        // Each pendant knop closes the tray at its exact lower rim.
        turn(cup, [[-10.37 * r, .13], [-8.5 * r, 1.07, A], [-8.12 * r, 1.08, B],
          [-7.52 * r, .81], [-6.71 * r, 1.36, A], [-5.8 * r, 1.31],
          [-5.36 * r, 1.08, B], [-4.5 * r, .6 * r]], I, 12, 1);
        pan(cup, r, id, false, 2);
        taper(cup, 17.4, 1.21, id);
      }
    }
  }
  function desk() {
    if (grand) return grandDesk();
    // Three swept feet spring from the lower knop. The central stem is
    // deliberately slim between the turned bronze collars.
    for (let j = 0; j < 3; j++) {
      const v = radial(((j + 0.5) * T) / 3),
        at = span(O, v, Y);
      curve(
        O,
        v,
        Y,
        [
          [0.22, 5.15, 1.16],
          [2.34, 5.08, 1.05],
          [3.9, 4.58],
          [4.97, 3.58],
          [5.49, 2.31],
          [5.93, 1.55],
          [6.85, 1.22],
          [7.48, 1.43, 0.64],
          [7.6, 1.96, 0.4],
        ],
        0.84
      );
      turn(
        at(6.29, 0),
        [
          [0, 1.12],
          [0.41, 1.1],
          [0.77, 0.71, A],
          [1.31, 0.66],
        ],
        I,
        8,
        3
      );
      leaf(at(0.13, 6.5), cross(Y, v), unit(plus(v, Y, -0.6)), unit(plus(Y, v, 0.6)), 5.7, 0.91, A, 0.36);
    }
    turn(
      O,
      [
        [2.64, 0.14],
        [3.66, 1.06, B],
        [4.45, 1.56],
        [5.81, 1.89],
        [6.18, 1.58, A],
        [6.48, 1.68, B],
        [6.76, 1.05, A],
        [10.95, 0.72],
        [11.13, 1.21, B],
        [11.47, 1.22],
        [12.12, 1.96, A],
        [12.43, 1.98, B],
        [13.11, 1.14, A],
        [13.46, 1.21, B],
        [13.57, 0.86],
        [16.9, 0.85],
        [17.27, 1.51, B],
        [17.51, 1.51, A],
        [18.09, 2.3],
        [18.86, 4.79, A],
        [19.71, 5.28, A],
        [20.01, 5.17, B],
        [20.01, 4.93, B],
        [19.33, 4.38, A],
        [18.87, 1.96, A],
        [20.98, 1.7],
        [21.14, 1.96, B],
        [21.67, 1.88, A],
        [21.81, 1.39, B],
      ],
      I,
      12,
      3
    );
    taper([0, 21.73, 0], large ? 20.9 : 14.98, 1.37, 2);
    if (large) for (let sign of [-1, 1]) {
      const side = times(X, sign);
      curve(O, side, Y, [[0, 12.5], [3, 12], [6, 10.3], [8, 9.7],
        [10.7, 10.2], [12.7, 11.8], [13.8, 14.1], [14, 17.2]], .91);
      curve(O, side, Y, [[1, 11.9], [2, 10.7], [4.5, 9.3], [7.2, 9.7],
        [9.8, 11.4], [10, 13.3], [9, 14.2], [7.6, 14], [7.5, 13]], .48, A);
      const cup = [14 * sign, 20.55, 0];
      pan(cup, 1.03, 2 + sign);
      taper(cup, 13.62 + sign * .26, 1.11, 2 + sign);
    }
  }
  function sling(a, b, u) {
    // Alternating welded oval links. The line serves as the axis of tension.
    const v = unit(plus(b, a, -1)),
      len = Math.hypot(...plus(a, b, -1));
    if (icon) return bar([a, b], u, 0.69, I);
    // Continue alternating pairs so the end links meet the same anchors.
    const links = rise ? 12 + 2 * Math.round((rise - 12) / 12) : 10;
    const step = len / links,
      half = step * 0.5 + 0.214;
    for (let i = 0; i <= links; i++) {
      const p = plus(a, v, step * i);
      const side = i % 2 ? cross(u, v) : u;
      const shape = loop(p, v, side, half, 1.33, 8, 0);
      bar(shape, cross(v, side), 0.31, i === 0 || i === links ? A : I, 4, true);
    }
  }
  function pendant() {
    if (part === 'canopy') {
      turn(
        O,
        [
          [-10.2, 0.43],
          [-9.58, 2.21, A],
          [-8.6, 2.41, B],
          [-7.33, 1.56],
          [-5.13, 1.88],
          [-3.58, 3.4, A],
          [-2.03, 5.59],
          [-1.73, 6.09, B],
          [-1.18, 6.21],
          [-0.52, 5.78],
          [0, 5.77],
        ],
        I,
        12,
        3
      );
      return;
    }
    if (part === 'bottom') {
      // Suspension hub where the single extension chain fans into three stays.
      turn(
        O,
        [
          [-10.2, 0.43],
          [-9.58, 2.21, A],
          [-8.6, 2.41, B],
          [-7.33, 1.56],
          [-5.13, 1.88],
          [-4.42, 2.31, A],
          [-3.76, 2.18, B],
          [-2.8, 1.11],
          [-1.21, 1.11],
          [0, 1.44, A],
        ],
        I,
        12,
        3
      );
      return;
    }
    // Larger wheels use the same single central suspension and three stays.
    const extra = large ? 31.92 : 0, count = large ? 16 : 8;
    turn(
      O,
      [
        [-57.17, extra + 31.32],
        [-57.17, extra + 32.58],
        [-56.67, extra + 32.84, A],
        [-56.29, extra + 32.54, B],
        [-53.57, extra + 32.54, I],
        [-53.36, extra + 32.82, A],
        [-53.01, extra + 32.62, B],
        [-53.01, extra + 31.32],
        [-57.17, extra + 31.32],
      ],
      I,
      large ? 64 : 40,
      0
    );
    for (let j = 0; j < 3; j++) {
      const v = radial((j * T) / 3 + 0.151),
        at = span(O, v, Y);
      const start = faces.length;
      sling(at(2, rise - 7), at(extra + 31.94, -52.38), cross(Y, v));
      if (stays) stays.push(...faces.splice(start));
      turn(
        at(extra + 31.94, -52.3),
        [
          [-9.28, 0.18],
          [-6.25, 1.15, A],
          [-4.73, 1.24, B],
          [-4.36, 1.19],
          [-0.66, 1.02],
          [-0.14, 1.29, A],
          [0.48, 1.17, B],
        ],
        I,
        6,
        3
      );
    }
    for (let i = 0; i < count; i++) {
      const v = radial(((i + 0.5) * T) / count + 0.151),
        at = span(O, v, Y);
      const c = at(extra + 31.92, -49.94);
      pan(c, 1.04, i, true);
      taper(c, 12.38 + 0.78 * sin(i * 1.9), 1.04, i, true);
      turn(
        at(extra + 32.28, -54.93),
        [
          [0, 0.85],
          [0.68, 0.85, A],
          [1.23, 0.31, B],
        ],
        A,
        6,
        3,
        v,
        Y
      );
    }
  }
  // Alternate the links by a quarter turn. Sixteen links per metre keeps
  // the pitch and orientation continuous at the seam of adjacent blocks.
  if (type === 'chain') {
    const { first, metal } = part;
    for (let i = first; i < 16; i++) {
      const side = i % 2 ? X : Z;
      const shape = loop([0, -2 - 4 * i, 0], Y, side, 2.32, 1.21, 10, 0);
      bar(shape, cross(Y, side), 0.36, metal, 4, true);
    }
  } else ({ desk, wall, pendant })[type]();
  return faces;
};
