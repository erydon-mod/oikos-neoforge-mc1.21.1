'use strict';
// The axis of each tube section is local X. All positions use 64 parts per block.
module.exports = function build(type, part = 'body', icon = false, large = false, { rise = 0, stays } = {}) {
  const faces = [],
    cos = Math.cos,
    sin = Math.sin,
    pi = Math.PI,
    tau = pi * 2;
  const X = [1, 0, 0],
    Y = [0, 1, 0],
    Z = [0, 0, 1],
    A = 'dark',
    B = 'bronze',
    C = 'antique',
    G = 'glass';
  const add = (p, q) => p.map((v, i) => v + q[i]),
    mul = (p, t) => p.map((v) => v * t),
    unit = (p) => mul(p, 1 / Math.hypot(...p)),
    sub = (p, q) => add(p, mul(q, -1));
  const cross = ([x, y, z], [a, b, c]) => [y * c - z * b, z * a - x * c, x * b - y * a];
  let point = (p) => p;
  function local(o, u, v, w, callback) {
    const before = point;
    point = ([x, y, z]) => before(add(o, add(mul(u, x), add(mul(v, y), mul(w, z)))));
    callback();
    point = before;
  }
  function face(k, ...ps) {
    faces.push({ kind: k, pts: ps.map(point) });
  }
  function strip(a, b, k, omit = () => false) {
    for (let i = 0; i < a.length; i++)
      if (!omit(i)) {
        let j = (i + 1) % a.length;
        face(k, a[i], a[j], b[j], b[i]);
      }
  }
  function cap(r, k) {
    for (let i = 0; i < r.length / 2 - 1; i++)
      face(k, r[i], r[i + 1], r[r.length - 2 - i], r[r.length - 1 - i]);
  }
  function lathe(p, axis, profile, k = A, n = 16, caps = 3, stretch = 0) {
    if (icon) n = n >= 24 ? 10 : n >= 14 ? 8 : 4;
    let u = unit(cross(Math.abs(axis[1]) > 0.9 ? X : Y, axis)),
      v = cross(axis, u);
    // Round-ended, flat-sided sections are used on the backplate and foot.
    if (stretch) {
      u = X;
      v = cross(axis, u);
    }
    let prev;
    for (let [s, r, colour] of profile) {
      const ring = Array.from({ length: n }, (_, i) => {
        let t = (tau * (i + (stretch ? 0.5 : 0))) / n;
        return add(
          add(p, mul(axis, s)),
          add(mul(u, r * cos(t) + stretch * Math.sign(cos(t))), mul(v, r * sin(t)))
        );
      });
      if (prev) strip(prev, ring, colour || k);
      else if (caps & 1) cap([...ring].reverse(), k);
      prev = ring;
    }
    if (caps & 2) cap(prev, profile.at(-1)[2] || k);
  }
  function tube(p, q, r, k = A, n = 10) {
    lathe(
      p,
      unit(sub(q, p)),
      [
        [0, r],
        [Math.hypot(...sub(p, q)), r],
      ],
      k,
      n
    );
  }
  function arc(path, k = A, n = 10) {
    if (icon) n = 4;
    let prev;
    for (let i = 0; i < path.length; i++) {
      const [y, z, r] = path[i],
        [a, b] = path[Math.max(0, i - 1)],
        [c, d] = path[Math.min(path.length - 1, i + 1)];
      let N = unit([0, d - b, a - c]);
      const ring = Array.from({ length: n }, (_, j) =>
        add([r * cos((tau * j) / n), y, z], mul(N, r * sin((tau * j) / n)))
      );
      if (prev) strip(prev, ring, k);
      prev = ring;
    }
  }
  function plate() {
    lathe(
      [0, 0, 0],
      Z,
      [
        [0, 2.52],
        [0.25, 2.52],
        [0.33, 2.68],
        [1.22, 2.68],
        [1.45, 2.46],
      ],
      A,
      20,
      3,
      4.1
    );
    lathe(
      [0, 0, 1.4],
      Z,
      [
        [0, 1.24],
        [0.44, 1.24],
        [0.56, 1.12, C],
        [0.71, 0.99, B],
        [1, 0.79],
      ],
      A,
      14,
      2
    );
    for (let x of [-5.25, 5.25])
      lathe(
        [x, 0, 1.44],
        Z,
        [
          [0, 0.32],
          [0.11, 0.27],
        ],
        C,
        8,
        2
      );
  }
  // A spun bronze housing closed at both ends. Two real cut-outs and return
  // lips keep the body dark from above. The two lamps face away from the joint.
  function capsule(length, r, pendant = false) {
    let h = length / 2,
      shoulder = h - r,
      end = shoulder - 0.32,
      gap = pendant ? 2.5 : 2.05;
    const n = icon ? 8 : 20,
      slot = icon ? 2 : 6,
      open = (i) => i >= slot && i < n - slot;
    const ring = (x, rad) =>
      Array.from({ length: n }, (_, i) => [x, rad * cos((tau * i) / n), rad * sin((tau * i) / n)]);
    for (const sign of [-1, 1]) {
      local([0, 0, 0], mul(X, sign), Y, mul(Z, sign), () => {
        function band(x1, r1, x2, r2, k, omit) {
          strip(ring(x1, r1), ring(x2, r2), k, omit);
        }
        band(0, r, gap - 0.32, r, A);
        band(gap - 0.32, r, gap - 0.245, r - 0.07, A);
        band(gap - 0.245, r - 0.07, gap - 0.123, r - 0.07, pendant ? B : C);
        band(gap - 0.123, r - 0.07, gap, r, A);
        band(gap, r, end, r, A, open);
        band(end, r, shoulder, r, A);
        let a = shoulder,
          b = r;
        const segments = icon ? 2 : 5;
        for (let i = 1; i <= segments; i++) {
          let t = (i * pi) / (2 * segments),
            xx = shoulder + r * sin(t),
            rr = Math.max(0.06, r * cos(t));
          band(a, b, xx, rr, A);
          a = xx;
          b = rr;
        }
        cap(ring(a, b), A);
        const rin = r - 0.27;
        band(gap, r, gap, rin, C, (i) => !open(i));
        band(end, rin, end, r, C, (i) => !open(i));
        band(end, rin, gap, rin, C, open);
        for (let i of [slot, n - slot]) {
          let q = [ring(gap, r)[i], ring(end, r)[i], ring(end, rin)[i], ring(gap, rin)[i]];
          face(C, ...(i === slot ? q.reverse() : q));
        }
        cap(ring(gap, rin), C);
        cap(ring(end, rin).reverse(), C);
        lathe(
          [0, -r * 0.08, 0],
          X,
          [
            [gap - 0.02, r * 0.52],
            [gap + 0.57, r * 0.52],
            [gap + 0.72, r * 0.43, B],
          ],
          C,
          10,
          2
        );
        let l = end - gap - 1.1;
        lathe(
          [gap + 0.55, -0.08 * r, 0],
          X,
          [
            [0, r * 0.35],
            [l * 0.09, r * 0.45],
            [l * 0.19, r * 0.59],
            [l * 0.78, r * 0.59],
            [l * 0.92, r * 0.52],
            [l * 0.99, r * 0.25],
            [l, 0.06],
          ],
          pendant ? G : 'bulb',
          10,
          2
        );
      });
    }
  }
  if (type === 'picture') {
    plate();
    tube([0, 0, 2], [0, 0, 15.5], 0.62);
    lathe(
      [0, 0, 12],
      Z,
      [
        [0, 0.69],
        [0.16, 0.85],
        [0.91, 0.85],
        [1.05, 0.78, B],
        [1.6, 0.78],
        [1.74, 0.6],
      ],
      A,
      14
    );
    arc([
      [0, 15, 0.62],
      [-0.1, 16.9, 0.62],
      [-0.42, 18.3, 0.62],
      [-1.25, 19.9, 0.62],
      [-2.65, 21.32, 0.62],
      [-4.27, 22.2, 0.62],
      [-5.4, 22.53, 0.62],
    ]);
    lathe(
      [0, -5.4, 22.5],
      Y,
      [
        [-0.24, 0.94],
        [0.13, 0.94],
        [0.44, 0.75, C],
      ],
      A,
      12
    );
    // Roll the whole hollow section towards the picture. The slot and the
    // two lamps, including the rim returns, follow the beam.
    const roll = (28 * pi) / 180;
    local([0, -7.65, 22.5], X, [0, cos(roll), sin(roll)], [0, -sin(roll), cos(roll)], () => {
      capsule(large ? 80 : 40, 2.65);
    });
  } else if (type === 'flush') {
    // Widen the opal field. Keep the projection and rolled edge low.
    if (large) point = ([x,y,z]) => {
      const r = Math.hypot(x,z);
      const wide = r >= 13.3 ? r + 17.36 : r * (1 + 17.36/13.3);
      const factor = r < .01 ? 1 : wide / r;
      return [x * factor, y, z * factor];
    };
    const down = [0, -1, 0];
    lathe(
      [0, 0, 0],
      down,
      [
        [0, 12.2],
        [1.4, 12.2],
        [1.56, 11.8],
        [1.56, 15.1],
        [1.9, 16.3],
        [2.52, 16.98],
        [3.33, 17.31],
        [4.46, 17.36],
        [5.12, 17.2],
        [5.27, 17.14, B],
        [5.71, 16.88],
        [6.05, 16.37],
        [6.22, 15.76],
        [6.22, 13.78],
        [6.05, 13.45, C],
        [5.53, 13.41, B],
      ],
      A,
      40,
      1
    );
    lathe(
      [0, 0, 0],
      down,
      [
        [5.45, 13.42],
        [6.2, 13.37],
        [6.72, 12.87],
        [7.17, 11.45],
        [7.62, 8.15],
        [7.92, 4.02],
      ],
      G,
      40,
      2
    );
  } else if (type === 'pendant') {
    let down = [0, -1, 0];
    if (part === 'canopy') {
      lathe(
        [0, 0, 0],
        down,
        [
          [0, 2.45],
          [0.54, 2.65],
          [1.9, 2.65],
          [2.24, 2.36],
        ],
        A,
        20,
        3,
        rise ? 16.1 : 33.1
      );
    }
    for (let x of [-32, 32]) {
      const section = {
        canopy: [
          [2.12, 0.84],
          [2.6, 0.84],
          [3.26, 0.48, B],
          [3.36, 0.24],
        ],
        rod: [
          [0, 0.24],
          [64, 0.24],
        ],
        top: [
          [3.36, 0.24],
          [64, 0.24],
        ],
        bottom: [
          [0, 0.24],
          [3.36, 0.24],
        ],
        body: [
          [3.36, 0.24],
          [41.46, 0.24],
          [41.62, 0.71, C],
          [42.29, 0.71, B],
          [42.48, 0.95],
          [43.75, 0.95],
        ],
      };
      // Inside a coffer the narrower bar clears the perimeter moulding.
      // Fan the cords back out to the original centres on the light.
      const anchor = rise ? Math.sign(x) * 15 : x;
      if (part === 'body' || part === 'top') {
        const start = faces.length;
        if (rise > 12) {
          // The new sloping stays join vertical sockets and rods. Use
          // their horizontal end rings exactly, with no internal caps.
          const ring = (centre, y) => Array.from({length: 10}, (_, i) =>
            [centre + .24 * sin(tau * i / 10), y, -.24 * cos(tau * i / 10)]);
          strip(ring(anchor, rise - 3.36), ring(x, -section[part][1][0]), A);
        } else {
          tube([anchor, rise - 3.36, 0], [x, -section[part][1][0], 0], 0.24, A);
        }
        if (stays) stays.push(...faces.splice(start));
        if (part === 'top') continue;
        section.body.shift();
      }
      lathe([part === 'canopy' ? anchor : x, 0, 0], down, section[part], A, 10, 0);
    }
    if (part !== 'body') return faces;
    // The long pendant doubles its lit length on a pair of yoked rails.
    // Independent cords would foul the coffer and break the extension rods.
    if (large) for (const x of [-32,32]) {
      tube([x,-43, -12], [x,-43,12], .82, A);
      for (const z of [-12,12]) tube([x,-42.8,z], [x,-44.6,z], .95, B);
    }
    for (const z of large ? [-12,12] : [0]) {
      local([0, -47, z], X, Y, Z, () => capsule(112, 3.84, true));
    }
  } else if (type === 'wall') {
    local([0, 0, 0], Y, [-1, 0, 0], Z, plate);
    arc([
      [0, 2, 0.71],
      [0, 7.1, 0.71],
      [-0.16, 8.4, 0.71],
      [-0.6, 9.29, 0.71],
      [-1.5, 10.25, 0.71],
      [-2.3, 10.63, 0.71],
    ]);
    lathe(
      [0, -1.6, 10.5],
      X,
      [
        [-1.3, 0.8],
        [-1.18, 0.97],
        [-0.8, 0.97],
        [-0.68, 0.81, B],
        [0.68, 0.81],
        [0.8, 0.97, B],
        [1.18, 0.97],
        [1.3, 0.8],
      ],
      C,
      12
    );
    const a = 0.075;
    // Twin independently spun downlights on one axle.
    if (large) tube([-6,-1.6,10.5], [6,-1.6,10.5], .68, B);
    for (const x of large ? [-6,6] : [0]) {
      if (large) tube([x,-1.6,10.5], [x,-2.7,10.5], .81, A);
      local([x, -2.08, 10.52], X, [0, cos(a), sin(a)], [0, -sin(a), cos(a)], () => {
        let down = [0, -1, 0];
        lathe(
          [0, 0, 0],
          down,
          [
            [0, 1.08],
            [0.6, 1.08],
            [0.91, 0.91, B],
            [1.08, 1.22],
            [1.49, 2.32],
            [2.1, 3.41],
            [3.2, 4.43],
            [4.48, 5.02],
            [5.8, 5.21],
            [11.84, 5.21],
            [11.99, 5.08],
            [12.22, 5.08, B],
            [12.38, 5.21],
            [15.62, 5.21],
            [16.06, 5.02],
            [16.24, 4.71],
            [16.24, 4.26],
            [16, 4.08, B],
            [15.11, 3.84, C],
          ],
          A,
          24,
          1
        );
        lathe(
          [0, 0, 0],
          down,
          [
            [15, 3.91],
            [15.63, 3.78],
            [16, 3.26],
            [16.2, 1.9],
          ],
          G,
          20,
          2
        );
      });
    }
  } else if (type === 'desk') {
    // Lift the stem clear of the new broad reflector. Keep the neck,
    // end fittings and switch at their original gauge.
    if (large) point = ([x,y,z]) => [x * 1.5, y, -4.82 + (z + 4.82) * 1.5];
    // Spun dish and a continuous bent stem. There is no pivot or counterweight.
    const down = [0, -1, 0];
    lathe(
      [0, 0, -4.82],
      Y,
      [
        [0, 7.26],
        [0.46, 7.26],
      ],
      'black',
      28
    );
    lathe(
      [0, 0, -4.82],
      Y,
      [
        [0.4, 7.54],
        [0.66, 7.97],
        [0.86, 7.97, C],
        [0.9, 8.12],
        [1.45, 8.12],
        [1.84, 7.75],
        [2.01, 7.1],
      ],
      A,
      32
    );
    if (large) point = ([x,y,z]) => [x, y + 14 * Math.max(0, Math.min(1, (y - 4)/10)), z];
    lathe(
      [0, 0, -9.45],
      Y,
      [
        [2, 1.81],
        [2.37, 1.81],
        [2.58, 1.32, C],
        [3.18, 1.12],
        [3.4, 0.78, B],
      ],
      A,
      16,
      2
    );
    lathe(
      [0, 0, -0.35],
      Y,
      [
        [2.0, 1.05],
        [2.46, 1.05],
        [2.61, 0.82, B],
        [2.62, 0.67],
        [2.92, 0.67, C],
      ],
      A,
      14,
      2
    );
    const loop = [
      [2.96, -9.45, 0.76],
      [11, -9.45, 0.76],
      [20, -9.45, 0.76],
    ];
    for (let i = 0; i <= 14; i++) {
      const phase = (pi * i) / 16;
      loop.push([23.4 + 9.9 * sin(phase), 0.45 - 9.9 * cos(phase), 0.76]);
    }
    arc([...loop, [26.0, 10.18, 0.76], [24.7, 10.35, 0.76]], A, 12);
    lathe(
      [0, 24.3, 10.34],
      Y,
      [
        [0.14, 1.53],
        [0.67, 1.53],
        [1.11, 1.05, C],
        [1.32, 1.05, B],
        [1.37, 0.76],
      ],
      A,
      16
    );
    // A shallow dome, with a brass reflector turned up inside the rolled rim.
    const t = -0.21;
    local([0, 24.84, 10.24], X, [0, cos(t), sin(t)], [0, -sin(t), cos(t)], () => {
      const socket = point;
      if (large) point = ([x,y,z]) => socket([2*x,y,1.48*z]);
      lathe(
        [0, 0, 0],
        down,
        [
          [0, 1.71],
          [0.22, 3.85],
          [0.62, 5.53],
          [1.37, 7.45],
          [2.55, 9.22],
          [3.72, 10.24],
          [4.9, 10.88],
          [5.78, 11.08],
          [6.51, 11.13],
          [6.65, 11.09, B],
          [6.78, 10.95, C],
          [6.8, 10.4],
          [6.48, 10.14, C],
          [5.97, 10.1, B],
          [5.38, 9.76, C],
          [4.35, 8.92, B],
          [3.6, 7.31],
          [2.85, 5.17],
          [2.46, 3.41],
          [2.25, 1.66],
        ],
        A,
        32,
        3
      );
      point = socket;
      lathe(
        [0, 0, 0],
        down,
        [
          [2.17, 1.76],
          [3.25, 1.74],
          [3.52, 1.5, B],
        ],
        C,
        12,
        2
      );
      lathe(
        [0, 0, 0],
        down,
        [
          [3.36, 1.43],
          [4.18, 2.3],
          [5.16, 2.56],
          [6.1, 2.28],
          [6.91, 1.61],
          [7.18, 0.86],
        ],
        'bulb',
        16,
        2
      );
    });
  }
  return faces;
};
