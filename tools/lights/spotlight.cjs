'use strict';

// One metre is 64 texels. A 120 mm fitting, 20 mm machined rim and 10 mm lip.
// The lamp seats at y=0 and projects down into the room.
function ring(count, radius, drop) {
  return Array.from({length: count}, (_, i) => {
    const angle = Math.PI * 2 * i / count;
    return [radius * Math.cos(angle), -drop, radius * Math.sin(angle)];
  });
}

function cap(faces, points, kind) {
  for (let i = 0; i < points.length / 2 - 1; i++) {
    faces.push({kind, pts: [points[i], points[i + 1], points.at(-2-i), points.at(-1-i)]});
  }
}

module.exports = function spotlight(finish, icon) {
  const rim = finish === 'white' || finish === 'black' ? finish + '_gloss' : finish;
  const outer = .06 * 64;
  const inner = outer - .02 * 64;
  const count = icon ? 16 : 12;
  const faces = [];
  let previous = ring(count, outer, 0);
  function turn(r, drop, kind) {
    const next = ring(count, r, drop);
    for (let i = 0; i < count; i++) {
      const j = (i + 1) % count;
      faces.push({kind, pts: [previous[i], previous[j], next[j], next[i]]});
    }
    previous = next;
  }
  cap(faces, previous.slice().reverse(), rim);
  // The rim and the dark inner edge stay put when the lens lights up.
  turn(outer, .64, rim);
  turn(inner, .64, rim);
  turn(inner - .12, .50, 'black');
  cap(faces, previous, 'bulb');
  return faces;
};

// Shared sleeve for the deep centre of Byzantine coffers. The renderer
// stretches only the upper ring so the lip never passes through a petal.
module.exports.back = function back() {
  const faces = [];
  const bottom = ring(12, 3.5, 0), top = ring(12, 3.5, -1);
  for (let i = 0; i < top.length; i++) {
    const j = (i+1) % top.length;
    faces.push({kind: 'black', pts: [top[i], top[j], bottom[j], bottom[i]]});
  }
  cap(faces, top.reverse(), 'black');
  return faces;
};
