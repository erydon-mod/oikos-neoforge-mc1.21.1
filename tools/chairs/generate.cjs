'use strict';
// Orthogonal axes in native 64 px units. Seen from the front, X increases
// to the right and Z recedes. FurnitureMeshes mirrors X for the north face.
const path = require('node:path');
const writeMeshes = require('../mesh-writer.cjs');

function klismos(icon = false) {
  const mesh = [];
  const quad = (...pts) => mesh.push({ pts });
  // A ring runs around the section in X,Z order. The winding here is for
  // a sweep upwards. Open profiles use the same convention.
  function strip(a, b, closed = false) {
    for (let i = 0; i < a.length - (closed ? 0 : 1); i++) {
      const j = (i + 1) % a.length;
      quad(a[i], b[i], b[j], a[j]);
    }
  }
  function sweep(rows, closed = false) {
    for (let i = 1; i < rows.length; i++) strip(rows[i-1], rows[i], closed);
  }
  // Octagonal stock with a flat front, narrow arrises and square joints.
  function stock(x, y, z, w, d, c) {
    const a = x - w/2, b = x + w/2, p = z - d/2, q = z + d/2;
    if (icon) return [[a,y,p],[b,y,p],[b,y,q],[a,y,q]];
    return [[a+c,p],[b-c,p],[b,p+c],[b,q-c],[b-c,q],[a+c,q],[a,q-c],[a,p+c]]
      .map(([u,v]) => [u,y,v]);
  }
  function cap(ring, top) {
    const a = top ? ring.slice().reverse() : ring;
    if (a.length === 4) return quad(...a);
    quad(a[0], a[1], a[2], a[7]);
    quad(a[7], a[2], a[3], a[6]);
    quad(a[6], a[3], a[4], a[5]);
  }
  // Four legs, each with an unbroken tapered section at the change of
  // tangent. The rear legs carry on through the side rails into the stiles.
  for (const side of [-1, 1]) {
    function upright(sections, short) {
      const rings = (icon ? short.map(i => sections[i]) : sections).map(([y, spread, z, w, d]) =>
        stock(32 + spread*side, y, z, w, d, w*.105));
      sweep(rings, true);
      cap(rings[0], false);
      cap(rings.at(-1), true);
    }
    upright([
      [0,16.15,5.6,1.94,2.7], [.55,16.1,5.87,2.04,2.9],
      [5,15.8,8.9,1.94,2.85], [10.7,15.5,11.45,2.08,3.11],
      [16.8,15.37,13.05,2.34,3.39], [21.5,15.35,13.43,2.71,3.7],
      [25.5,15.35,13.05,3.09,4.18], [29.45,15.35,13.05,3.09,4.18],
      [29.86,15.35,13.12,2.62,3.79],
    ], [0,2,4,7,8]);
    const stile = [
      [0,15.85,53.4,1.95,2.8], [5.5,15.53,49.95,2.06,3.07],
      [12,15.22,46.91,2.22,3.27], [19,15,44.79,2.62,3.69],
      [25,14.85,43.88,2.95,4.19], [30,14.85,43.74,2.95,4.25],
      [35,14.85,44.33,2.62,3.8], [41,14.95,45.85,2.32,3.37],
      [47.5,15.12,48.07,2.35,3.12], [52.85,15.33,50.43,2.68,2.75],
    ];
    upright(stile, [0,2,4,5,7,9]);
    if (icon) continue;
    // Two bevels catch a fine line along the sweeping back support.
    sweep(stile.slice(5).map(([y, spread, z, w, d]) => {
      const x = 32 + spread*side, face = z-d/2;
      const height = y === 30 ? 0 : .42;
      return [[x-.33*w,y,face+.09],[x-.14*w,y,face-height],
        [x+.14*w,y,face-height],[x+.33*w,y,face+.09]];
    }));

    // Reeding is cut across the head of each front leg. A folded profile
    // gives the six ribs both their highlights and their undercuts.
    const front = 32 + side*15.35;
    const rows = [];
    for (let i = 0; i <= 12; i++) {
      const y = 25.58 + i*.305, z = i%2 ? 10.60 : 11.02;
      rows.push([[front-1.04,y,z],[front+1.04,y,z]]);
    }
    sweep(rows);
    for (const edge of [0, 1]) {
      for (let i=0; i<12; i+=2) {
        const [a,b,c] = [rows[i][edge], rows[i+1][edge], rows[i+2][edge]];
        if (edge) quad(a,b,c,c);
        else quad(c,b,a,a);
      }
    }
    // Side aprons rise in a continuous curve where they meet the rear stiles.
    const profile = [
      [13,25.1,28.46], [24,24.97,28.46], [33,25.04,28.47],
      [37.8,25.54,28.98], [40.6,26.42,30.34], [42.4,27.43,32.61],
      [43.65,28.4,36.3],
    ];
    sweep(profile.map(([z,low,high]) => {
      const x = 32 + side*(15.32 - .46*(z-13)/31);
      const a = x-1.21, b = x+1.21;
      // Facing forward along the stock here is +Z, so the second
      // section axis is -Y.
      return [[a,high],[b,high],[b,low+.21],[b-.21,low],[a+.21,low],[a,low+.21]].map(([u,v]) => [u,v,z]);
    }), true);
  }

  // A solid board with a rolled front edge and a slight hollow through
  // the middle. The underside bridges the rails without a separate pad.
  const edges = [
    [27.52,33.55,31.7,.8], [28.32,34.12,32.52,1.08],
    [29.53,34.12,32.52,1.08], [30,33.24,31.64,.78],
    [30,29.7,28.6,1.65], [29.46,22.7,22.2,2.38], [29.28,14.8,14.4,2.58],
  ].filter((_,i) => !icon || i === 0 || i === 3).map(([y,w,d,c]) => stock(32,y,28.77,w,d,c));
  sweep(edges, true);
  cap(edges[0], false);
  cap(edges.at(-1), true);

  // Profile around the front apron and the simpler rear rail.
  function rail(profile, radius) {
    sweep([radius,-radius].map(x => profile.map(([y,z]) => [32+x,y,z])), true);
  }
  if (icon) {
    rail([[25,12],[28,12],[28,44],[25,44]],15.6);
  } else {
    rail([[25,11.98],[25.33,11.64],[25.69,11.64],[25.89,12.11],
    [26.98,12.11],[27.25,11.66],[27.66,11.66],[28.26,12.12],
    [28.26,14.15],[25,14.15]],14.21);
    rail([[25.58,42.86],[28.45,42.86],[28.45,44.95],[25.58,44.95]],14.1);
  }

  // A continuous bow across the shoulders, leaning back as it rises.
  // Every moulding uses the same chord divisions as the board underneath.
  const bow = (x,y,depth=0) => [32+x, y, 54.13 - .022*x*x + .24*(y-52) + depth];
  const chords = icon ? [-17.7,-9,0,9,17.7] : [-17.7,-14,-12.5,-9,-6,-3,0,3,6,9,12.5,14,17.7];
  const low = 51.06, high = 60.76;
  const row = (y,d) => chords.map(x => bow(x,y,d));
  const edge = icon ? [[low,0],[high,0],[high,2.14],[low,2.14],[low,0]]
    : [[low,.27],[low+.28,0],[high-.28,0],[high,.27],
    [high,1.88],[high-.26,2.14],[low+.26,2.14],[low,1.88],[low,.27]];
  const board = edge.map(([y,d]) => row(y,d));
  sweep(board);
  cap(board.slice(0,-1).map(r => r[0]), true);
  cap(board.slice(0,-1).map(r => r.at(-1)), false);

  // Framed field. The curved returns at the four corners follow the bow.
  // Build the bead as a small, closed run around the panel.
  function bead(inset,d) {
    const reach = 16.18 - inset, top = high-1.16-inset, bottom = low+1.16+inset;
    const line = chords.filter(x => Math.abs(x) <= 12.5);
    const path = line.map(x => [x,top]);
    path.push([14-inset,top], [reach-1.42,top-.64], [reach-.69,top-1.39], [reach,top-1.95],
      [reach,bottom+1.95], [reach-.69,bottom+1.39], [reach-1.42,bottom+.64], [14-inset,bottom]);
    for (const x of line.slice().reverse()) path.push([x,bottom]);
    path.push([inset-14,bottom], [1.42-reach,bottom+.64], [.69-reach,bottom+1.39], [-reach,bottom+1.95],
      [-reach,top-1.95], [.69-reach,top-1.39], [1.42-reach,top-.64], [inset-14,top]);
    return path.reverse().map(([x,y]) => bow(x,y,d));
  }
  if (!icon) sweep([bead(0,.11),bead(.32,-.67),bead(.60,-.67),bead(.98,.14)], true);

  // The small scalloped crest is part of the woodwork. A succession of
  // nested arcs takes the light even with a single flat albedo.
  const crest = x => Math.abs(x) < 7 ? 63.53 : Math.abs(x) < 8 ? 61.41 : 60.57;
  const crown = [-9,-7.5,-6,-3,0,3,6,7.5,9];
  const cheek = (top,d) => crown.map(x => bow(x,top ? crest(x) : 60.23,d));
  sweep([cheek(false,.16),cheek(true,.16),cheek(true,1.86),cheek(false,1.86)]);
  if (icon) return mesh;
  const arc = (r,d) => Array.from({length:11}, (_,i) => {
    const angle = (i-5)*Math.PI/10;
    const x = 6.06*r*Math.sin(angle), y = 63.53-5.52*r*Math.cos(angle);
    return bow(x,y,d);
  });
  const carving = [arc(1,.49),arc(1,-.59)];
  for (let r=1; r>.29; r-=.18) carving.push(arc(r-.13,-1.16),arc(r-.18,-.59));
  carving.push(arc(.14,-.82));
  sweep(carving);
  const inner = carving.at(-1);
  const centre = bow(0,63.53,-.88);
  for (let i=0; i<10; i++) quad(inner[i], centre, inner[i+1], inner[i+1]);
  // Close the top lip of the carving.
  for (const end of [0,10]) {
    const lip = carving.slice(1).map(r => r[end]).concat([centre]);
    const top = lip.map(([x]) => bow(x-32,63.53,.16));
    if (end) strip(top, lip);
    else strip(lip, top);
  }
  return mesh;
}

