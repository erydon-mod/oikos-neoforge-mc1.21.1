'use strict';

// The flat timber above each Gothic spring, measured in 64ths from the
// viewer's left. Mirror the carving on the back, leaving the soffit clear.
const {sweep} = require('../moulding.cjs');
const {bed, quatrefoil} = require('../gothic.cjs');

module.exports = function spandrel(name, faces) {
  require('../frozen-geometry.cjs')('joinery');
  if (!['corner_small', 'corner_medium', 'corner_large_upper'].includes(name)) return;
  const small = name === 'corner_small', large = name === 'corner_large_upper';

  function relief(left) {
    function face(points, inlay = false) {
      // The canonical ERYDON corner is on the right. Its importer flips Z
      // and reverses the winding when it packs the joinery library.
      const front = points.map(([x,y,z]) => [(left ? x : 64-x)/4, y/4, 16-z/4]);
      if (left) front.reverse();
      const back = front.map(([x,y,z]) => [x,y,16-z]).reverse();
      if (inlay) front.inlay = back.inlay = true;
      faces.push(front, back);
    }
    const mould = sweep(face);
    const border = small
      ? [[2,62],[24,62],[24,57],[16,52],[9,46],[4,40],[2,40]]
      : large
      ? [[3.5,61],[60,61],[60,39],[48,30],[36,20],[24,8],[12,5],[3.5,19]]
      : [[3,61],[52,61],[52,56],[44,51],[32,42],[22,33],[14,24],[8,15],[3,15]];
    const size = small ? .55 : 1;
    // The foot of each bead sinks just into the slight relief of the boards.
    mould(border, [[0,.18],[.62*size,-2*size],[1.6*size,-2*size],[2.42*size,.18]]);
    function rose(x,y,r) {
      const scale = r/10;
      quatrefoil(x,y,r,(edge,profile,inlay) => mould(edge,profile.map(([u,z]) =>
        [u*scale,.18+(z-bed)*.65*Math.min(1,scale)]),inlay));
    }
    function jewel(x,y,w,h) {
      const edge = [[x-w,y],[x,y+h],[x+w,y],[x,y-h]];
      mould(edge,[[0,.18],[.6,-1.99],[1.21,-1.99],[1.74,.18]]);
      mould(edge,[[.6,-2.09],[1.21,-2.09]],true);
    }
    if (small) {
      rose(8.1,55.6,4.65);
    } else if (large) {
      rose(24,41,15.4);
      jewel(48,49,6.4,7.4);
      jewel(14,18,4.7,8);
    } else {
      rose(16.5,47.7,9.95);
      jewel(35,54.1,6.7,3);
      jewel(9.3,31.15,2.74,6.48);
    }
  }
  relief(false);
  if (small) relief(true);
};
