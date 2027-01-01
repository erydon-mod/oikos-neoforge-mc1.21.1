'use strict';

// Distances are in 64ths of a block. All local pivots follow the shelf.
module.exports = function office(variant, box) {
  const gold = 'brass',
    wood = 'wood',
    copper = 'copper',
    silver = 'silver',
    bone = '#f8e9bd',
    vellum = '#d9b77b',
    scarlet = '#b13b2e',
    claret = '#7e302c',
    spruce = '#285c50',
    peacock = '#326878',
    navy = '#244366',
    jet = '#30272a',
    ochre = '#ae6b33';
  const rad = Math.PI / 180;
  let Y = 0,
    pose = {};
  function put(x, y, z, w, h, d, m, o = {}) {
    const opts = { ...pose, ...o };
    if (opts.pivot) opts.pivot = [opts.pivot[0], opts.pivot[1] + Y, opts.pivot[2]];
    box(x, y + Y, z, w, h, d, m, opts);
  }
  const badge = (x, y, z, w, h, m) => put(x, y, z - 0.5, w, h, 0.5, m);
  const pivot = (x, y, z, a, b, c) => ({ pivot: [x, y, z], rot: [a, b, c] });
  function bar(x1, y1, x2, y2, z, t, d, m) {
    const l = Math.hypot(x2 - x1, y2 - y1);
    put((x1 + x2 - l) / 2, (y1 + y2 - t) / 2, z - d / 2, l, t, d, m, {
      rot: [0, 0, Math.atan2(y2 - y1, x2 - x1) / rad],
    });
  }
  // Turned lathe profile. The ratios let the plinths be oval in plan.
  function lathe(x, y, z, r, steps, ratio = 1, n = 12) {
    for (const [i, [h, R, m]] of steps.entries()) {
      let w = 2 * Math.max(r, R);
      put(x - w / 2, y, z - (w * ratio) / 2, w, h, w * ratio, m, {
        turn: [r, R, r * ratio, R * ratio, n],
        caps: i === 0 || i === steps.length - 1,
      });
      y += h;
      r = R;
    }
  }
  function disc(x, y, z, r, d, m, n = 16) {
    put(x - r, y - d / 2, z - r, 2 * r, d, 2 * r, m, { turn: [r, r, r, r, n], rot: [90, 0, 0] });
  }
  function folio(x, y, z, w, h, cloth, angle = 0) {
    pose = pivot(x + w / 2, y, z + 6, 0, angle, 0);
    put(x, y, z, w, h, 1.7, cloth);
    put(x, y, z + 1.7, w, 0.55, 12, cloth);
    put(x, y + h - 0.55, z + 1.7, w, 0.55, 12, cloth);
    put(x + 0.65, y + 0.55, z + 1.7, w - 1.3, h - 1.1, 11.4, bone);
    for (const end of [x + 1.6, x + w - 2.3]) badge(end, y, z, 0.7, h, gold);
    badge(x + w / 2 - 3.5, y + 0.8, z, 7, h - 1.6, jet);
    badge(x + w / 2 - 2.3, y + h / 2 - 0.25, z - 0.5, 4.6, 0.5, gold);
    pose = {};
  }

  if (variant === 0) {
    // A chased hand bell and three slightly askew clothbound volumes.
    folio(3, 0, 3, 22.5, 3.5, peacock, 3);
    folio(4.5, 3.5, 4, 20, 4.5, claret, -7);
    folio(3.5, 8, 3.5, 21, 3.5, ochre, 1);
    lathe(14, 11.5, 10, 5, [
      [0.7, 5, gold],
      [0.9, 3.85, gold],
      [1.3, 3.25, gold],
      [1.8, 2.85, gold],
      [1, 1.2, gold],
      [0.6, 1.2, gold],
      [0.5, 0.65, jet],
      [2.4, 1.35, jet],
      [1.1, 0.9, jet],
      [0.45, 0.75, gold],
    ]);
    // A green morocco dispatch case with corner straps and a folded handle.
    for (const x of [31, 47]) put(x, 0, 5, 3, 1.2, 11, gold);
    put(29.5, 1.2, 4, 22, 9, 13, spruce);
    put(29, 10.2, 3.5, 23, 1, 14, gold);
    put(29.5, 11.2, 4, 22, 2.5, 13, spruce);
    put(31, 13.7, 5, 19, 1, 11, spruce);
    for (const x of [30, 48.5]) {
      badge(x, 1.2, 4, 2.5, 9, ochre);
      badge(x, 11.2, 4, 2.5, 2.5, ochre);
      for (const y of [1.2, 8.7, 11.2]) badge(x, y, 3.5, 2.5, 1.5, gold);
      disc(x + 1.25, 5.5, 3.3, 0.46, 0.46, gold, 8);
    }
    badge(38, 6.5, 4, 5, 3.7, gold);
    disc(40.5, 8.8, 3.31, 0.78, 0.42, jet, 8);
    badge(40.18, 7.1, 3.5, 0.64, 1.1, jet);
    badge(39.5, 10.2, 3.5, 2, 1, gold);
    badge(39.5, 11.2, 4, 2, 1.65, gold);
    for (const s of [-1, 1]) {
      const x = 40.5 + s * 4.5;
      put(x - 1.25, 14.7, 8.4, 2.5, 0.85, 3, gold);
      bar(x, 15.3, x - s * 1.4, 18.3, 9.9, 1.35, 1.6, gold);
    }
    put(37.2, 17.75, 9, 6.6, 1.5, 1.8, claret);

    Y = 28;
    // Cobalt inkstand and pounce pot. Inclined vanes meet a single tapered shaft.
    for (const x of [5, 22]) put(x, 0, 4, 2, 1, 7, gold);
    put(3.5, 1, 2.5, 22.5, 1, 11, wood);
    badge(4, 1, 2.5, 21.5, 0.65, gold);
    lathe(13, 2, 7.5, 4, [
      [0.8, 4, silver],
      [3.3, 3.9, navy],
      [1.35, 1.8, navy],
      [1, 1.8, navy],
      [0.65, 2.35, silver],
    ]);
    badge(11.4, 3.25, 3.88, 3.2, 2.45, bone);
    badge(12.2, 4, 3.38, 1.6, 0.95, navy);
    lathe(21.5, 2, 7.5, 3, [
      [0.75, 3, gold],
      [3, 2.6, peacock],
      [0.75, 2.9, gold],
      [0.75, 2, gold],
    ]);
    for (const x of [20, 21.25, 22.5]) put(x, 7.25, 6.8, 0.5, 0.29, 0.5, jet);
    pose = pivot(13, 8.85, 7.5, 0, 0, 31);
    lathe(13, 8.7, 7.5, 0.48, [[16.7, 0.115, vellum]], 1, 8);
    pose = {};
    const feather = (u, v) => [
      13 + u * Math.cos(31 * rad) - v * Math.sin(31 * rad),
      8.85 + u * Math.sin(31 * rad) + v * Math.cos(31 * rad),
    ];
    for (let j = 0; j < 12; j++)
      for (const s of [-1, 1]) {
        const v = 2.5 + j * 1.06,
          reach = Math.pow(Math.sin(((j + 1) / 13) * Math.PI), 0.65) * (s === 1 ? 2.9 : 2.15);
        const tip = v + Math.min(2.9, reach * 1.1);
        bar(
          ...feather(0, v),
          ...feather(s * reach, tip),
          7.72,
          (s === 1 && j === 4) || j === 8 ? 0.58 : 1.03,
          0.52,
          bone,
        );
      }
    // A fan of correspondence in a divided mahogany letter rack.
    put(29.5, 0, 3.5, 22, 1.5, 10, wood);
    for (const x of [30, 49.5]) put(x, 1.5, 4, 1.5, 8, 9, wood);
    put(31.5, 1.5, 11.7, 18, 7.5, 1, wood);
    put(31.5, 1.5, 9, 18, 5, 1, wood);
    put(31.5, 1.5, 6.5, 18, 4, 1, wood);
    put(32, 1.5, 10.5, 14.5, 17.5, 1, '#c8cba7', pivot(32, 1.5, 11, 0, 0, 3));
    put(34, 1.5, 7.8, 15, 15.5, 1, '#a7bfbb', pivot(49, 1.5, 8, 0, 0, -3));
    put(31.5, 1.5, 4.6, 18, 13, 1, bone);
    for (const x of [31.6, 49.4]) bar(x, 14.15, 40.5, 8.45, 4.42, 0.55, 0.4, vellum);
    disc(40.5, 8.3, 3.75, 2.35, 1.02, scarlet, 12);
    disc(40.5, 8.3, 3.16, 1.45, 0.2, claret, 10);
    put(39.9, 7.7, 2.88, 1.2, 1.2, 0.21, scarlet, { rot: [0, 0, 45] });
    put(30, 1.5, 3, 21, 3, 1, wood);
    badge(36, 2, 3, 9, 2, gold);
    badge(37, 2.5, 2.5, 7, 1, bone);
    return;
  }

  if (variant === 1) {
    // A compass with a graduated brass bezel and a red and blue needle.
    put(3, 0, 3.5, 22, 1.5, 12, wood);
    put(4, 1.5, 4.5, 20, 1, 10, gold);
    for (const x of [4, 22.5]) put(x, 2.5, 7.5, 1.5, 10.5, 3, wood);
    put(5.5, 2.5, 6.5, 17, 2.25, 5, wood);
    disc(14, 13, 8.5, 8.75, 8.5, gold, 20);
    disc(14, 13, 4.08, 7.64, 0.43, jet, 20);
    disc(14, 13, 3.84, 7.08, 0.3, bone, 20);
    for (let i = 0; i < 16; i++) {
      const l = i % 4 === 0 ? 1.78 : i % 2 === 0 ? 1.18 : 0.82,
        t = i % 4 === 0 ? 0.7 : 0.36;
      put(14 - t / 2, 19.8 - l, 3.4, t, l, 0.31, jet, pivot(14, 13, 4, 0, 0, 22.5 * i));
    }
    for (const s of [-1, 1]) {
      pose = pivot(14, 13, 3.2, 0, 0, s === 1 ? -22.5 : 157.5);
      lathe(14, 13, 3.2, 1.42, [[5.6, 0.1, s === 1 ? scarlet : navy]], 0.39, 6);
    }
    pose = {};
    disc(14, 13, 2.56, 1.04, 0.66, gold, 10);
    // The draw telescope and both cradle heights follow the barrel's pitch.
    folio(29, 0, 4, 23, 4, claret, -3);
    folio(30, 4, 3, 21, 4.5, peacock, 5);
    for (const x of [34, 45]) {
      put(x - 1.5, 8.5, 5, 3, 1.25, 7, wood);
      put(x - 1, 9.75, 7, 2, 5.25 + (x - 40.5) * Math.tan(12 * rad), 3, gold);
    }
    pose = pivot(40.5, 15, 8.5, 0, 0, -78);
    lathe(40.5, 2.75, 8.5, 2, [
      [1.25, 2, jet],
      [0.5, 1.35, gold],
      [4.5, 1.35, gold],
      [0.6, 2.2, gold],
      [4, 1.8, copper],
      [1, 2.5, gold],
      [0.55, 2.12, spruce],
      [6.8, 2.12, spruce],
      [1, 2.6, gold],
      [2.5, 3.1, copper],
      [0.85, 3.1, gold],
      [0.55, 2, navy],
    ]);
    pose = {};

    Y = 28;
    // Twelve latitude bands share one tilted polar axis. Longitude changes
    // material on the side facets, without raised patches on the ocean.
    const sea = '#357b87',
      land = '#ddbd73',
      cx = 14.65,
      cy = 13.45,
      cz = 12;
    lathe(
      cx,
      0,
      cz,
      7.8,
      [
        [1.1, 7.8, wood],
        [0.8, 6, gold],
        [1.1, 2.5, wood],
        [1.25, 1.42, gold],
      ],
      0.74,
    );
    const earth = [
      '................',
      '..#.............',
      '..............#.',
      '..#....#......#.',
      '..#...##......##',
      '..#..........###',
      '###..........##.',
      '####..##.....#..',
      '.######.....##..',
      '.#######...####.',
      '###############.',
      '..............#.',
    ];
    const R = 8.55;
    pose = pivot(cx, cy, cz, 0, 0, -19);
    for (let j = 0; j < 12; j++) {
      const b = ((j - 6) * Math.PI) / 12,
        t = b + Math.PI / 12;
      const a = Math.max(0.03, R * Math.cos(b)),
        r = Math.max(0.03, R * Math.cos(t));
      const h = R * (Math.sin(t) - Math.sin(b));
      put(cx - R, cy + R * Math.sin(b), cz - R, R * 2, h, R * 2, sea, {
        turn: [a, r, a, r, 16],
        caps: j === 0 || j === 11,
        rim: [...earth[j]].map((c) => (c === '#' ? land : sea)),
      });
    }
    for (const s of [-1, 1]) lathe(cx, cy + (s === 1 ? 8.38 : -10.8), cz, 0.66, [[2.42, 0.66, gold]], 1, 8);
    for (let j = 0; j < 24; j++) {
      put(cx - 1.35, cy + 9.4, cz - 0.65, 2.7, 1.04, 1.3, gold, pivot(cx, cy, cz, 0, 0, 15 * j - 19));
    }
    pose = {};
    // Rolled maps, each with its own tie and an inset open end.
    lathe(
      40,
      0,
      10,
      9,
      [
        [1, 9, gold],
        [0.42, 8.35, claret],
        [6.58, 8.35, claret],
        [1, 9, gold],
      ],
      0.73,
      16,
    );
    badge(36, 2.5, 4.58, 8, 4, gold);
    badge(36.75, 3.25, 4.08, 6.5, 2.5, navy);
    for (const dx of [-1.75, 0, 1.75]) badge(39.6 + dx, 4, 3.58, 0.8, 1, gold);
    function chart(x, z, w, h, m, tie, tilt) {
      pose = pivot(x, 9, z, 0, 0, tilt);
      let r = w / 2;
      lathe(x, 8.5, z, r, [
        [4, r, m],
        [0.25, r + 0.22, tie],
        [1, r + 0.22, tie],
        [0.25, r, m],
        [h - 5, r, m],
      ]);
      lathe(x, 9 + h, z, r - 0.54, [[0.34, r - 0.54, ochre]]);
      badge(x - 0.45, 12.5, z - r - 0.17, 0.9, 1.5, gold);
      pose = {};
    }
    chart(40, 12.5, 4.5, 13, bone, spruce, 2);
    chart(34.5, 8, 4.5, 10, vellum, navy, 11);
    chart(40, 7, 4, 8, bone, scarlet, 0);
    chart(45.5, 8, 4.5, 11.5, '#e5d6a4', spruce, -10);
    return;
  }

  // Four ledgers with tooled spines. The last leans into its neighbour.
  let x = 3;
  for (const [i, w, h, cloth] of [
    [1, 5.5, 18, spruce],
    [2, 5.5, 20, claret],
    [3, 6, 20, claret],
    [1, 5, 16, navy],
  ]) {
    if (cloth === navy) {
      x += 2.35;
      pose = pivot(x, 0, 3, 0, 0, 9);
    }
    put(x, 0, 3, w, h, 2, cloth);
    put(x, 0, 5, 0.5, h, 13, cloth);
    put(x + w - 0.5, 0, 5, 0.5, h, 13, cloth);
    put(x + 0.5, 0, 5, w - 1, h - 0.5, 12.5, bone);
    for (const band of [1.5, 3.25, h - 3.5, h - 1.75]) badge(x + 0.25, band, 3, w - 0.5, 0.7, gold);
    badge(x + 0.5, h - 10, 3, w - 1, 5, gold);
    badge(x + 1, h - 9.5, 2.5, w - 2, 4, jet);
    for (let j = 0; j < i; j++) badge(x + w / 2 - 0.25 + j - (i - 1) / 2, h - 8.5, 2, 0.5, 2, bone);
    x += w + 0.25;
    pose = {};
  }
  // A bead counter with turned beads threaded onto brass rods.
  put(29, 0, 3, 23, 1.5, 9, wood);
  put(29, 1.5, 4, 2, 17, 4, ochre);
  put(50, 1.5, 4, 2, 17, 4, ochre);
  put(29, 18.5, 3.5, 23, 1.8, 5, wood);
  for (const side of [30, 51]) for (const bottom of [2.8, 17.2]) disc(side, bottom, 3.85, 0.69, 0.5, gold, 8);
  for (const [i, count] of [2, 4, 1, 3, 5].entries()) {
    const cy = 3.3 + i * 3.3;
    put(31, cy - 0.23, 5.77, 19, 0.46, 0.46, gold);
    for (let j = 0; j < 6; j++) {
      const s = j < count ? 31.5 + j * 2.25 : 49.5 - (6 - j) * 2.25;
      const m = j < 3 ? [scarlet, peacock, bone, scarlet, peacock][i] : vellum;
      pose = pivot(s, cy, 6, 0, 0, -90);
      lathe(
        s,
        cy,
        6,
        0.62,
        [
          [0.63, 1.35, m],
          [0.59, 1.35, m],
          [0.63, 0.62, m],
        ],
        1,
        8,
      );
      pose = {};
    }
  }
  Y = 28;
  // A balance at rest. The slightly angled beam carries vertical hangers.
  const ly = 17.6,
    alpha = 6 * rad;
  lathe(
    15,
    0,
    8,
    6.5,
    [
      [1.25, 6.5, wood],
      [0.8, 5.5, gold],
      [1.5, 2.65, wood],
      [1, 1.65, gold],
      [1, 0.79, gold],
      [10, 0.79, gold],
      [1, 1.6, gold],
      [2, 0.95, gold],
      [1.5, 0.75, gold],
      [0.65, 1.3, gold],
      [0.88, 0.51, gold],
    ],
    0.86,
  );
  put(5.1, ly - 0.55, 5.5, 19.8, 1.1, 1.5, gold, pivot(15, ly, 6.25, 0, 0, 6));
  disc(15, ly, 6.4, 1.6, 2.9, gold, 12);
  disc(15, ly, 4.8, 0.69, 0.55, jet, 8);
  for (const s of [-1, 1]) {
    const cx = 15 + s * 8.7 * Math.cos(alpha),
      cy = ly + s * 8.7 * Math.sin(alpha);
    disc(cx, cy, 6.25, 0.83, 1.9, gold, 8);
    put(cx - 0.36, cy - 1.83, 5.82, 0.72, 1.75, 0.86, gold);
    for (const dir of [-1, 1]) bar(cx, cy - 1.58, cx + dir * 3.88, cy - 8.8, 6.25, 0.58, 0.56, gold);
    lathe(
      cx,
      cy - 10.7,
      6.25,
      1.8,
      [
        [1.3, 4.48, gold],
        [0.58, 4.48, gold],
      ],
      0.85,
    );
    if (s < 0)
      lathe(cx, cy - 8.82, 6.25, 1.86, [
        [0.65, 1.86, silver],
        [0.8, 1.2, silver],
        [1, 1.2, silver],
      ]);
  }

  // Gathered purse, knotted tie, and stacks of minted coins.
  lathe(
    41,
    0,
    13,
    5.5,
    [
      [0.85, 6.7, vellum],
      [2.5, 8.5, vellum],
      [4.5, 8.65, vellum],
      [4, 7, vellum],
      [3.55, 3, vellum],
      [1.65, 3.4, claret],
      [1.5, 4.6, vellum],
      [1.3, 5.42, vellum],
    ],
    0.72,
  );
  for (const s of [-1, 1]) {
    bar(41 + s * 0.6, 15.8, 41 + s * 2.6, 10.8, 8.64, 0.85, 0.86, scarlet);
    bar(41 + s * 2.6, 10.8, 41 + s * 2.12, 9.2, 8.14, 0.87, 0.79, claret);
    put(41 + s * 2.9 - 1.77, 18.62, 10.95, 3.54, 2.3, 3.82, vellum, { rot: [0, 0, s * 14] });
  }
  put(39.1, 18.86, 10.35, 3.4, 2.93, 4.12, vellum, { rot: [0, 0, -11] });
  disc(41, 16.1, 9.23, 1.46, 3, scarlet, 8);
  for (const [cx, n, m] of [
    [32.5, 5, gold],
    [38.5, 2, silver],
    [46.5, 4, copper],
  ]) {
    for (let i = 0; i < n; i++)
      lathe(
        cx + (i % 2) * 0.39,
        i * 0.94,
        4.12,
        2.3,
        [
          [0.72, 2.66, m],
          [0.22, 2.3, m],
        ],
        1,
        12,
      );
  }
};
module.exports.names = ['The writing desk', 'The map room', 'The counting house'];
