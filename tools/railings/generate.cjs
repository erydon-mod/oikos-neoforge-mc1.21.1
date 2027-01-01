'use strict';

// Draw in elevation in 64ths of a block. Local X runs along the rail, Y is
// height and Z is section depth. The packed half-runs point north (-world Z).
const path = require('node:path');
const assert = require('node:assert/strict');
const writeMeshes = require('../mesh-writer.cjs');
const { PI, cos, sin, hypot } = Math;
const groups = new Map();
const parts = ['base', 'body', 'head', 'lower', 'upper'];
const spans = {arm:32, diagonal:32*Math.SQRT2, column:52, oblique:32*Math.sqrt(5)};
const list = (n, f) => Array.from({length:n}, (_, i) => f(i));
const snap = v => Math.round(v*256)/256;
const normal = (a,b) => {
  const x = b[0]-a[0], y = b[1]-a[1], d = hypot(x,y);
  return [-y/d,x/d];
};

function face(key, ...points) {
  const pts = points.map(([x,y,z]) => [32+z,y,32-x].map(snap));
  assert(pts.every(([x,y,z]) => x>=25 && x<=39 && y>=0 && y<=64 && z>=-40 && z<=39), key);
  const [a,b,c,d] = pts;
  const fromA = p => p.map((v,i) => v-a[i]);
  const cross = ([x,y,z],[u,v,w]) => [y*w-z*v,z*u-x*w,x*v-y*u];
  const n=cross(fromA(b),fromA(c)), m=cross(fromA(c),fromA(d));
  assert(n[0]*m[0]+n[1]*m[1]+n[2]*m[2]>0, 'Empty or folded face in '+key);
  groups.get(key).push({pts});
}
function strip(key, a, b) {
  for (let i=0; i<a.length; i++) {
    const j=(i+1)%a.length;
    face(key,a[i],a[j],b[j],b[i]);
  }
}
function cap(key, ring) {
  for (let i=1; i<ring.length-1; i+=2) face(key,ring[0],ring[i],ring[i+1],ring[i+2]);
}

// A radius measures to the flat, or to a point for the rotated square finials.
// Only close exposed ends and joints that can change cross-section.
function shaft(key, x, profile, n=4, ends=0, pointed=false) {
  let prev;
  for (const [y,r] of profile) {
    const ring = list(n, i => {
      const a = (2*i+(pointed?0:1))*PI/n, size = pointed ? r : r/cos(PI/n);
      return [x+size*cos(a),y,-size*sin(a)];
    });
    if (prev) strip(key,prev,ring);
    else if (ends&1) cap(key,ring.slice().reverse());
    prev=ring;
  }
  if (ends&2) cap(key,prev);
}

// A bent strip of flat stock with mitred joints. Share the section through a
// bend, so the edges meet even after the renderer pitches the rail on stairs.
function band(key, points, width, depth, closed=false) {
  const side = points.map((p,i) => normal(p,points[(i+1)%points.length]));
  let prev, first;
  for (let i=0; i<points.length; i++) {
    const a = i===0 && !closed ? side[i] : side.at(i-1);
    const b = i===points.length-1 && !closed ? a : side[i];
    const m = width/2/(1+a[0]*b[0]+a[1]*b[1]), [x,y]=points[i];
    const ring = [[-1,-1],[1,-1],[1,1],[-1,1]].map(([u,v]) =>
      [x+u*m*(a[0]+b[0]),y+u*m*(a[1]+b[1]),v*depth/2]);
    if (prev) strip(key,prev,ring);
    else first=ring;
    prev=ring;
  }
  if (closed) strip(key,prev,first);
  else {
    cap(key,first.slice().reverse());
    cap(key,prev);
  }
}