// Cut through the uprights at the world cell boundary once, offline. Both
// halves then use ordinary block-local UV projection, lighting and picking.
function split(mesh, depth, native = false) {
  const lower = [], upper = [];
  const crest = Math.max(...mesh.flatMap(q => q.pts.map(p => p[1])));
  // All seats meet at 45/64. Allow for the longer sweep of the Greek legs.
  const scale = ([x,y,z]) => [32+(x-32)*1.5,
    y <= 30 ? y*1.5 : 45+(y-30)*51/(crest-30), 32+(z-32)*depth];
  function emit(target, pts, mat) {
    if (target === upper) pts = pts.map(([x,y,z]) => [x,y-64,z]);
    // Clipping a corner leaves a triangle and a pentagon. The latter
    // splits into a quad and a triangle without introducing any new edges
    // along the outside of the original face.
    if (pts.length === 5) {
      target.push({mat, pts:pts.slice(0,4)});
      pts = [pts[0],pts[3],pts[4]];
    }
    if (pts.length === 3) pts.push(pts[2]);
    if (pts.length !== 4) throw Error('Unexpected chair section');
    target.push({pts, mat});
  }
  for (const {pts, mat} of mesh) {
    const face = native ? pts : pts.map(scale);
    if (face.every(p => p[1] <= 64)) emit(lower, face, mat);
    else if (face.every(p => p[1] >= 64)) emit(upper, face, mat);
    else {
      const lo = [], hi = [];
      for (let i=0; i<4; i++) {
        const a = face[i], b = face[(i+1)%4];
        if (a[1] <= 64) lo.push(a);
        if (a[1] >= 64) hi.push(a);
        if ((a[1]-64)*(b[1]-64) < 0) {
          const t = (64-a[1])/(b[1]-a[1]);
          const cut = [a[0]+t*(b[0]-a[0]),64,a[2]+t*(b[2]-a[2])];
          lo.push(cut);
          hi.push(cut);
        }
      }
      emit(lower, lo, mat);
      emit(upper, hi, mat);
    }
  }
  return {lower, upper};
}

