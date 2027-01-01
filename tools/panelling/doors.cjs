'use strict';
// Shared door casing and furniture. Native 64ths, north elevation, depth centred at 32.
const path = require('node:path');
const write = require('../mesh-writer.cjs');
const {sweep} = require('../moulding.cjs');
const groups = new Map();
function part(name, build) {
  const faces = [];
  function box(x, y, z, w, h, d, kind = 0) {
    const X=x+w, Y=y+h, Z=z+d;
    const p=[[x,y,z],[X,y,z],[X,Y,z],[x,Y,z],[x,y,Z],[X,y,Z],[X,Y,Z],[x,Y,Z]];
    for (const order of [[0,3,2,1],[4,5,6,7],[0,4,7,3],[1,2,6,5],[0,1,5,4],[3,7,6,2]]) {
      faces.push({kind,pts:order.map(i => p[i])});
    }
  }
  build(box, faces);
  groups.set(name, faces);
}
// Work in the lock's own coordinates. U runs towards the hinge and W points
// out of the board. Reflect the whole casting for the other hand and face.
function lock(faces, style, hand, side) {
  // Give each grip the same stand-off. Its outermost point then clears
  // the arch by .13 of a texel on a common nine-texel reveal.
  const projection = 4.87;
  function quad(points) {
    const pts = points.map(([u,v,w]) => [32+hand*(u-26.5), 53+v, 32+side*(4+w)]);
    if (hand*side < 0) pts.reverse();
    faces.push({kind:4, pts});
  }
  function bridge(a,b) {
    for (let i=0; i<a.length; i++) {
      const j=(i+1)%a.length;
      quad([a[i],a[j],b[j],b[i]]);
    }
  }
  function cap(ring) {
    // Split a convex even-sided face into quads, with no zero-area triangles.
    for (let i=1; i<ring.length-2; i+=2) quad([ring[0],ring[i],ring[i+1],ring[i+2]]);
  }
  function loft(rings, closeBack=false) {
    if (closeBack) cap(rings[0].slice().reverse());
    for (let i=1; i<rings.length; i++) bridge(rings[i-1],rings[i]);
    cap(rings.at(-1));
  }
  function circle(n, phase=Math.PI/n) {
    return Array.from({length:n},(_,i) => {
      const a=phase+2*Math.PI*i/n;
      return [Math.cos(a), Math.sin(a)];
    });
  }
  // Turn the rosettes, collars and knob about the spindle. Profiles give
  // distance from the stile followed by radius in native sixty-fourths.
  function turned(v, profile, n=8) {
    const rim=circle(n);
    loft(profile.map(([w,r]) => rim.map(([x,y]) => [r*x,v+r*y,w])));
  }
  function plate(shape, v, depth) {
    loft([[-2.8,1],[depth-.22,1],[depth,.84]].map(([w,r]) =>
      shape.map(([x,y]) => [r*x,v+r*y,w])));
  }

  if (style === 'modern') {
    // Plain square rose, neck and level bar. A narrow chamfer catches the
    // light without changing the height or projection along the grip.
    const square = (r,c) => [[r,r-c],[r-c,r],[c-r,r],[-r,r-c],
                             [-r,c-r],[c-r,-r],[r-c,-r],[r,c-r]];
    plate(square(1.6,.16),0,.36);
    loft([.3,3.6].map(w => square(.54,.09).map(([u,v]) => [u,v,w])));
    const grip = square(.7,.13);
    loft([-.7,9].map(u => grip.map(([v,w]) => [u,v,projection-.7+w])),true);
  } else if (style === 'georgian') {
    // Beaded oval escutcheon with a ringed neck and faceted bun knob.
    plate(circle(12).map(([x,y]) => [x*2.85,y*5.65]),-.85,.28);
    turned(0,[[.27,2.38],[.62,2.38],[.84,2.1],[.85,1.3],[1.15,1.3],
              [1.48,.78],[2.05,.84],[2.68,1.78],[3.32,2.02],[4.05,1.86],
              [4.61,1.14],[4.7,.58],[projection,.45]],10);
    turned(-4,[[.26,.74],[.52,.74],[.74,.42]]);
  } else {
    // A lanceolate backplate, diamond studs and a suspended open drop.
    plate([[2.25,0],[1.47,3.32],[0,6.26],[-1.47,3.32],[-2.25,0],
           [-1.47,-3.32],[0,-6.26],[1.47,-3.32]],.15,.51);
    for (const v of [4.06,-3.92]) {
      const stud=circle(4,0);
      loft([ [.45,.86],[1.18,.21] ].map(([w,r]) => stud.map(([x,y]) => [x*r,v+y*r,w])));
    }
    const drop=[[0,2.41],[2.26,1.33],[2.83,-1.56],[1.98,-3.47],[0,-5.83],
                [-1.98,-3.47],[-2.83,-1.56],[-2.26,1.33]];
    // Closed loop of diamond-section bar with mitred corners.
    const rings=[[1,0],[0,.52],[-1,0],[0,-.52]].map(([r,w]) =>
      drop.map(([x,y]) => [x*(1+.21*r),y*(1+.15*r),2.41+w-.14*y]));
    const extension=projection-Math.max(...rings.flat().map(p=>p[2]));
    turned(1.45,[[.48,1.69],[.9,1.69],[1.27,1.16],[2.35+extension,.93],
                 [2.96+extension,1.29],[3.57+extension,.67]]);
    for (const p of rings.flat()) p[2]+=extension;
    for (let i=0; i<4; i++) bridge(rings[(i+1)%4],rings[i]);
  }
}