function upright(style, k, pier) {
  if (!pier) {
    if (style==='georgian') return georgianPicket(k,0,1.36,true);
    // A plain intermediate upright terminates inside the grip. Reserve the
    // heavy shoe, projecting capital and finial for the player's pier rhythm.
    const r = style==='modern' ? 1.28 : 1.06;
    shaft(k.base,0,[[0,2.15],[1.4,2.15],[2,r],[10,r]],4,1);
    shaft(k.body,0,[[10,r],[48,r]]);
    shaft(k.head,0,[[48,r],[style==='modern'?60:52,r]],4,2);
    shaft(k.lower,0,[[0,r],[10,r]],4,1);
    shaft(k.upper,0,[[48,r],[64,r]],4,2);
    return;
  }
  const r = style==='modern' ? 4.55 : 4;
  const stem = (part, profile, n=4, ends=0) => shaft(k[part],0,profile,n,ends);
  const n = style!=='modern' ? 8 : 4;
  const foot = 6.75;
  if (style==='modern') {
    stem('base',[[0,foot],[2,foot],[2.8,foot-.8],[2.8,r],[10,r]],4,1);
    stem('head',[[48,r],[54.6,r],[54.6,r-.9],[56.5,r-.9],[56.5,6.1],[62.9,6.1],[64,5]],4,2);
  } else {
    // A bevelled shoe sits over the tread. A neck and abacus provide a
    // positive seat for every handrail, including branches on a landing.
    stem('base',[[0,foot],[2,foot],[2.75,foot-.7],[5,r],[10,r]],n,1);
    if (style==='georgian') {
      const f = 4.9;
      stem('head',[[48,r],[50,r],[51,r+1.3],[53,r+1.3],[54,r-.35],
        [54.7,f*.64],[57.6,f],[60.1,f*.95],[62.65,f*.66],[64,f*.24]],n,2);
    } else {
      stem('head',[[48,r],[49.6,5.45],[50,6.5],[52.8,6.5],[54,5.25],[54.75,3.5],
        [56.1,3.5],[57.5,5.8],[58.3,5.8],[64,.28]],n,2);
    }
  }
  if (style==='gothic') {
    // Four reeded faces between the moulded foot and the pinnacled head.
    stem('body',[[10,r],[11,5.3],[12.5,5.3],[13.4,r],[45.5,r],[46.1,5.3],[47.3,5.3],[48,r]],n);
    for (let i=0; i<4; i++) {
      const ring = y => [[-1.32,3.92],[0,5.12],[1.32,3.92]].map(([u,v]) =>
        [u*cos(i*PI/2)-v*sin(i*PI/2),y,u*sin(i*PI/2)+v*cos(i*PI/2)]);
      const lo=ring(12.1), hi=ring(46.6);
      for(let j=0;j<2;j++) face(k.body,lo[j],lo[j+1],hi[j+1],hi[j]);
    }
  } else stem('body',[[10,r],[48,r]],n);
  // An upper tier can turn a corner and gain a wider pier over a thin
  // baluster. Cover both sides of a potential change in shaft section.
  stem('lower',[[0,r],[10,r]],n,1);
  stem('upper',[[48,r],[64,r]],n,2);
}

function span(style, k, length, end) {
  // The centre end disappears inside a post. The outboard edge is shared
  // with the facing half; only the inventory model needs its own closing face.
  function rail(part, profile) {
    const section = x => profile.map(([y,z])=>[x,y,z]);
    const start = section(style==='georgian' ? .7 : 0);
    strip(k[part],start,section(length));
    if (style!=='georgian') cap(k[part],start.slice().reverse());
    if (end) cap(end,section(length));
  }
  function tie(part, y, w, h) {
    rail(part, [[y-h/2,0],[y-h*.37,-w/2],[y+h*.37,-w/2],
      [y+h/2,0],[y+h*.37,w/2],[y-h*.37,w/2]]);
  }
  if (style==='modern') {
    // Thin horizontal blades, a deep rectangular grip with chamfered edges,
    // and an unbroken eight-unit rhythm across each vertical joint.
    const blade = (part,y) => tie(part,y,2.4,1.85);
    for (const y of [12,20,28,36,44]) blade('body',y);
    blade('lower',4);
    blade('upper',52); blade('upper',60);
    tie('base',4,4,3.5);
    blade('head',52);
    rail('head',[[58,0],[58.25,-2.7],[58.85,-3.25],[61.5,-3.25],
      [62.3,-2.45],[62.55,0],[62.3,2.45],[61.5,3.25],[58.85,3.25],[58.25,2.7]]);
    return;
  }
  if (style==='georgian') {
    // Pairs of straps capture small roundels. Each half-span owns half of
    // the last roundel so the rhythm continues through the join.
    tie('base',4.5,3.2,2.4);
    tie('head',41,3,1.85);
    tie('head',52,3,1.85);
    const count=Math.floor(length/10.3), pitch=length/(count+.5);
    for (let i=0;i<=count;i++) {
      if(i) georgianPicket(k,i*pitch,.74,i%2===0);
      roundel(k.head,(i+.5)*pitch,pitch/2-.47,i===count);
    }
    return;
  }
  // Divide longer runs into extra bays instead of stretching the ornaments.
  const count = length > 60 ? 3 : length > 40 ? 2 : 1;
  const pitch = (length-4)/count;
  tie('base',7.7,4.5,3.6);
  tie('head',52,5.1,4.2);
  for (let i=0; i<count; i++) {
    const x=4+(i+.5)*pitch;
    gothic(k,x,pitch);
  }
}

