'use strict';
const { rail } = require('./moulding.cjs');

// One 64-unit moulding for a whole bay, regardless of the height below it.
// Measure all depths from the front edge so the grain runs through joins.
module.exports = function cornice(height, georgian) {
  const bottom = height - (georgian ? 5.44 : 3);
  const board = georgian ? 2.4 : 1.62;
  const bevel = georgian ? 0.42 : 0.32;
  const bed = 2.25;
  const section = georgian
    ? [
        [bottom, 0.49],
        [height - 4.63, 0.49],
        [height - 4.63, bed],
        [height - 2.87, bed],
        [height - 2.87, 0.77],
        [height - 2, 0.77],
      ]
    : [
        [bottom, 0.61],
        [height - 2, 0.61],
      ];
  section.push([height - 2, bevel], [height - 2 + bevel, 0], [height - bevel, 0], [height, bevel]);

  function dentils(add) {
    // The two half gaps at the ends make one whole gap at every joint.
    if (georgian)
      for (let i = 0; i < 19; i++) {
        const centre = ((i + 0.5) * 64) / 19;
        add(centre - 0.915, height - 4.63, 0.87, 1.83, 1.76, bed - 0.87);
      }
  }

  function draw(front, ends, seat, back) {
    const path = [[bottom, seat], ...section, [height, back]];
    rail(path, back, front, ends);
    // Each dentil fits between two rails. The three remaining faces are buried.
    dentils((x, y, z, w, h, d) => {
      front([
        [x, y + h, z],
        [x + w, y + h, z],
        [x + w, y, z],
        [x, y, z],
      ]);
      front([
        [x, y + h, z + d],
        [x, y + h, z],
        [x, y, z],
        [x, y, z + d],
      ]);
      front([
        [x + w, y + h, z],
        [x + w, y + h, z + d],
        [x + w, y, z + d],
        [x + w, y, z],
      ]);
    });
  }

  // Vanilla inventory models only have boxes, so square off the top bevel.
  function inventory(put) {
    for (let i = 1; i < section.length; i++) {
      const [y, z] = section[i - 1],
        [v] = section[i];
      if (v > y && v <= height - 2) put(0, y, z, 64, v - y, board - z);
    }
    put(0, height - 2, 0, 64, 2, board);
    dentils(put);
  }
  return { bottom, board, draw, inventory };
};
