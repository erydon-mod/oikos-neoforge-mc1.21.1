'use strict';

// Both Gothic door leaves and the panelling are cut from this same drawing.
// Coordinates are in 64ths of a block, viewed from the front.
const bed = 7.82;

// A blind arcade under the same projecting cap as the Modern cabinets.
// The two circular arcs of each lancet meet at one sharp apex. Only
// the straight rails lengthen when the tracery spans a pair of blocks.
function tracery(y, t, upper, mould, body) {
  require('./frozen-geometry.cjs')('panelling');
  const diamond = (x, y, w, h, z) => [
    [x-w, y, z], [x, y+h, z], [x+w, y, z], [x, y-h, z],
  ];
  const tall = t-y > 68;
  const floor = y + 2.44, head = t - 2.45;
  // String the flat on the raised lozenge with the other timber. A complete
  // wooden bead stays beneath the optional veneer at every panel depth.
  function lozenge(x, y, w, h) {
    const edge = diamond(x,y,w,h);
    mould(edge, [[0,bed],[.38,5.51],[1.03,5.51],[1.40,bed]]);
    mould(edge, [[.38,5.43],[1.03,5.43]], true);
  }
  function lancet(cx, bottom, r, top, rise, n) {
    const radius = (r*r + rise*rise) / (2*r);
    const angle = Math.atan2(rise, radius-r);
    const left = Array.from({length:n+1}, (_,i) => {
      const a = i*angle/n;
      return [cx-r + radius*(1-Math.cos(a)), top-rise + radius*Math.sin(a)];
    });
    const right = left.slice(0,-1).reverse().map(([x,b]) => [2*cx-x,b]);
    return [...left, ...right, [cx+r,bottom],[cx-r,bottom]];
  }
  const rib = [[0,bed],[.58,3.82],[1.51,3.82],[2.37,bed]];
  if (!upper) {
    // The wainscot repeats below the chair rail, independently of the head.
    for (const centre of [14,32,50]) {
      mould(lancet(centre,floor,8.48,head,15.76,4), rib);
      lozenge(centre,y+19,4.46,10.1);
    }
    return;
  }

  const rise = tall ? 43.15 : 31.67;
  const outer = lancet(32,floor,26.07,head,rise,6);
  mould(outer, [[0,bed],[.91,2.51],[1.72,2.51],
    [2.65,4.74],[3.38,4.74],[4.06,bed]]);
  const apex = head - (tall ? 32.65 : 27.62);
  const roll = [[0,bed],[0,4.45],[.55,3.31],[1.29,3.31],[1.89,4.78],[3.06,bed]];
  for (const sign of [-1,1]) {
    const cx = 32 + sign*10.76;
    mould(lancet(cx,floor+4.51,10.45,apex,tall ? 17.41 : 12.45,4), roll);
    if (tall) {
      // Two fine lozenges echo the leaded panes of the Gothic window.
      const height = (apex-20-floor-8)/4;
      for (const offset of [1,3]) {
        lozenge(cx,floor+8+offset*height,5.38,height-.52);
      }
    } else {
      body(diamond(cx,20.7,2.8,4,bed-.10), true);
    }
    const shoulder = tall ? diamond(32+sign*19.87,head-8.19,4.35,6.86)
      : diamond(32+sign*21.55,head-5.76,3.45,5.04);
    mould(shoulder, [[0,bed],[.92,4.01],[1.83,bed]]);
    body(tall ? diamond(32+sign*19.87,head-8.19,1.98,3.13,bed-.10)
              : diamond(32+sign*21.55,head-5.76,1.15,1.69,bed-.10), true);
  }

  // Four intersecting circles form the cusps. The contrasting fillet
  // follows the four lobes, leaving the enclosing ring in the main wood.
  const cy = head - (tall ? 21.57 : 17.98);
  const r = tall ? 11.42 : 9.23;
  quatrefoil(32, cy, r, mould);
}

function quatrefoil(cx, cy, r, mould) {
  require('./frozen-geometry.cjs')('panelling');
  const point = (a, length) => [cx+length*Math.cos(a),cy-length*Math.sin(a)];
  const rim = Array.from({length:16}, (_,i) => point(i*Math.PI/8,r));
  mould(rim, [[0,bed],[.65,3.97],[1.47,3.97],[2.05,bed]]);
  const d = r*.34, radius = r*.414;
  const arc = Math.PI/4 + Math.asin(d/Math.SQRT2/radius);
  const foil = Array.from({length:4}, (_,k) => {
    const a = Math.PI*k/2, [x,v] = point(a,d);
    return Array.from({length:6}, (_,i) => {
      const b = a-arc + i*arc/3;
      return [x + radius*Math.cos(b),v - radius*Math.sin(b)];
    });
  }).flat();
  mould(foil, [[0,bed],[.42,3.68],[1.23,3.68],[1.63,bed]]);
  mould(foil, [[.42,3.60],[1.23,3.60]], true);
}

module.exports = { bed, tracery, quatrefoil };
