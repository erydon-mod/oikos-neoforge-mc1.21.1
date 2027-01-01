'use strict';

// The nine sets plus the fourth kitchen display have a second, independent
// model behind closed glazing. Profiles retain depth, pose, metals, tint and
// the large identifying details, with much less geometry in the chunk mesh.
// Each point on a profile gives its height, radius and material below it.
module.exports = function silhouettes(id) {
  const list = [];
  const porcelain = '#f0e8d5',
    blue = '#274f86',
    wood = 'wood',
    gold = 'brass',
    tin = 'silver',
    copper = 'copper',
    white = '#fff2d9',
    red = '#813745',
    green = '#285c50',
    iron = '#383635',
    cream = '#f8e9bd',
    brown = '#b87e46',
    teal = '#406d70',
    pale = '#91b2a4',
    ochre = '#d9b77b',
    pink = '#c77d77',
    glass = 'glassware',
    jade = 'jade';
  function add(x, y, z, w, h, d, m, opt = {}) {
    list.push({ x: 5 + x - w / 2, y: y + 5, z: z + 9 - d / 2, w, h, d, m, ...opt });
  }
  function card(x, y, z, w, h, m, angle = 0) {
    add(x, y - h / 2, z + 0.05, w, h, 0.1, m, { panel: true, rot: [0, 0, angle] });
  }
  function bar(x, y, u, v, z, r, m) {
    const a = (Math.atan2(v - y, u - x) * 180) / Math.PI;
    add((x + u) / 2, (y + v - r) / 2, z, Math.hypot(u - x, v - y) + 0.15, r, r, m, { rot: [0, 0, a] });
  }
  function profile(x, y, z, r, levels, n = 6, tilt = 0, open = false) {
    let h = 0;
    for (const [i, [top, s, m]] of levels.entries()) {
      const d = 2 * Math.max(r, s);
      add(x, y + h, z, d, top - h, d, m, {
        turn: [r, s, r, s, n],
        top: !open && i === levels.length - 1,
        bottom: !open && i === 0,
        rot: [0, 0, tilt],
        pivot: [x + 5, y + 5, z + 9],
      });
      h = top;
      r = s;
    }
  }
  function face(x, y, z, r, d, m, n = 8) {
    add(x, y - d / 2, z, 2 * r, d, 2 * r, m, { turn: [r, r, r, r, n], rot: [90, 0, 0], top: false });
  }
  if (id === 0) {
    profile(
      13,
      28,
      12,
      5,
      [
        [6, 8.5, porcelain],
        [11, 8.5, porcelain],
        [13, 7, blue],
        [16, 2, porcelain],
        [18, 1.7, blue],
      ],
      8,
    );
    bar(6, 33, 3, 35, 12, 1.7, blue);
    bar(3, 35, 3, 40, 12, 1.7, blue);
    bar(3, 40, 7, 40, 12, 1.7, blue);
    bar(20, 33, 24, 36, 12, 3.2, porcelain);
    bar(24, 36, 28, 43, 12, 2.6, porcelain);
    for (const s of [-1, 1]) card(13 + s * 2.65, 35, 4.1, 1.3, 1.3, blue, 45);
    card(13, 35, 3.8, 2, 2, blue, 45);
    for (let i = 0; i < 2; i++) {
      const y = 28 + i * 10,
        s = i ? -1 : 1;
      profile(40, y, 11, 5, [
        [2, 9, blue],
        [3, 4, porcelain],
        [9, 7, porcelain],
        [10, 7, blue],
      ]);
      card(40, y + 6.5, 4.1, 2, 2, blue, 45);
      for (const dx of [-1, 1]) card(40 + dx * 1.9, y + 6.5, 4.4, 1.1, 1.1, blue, 45);
      bar(40 + s * 5, y + 5, 40 + s * 10, y + 7, 11, 1.3, blue);
      bar(40 + s * 10, y + 7, 40 + s * 6, y + 9, 11, 1.3, blue);
    }
    for (let i = 0; i < 4; i++)
      profile(
        13.5,
        i * 2.7,
        12,
        7,
        [
          [2, 10.5, porcelain],
          [2.7, 10.5, blue],
        ],
        6,
        0,
        true,
      );
    profile(
      13.5,
      10.8,
      12,
      6,
      [
        [7.7, 10.2, porcelain],
        [9, 10.2, blue],
      ],
      8,
    );
    card(13.5, 16, 2.6, 2.4, 2.4, blue, 45);
    for (const s of [-1, 1]) card(13.5 + s * 3.5, 16, 3.2, 1.5, 1.5, blue, 45);
    face(39, 11, 8, 10.8, 2, blue, 12);
    face(39, 11, 6.5, 9.6, 1.1, porcelain, 12);
    card(39, 6, 5.7, 8, 0.7, blue);
    card(38, 11.5, 5.7, 1, 7, blue, -12);
    card(39, 15, 5.6, 8, 1, blue);
    card(42, 13, 5.6, 0.6, 4, blue);
    card(38, 7, 5.6, 5.5, 0.48, blue);
    card(39, 13.5, 5.4, 1, 4.5, blue, -44);
    for (const dx of [-3.4, -2.4, 2]) card(39 + dx, 13.64, 5.4, 0.5, 2.4, blue);
    add(39, 0, 9, 15, 1.2, 9, wood);
  }
  if (id === 1) {
    for (const [x, h, m, bottle] of [
      [8, 14, '#742837', false],
      [20, 16, '#bb5a22', false],
      [34.5, 23, '#405c39', true],
      [46, 20, '#73452b', true],
    ]) {
      if (bottle)
        profile(x, 28, 9, 4.5, [
          [h - 9, 4.5, m],
          [h - 6, 1.7, m],
          [h - 1, 1.7, m],
          [h, 1.5, brown],
        ]);
      else
        profile(x, 28, 9, 4.6, [
          [h - 3, 5, m],
          [h - 2, 5.5, cream],
          [h, 4.5, cream],
        ]);
      card(x, 34, 4.2, 5, 5.2, cream);
      card(x, 34, 4, 2, 2, m, 45);
    }
    add(13, 0, 10, 22, 8, 16, wood);
    for (const [x, y, m] of [
      [7, 5, '#af3929'],
      [13, 5, '#c99c3e'],
      [19, 5, '#94372b'],
      [10, 10, '#b63b2e'],
      [16, 10, '#829145'],
    ]) {
      profile(x, y, 8, 2, [
        [3, 3.5, m],
        [6, 2, m],
      ]);
      if (y > 5) card(x, y + 6.5, 7, 1, 2, wood, 20);
    }
    for (const [x, h] of [
      [34, 22],
      [46, 17],
    ]) {
      profile(x, 0, 9, 5, [
        [h - 6, 5.4, cream],
        [h - 5, 5.4, red],
        [h - 3, 5, cream],
        [h - 2, 1.7, red],
        [h, 1.5, red],
      ]);
      card(x, h / 2 - 1.5, 3.9, 2.5, 2.5, red, 45);
    }
  }
  if (id === 2) {
    profile(
      14,
      28,
      12,
      7,
      [
        [3, 9, copper],
        [10, 9, copper],
        [13, 6, copper],
        [14, 6, gold],
        [15, 2, copper],
      ],
      8,
    );
    for (const s of [-1, 1]) {
      bar(14 + s * 9, 36, 14 + s * 9, 44, 12, 1.6, iron);
      bar(14 + s * 9, 44, 14 + s * 4, 49, 12, 1.6, iron);
    }
    bar(10, 49, 18, 49, 12, 2, wood);
    bar(21, 33, 25, 36, 12, 3, copper);
    bar(25, 36, 29, 42, 12, 2.4, copper);
    profile(
      41,
      28,
      11,
      6,
      [
        [7, 7, tin],
        [14, 5, tin],
        [19, 5, tin],
        [21, 6, tin],
      ],
      8,
    );
    bar(46, 35, 52, 39, 11, 1.8, gold);
    bar(52, 39, 52, 45, 11, 1.8, gold);
    bar(52, 45, 46, 45, 11, 1.8, gold);
    bar(36, 46, 33, 48, 11, 1.9, tin);
    profile(
      15,
      0,
      12,
      9,
      [
        [14, 9.6, copper],
        [15, 10, tin],
        [17, 4, copper],
        [19, 2, iron],
      ],
      8,
    );
    for (const s of [-1, 1]) {
      bar(15 + s * 9, 8, 15 + s * 13, 11, 12, 1.6, gold);
      bar(15 + s * 13, 11, 15 + s * 9, 13, 12, 1.6, gold);
    }
    for (let i = 0; i < 2; i++) {
      const y = 8 * i;
      profile(37 + i, y, 11, 6, [
        [7, 7.5 - i, copper],
        [8, 7.5 - i, tin],
      ]);
      bar(43, y + 4, 53, y + 7, 11, 2, iron);
      for (const x of [36, 39]) card(x + i, y + 4, 4 + i, 1.3, 1.3, gold, 45);
    }
  }
  const book = (x, y, h, m) => {
    add(x, y, 10, 21, h, 13, m);
    for (const s of [-1, 1]) card(x + s * 8, y + h / 2, 3.4, 1, h, gold);
    card(x, y + h / 2, 3.4, 7, h * 0.58, iron);
    card(x, y + h / 2, 3.3, 5, 0.52, gold);
  };
  if (id === 3) {
    book(14, 0, 3.5, '#326878');
    book(14.5, 3.5, 4.5, red);
    book(14, 8, 3.5, brown);
    profile(14, 11.5, 10, 5, [
      [1, 5, gold],
      [6, 1.4, gold],
      [10, 1, iron],
    ]);
    add(40.5, 0, 10, 22, 14, 13, green);
    card(40.5, 10.5, 3.3, 22, 1, gold);
    for (const s of [-1, 1]) {
      card(40.5 + s * 9, 7, 3.25, 2, 14, brown);
      bar(40.5 + s * 4, 14, 40.5 + s * 3, 18, 10, 1.5, gold);
    }
    bar(37, 18, 44, 18, 10, 1.5, red);
    card(40.5, 9, 3, 4, 5, gold);
    card(40.5, 9, 2.8, 1, 3, iron);
    add(14.5, 28, 8, 23, 3, 11, wood);
    for (const x of [13, 21.5])
      profile(x, 31, 8, 4, [
        [4, 4, x === 13 ? '#244366' : '#326878'],
        [5, 3, gold],
      ]);
    bar(13, 36, 5, 50, 8, 0.64, ochre);
    for (let j = 0; j < 9; j++) {
      const y = 39 + j * 1.46,
        x = 13 - (y - 36) * 0.6;
      card(x, y, 7.5, 4.8 * Math.sin(((j + 1) * Math.PI) / 10), 1.46, cream, 31);
    }
    add(40.5, 28, 8, 23, 5, 11, wood);
    card(40.5, 30.5, 2.4, 9, 2.4, gold);
    for (const [z, a, m] of [
      [11, 5, '#c8cba7'],
      [8, -6, '#a7bfbb'],
      [5, 0, cream],
    ]) {
      add(40, 32, z, 18, z + 5, 1, m, { rot: [0, 0, a] });
    }
    for (const s of [-1, 1]) card(40.5 + s * 4.4, 39.4, 4, 10, 0.55, ochre, s * 31);
    face(40.5, 36.8, 3.6, 2.3, 1, '#b13b2e', 6);
  }
  if (id === 4) {
    add(14, 0, 9, 22, 2, 12, wood);
    face(14, 12, 9, 9, 8, gold, 12);
    face(14, 12, 4.2, 7.5, 1, cream, 12);
    for (let j = 0; j < 8; j++) {
      const a = (j * Math.PI) / 4;
      card(14 + Math.sin(a) * 6.4, 12 + Math.cos(a) * 6.4, 3.6, 0.75, 1.5, iron, -j * 45);
    }
    card(15, 14.6, 3.2, 1.65, 6, '#b13b2e', -22.5);
    card(13, 9.4, 3.2, 1.65, 6, '#244366', -22.5);
    book(40, 0, 4, red);
    book(40, 4, 4, '#326878');
    for (const x of [34, 45]) add(x, 8, 8, 1.65, x === 34 ? 5 : 7, 3, gold);
    profile(
      28,
      12.5,
      9,
      1.3,
      [
        [6, 1.4, gold],
        [11, 2, copper],
        [21, 2.5, green],
        [24, 3, copper],
        [25, 2, gold],
      ],
      6,
      -78,
    );
    profile(14, 28, 12, 7, [
      [2, 5, wood],
      [5, 2, gold],
    ]);
    const earth = [
      '..........',
      '........##',
      '.##....###',
      '..#....##.',
      '#...##...#',
      '##..##...#',
      '.##.......',
      '.#.......#',
    ];
    for (let j = 0; j < 8; j++) {
      const r = (i) => Math.max(0.3, 8.5 * Math.cos(((i - 4) * Math.PI) / 8));
      const y = (i) => 41.5 + 8.5 * Math.sin(((i - 4) * Math.PI) / 8);
      add(14, y(j), 12, 17, y(j + 1) - y(j), 17, '#357b87', {
        turn: [r(j), r(j + 1), r(j), r(j + 1), 10],
        top: false,
        bottom: false,
        rim: [...earth[j]].map((c) => (c === '#' ? '#ddbd73' : '#357b87')),
        rot: [0, 0, -19],
        pivot: [19, 46.5, 21],
      });
    }
    for (let i = 0; i < 12; i++) {
      const a = (i * Math.PI) / 6;
      card(14 + 9.5 * Math.sin(a), 41.5 + 9.5 * Math.cos(a), 12, 5.5, 1.15, gold, -i * 30);
    }
    profile(40, 28, 11, 9, [
      [8, 9, red],
      [9, 9, gold],
    ]);
    card(40, 32, 2.7, 8, 4, gold);
    card(40, 32, 2.5, 6, 2.5, '#244366');
    for (const [x, z, h, tilt, m, band] of [
      [40, 12, 13, 3, cream, green],
      [35, 9, 10, 10, ochre, '#244366'],
      [40, 7, 8, 0, cream, red],
      [45, 9, 11, -11, cream, green],
    ]) {
      profile(
        x,
        36,
        z,
        2.15,
        [
          [4, 2.15, m],
          [5.5, 2.15, band],
          [h, 2.15, m],
        ],
        4,
        tilt,
      );
    }
  }
  if (id === 5) {
    for (const [x, h, m, a] of [
      [6, 18, green, 0],
      [11.6, 20, red, 0],
      [17.5, 20, red, 0],
      [24, 16, '#244366', 8],
    ]) {
      add(x, 0, 11, 5.2, h, 13, m, { rot: [0, 0, a] });
      for (const y of [2, h - 2]) card(x + ((h / 2 - y) * a) / 57, y, 4, 5, 0.9, gold, a);
      card(x, h / 2, 4, 4, 5, gold, a);
      card(x, h / 2, 3.8, 3, 4, iron, a);
    }
    for (const x of [30, 51]) add(x, 0, 7, 2, 20, 7, brown);
    for (const y of [0, 18.5]) add(40.5, y, 7, 23, 1.5, 9, wood);
    for (const [i, count] of [2, 4, 1, 3, 5].entries()) {
      const y = 3.3 + i * 3.3;
      card(40.5, y, 6.3, 20, 0.55, gold);
      for (let j = 0; j < 6; j++)
        card(
          j < count ? 32 + j * 2.25 : 49.5 - (6 - j) * 2.25,
          y,
          4.7,
          1.78,
          1.78,
          j < 3 ? [red, teal, cream, red, teal][i] : ochre,
          45,
        );
    }
    profile(15, 28, 8, 6, [
      [3, 1.6, gold],
      [20, 1, gold],
      [24, 1.6, gold],
    ]);
    bar(5, 44.6, 25, 46.7, 6, 1.5, gold);
    for (const s of [-1, 1]) {
      const x = 15 + s * 8.7,
        y = 45 + s;
      for (const d of [-1, 1]) bar(x, y, x + d * 3.9, y - 8.8, 6, 0.56, gold);
      profile(x, y - 10.5, 6, 1.8, [[1.8, 4.5, gold]]);
    }
    profile(
      41,
      28,
      13,
      5.5,
      [
        [5, 9, ochre],
        [11, 7, ochre],
        [15, 3, ochre],
        [16.6, 3.6, red],
        [20, 6, ochre],
      ],
      8,
    );
    for (const s of [-1, 1]) card(41 + s * 1.9, 40, 8.5, 1, 7, red, s * 18);
    for (const [x, n, m] of [
      [32.5, 5, gold],
      [38.5, 2, tin],
      [46.5, 4, copper],
    ])
      profile(x, 28, 4, 2.5, [[n, 2.5, m]]);
  }
  const ribbon = (x, y, z, m) => {
    for (const s of [-1, 1]) {
      card(x + s * 2, y, z, 4, 2, m, s * 17);
      card(x + s * 1.1, y - 2, z - 0.1, 1.3, 4.5, m, s * 22);
    }
    card(x, y, z - 0.2, 2, 2, m, 20);
  };
  if (id === 6) {
    for (let i = 0; i < 4; i++)
      for (const side of [0, 1]) {
        const x = side ? 41 : 15,
          w = (side ? 21 : 26) - i;
        add(x, i * 4.6, 11, w, 4.56, 15, side ? (i % 2 ? teal : pale) : i % 2 ? white : cream);
        for (const s of [-1, 1]) card(x + s * (w / 2 - 4), i * 4.6 + 2.3, 3.3, 1.4, 4.4, side ? cream : red);
      }
    card(41, 16, 3, 9, 6, white);
    add(13, 28, 11, 21, 8, 16, ochre);
    for (let j = 0; j < 3; j++)
      for (let i = 0; i < 5; i++) card(4.6 + i * 4.2, 29.5 + j * 2.28, 2.7, 3.8, 1.8, (i + j) % 2 ? brown : cream);
    for (const [x, y] of [
      [6, 39.4],
      [12.8, 39.4],
      [19.6, 39.4],
      [9.4, 45.3],
      [16.2, 45.3],
    ]) {
      face(x, y, 11, 3.5, 13, cream, 8);
      for (let j = 0; j < 6; j++) {
        const a = (j * Math.PI) / 3;
        card(x + 1.68 * Math.sin(a), y + 1.68 * Math.cos(a), 4.4, 2, 0.48, y > 43 ? pink : teal, -j * 60);
      }
    }
    add(39, 28, 12, 25, 8, 16, '#9e8394');
    add(39, 36, 12, 25, 8, 16, cream);
    for (const x of [30, 48]) card(x, 36, 3.7, 1.5, 16, '#9e8394');
    card(39, 36, 3, 2.4, 16, red);
    ribbon(39, 37, 2.7, red);
  }
  if (id === 7) {
    const bottle = (x, y, z, r, h, m) => {
      profile(x, y, z, r, [
        [h - 5, r, m],
        [h - 3, 1, m],
        [h - 2, 1.1, gold],
        [h, 1.7, white],
      ]);
      card(x, y + 4, z - r, 2 * r - 2, 2.5, cream);
    };
    add(15, 0, 11, 26, 18, 15, green);
    for (const y of [4, 11]) {
      card(15, y + 3, 3, 23, 6, teal);
      for (const x of [9, 21]) face(x, y + 3, 2.3, 1.5, 0.8, gold, 6);
    }
    add(15, 18, 11, 27, 1, 16, gold);
    for (const [x, y, z, r, h, m, t] of [
      [42, 0, 20, 8, 15, pale, white],
      [37, 0, 8, 5.5, 8, white, teal],
    ]) {
      profile(x, y, z, r, [
        [h - 2, r, m],
        [h - 1, r, t],
        [h, 1.6, m],
      ]);
      card(x, y + h / 2, z - r, 2, 2, t, 45);
    }
    bottle(48, 0, 6, 3.4, 13, pink);
    bottle(6, 28, 8, 3.6, 15, pale);
    bottle(14, 28, 12, 3.5, 19, pink);
    bottle(13, 28, 5, 2.7, 11, '#88b5bf');
    add(29, 28, 10, 21, 2, 9, gold);
    for (const x of [19.8, 38.2]) add(x, 30, 10, 1.3, 14, 1.3, gold);
    face(29, 41, 10, 8.9, 2, gold, 12);
    face(29, 41, 8.8, 7.9, 0.8, 'mirror', 12);
    profile(46, 28, 9, 5, [
      [2, 2, gold],
      [7, 1, gold],
      [8, 3.4, gold],
      [9, 1.6, gold],
      [21, 1.3, white],
    ]);
  }
  if (id === 8) {
    for (const [x, y, z, r, h, m, t, stripe] of [
      [14, 0, 13, 12, 17, teal, pale, true],
      [40, 0, 13, 11, 8.5, red, pink, false],
      [40, 10.5, 13, 9, 8, ochre, cream, true],
    ]) {
      profile(
        x,
        y,
        z,
        r,
        [
          [h, r, m],
          [h + 2, r + 0.5, t],
        ],
        8,
      );
      if (stripe)
        for (let i = -5; i <= 5; i++) {
          const a = i * 0.24;
          add(x + r * Math.sin(a), y, z - r * Math.cos(a), 0.83, h, 0.24, white, {
            panel: true,
            rot: [0, (-a * 180) / Math.PI, 0],
          });
        }
      card(x, y + h / 2, z - r - 0.1, 6, 3, gold);
      card(x, y + h / 2, z - r - 0.24, 5, 2, white);
    }
    profile(16, 28, 13, 6, [
      [2, 2, wood],
      [5, 1, wood],
    ]);
    profile(
      16,
      33,
      13,
      14,
      [
        [1, 14, ochre],
        [2, 9, ochre],
        [5.5, 9, red],
        [10, 8, ochre],
        [12, 6, ochre],
      ],
      8,
      8,
    );
    card(13, 36, 4, 8, 2, green, -25);
    face(12, 37, 3.5, 2.6, 2, pink, 8);
    profile(
      42,
      28,
      13,
      6,
      [
        [3, 2, wood],
        [4, 11, iron],
        [5, 8, iron],
        [8, 8, pale],
        [14, 7, iron],
        [22, 8, iron],
      ],
      8,
    );
    ribbon(42, 35, 4, teal);
  }
  if (id === 9) {
    for (const [i, x] of [7.6, 19.1, 34.9, 46.4].entries()) {
      const tall = i === 0 || i === 3,
        h = tall ? 21.6 : 17.1,
        m = tall ? glass : jade;
      profile(
        x,
        28,
        tall ? 13.4 : 10.4,
        3.9,
        [
          [0.95, 0.6, glass],
          [8, 0.6, glass],
          [9, 1.4, jade],
          [12.8, 5.2, m],
          [h, 5, m],
          [h + 0.34, 5, gold],
        ],
        6,
        0,
        true,
      );
    }
    for (const [x, z, s, m] of [
      [8.6, 12, 1, jade],
      [20.5, 10.2, 0.8, glass],
    ]) {
      profile(
        x,
        0,
        z,
        5 * s,
        [
          [1.5, 6, glass],
          [10, 6, m],
          [13, 1.7, m],
          [16, 1.7, glass],
          [16.7, 2, gold],
          [17.5, 1.3, glass],
          [19, 3, glass],
          [21.4, 1, glass],
        ].map(([h, r, t]) => [h * s, r * s, t]),
        6,
        0,
        true,
      );
    }
    add(41, 0, 10.6, 25.7, 0.85, 15, gold);
    for (const x of [35, 46.5])
      profile(
        x,
        0.85,
        10.8,
        4.6,
        [
          [1, 5, glass],
          [9.5, 5.3, glass],
          [9.8, 5.3, gold],
        ],
        8,
        0,
        true,
      );
  }
  return list;
};
