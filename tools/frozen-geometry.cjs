'use strict';

// These banks hold several related poses in a single file. Stop the entire
// export before touching that file, its icons, its palette or its colliders.
const conflicts = new Map([
  ['joinery', 'arch_georgian_base_left element 0/down and alcove_georgian_base_detail_left element 0/north use legacy normal offsets. Import the fitted ERYDON surface plans and validate each assembled span first.'],
  ['spiral', 'stairs_spiral_large elements 2..9 have staggered upper caps (16.002..16.009). Fit the spindle, treads, landing and icon together.'],
  ['panelling', 'Georgian compass and Gothic tracery veneers cover uncut timber. Fit the optional inlay and plain faces at every thickness first.'],
  ['cabinets', 'Gothic and Georgian icon inlays cross at staggered depths and the linen roll steps each segment by 0.001. Fit the mitres and embroidery before rebuilding.'],
  ['chairs', 'the Gothic chair lancets coincide at the centre post and use different rib depths (1.79 and 1.91). Fit their shared spring in both placed and icon poses.'],
]);

module.exports = function checkExport(family) {
  if (conflicts.has(family)) {
    throw new Error('Frozen ' + family + ' geometry: ' + conflicts.get(family));
  }
};