if (require.main === module) {
  require('../frozen-geometry.cjs')('chairs');
  const dir = path.resolve(__dirname, '../../src/main/resources/assets/oikos/chairs');
  const models = new Map();
  for (const [name, build] of Object.entries({klismos, ...require('./styles.cjs'), shell: require('./shell.cjs')})) {
    const depth = {klismos:1.125, thronos:1.4375}[name] ?? 1.5;
    const {lower, upper} = split(build(), depth, name === 'shell');
    models.set(name + '/lower', lower);
    models.set(name + '/upper', upper);
    const icon = build(true);
    if (name === 'shell') for (const face of icon) {
      face.pts = face.pts.map(([x,y,z]) => [32+(x-32)/1.5, y/1.5, 32+(z-32)/1.5]);
    }
    models.set(name + '/icon', icon);
  }
  // Synapheia projects both timbers after rotation. Give the metal a
  // non-degenerate UV island well inside the solid gold swatch.
  const materials = {
    wood:  {kind:0, uv:Array(4).fill([0,0])},
    inlay: {kind:1, uv:Array(4).fill([0,0])},
    gilt:  {kind:2, uv:[[4,12],[4,4],[12,4],[12,12]]},
  };
  writeMeshes(dir, models, ({mat = 'wood'}) => {
    if (!Object.hasOwn(materials, mat)) throw Error('Unknown chair material ' + mat);
    return materials[mat];
  });
}
module.exports = klismos;
