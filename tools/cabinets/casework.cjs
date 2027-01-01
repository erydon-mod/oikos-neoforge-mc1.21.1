'use strict';
const cornice = require('../cornice.cjs');
const gothic = require('../gothic.cjs');
const { inset: offset, sweep, rail: drawRail, chairRail } = require('../moulding.cjs');

// Cabinet parts are local to a north-facing case. X runs right as seen by
// the player, Y runs up, and Z goes into the case. One block is 64 units.
module.exports = function casework(style, segment, inventory = false) {
  if (style === 'gothic' || style === 'georgian') require('../frozen-geometry.cjs')('cabinets');
  const list = [],
    timber = 'wood',
    vertical = 'vertical',
    metal = 'brass';
  let part = 'case';
  function put(x, y, z, w, h, d, m = timber, slope = 0, opt = {}) {
    list.push({ x, y, z, w, h, d, m, part, slope, ...opt });
  }
  function frame(x, y, z, w, h, d, k, m = timber) {
    put(x, y, z, k, h, d, m === timber ? vertical : m);
    put(x + w - k, y, z, k, h, d, m === timber ? vertical : m);
    put(x + k, y, z, w - 2 * k, k, d, m);
    put(x + k, y + h - k, z, w - 2 * k, k, d, m);
  }
  function disc(cx, cy, z, rad, back, d, m = metal, sides = 8) {
    let r = Math.max(rad, back);
    put(cx - r, cy - d / 2, z - r, 2 * r, d, 2 * r, m, 0, { rot: [90, 0, 0], turn: [rad, back, rad, back, sides] });
  }
  function straightPull(cx, cy, span = 7.3) {
    // Narrow pull with two splayed returns. The ends meet the stile at 45°.
    for (const sign of [-1, 1]) {
      put(cx - 0.89, cy + sign * (span / 2 + 0.69) - 0.92, 1.57, 1.78, 1.84, 0.43, metal, 0.18);
      put(cx - 0.48, cy + sign * (span / 2 + 0.34) - 0.85, 0.71, 0.96, 1.7, 0.96, metal, 0, {
        rot: [sign * 45, 0, 0],
      });
    }
    put(cx - 0.49, cy - span / 2, 0.23, 0.98, span, 0.98, metal);
  }
  function drop(cx, cy) {
    if (tall) {
      // Raised spade-shaped escutcheons sit above the ring mounts.
      put(cx - 1.04, cy + 3.69, 1.76, 2.08, 3.28, 0.24, metal, 0.22);
      put(cx - 1.21, cy + 5.78, 1.51, 2.42, 2.42, 0.49, metal, 0.24, { rot: [0, 0, 45] });
      disc(cx, cy + 6.99, 1.29, 0.42, 0.61, 0.44);
    }
    // A turned escutcheon with a keyhole, a knuckle and a hanging bevelled ring.
    put(cx - 1.22, cy - 0.33, 1.69, 2.44, 4.02, 0.31, metal, 0.19);
    put(cx - 0.28, cy + 2.24, 1.57, 0.56, 0.94, 0.12, '#382616', 0, { panel: true });
    disc(cx, cy + 0.57, 1.04, 0.74, 0.91, 1.62);
    function ring(index, r) {
      const theta = ((index - 0.5) * Math.PI) / 8;
      return [cx + (2.34 + r) * Math.sin(theta), cy - 1.975 + (2.55 + r) * Math.cos(theta)];
    }
    for (let i = 0; i < 16; i++) {
      const outline = [ring(i, 0.38), ring(i + 1, 0.38), ring(i + 1, -0.38), ring(i, -0.38)];
      prism(outline, outline, 0.34, 0.66, metal, 0);
    }
    put(cx - 0.71, cy - 4.98, 0.17, 1.42, 0.99, 1, metal, 0.14);
  }
  function modern(x, y, w, h) {
    put(x, y, 4.5, w, h, 1.1, vertical);
    put(x + 0.62, y + 0.62, 2.85, w - 1.24, h - 1.24, 1.65, vertical, 1.65);
  }
  // Each strip has a front and rear outline. Adjacent facets share a mitre.
  function prism(front, back, z, d, m, ends = 3) {
    const xs = back.map((p) => p[0]),
      ys = back.map((p) => p[1]),
      a = Math.min(...xs),
      b = Math.min(...ys);
    const ring = (poly, depth) => poly.map(([u, v]) => [u, v, depth]);
    put(a, b, z, Math.max(0.01, Math.max(...xs) - a), Math.max(0.01, Math.max(...ys) - b), d, m, 0, {
      ends,
      points: [...ring(front, z), ...ring(back, z + d)],
    });
  }
  function compass(cx, cy, width = 1, height = 1) {
    // A bookmatched lozenge surrounds each tall compass. The two diamonds
    // are cut together so the bevels meet exactly at all four mitres.
    if (tall) {
      const ring = (k) => [
        [cx, cy + 8.5 * height * k],
        [cx + 6.58 * width * k, cy],
        [cx, cy - 8.5 * height * k],
        [cx - 6.58 * width * k, cy],
      ];
      const outer = ring(1),
        inner = ring(0.93);
      for (let i = 0; i < 4; i++) {
        const j = (i + 1) % 4,
          strip = [outer[i], outer[j], inner[j], inner[i]];
        prism(strip, strip, 2.345, 0.045, 'inlay');
      }
    }
    // Two fitted veneers per point leave a tiny octagonal centre.
    for (let i = 0; i < 8; i++) {
      const theta = (i * Math.PI) / 4,
        dx = Math.cos(theta),
        dy = Math.sin(theta);
      const spin = (u, v) => [cx + width * (dx * u - dy * v), cy + height * (dy * u + dx * v)];
      const poly = [spin(1.1, 0.0), spin(1.99, 0.795), spin(i % 2 === 0 ? 5.17 : 3.87, 0), spin(1.99, -0.795)];
      prism(poly, poly, 2.345, 0.045, 'inlay');
    }
    put(cx - 0.515, cy - 0.515, 2.33, 1.03, 1.03, 0.06, 'inlay', 0, { rot: [0, 0, 45] });
  }
  // Mitre a continuous bead around a clockwise path. Each facet shares
  // its ends with both neighbours, so only the two bevels and face show.
  function moulding(edge) {
    const inset = (amount) => offset(edge, amount, 0);
    function mould(a, b, c, d, z, depth, material) {
      const A = inset(a),
        B = inset(b),
        C = inset(c),
        D = inset(d);
      for (let i = 0; i < A.length; i++) {
        let j = (i + 1) % A.length;
        prism(
          [A[i], A[j], B[j], B[i]],
          [C[i], C[j], D[j], D[i]],
          z,
          depth,
          material || (edge[i][0] === edge[j][0] ? vertical : timber),
          0,
        );
      }
    }
    return mould;
  }
  function gothicPanel(left, right, b, t, sign) {
    const bed = 5.13, x = (left + right) / 2, y = (b + t) / 2;
    put(left, b, bed, right - left, t - b, 6 - bed, vertical);
    if (inventory) {
      frame(left, b, 2.05, right - left, t - b, bed - 2.05, 4);
      put(x - 7.9, y - 21.26, 3.43, 15.8, 42.52, bed - 3.43, vertical);
      return;
    }
    function surface(points, inlay = false) {
      put(left, b, 0, right - left, t - b, 6, inlay ? 'inlay' : timber, 0, { panel: true, points });
    }
    const mould = sweep(surface);
    // Frame each independent leaf around a single chamfered field.
    mould([[left, t], [right, t], [right, b], [left, b]], [
      [0, bed], [0, 2.53], [0.44, 2.05], [3.21, 2.05], [3.81, 2.92],
      [3.81, 3.72], [4.27, 3.72], [4.55, 2.94], [4.96, 2.94], [5.74, bed],
    ]);
    const field = [[x - 7.9, y + 21.26], [x + 7.9, y + 21.26],
      [x + 7.9, y - 21.26], [x - 7.9, y - 21.26]];
    surface(mould(field, [[0, bed], [1.47, 3.11], [1.84, 3.11], [2.16, 3.43]]));
    const diamond = (w, h, z) => [[x, y + h, z], [x + w, y, z], [x, y - h, z], [x - w, y, z]];
    const edge = diamond(4.96, 16.7);
    // The complete timber relief is visible when the veneer is switched off.
    mould(edge, [[0, 3.43], [0.28, 2.22], [1.09, 2.22], [1.36, 3.43]]);
    mould(edge, [[0.28, 2.15], [1.09, 2.15]], true);
    surface(diamond(1.08, 4.04, 3.32), true);
    pendant(32 + sign * 2.13, 44.6, 2.05);
  }
  function gothicLeaf(l, r, b, t, sign) {
    const seam = 32 + sign * 0.2;
    const left = sign < 0 ? l : seam, right = sign < 0 ? seam : r;
    if (!tall) return gothicPanel(left, right, b, t, sign);
    // Split the tall drawing down the axis of the rose. The reveal is narrower
    // than the gap between the two inner lancets, so both stay intact.
    const bed = 4.66, sill = raised ? 6.16 : 7.95;
    put(left, b, bed, right - left, t - b, 6 - bed, vertical);
    put(sign < 0 ? left : right - 1.22, sill, 2, 1.22, t - 1.18 - sill, bed - 2, vertical);
    put(left, b, 2, right - left, sill - b, bed - 2);
    put(left, t - 1.18, 2, right - left, 1.18, bed - 2);
    if (inventory) return;

    function surface(points, material) {
      put(left, b, 0, right - left, t - b, 6, material, 0, { panel: true, points });
    }
    function face(points, inlay = false) {
      // All curves have a vertex on the centre line. Only the horizontal
      // sill crosses it, so projecting its far end gives the same cut.
      if (!points.some(([x]) => sign * (x - 32) > 1e-6)) return;
      const half = points.map(([x, y, z]) => [
        sign * (x - 32) < 0.2 ? seam : x, y, bed + 0.6 * (z - gothic.bed),
      ]);
      surface(half, inlay ? 'inlay' : timber);
      if (inlay) return;
      // Close the sawn edges of the carved rail, arch and quatrefoil.
      for (let i = 0; i < 4; i++) {
        const a = half[i], b = half[(i + 1) % 4];
        if (a[0] !== seam || b[0] !== seam || a[1] === b[1]) continue;
        const mid = [seam, (a[1] + b[1]) / 2, bed];
        const lo = [seam, a[1], bed], hi = [seam, b[1], bed];
        if (a[2] === bed) surface([b, a, mid, hi], timber);
        else if (b[2] === bed) surface([a, lo, mid, b], timber);
        else surface([b, a, lo, hi], timber);
      }
    }
    // A raised arch springs from the chair rail instead of the deeper skirting.
    gothic.tracery(raised ? 4 : 7.5, top, true, sweep(face), face);
    pendant(32 + sign * 1.72, raised ? 26.6 : 73, bed);
  }
  function pendant(cx, cy, bed) {
    // Pin the escutcheon to the recessed board even where the inner arch
    // curves away from the pull. The bevelled plate meets the pin at Z=2.
    put(cx - 0.4, cy - 0.4, 2, 0.8, 0.8, bed - 2, metal);
    put(cx - 1.21, cy - 1.21, 1.47, 2.42, 2.42, 0.53, metal, 0.28, { rot: [0, 0, 45] });
    disc(cx, cy, 0.89, 0.74, 0.63, 1.37);
    // A slender brass drop, faceted to catch the light without painted highlights.
    const profile = [[-7.3, 0.16], [-5.59, 0.86], [-4.35, 0.53], [-0.26, 0.34]];
    for (let i = 1; i < profile.length; i++) {
      const [a, lo] = profile[i - 1], [b, hi] = profile[i];
      put(cx - 1, cy + a, 0, 2, b - a, 2, metal, 0, {
        turn: [lo, hi, lo, hi, 6], top: false, bottom: i === 1,
      });
    }
  }
  function ogee(x, y, w, h) {
    put(x, y, 4.85, w, h, 0.9, vertical);
    frame(x, y, 2.72, w, h, 2.13, 0.68);
    const high = h > 36,
      hm = high ? 5.52 : 3.54;
    const span = w - 2.54,
      cx = x + w / 2,
      base = y + 1.34,
      spring = y + h - hm - 1.5;
    // The shoulders climb through 22.5, 45 and 67.5 degrees on each side.
    const lengths = high ? [2.19, 0.89, 1.32, 2.57, 1.33, 1.45] : [2.19, 1, 1.16, 1.5, 1.18, 1.39],
      angles = [0, 22.5, 45, 67.5, 45, 22.5];
    const ht = lengths.reduce((v, r, i) => v + r * Math.sin((angles[i] * Math.PI) / 180), 0);
    const left = [[cx - span / 2, spring]];
    for (let i = 0; i < lengths.length; i++) {
      const [u, v] = left.at(-1),
        a = (angles[i] * Math.PI) / 180,
        l = i ? (lengths[i] * hm) / ht : lengths[i];
      left.push([u + Math.cos(a) * l, v + Math.sin(a) * l]);
    }
    const top = [
      ...left,
      ...left
        .slice()
        .reverse()
        .map(([u, v]) => [2 * cx - u, v]),
    ];
    const edge = [...top, [cx + span / 2, base], [cx - span / 2, base]];
    // A thin ogee bead, recessed fillet and a rising bevel around the centre field.
    const mould = moulding(edge);
    mould(0.18, 0.81, -0.06, 1.03, 1.86, 1.72);
    mould(1.1, 1.38, 0.94, 1.5, 2.69, 0.89);
    // At z=3.58 the two mitred beads and central bevel overlap edge
    // to edge. Only the outside return, bevel and field are exposed.
    const surface = (points) => put(x, y, 0, w, h, 4.85, vertical, 0, { panel: true, points });
    const outline = sweep((points) => {
      // Keep the tall side bevels on their original triangle diagonals.
      const [a, b] = points;
      if (a[0] === b[0]) {
        if (a[1] < b[1]) points.push(points.shift());
        else points.unshift(points.pop());
      }
      surface(points);
    });
    outline(edge, [[0, 4.85], [0, 3.58]]);
    const field = outline(edge, [[1.48, 3.58], [2.36, 2.39]]);
    const y0 = field.at(-1)[1];
    for (let i = 0; i < top.length - 1; i++) {
      const a = field[i], b = field[i + 1];
      surface([a, b, [b[0], y0, 2.39], [a[0], y0, 2.39]]);
    }
    if (high) {
      for (let side of [-1, 1]) {
        const u = cx + side * (w / 2 - 2.76),
          v = spring + hm - 2.07;
        put(u - 0.95, v - 0.95, 2.6, 1.9, 1.9, 2.25, vertical, 0.15, { rot: [0, 0, 45] });
        disc(u, v, 2.185, 0.54, 0.72, 0.83, vertical, 8);
      }
      compass(cx, base + (spring + hm * 0.55 - base) * 0.5, tall ? 0.93 : 1, tall ? 1.59 : 1);
    } else if (tall) {
      compass(cx, base + (spring - base) * 0.53, 0.86, 0.91);
    }
  }
  // Elliptical head mortised into the upper rail. Only the two faces
  // and the sloping soffit are exposed; no caps between adjacent strips.
  function arch(x, y, w) {
    const segment = [
      [0, 6.9],
      [0.085, 3.66],
      [0.19, 1.93],
      [0.33, 0.91],
      [0.5, 0.6],
    ];
    const profile = [
      ...segment,
      ...segment
        .slice(0, -1)
        .reverse()
        .map(([u, v]) => [1 - u, v]),
    ];
    for (let i = 0; i < profile.length - 1; i++) {
      const [l, a] = profile[i],
        [r, b] = profile[i + 1];
      const left = x + w * l,
        right = x + w * r;
      const edge = (z, h) => [
        [left, y, z],
        [right, y, z],
        [right, y - b - h, z],
        [left, y - a - h, z],
      ];
      put(left, y - 7.4, 3.35, right - left, 7.4, 1.17, timber, 0, {
        soffit: true,
        points: [...edge(3.35, 0), ...edge(4.52, 0.44)],
      });
    }
  }
  function leaf(l, r, b, t, sg, sty) {
    let w = r - l,
      h = t - b,
      glass = sty === 'glazed',
      georgian = sty === 'georgian',
      st = glass ? 3 : 4;
    let rail = glass ? 3 : georgian ? 3.25 : 4;
    part = sg < 0 ? 'left' : 'right';
    if (sty === 'gothic') {
      gothicLeaf(l, r, b, t, sg);
      part = 'case';
      return;
    }

    put(l, b, 2, st, h, 4, vertical);
    put(r - st, b, 2, st, h, 4, vertical);
    put(l + st, b, 2, w - 2 * st, rail, 4);
    put(l + st, t - rail, 2, w - 2 * st, rail, 4);

    let x = l + st,
      y = b + rail,
      iw = w - 2 * st,
      ih = h - 2 * rail;
    if (glass) {
      frame(x, y, 3.35, iw, ih, 1.92, 0.65);
      put(x + 0.65, y + 0.65, 4.56, iw - 1.3, ih - 1.3, 0.38, 'glass');
      if (tall) arch(x + 0.65, y + ih - 0.65, iw - 1.3);
      // Small horizontal glazing bars align with the shelves.
      for (const cy of tall ? [32, 66.5, 96] : [32])
        put(x + 0.65, cy - 0.67, 2.32, iw - 1.3, 1.34, 2.24, timber, 0.29);
    } else {
      const field = georgian ? ogee : modern;
      if (tall && sty === 'modern') {
        // A single field from foot to crown. The bead follows its edge
        // all the way through both blocks, like the two outer stiles.
        frame(x, y, 2.54, iw, ih, 3.06, 1.24);
        field(x + 1.24, y + 1.24, iw - 2.48, ih - 2.48);
      } else if (tall) {
        put(x, b + 35, 2, iw, 4, 4);
        field(x, y, iw, 35 - rail);
        field(x, b + 39, iw, t - rail - b - 39);
      } else field(x, y, iw, ih);
    }
    const cx = 32 + sg * (st / 2 + 0.59);
    if (georgian) drop(cx + sg * 0.77, raised ? 24 : tall ? 71 : 45);
    else if (tall) straightPull(cx, raised ? 24 : 65.5, glass ? 17.3 : 24.3);
    else straightPull(cx, 47);
    part = 'case';
  }
  function ornaments(top) {
    const capital = top - 4.8, foot = onRail ? 4 : 3.85;
    for (let x of [0, 60.6]) {
      put(x, foot, 0.72, 3.4, top - foot, 1.68, vertical);
      for (let j = 0; j < 3; j++) put(x + 0.2 + 1.06 * j, 9, 0.12, 0.76, capital - 9.75, 0.6, vertical, 0.19);
      for (let y of [4.2, capital]) {
        put(x, y, 0.05, 3.4, 4.05, 0.67, vertical, 0.35);
        put(x + 0.86, y + 1.1, 0, 1.68, 1.68, 0.23, vertical, 0.44);
      }
    }
    if (onRail) return;
    put(0, 3, 0.04, 64, 1.58, 2.42, timber, 0.34);
    put(0.68, 2.22, 0.72, 62.64, 0.78, 1.68);
  }
  // Split one continuous chair rail between two independent doors. Its
  // section reaches the rear of the unit and serves as floor or ceiling.
  function rail(y, low, high) {
    const path = chairRail(y).filter(([v]) => v >= low && v <= high);
    if (y === h) {
      // Shorten only the flat at the back for the taller non-Georgian leaf.
      if (path[0][0] > low) path.unshift([low, 4]);
      path.unshift([low, 64]);
    }
    const face = (points) => put(0, low, 0, 64, high - low, 64, timber, 0, { panel: true, points });
    drawRail(path, 64, face, (side, points) => face(points));
    face([[0, low, 64], [64, low, 64], [64, high, 64], [0, high, 64]]);
  }

  const raised = segment === 'middle' || segment === 'crown',
    tall = raised || segment === 'bottom' || segment === 'top',
    onRail = raised || segment === 'extra',
    underRail = segment === 'base' || segment === 'extra';
  const h = tall ? 128 : 64,
    georgian = style === 'georgian',
    crown = cornice(h, georgian),
    f = crown.board,
    top = crown.bottom,
    floor = onRail ? 4 : 0,
    end = underRail ? Math.max(h - 4, top) : h,
    ceiling = underRail ? end : h - 3;
  for (let x of [0, 61]) put(x, floor, f, 3, end - floor, 64 - f, vertical);
  if (onRail) {
    rail(0, 0, floor);
    put(3, floor, f, 58, 5 - floor, 64 - f);
  } else {
    put(3, 0, 2, 58, 3, 62);
    put(3, 3, f, 58, 2, 64 - f);
  }
  put(3, 5, 42, 58, ceiling - 5, 22, vertical);
  if (underRail) rail(h, end, h);
  else put(3, h - 3, f, 58, 3, 64 - f);
  if (inventory) crown.inventory(put);
  else if (!underRail) {
    const face = (points) => put(0, top, 0, 64, h - top, f, timber, 0, { panel: true, points });
    // The two pilasters meet the underside at Z 0.72. Close only the
    // space between them behind that lip, leaving their caps covered.
    crown.draw(face, (side, points) => face(points), georgian ? 0.72 : f, f);
    if (georgian)
      face([
        [3.4, top, 0.72],
        [60.6, top, 0.72],
        [60.6, top, f],
        [3.4, top, f],
      ]);
  }
  if (georgian) {
    put(3, top, f, 58, ceiling - top, 6.05 - f);
    ornaments(top);
  } else if (!onRail) {
    put(0, 3.39, 0, 64, 1.61, f, timber, 0.25);
    put(0.18, 2.31, 0.58, 63.64, 1.08, 1.42);
  }
  for (let y of tall ? [31, 64, 95] : [31]) put(3, y, 6.5, 58, y === 64 ? 5 : 2, 35.5);
  for (let x of [3.05, 59.45])
    for (let y of tall ? [9, 69, top - 8] : [9, top - 8]) put(x, y, 1.76, 1.5, 4, 4.02, metal, 0, { hinge: true });
  // Each independent lower cabinet uses the original single doors.
  if (!underRail) {
    const bottom = raised && style === 'gothic' ? 5.3 : 5.68;
    leaf(3.8, 31.52, bottom, top - 0.68, -1, style);
    leaf(32.48, 60.2, bottom, top - 0.68, 1, style);
  }
  return list;
};