function roundel(key,x,r,half) {
  let prev;
  for(let i=0;i<=(half?6:12);i++) {
    const a=PI*i/6;
    const ring=[[-1,-1],[1,-1],[1,1],[-1,1]].map(([u,v])=>
      [x-(r+u*.51)*sin(a),46.5+(4.8+u*.51)*cos(a),-v*.64]);
    if (prev) strip(key,prev,ring);
    prev=ring;
  }
}

function georgianPicket(k,x,r,collar) {
  shaft(k.base,x,[[x?4.5:0,r],[10,r]],4,x?0:1);
  shaft(k.body,x,[[10,r],...(collar?[[18,r],[18.6,1.51],[19.4,1.51],[20.2,1.96],
    [21,1.51],[21.8,1.51],[22.4,r]]:[]),[39.8,r]]);
  shaft(k.head,x,[[39.8,r],[45,r],[45.5,1.42],[46.5,1.42],[47,r],[52.4,r],
    [53.1,1.49],[53.9,1.49],[54.5,.86],[55.4,.86],[56.25,1.77],[63,.15]],4,2);
  shaft(k.upper,x,[[39.8,r],[64,r]],4,x?0:2);
  shaft(k.lower,x,[[0,r],[10,r]],4,x?0:1);
}

// A pair of lancets under a taller two-centred arch, with a pierced
// lozenge in the spandrel. Continue the mullions below a stacked head.
function gothic(k,x,pitch) {
  const span = pitch/2-1.1, bars=[x-span,x,x+span], bar=.97;
  for (const s of bars) {
    shaft(k.base,s,[[8,bar],[10,bar]]);
    shaft(k.lower,s,[[0,bar],[10,bar]]);
    shaft(k.body,s,[[10,bar],[31,bar]],4,2);
    shaft(k.upper,s,[[31,bar],[64,bar]]);
  }
  function lancet(cx,r,peak,n,width,depth) {
    const h = peak-30.5, rad = (r*r+h*h)/(2*r);
    const angle = Math.atan2(h,rad-r);
    const left = list(n+1,i => [cx-r+rad*(1-cos(i*angle/n)),30.5+rad*sin(i*angle/n)]);
    band(k.head,[...left,...left.slice(0,-1).reverse().map(([s,y])=>[2*cx-s,y])],width,depth);
  }
  lancet(x,span,50.6,4,1.96,2.12);
  for (const side of [-1,1]) lancet(x+span*side/2,span/2,39.75,3,1.45,1.61);
  const diamond = (key,y,r,h) => band(key,[[x-r,y],[x,y+h],[x+r,y],[x,y-h]],1.4,1.73,true);
  diamond(k.head,42.1,span*.31,7.65);
  diamond(k.upper,48,span-.65,13.45);
  shaft(k.head,x,[[53,1.2],[55.25,1.2],[57.75,3.2],[61.35,.22]],4,2,true);
}

for (const style of ['modern','georgian','gothic']) {
  const end = style+'/end';
  groups.set(end,[]);
  for (const role of ['post','baluster',...Object.keys(spans)]) {
    const k = {};
    for (const part of parts) {
      k[part]=style+'/'+role+'/'+part;
      groups.set(k[part],[]);
    }
    if (spans[role]) span(style,k,spans[role],role==='arm'?end:null);
    else upright(style,k,role==='post');
    for (const name of Object.values(k)) assert(groups.get(name).length, name);
  }
}

// Kind zero takes the renderer's projected metal UVs, shared by both finishes.
const material = () => ({kind:0,uv:[[0,0],[16,0],[16,16],[0,16]]});
writeMeshes(path.join(__dirname,'../../src/main/resources/assets/oikos/railings'),groups,material,40);