for (const left of [true, false]) {
  const key = left ? 'left' : 'right';
  for (const height of [60,64]) part(key+height, box => {
    box(left ? 0 : 60,0,28,4,height,8);
    for (const z of [27,36]) box(left ? .5 : 61,0,z,2.5,height,1);
  });
  for (const style of ['modern','georgian','gothic']) {
    part(style+'/'+key, (_, faces) => {
      for (const side of [-1,1]) lock(faces,style,left ? -1 : 1,side);
    });
  }
}
part('lintel', box => {
  // Recess the crown by a sixteenth of a texel so the arch soffit and
  // the top of the door casing never share a horizontal face.
  box(0,60,28,64,3.9375,8);
  for (const z of [27,36]) box(0,61,z,64,2.5,1);
});

// Door joinery is drawn at the finished thickness. Each stile runs from
// foot to head, with a wide lock rail behind both escutcheons. Only the
// rails have cross grain. The back is the same cut reflected in the core.
function leaf(style, section, fitted = false) {
  const modern = style === 'modern', gothic = style === 'gothic';
  const single = section === 'single', tall = section === 'tall';
  const H = tall ? 128 : 64, stile = modern ? 8 : 9.25;
  const uprights = [], rails = [];
  function front(points, inlay = false, target = uprights) {
    const kind = inlay ? 1 : 0;
    target.push({kind, pts:points});
    target.push({kind, pts:points.map(([x,y,z]) => [x,y,64-z]).reverse()});
  }
  const rect = (x,y,X,Y,z=28) => [[x,Y,z],[X,Y,z],[X,y,z],[x,y,z]];
  const diamond = (x,y,a,b,z) => [[x-a,y,z],[x,y+b,z],[x+a,y,z],[x,y-b,z]];
  const mould = sweep(front);
  const rail = (y,Y) => front(rect(stile,y,64-stile,Y),false,rails);
  function field(x,y,X,Y) {
    const edge = rect(x,y,X,Y);
    if (modern) {
      // A broad, flat panel behind a double square rebate.
      front(mould(edge, [[0,28],[.85,28.75],[.85,30.1],[1.85,30.1],[2.23,30.5]]));
    } else if (gothic) {
      front(mould(edge, [[0,28],[.65,28.96],[.65,30.8],[1.5,30.8]]));
    } else {
      // Ovolo bead and a raised, bevelled field, in six unequal panels.
      front(mould(edge, [[0,28],[.64,28.75],[.64,29.64],[1.15,29.08],[1.83,29.08],
                         [2.35,29.61],[2.35,30.87],[2.98,30.87],[4.35,28.97],[4.7,28.97],[5,29.18]]));
    }
  }
  function pair(y,Y) {
    field(stile,y,29.5,Y);
    front(rect(29.5,y,34.5,Y));
    field(34.5,y,64-stile,Y);
  }
  function row(y,Y,strip) {
    if (modern) {
      field(stile,y,64-stile,Y);
      return;
    }
    if (!gothic) return pair(y,Y);
    field(stile,y,64-stile,Y);
    if (strip) {
      // Three linenfolds with a raised arris, between the kick and lock rails.
      for (const cx of [18.4,32,45.6]) {
        const edge = rect(cx-6,y+2.4,cx+6,Y-2.4);
        front(mould(edge,[[0,30.8],[1,29.22],[1.67,29.22],[2.35,30.06]]));
        const fold = diamond(cx,(y+Y)/2,2.85,(Y-y)/2-5);
        mould(fold,[[0,30.06],[.93,28.68],[1.3,28.68],[1.72,30.06]]);
      }
      return;
    }
    // A pair of long lancets, each cut with two circular arcs meeting at
    // a point. Narrow inlaid drops follow the spandrels of the wall tracery.
    for (const cx of [21.65,42.35]) {
      const r=9.87, rise=Math.min(18,(Y-y)*.46), head=Y-2.75;
      const radius=(r*r+rise*rise)/(2*r), angle=Math.atan2(rise,radius-r);
      const left = Array.from({length:6},(_,i) => {
        const a=i*angle/5;
        return [cx-r+radius*(1-Math.cos(a)),head-rise+radius*Math.sin(a)];
      });
      const edge = [...left,...left.slice(0,-1).reverse().map(([x,v]) => [2*cx-x,v]),
                    [cx+r,y+2.55],[cx-r,y+2.55]];
      mould(edge,[[0,30.8],[.62,28.65],[1.6,28.65],[2.55,30.8]]);
      const drop = diamond(cx,head-15,3.17,7.8);
      mould(drop,[[0,30.8],[.79,29.02],[1.61,29.02],[2.45,30.8]]);
      mould(drop,[[.8,28.98],[1.6,28.98]],true);
      // A narrow second fillet around the tall field.
      mould(edge,[[3.6,30.8],[4.2,29.65],[4.7,30.8]]);
    }
  }
  function lockRail(y,Y) {
    rail(y,Y);
    if (modern) return;
    const cy = single ? 34 : 53;
    if (gothic) {
      for (const dx of [-6,0,6]) front(diamond(32+dx,cy,dx ? 1.32 : 2.24,dx ? 2.5 : 5.6,27.95),true);
    } else {
      // An eight-point compass inset in the lock rail rather than a large
      // lozenge filling the centre of a wall panel.
      for (let i=0;i<8;i++) {
        const a=i*Math.PI/4;
        const p=(x,y)=>[32+x*Math.cos(a)-y*Math.sin(a),cy+x*Math.sin(a)+y*Math.cos(a),27.95];
        front([p(.22,0),p(1.97,.8),p(i%2?4:5.6,0),p(1.97,-.8)],true);
      }
    }
  }

  // A fitted leaf has one continuous field from the lock rail to the curved
  // head. The studs run through every upper course with identical end profiles.
  // Leave the first unit of relief free for the mouldings around the arch.
  function boards(y) {
    const run = [[stile,28]], span = 64-2*stile;
    const pitch = modern ? .36 : gothic ? 1.28 : .85;
    function repeat(count, pattern) {
      for (let i=0; i<count; i++) {
        for (const [x,z] of pattern) run.push([stile+span*(i+x)/count,z]);
      }
    }
    run.push([stile+.5,30.85]);
    if (modern) {
      // Slim square battens and narrow shadow gaps.
      repeat(9, [[.11,30.85],[.18,29.15],[.82,29.15],[.89,30.85]]);
    } else if (gothic) {
      // Four folded boards. Sloping the foot of the field cuts a pair of
      // pointed returns into the flanks of each raised arris.
      repeat(4, [[.10,30.85],[.16,29.55],[.23,29.55],[.32,30.35],
                 [.5,29.15],[.68,30.35],[.77,29.55],[.84,29.55],[.90,30.85]]);
    } else {
      // Three broad Georgian boards, divided by pairs of fine reeds.
      repeat(3, [[.07,30.85],[.105,29.88],[.155,29.48],[.205,29.88],
                 [.23,30.56],[.30,29.15],[.70,29.15],[.77,30.56],
                 [.795,29.88],[.845,29.48],[.895,29.88],[.93,30.85]]);
    }
    run.push([64-stile-.5,30.85],[64-stile,28]);
    const foot = z => y ? y+pitch*(z-28) : 0;
    for (let i=1; i<run.length; i++) {
      const [x,z] = run[i-1], [X,Z] = run[i];
      front([[x,H,z],[X,H,Z],[X,foot(Z),Z],[x,foot(z),z]]);
    }
    // One mitred bevel closes the foot of every reed where it meets the rail.
    if (y) front([[stile,foot(30.85),30.85],[64-stile,foot(30.85),30.85],
                  [64-stile,y,28],[stile,y,28]],false,rails);
  }

  function kick(y,Y) {
    if (modern) {
      // A single sunken plinth with two crisp steps.
      field(stile,y,64-stile,Y);
    } else if (gothic) {
      field(stile,y,64-stile,Y);
      for (const cx of [18.4,32,45.6]) {
        const spring = Y-2.5-Math.min(8,(Y-y)/3);
        const lancet = [[cx-6,spring],[cx,Y-2.5],[cx+6,spring],[cx+6,y+2.5],[cx-6,y+2.5]];
        mould(lancet,[[0,30.8],[.98,28.78],[1.7,28.78],[2.55,30.8]]);
        const dart = diamond(cx,(y+spring+2)/2,2,(spring-y-3)/2,30.8);
        front(mould(dart,[[0,30.8],[.85,29.25]]),true);
      }
    } else {
      // A pair of raised fields with clipped corners within a square rebate.
      front(rect(30,y,34,Y));
      for (const x of [stile,34]) {
        const X = x + 30-stile;
        front(mould(rect(x,y,X,Y),[[0,28],[.85,29.65],[1.55,29.25],[2.3,30.85]]));
        const a=x+2.85, b=X-2.85, c=y+2.85, d=Y-2.85, r=2.7;
        const edge = [[a,d-r],[a+r,d],[b-r,d],[b,d-r],[b,c+r],[b-r,c],[a+r,c],[a,c+r]];
        const centre = mould(edge,[[0,30.85],[1.55,28.9],[2,28.9],[2.5,29.38]]);
        for (let i=1; i<=5; i+=2) front([centre[0],centre[i],centre[i+1],centre[i+2]]);
      }
    }
  }

  // Continuous full-height stiles and exposed edges of the leaf.
  front(rect(0,0,stile,H));
  front(rect(64-stile,0,64,H));
  uprights.push({kind:0,pts:[[0,0,28],[0,0,36],[0,H,36],[0,H,28]]});
  uprights.push({kind:0,pts:[[64,0,36],[64,0,28],[64,H,28],[64,H,36]]});
  if (fitted) {
    const bottom = single || section === 'bottom';
    const shoulder = single ? 42 : 59.75;
    if (bottom) {
      rails.push({kind:0,pts:[[0,0,28],[64,0,28],[64,0,36],[0,0,36]]});
      rail(0,single ? 7 : 10);
      kick(single ? 7 : 10,single ? 26 : 45);
      lockRail(single ? 26 : 45,shoulder);
    }
    boards(bottom ? shoulder : 0);
  } else if (single || section === 'bottom') {
    rails.push({kind:0,pts:[[0,0,28],[64,0,28],[64,0,36],[0,0,36]]});
    rail(0, single ? 7 : 10);
    if (single) {
      row(7,26,true);
      lockRail(26,42);
      row(42,57,true);
    } else {
      if (modern) {
        row(10,25); rail(25,29); row(29,45);
      } else row(10,45,true);
      lockRail(45,64);
    }
  } else if (section === 'extra') {
    row(0,57);
    rail(57,64);
  } else if (modern) {
    if (tall) {
      row(0,28); rail(28,32); row(32,60); rail(60,64);
    }
    row(H-64,H-37.5); rail(H-37.5,H-33.5); row(H-33.5,H-7);
  } else if (gothic) {
    row(0,H-7);
  } else {
    const cross = H-(tall ? 38 : 28);
    row(0,cross);
    rail(cross,cross+5.5);
    row(cross+5.5,H-7);
  }
  if (!fitted && (single || section === 'top' || tall)) {
    rail(H-7,H);
    rails.push({kind:0,pts:[[0,H,36],[64,H,36],[64,H,28],[0,H,28]]});
  }
  // The tall leaf is one drawing. Split it only where it crosses the block
  // boundary so neither a transverse cap nor a false rail appears at the join.
  for (const [name,faces] of [['uprights',uprights],['rails',rails]]) {
    for (const [i,key] of (tall ? ['middle','crown'] : [section]).entries()) {
      const quads = [];
      for (const {kind,pts} of faces) {
        if (tall && pts.every(p => i ? p[1] <= 64 : p[1] >= 64)) continue;
        const vertices = pts.map(p => {
          if (!tall || (i ? p[1]>=64 : p[1]<=64)) return [p[0],p[1]-i*64,p[2]];
          const q = pts.find(q => q[0]===p[0] && q[2]===p[2] && (i ? q[1]>64 : q[1]<64));
          if (!q) throw new Error('Door moulding must cross the seam vertically: '+style+' '+JSON.stringify(pts));
          return [p[0],64-i*64,p[2]];
        });
        // Keep a sixteenth of a model unit for the inlaid fillets.
        quads.push({kind,pts:vertices.map(([x,y,z]) => [x,y,32+(z-32)*63/64])});
      }
      groups.set((fitted ? 'fitted/' : '')+style+'/'+key+'/'+name,quads);
    }
  }
}
for (const style of ['modern','georgian','gothic'])
  for (const section of ['single','bottom','top','extra','tall']) leaf(style,section);
for (const style of ['modern','georgian','gothic'])
  for (const section of ['single','bottom','top','extra','middle','crown']) leaf(style,section,true);
write(path.resolve(__dirname,'../../src/main/resources/assets/oikos/doors'), groups,
  ({kind}) => ({kind,uv:[[1,1],[15,1],[15,15],[1,15]]}));
