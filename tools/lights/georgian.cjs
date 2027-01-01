'use strict';

// Georgian companions to the Oikos reading-room picture light.
// Profiles and rod gauges are in 64ths of a block. +Y is up and +Z is towards the room.
module.exports = function georgian(type, part = 'body', icon = false, large = false, { rise = 0, stays } = {}) {
  const faces = [];
  const X = [1, 0, 0],
    Y = [0, 1, 0],
    Z = [0, 0, 1],
    DOWN = [0, -1, 0],
    O = [0, 0, 0];
  const B = type === 'desk' || type === 'urn' ? 'brass' : 'bronze',
    A = type === 'desk' ? 'brass' : 'antique',
    G = type === 'urn' ? 'silk_ivory' : 'selenephos',
    E = 'bulb';
  const add = (p, v, t = 1) => p.map((x, i) => x + t * v[i]);
  const sub = (a, b) => add(a, b, -1);
  const unit = (v) => v.map((x) => x / Math.hypot(...v));
  const cross = ([a, b, c], [x, y, z]) => [b * z - c * y, c * x - a * z, a * y - b * x];
  const mix = (a, b, t) => add(a, sub(b, a), t);
  const { cos, sin, PI } = Math;
  const list = (n, f) => Array.from({ length: n }, (_, i) => f(i));
  function face(kind, ...pts) {
    faces.push({ pts, kind });
  }
  function cap(ring, m) {
    for (let i = 0, n = ring.length; i < n / 2 - 1; i++)
      face(m, ring[i], ring[i + 1], ring[n - 2 - i], ring[n - 1 - i]);
  }
  function link(a, b, m, closed = true) {
    for (let i = 0, n = a.length; i < n - (closed ? 0 : 1); i++) {
      const j = (i + 1) % n;
      face(m, a[i], a[j], b[j], b[i]);
    }
  }
  function circle(p, u, v, n, r, flute = 0) {
    return list(n, (i) => {
      const angle = (2 * PI * i) / n,
        radius = i % 2 ? r - flute : r;
      return add(add(p, u, radius * cos(angle)), v, radius * sin(angle));
    });
  }
  // Each optional third field labels the metal, glass or lamp on the preceding interval.
  function turn(p, axis, n, steps, material = B, caps = 3, stretch = 1) {
    if (icon) n = n >= 20 ? 10 : 4;
    const u = unit(cross(Math.abs(axis[1]) > 0.95 ? X : Y, axis)),
      v = cross(axis, u).map((x) => x * stretch);
    let last;
    for (const [t, r, m = material, flute = 0] of steps) {
      const next = circle(add(p, axis, t), u, v, n, r, flute);
      if (last) link(last, next, m);
      else if (caps & 1) cap([...next].reverse(), material);
      last = next;
    }
    if (caps & 2) cap(last, steps.at(-1)[2] || material);
  }
  function rod(a, b, r, n = 8, m = B) {
    turn(
      a,
      unit(sub(b, a)),
      n,
      [
        [0, r],
        [Math.hypot(...sub(a, b)), r],
      ],
      m,
      0
    );
  }
  function curve(points, n) {
    return list(n + 1, (i) => {
      let a = points;
      while (a.length > 1) a = a.slice(1).map((p, j) => mix(a[j], p, i / n));
      return a[0];
    });
  }
  // The centre line may turn in all three axes. Project the reference direction
  // on the normal plane at every station to preserve tube radius.
  function wire(points, ref, r, n = 8, m = B, closed = false) {
    if (icon) n = 4;
    let last;
    for (let i = 0, L = points.length; i < L; i++) {
      const prev = points[i - 1] ?? (closed ? points[L - 2] : points[0]);
      const next = points[i + 1] ?? (closed ? points[1] : points[L - 1]);
      const tangent = unit(sub(next, prev)),
        v = unit(cross(tangent, ref)),
        u = cross(v, tangent);
      const here = circle(points[i], u, v, n, r);
      if (last) link(last, here, m);
      last = here;
    }
  }
  function acorn(p, axis, s = 1, n = 12) {
    turn(
      p,
      axis,
      n,
      [
        [0, 1.38],
        [0.36, 1.46],
        [0.67, 1.22],
        [0.68, 0.86, A],
        [1.2, 0.7],
        [1.37, 1.04],
        [1.73, 1.04],
        [1.82, 0.9, A],
        [2.35, 0.82],
        [2.9, 0.5],
        [3.18, 0.14],
      ].map(([y, r, c]) => [y * s, r * s, c]),
      B,
      3
    );
  }
  // Two astragals flank a warmer central band. Repeated around the bowl,
  // the wall pocket, the table foot and the ceiling roses.
  function gallery(p, axis, r, s, n) {
    turn(
      p,
      axis,
      n,
      [
        [0, -1],
        [0.08, -0.2],
        [0.37, 0.04],
        [0.64, -0.09],
        [0.76, -0.37],
        [2.02, -0.37, A],
        [2.19, 0.04],
        [2.54, 0.12],
        [2.82, -0.08],
        [2.94, -0.62],
        [2.97, -1.05],
      ].map(([t, w, m]) => [t * s, r + w * s, m]),
      B,
      0
    );
  }
  function canopy() {
    turn(
      O,
      DOWN,
      20,
      [
        [0, 7.72],
        [0.7, 7.72],
        [1.15, 7.38],
        [1.18, 6.57],
        [1.59, 6.17],
        [1.57, 5.67],
        [1.33, 5.3, A],
        [1.32, 3.74, A],
        [2.04, 3.28],
        [2.31, 2.95],
        [2.31, 2.48],
        [3.26, 1.45],
      ],
      B,
      3
    );
    acorn([0, -3.18, 0], DOWN, 0.99);
  }

  function ceiling(suspended) {
    // Wide and shallow. The gallery, links, rose and finial keep their gauge.
    const rim = suspended ? -38 : -1.1,
      k = (suspended ? 28.5 : 16.6) / 18.7,
      r = (large ? 2 : 1) * (suspended ? 28.5 : 16.6),
      radialScale = r / 18.7;
    const at = [0, rim, 0];
    if (suspended) {
      if (part === 'canopy') return canopy();
      if (part === 'bottom') {
        // Cast triple-stay junction below the central drop chain.
        turn(
          O,
          DOWN,
          20,
          [
            [0, 1.36],
            [0.61, 1.54],
            [1.06, 4.98],
            [1.63, 5.3, A],
            [2.1, 5.16],
            [2.6, 3.37],
            [3.3, 1.47],
          ],
          B,
          3
        );
        return acorn([0, -3.18, 0], DOWN, 0.99);
      }
      // Three stays end in oval links. Each is fixed to a cast lug on the gallery.
      for (const angle of [0.34, 0.34 + (2 * PI) / 3, 0.34 + (4 * PI) / 3]) {
        const radial = [cos(angle), 0, sin(angle)],
          lateral = cross(Y, radial);
        const start = faces.length;
        const a = add([0, rise - 1.21, 0], radial, 4.57),
          b = add([0, rim - 0.84, 0], radial, r - 0.38);
        const axis = unit(sub(b, a)),
          l = Math.hypot(...sub(a, b));
        const pin = add(b, axis, -0.47);
        turn(
          a,
          axis,
          8,
          [
            [0, 0.68],
            [0.68, 0.68],
            [1, 0.53],
            [1.24, 0.41],
            [2.64, 0.35],
            [2.77, 0.55],
            [3.23, 0.55],
            [3.39, 0.274],
            [l - 7.9, 0.274],
            [l - 7.7, 0.52],
            [l - 7.22, 0.52],
            [l - 7.02, 0.32],
            [l - 5.15, 0.32],
            [l - 4.81, 0.51],
            [l - 4.37, 0.46],
          ],
          B,
          3
        );
        const center = add(pin, axis, -2.04);
        wire(
          list(13, (i) => add(add(center, axis, 2.11 * cos((i * PI) / 6)), lateral, 1.03 * sin((i * PI) / 6))),
          unit(cross(axis, lateral)),
          0.212,
          6,
          B,
          true
        );
        if (stays) stays.push(...faces.splice(start));
        turn(
          b,
          Y,
          8,
          [
            [-1.57, 0.53],
            [-1.18, 0.74],
            [0.87, 0.73],
            [1.17, 0.51],
          ],
          B,
          3
        );
        // Narrow polished ribs continue the rod lines down the bowl.
        wire(
          [
            [2.72, 18.15],
            [4.98, 16.9],
            [7.53, 14.82],
            [9.65, 11.74],
            [11.11, 8.12],
            [11.96, 4.27],
            [12.14, 2.27],
          ].map(([d, t]) => add([0, rim - 2.93 - (d - 2.93) * k, 0], radial, t * radialScale)),
          lateral,
          0.3,
          6
        );
      }
    } else {
      turn(
        O,
        DOWN,
        24,
        [
          [0, r - 0.52],
          [0.4, r - 0.22],
          [1.38, r - 0.87],
        ],
        A,
        1
      );
    }
    gallery(at, DOWN, r, 1, 32);
    // The flush lamp retains its ceiling plate. The pendant has an open lip and a separate inner surface.
    const bowl = [
      [2.81, 17.96],
      [4.89, 16.82],
      [7.48, 14.76],
      [9.57, 11.7],
      [11.02, 8.07],
      [11.87, 4.22],
      [12.08, 2.54],
    ];
    const outer = bowl.map(([d, w]) => [2.93 + (d - 2.93) * k, w * radialScale, G]);
    if (suspended) {
      // Brass seating follows the Selenephos bowl down inside the gallery.
      turn(at, DOWN, 32, [[2.97, r - 1.05], [2.97, r - 1.29, A], [3.41, r - 1.53, G], ...outer.slice(1)], B, 2);
      const inner = outer
        .slice(0, 6)
        .reverse()
        .map(([y, r]) => [y - 0.76, r - 0.89, G]);
      turn(
        at,
        DOWN,
        32,
        [...inner, [2.06, r - 2.07, B], [0.49, r - 2.07, A], [0.08, r - 1.74, B], [0, r - 1, B]],
        G,
        1
      );
      // A concealed branched holder carries the lamps below the lip.
      const hub = add(at, DOWN, 15.14);
      turn(
        hub,
        Y,
        12,
        [
          [-0.88, 3.47],
          [0.79, 3.47],
          [1.35, 2.47],
          [3.29, 2.47],
          [3.68, 1.82],
        ],
        B
      );
      const count = large ? 6 : 3;
      for (let i = 0; i < count; i++) {
        const t = (i * PI * 2) / count,
          radial = [cos(t), 0, sin(t)];
        const a = add(add(hub, Y, 2.48), radial, 2.08),
          b = add(a, radial, large ? 19 : 8.7);
        rod(a, b, 0.66);
        lamp(b, 1.38);
      }
    } else {
      turn(at, DOWN, 32, [[0.02, r - 0.86], [2.62, r - 0.87, A], ...outer], B, 1);
    }
    const socket = add(at, DOWN, 2.93 + 8.71 * k);
    const finialScale = suspended ? 1.29 : 1;
    turn(
      socket,
      DOWN,
      20,
      [
        [0, 2.83],
        [0.49, 3.71],
        [0.84, 3.67],
        [1, 3.23],
        [1.14, 2.54, A],
        [1.46, 2.17],
        [1.47, 1.67],
        [1.79, 1.21],
      ].map(([d, r, m]) => [d * finialScale, r * finialScale, m]),
      B,
      0
    );
    acorn(add(socket, DOWN, 1.68 * finialScale), DOWN, 0.96 * finialScale);
  }

  function lamp(p, s) {
    const profile = (seq) => seq.map(([h, r, k]) => [h * s, r * s, k]);
    turn(
      p,
      Y,
      10,
      profile([
        [-0.68, 0.99],
        [-0.32, 1.16],
        [1.58, 1.16, A],
        [1.82, 1.32],
        [2.01, 1.12],
      ]),
      B
    );
    turn(
      p,
      Y,
      12,
      profile([
        [1.98, 0.94],
        [2.81, 1.05],
        [4.43, 1.8],
        [5.36, 1.94],
        [6.17, 1.73],
        [6.86, 1.18],
        [7.23, 0.43],
      ]),
      E,
      2
    );
  }

  // A demilune wall pocket. Its flat rear seats against the panel and its
  // ormolu swags curve around the stone from three small applied rosettes.
  function wall() {
    const segments = icon ? 8 : 28,
      top = 5.34;
    const edge = (d, r) =>
      list(segments + 1, (i) => {
        const a = (PI * i) / segments;
        return [r * cos(a), top - d, r * sin(a)];
      });
    const outline = [
      [0, 14.64],
      [0.07, 15.22],
      [0.35, 15.55],
      [0.65, 15.52],
      [0.79, 15.2],
      [1.09, 14.96],
      [2.49, 14.96, A],
      [2.63, 15.27],
      [2.99, 15.34],
      [3.22, 15.07],
      [3.3, 14.62],
      [3.53, 14.5, G],
      [5.36, 13.84, G],
      [7.42, 12.63, G],
      [9.29, 10.78, G],
      [10.82, 8.29, G],
      [11.84, 5.72, G],
      [12.26, 3.64, G],
      [12.37, 4.17],
      [12.75, 4.24],
      [12.97, 3.87],
      [13.01, 2.82],
      [13.56, 2.04, A],
      [13.97, 1.45],
      [14.27, 1.4],
      [14.38, 1.86],
      [14.82, 1.96],
      [15.14, 1.69],
      [16.17, 1.37],
      [16.98, 0.72],
      [17.29, 0.19],
    ];
    let previous;
    for (const [d, r, m = B] of outline) {
      const current = edge(d, r);
      if (previous) link(previous, current, m, false);
      previous = current;
    }
    // The bottom of the half-finial and the bowl floor are convex fans.
    function fan(row, centre, m, reverse = false) {
      for (let i = 0; i < segments; i++)
        if (reverse) face(m, row[i + 1], row[i], centre);
        else face(m, row[i], row[i + 1], centre);
    }
    fan(previous, [0, top - 17.3, 0], B);
    const liner = [
      [11.48, 4.4, G],
      [11.08, 5.39, G],
      [10.11, 7.9, G],
      [8.62, 10.26, G],
      [6.88, 12.01, G],
      [5.03, 13.04, G],
      [3.11, 13.68, G],
      [2.95, 13.86],
      [0.35, 13.86, A],
      [0.04, 14.15],
      [0, 14.64],
    ];
    previous = null;
    for (const [d, r, m = B] of liner) {
      const current = edge(d, r);
      if (previous) link(previous, current, m, false);
      else fan(current, [0, top - 11.61, 0], G, true);
      previous = current;
    }
    // Flat brass backing with two attachment bosses under the rim.
    let old;
    for (const [d, r] of outline) {
      const l = [-r, top - d, 0],
        q = [r, top - d, 0];
      if (old) face(A, old[0], old[1], q, l);
      old = [l, q];
    }
    const finialRear = [0, top - 17.3, 0];
    face(A, old[0], old[1], finialRear);
    // An inset return catches light on the back of the open bowl.
    old = null;
    for (const [d, r] of liner) {
      const l = [-r, top - d, 0.22],
        q = [r, top - d, 0.22];
      if (old) face(B, old[0], old[1], q, l);
      else face(B, [0, top - 11.61, 0.22], q, l);
      old = [l, q];
    }
    face(B, old[0], old[1], [14.64, top, 0], [-14.64, top, 0]);
    for (const sign of [-1, 1]) {
      // Four smaller holders follow the wider gallery in two pairs.
      for (const x of large ? [3.3, 8.8] : [5.29]) {
        const holder = [x * sign, large ? -.2 : -2.77, 6.37];
        rod([holder[0], holder[1], 0], holder, 0.54);
        lamp(holder, large ? .61 : .92);
      }
    }
    if (icon) return;
    // Each festoon sits just clear of the stone. Vary its radius with the bowl section.
    const position = (a, d, r) => [r * sin(a), top - d, r * cos(a)];
    for (const sign of [-1, 1]) {
      const path = list(19, (j) => {
        const t = j / 18,
          a = 1.29 * t * sign;
        const d = 2.81 + 4.56 * (4 * t * (1 - t));
        const i = outline.findIndex(([depth]) => depth >= d),
          [dl, rl] = outline[i - 1],
          [du, ru] = outline[i];
        return position(a, d, rl + ((ru - rl) * (d - dl)) / (du - dl) + 0.18);
      });
      wire(path, Y, 0.191, 6);
    }
    for (const a of [-1.29, 0, 1.29]) {
      const axial = [sin(a), 0, cos(a)],
        p = position(a, 2.34, 14.89);
      turn(
        p,
        axial,
        12,
        [
          [-0.43, 1.18],
          [0.26, 1.24],
          [0.45, 1.1],
          [0.46, 0.78, A],
          [0.64, 0.68],
          [0.83, 0.34],
        ],
        B,
        3
      );
      acorn(add(p, DOWN, 0.94), DOWN, a === 0 ? 0.87 : 0.6, 8);
    }
  }

  function desk() {
    // Classic reading lamp. A reeded pedestal carries the curved two-sided yoke.
    const foot = [0, 0, -1.4];
    gallery(foot, Y, 8.06, 0.62, 24);
    turn(
      foot,
      Y,
      24,
      [
        [0, 7.9],
        [1.63, 7.61],
        [1.83, 7.55],
        [2.52, 6.41],
        [2.85, 5.13],
        [2.99, 3.53],
        [3.25, 2.99],
        [3.62, 2.89],
        [3.67, 2.22],
        [4.25, 1.67],
      ],
      B,
      1
    );
    turn(
      foot,
      Y,
      16,
      [
        [4.14, 1.94],
        [4.59, 1.97],
        [4.84, 1.57],
        [5.21, 1.53],
        [5.49, 1.78],
        [6.06, 1.78],
        [6.35, 1.57, B, 0.27],
        [16.07, 1.31, A, 0.22],
        [16.26, 1.58],
        [16.75, 1.58],
        [16.94, 1.33],
        [17.46, 1.32],
        [17.8, 1.93],
        [18.64, 1.93],
        [19.31, 1.58],
        [19.46, 1.01],
      ],
      B,
      0
    );
    acorn(add(foot, Y, 19.21), Y, 0.82, 10);
    const h = [0, 29.44, 3.55],
      t = (14 * PI) / 180;
    const down = [0, -cos(t), sin(t)],
      along = [0, sin(t), cos(t)];
    for (const sign of [-1, 1]) {
      const side = [sign, 0, 0],
        end = add(h, side, 14.88);
      const path = curve(
        [
          [sign * 1.25, 18.25, -1.4],
          [sign * 9.07, 18.25, -1.4],
          [sign * 14.88, 19.38, 1.4],
          add(end, Y, -0.64),
        ],
        15
      );
      wire(path, Z, 0.56, 8);
      turn(
        end,
        Y,
        8,
        [
          [-2.49, 0.55],
          [-2.29, 0.77],
          [-1.52, 0.77],
          [-1.25, 0.58],
          [-0.63, 0.65],
        ],
        B,
        3
      );
      turn(
        h,
        side,
        12,
        [
          [11.38, 1.9],
          [12.08, 1.96],
          [12.36, 1.73],
          [12.42, 1.31],
          [13.16, 1.17],
          [13.4, 1.49],
          [13.83, 1.49],
          [13.9, 1.28, A],
          [15.7, 1.28],
          [15.97, 1.54],
          [16.43, 1.54],
          [16.72, 1.2],
          [16.79, 0.68],
          [17.05, 0.68],
          [17.47, 0.23],
        ],
        B,
        3
      );
    }
    // A spun brass barrel with rounded shoulders.
    // The shade is brass inside and out, with a rolled double bead under the lip.
    const point = (x, y, z) => add(add(add(h, X, x), down, -y), along, z);
    const n = icon ? 6 : 14;
    function shell(x, r) {
      const ring = list(n + 1, (i) => point(x, r * sin((i * PI) / n), r * cos((i * PI) / n)));
      return [point(x, -1.37, r), ...ring, point(x, -1.37, -r)];
    }
    let prev;
    for (const [x, r] of [
      [-12.09, 3.87],
      [-11.82, 4.67],
      [-11.32, 5.13],
      [-10.44, 5.38],
      [10.44, 5.38],
      [11.32, 5.13],
      [11.82, 4.67],
      [12.09, 3.87],
    ]) {
      const row = shell(x, r);
      if (prev) link(row, prev, B, false);
      prev = row;
    }
    // End cheek fans continue down to the rolled bead.
    for (const s of [-1, 1]) {
      const ring = shell(s * 12.09, 3.87);
      if (s > 0) ring.reverse();
      for (let j = 0; j < ring.length - 1; j++) face(B, point(12.09 * s, -1.37, 0), ring[j], ring[j + 1]);
    }
    let last;
    for (const [x, r] of [
      [11.57, 3.79],
      [10.94, 4.67],
      [10.31, 4.98],
      [-10.31, 4.98],
      [-10.94, 4.67],
      [-11.57, 3.79],
    ]) {
      const row = shell(x, r);
      if (last) link(row, last, B, false);
      last = row;
    }
    for (const s of [-1, 1]) {
      const ring = shell(s * 11.57, 3.79);
      if (s < 0) ring.reverse();
      for (let j = 0; j < ring.length - 1; j++) face(B, point(11.57 * s, -1.37, 0), ring[j], ring[j + 1]);
    }
    const flats = [
      [12.09, 3.87],
      [11.82, 4.67],
      [11.32, 5.13],
      [10.44, 5.38],
      [-10.44, 5.38],
      [-11.32, 5.13],
      [-11.82, 4.67],
      [-12.09, 3.87],
    ];
    const boundary = [
      ...flats,
      ...flats
        .slice()
        .reverse()
        .map(([x, z]) => [x, -z]),
    ];
    let lip;
    for (const [y, r] of [
      [-1.05, 0.994],
      [-1.19, 1.014],
      [-1.32, 1.014],
      [-1.39, 1.004],
      [-1.5, 1.018],
      [-1.69, 1.018],
      [-1.82, 1],
      [-1.82, 0.922],
      [-1.14, 0.908],
    ]) {
      const here = boundary.map(([x, z]) => point(x * r, y, z * r));
      if (lip) link(lip, here, B);
      lip = here;
    }
    // Brass bulb holder, two frosted lamps.
    turn(
      h,
      X,
      8,
      [
        [-2, 0.94],
        [-1.82, 1.05],
        [1.82, 1.05],
        [2, 0.94],
      ],
      B,
      3
    );
    rod(point(0, 0.9, 0), point(0, 5.1, 0), 0.62);
    for (const s of [-1, 1])
      turn(
        h,
        [s, 0, 0],
        8,
        [
          [1.98, 0.74],
          [3.23, 0.83],
          [4.27, 1.49],
          [6.91, 1.49],
          [7.91, 1.11],
          [8.51, 0.31],
        ],
        E,
        2
      );
    const pull = point(9.6, 1.4, 3.21);
    rod(add(pull, Y, 2.21), add(pull, DOWN, 11.55), 0.131, 6, A);
    for (let i = 4; i <= 10; i++)
      turn(
        add(pull, DOWN, i),
        DOWN,
        6,
        [
          [-0.18, 0.15],
          [0, 0.24],
          [0.18, 0.15],
        ],
        B,
        0
      );
    acorn(add(pull, DOWN, 11.32), DOWN, 0.42, 8);
  }
  function urn() {
    // A bell of ten paired flutes over a turned urn. The base and shade
    // use the same angular stations so the ribs line up in a low side view.
    const n = 20;
    turn(O, Y, n, icon ? [
      [0, 7.5], [1.8, 7.5], [3, 5.7], [4, 3], [5, 2.4], [8.2, 1.8],
      [10.6, 3.6], [15.6, 4.5], [17, 4.3], [19, 2.2], [20, 1.8], [21, 2.4], [23.5, 1.6]
    ] : [
      [0, 7.13], [.36, 7.5], [1.18, 7.5], [1.55, 6.8, A],
      [1.91, 6.8], [2.22, 6.36], [2.3, 5.91, A], [2.82, 5.46],
      [3.72, 3.13], [4.12, 2.68], [4.47, 2.68, A], [4.55, 2.94],
      [4.96, 2.94], [5.23, 2.07, A], [6.26, 1.59],
      [7.24, 1.51], [7.86, 1.94], [8.19, 2.47], [8.45, 2.47, A],
      [8.63, 2.35], [10.1, 3.46, B, .33], [13.33, 4.32, B, .51],
      [15.67, 4.47, B, .58], [16.06, 4.33], [16.21, 4.52],
      [16.55, 4.52], [16.75, 4.16, A], [17.14, 4.16, A],
      [17.36, 4.4], [17.61, 4.4], [18.1, 3.44], [18.75, 2.1],
      [19.27, 1.63], [20.51, 1.57], [20.76, 2.24, A], [21.27, 2.31],
      [21.53, 1.62], [22.82, 1.39]
    ], B, 1);

    const bell = faces.length;
    // Follow the fluting through the binding rings and back up the inside.
    // Keep the middle open so the lamp and its spider are visible from above.
    turn(O, Y, n*2, icon ? [
      [22, 14], [23, 14], [28, 11, G], [34, 9, G], [38, 8.5, G], [39, 8.5],
      [39, 7.8], [38, 7.8], [28, 10.3, G], [22, 13.4, G], [22, 14]
    ] : [
      [22, 13.78, B, .58], [22.17, 14, B, .58], [22.66, 14, B, .58],
      [22.94, 13.7, B, .58], [23.06, 13.32, A, .6],
      [24.71, 12.11, G, .67], [27.57, 10.59, G, .68], [30.94, 9.44, G, .63],
      [34.49, 8.8, G, .52], [38.11, 8.53, G, .42],
      [38.46, 8.89, B, .42], [38.84, 8.88, B, .42],
      [39, 8.65, B, .42], [39, 7.82, B, .42], [38.04, 7.82, B, .42],
      [32, 8.53, G, .56], [27.52, 9.95, G, .68],
      [22.84, 12.74, G, .59], [22, 12.74, B, .58], [22, 13.78, B, .58]
    ], B, 0);

    const carrier = faces.length;
    lamp([0, 22.7, 0], 1.27);
    // The legs of the harp carry a three-arm shade spider and an acorn
    // finial. The bulb's widest point is at y = 29.51.
    if (!icon) {
      for (const sign of [-1, 1]) {
        wire([[1.27*sign, 23.02, 0], [4.2*sign, 25.6, 0], [4.66*sign, 26.84, 0],
          [4.66*sign, 34.8, 0], [4.03*sign, 36.27, 0], [2.65*sign, 37.4, 0],
          [.57*sign, 38.42, 0]], Z, .18, 6);
      }
      const pull = [3.76, 23.16, 3.44];
      rod([.69, 23.51, .6], pull, .27);
      rod(pull, add(pull, DOWN, 5.41), .093, 5);
      acorn(add(pull, DOWN, 5.38), DOWN, .37, 6);
    }
    for (const a of [0, 2*PI/3, 4*PI/3]) {
      rod([0, 38.65, 0], [sin(a)*(large ? 16 : 8), 38.58, cos(a)*(large ? 16 : 8)], .185, 6);
    }
    turn(O, Y, 12, [[38.1, .99], [38.62, 1.37], [39.05, 1.37, A], [39.41, 1.13]], B, 1);
    acorn([0, 39.33, 0], Y, 1.15, 8);
    if (large) {
      // Preserve the lamp harp and cap. Only the urn grows broader and
      // the pleated silk bell gets the full double diameter.
      for (let i = 0; i < faces.length; i++) {
        const k = i < bell ? 1.5 : i < carrier ? 2 : 1;
        faces[i].pts = faces[i].pts.map(([x,y,z]) => [k*x,1.4*y,k*z]);
      }
    }
  }
  switch (type) {
    case 'urn':
      urn();
      break;
    case 'desk':
      desk();
      break;
    case 'flush':
    case 'pendant':
      ceiling(type === 'pendant');
      break;
    case 'wall':
      wall();
      break;
    default:
      throw Error('No Georgian study for ' + type);
  }
  if (large && type === 'wall') {
    // Preserve the gauges of applied decoration where possible.
    for (const f of faces) f.pts = f.pts.map(([x,y,z]) => [2*x,2*y,2*z]);
  }
  if (large && type === 'desk') {
    // Draw out the yoke and reflector. The weight and stem grow by
    // less than the reflector, and the end pivots stay compact.
    for (const f of faces) f.pts = f.pts.map(([x,y,z]) => {
      const width = Math.abs(x);
      const at = y < 10 || width < 3 ? 1.5 * width : width <= 11 ? 4.5 + 2.59*(width - 3) : 25.22 + 1.5*(width - 11);
      return [Math.sign(x)*at, 1.4*y, 1.5*z];
    });
  }
  return faces;
};
