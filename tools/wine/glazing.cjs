'use strict';

// North elevation in 64ths. A pair of outward-opening bronze leaves
// sits inside the front of the case and a second pair at the back.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {writePng} = require('./palette.cjs');
const write = require('../mesh-writer.cjs');
const {uv} = require('../cabinets/materials.cjs');
const root = path.join(__dirname,'../../src/main/resources/assets/oikos');
const groups = new Map();
const snap = x => Math.round(x * 256) / 256;

function bridge(emit,a,b) {
  for (let i=0; i<a.length; i++) {
    const j=(i+1)%a.length;
    emit([a[i],a[j],b[j],b[i]]);
  }
}

const rect = (x,y,X,Y,z) => [[x,Y,z],[X,Y,z],[X,y,z],[x,y,z]];

// A faceted pull on two bevelled lozenge plates. The returned ends of the
// bar disappear into the castings, with a real air gap under the grip.
function handle(emit,x,y) {
  const diamond = (v,k,z) => [[x-1.02*k,v,z],[x,v+1.42*k,z],[x+1.75*k,v,z],[x,v-1.42*k,z]];
  for (const v of [y-4.08,y+4.08]) {
    const cap = diamond(v,.72,.31);
    const plate = diamond(v,1,.61);
    bridge(emit,plate,cap);
    emit(plate.reverse());
    emit(cap);
  }
  const loops = [[-4.25,.47],[-3.52,.17],[3.52,.17],[4.25,.47]].map(([v,d]) =>
    [[x-.235,y+v,d],[x,y+v,d-.14],[x+.235,y+v,d],[x,y+v,d+.14]]);
  for (let i=1; i<loops.length; i++) bridge(emit,loops[i],loops[i-1]);
}

// The perimeter has true mitres on both faces. A narrow turned bead
// catches the light around the glass. Leave the middle free of glazing
// bars so labels can be read even with the doors shut.
function casting(emit,l,b,r,t) {
  const ring = (n,z) => rect(l+1.08*n,b+1.02*n,r-1.26*n,t-1.02*n,z);
  const section = [[0,.94],[0,.59],[.17,.48],[.71,.48],[.84,.39],[1,.56],[1,.84],[.85,.97]];
  section.forEach(([f,d],i) => bridge(emit,ring(f,d),ring(...section[(i+1)%section.length])));
  const pane = ring(1,.715);
  emit(pane,'glass');
  emit(pane.slice().reverse(),'glass');

  // Lozenge-section corner braces run from the stiles into the rails.
  // A small pendant cut into the centre of each rail echoes the pulls.
  const x0 = l+1.08, x1 = r-1.26;
  for (const top of [false,true]) {
    const y = top ? t-1.02 : b+1.02;
    const edge = (p) => emit(top ? p.map(([x,h,z])=>[x,y-h,z]).reverse()
                                : p.map(([x,h,z])=>[x,y+h,z]));
    for (const right of [false,true]) {
      const part = (p) => edge(right ? p.map(([x,h,z])=>[x1-x,h,z]).reverse()
                                     : p.map(([x,h,z])=>[x0+x,h,z]));
      const cross = [[-.48,.68],[0,.35],[.48,.68],[0,.94]];
      const a = cross.map(([s,z])=>[4.4+s,-.22,z]);
      const c = cross.map(([s,z])=>[-.22,4.4+s,z]);
      bridge(part,c,a);
    }
    const mid=(x0+x1)/2;
    const tip = (k,z) => [[mid-3.3*k,1.27,z],[mid,1.27+2.14*k,z],
                          [mid+3.3*k,1.27,z],[mid,1.27-2.14*k,z]];
    bridge(edge,tip(1,.68),tip(.68,.38));
    bridge(edge,tip(.68,.38),tip(.68,.92));
    bridge(edge,tip(.68,.92),tip(1,.68));
    // Chamfered hinge straps in relief on the outside stile.
    const step = rect(l+.22,4.2,l+.84,9.1,.13);
    bridge(edge,rect(l+.04,3.75,l+1.01,9.55,.55),step);
    edge(step);
  }
  handle(emit,r-2.44,(b+t)/2);
}

function leaf(mask,index) {
  // Left/right refer to the view from the front, even for the rear pair.
  // The stone or wood outside the case does not participate in the swing.
  const right = !!(index&1), rear = !!(index&2);
  const hinge = mask & (right ? 2 : 1) ? .75 : 2.4;
  const bottom = mask&4 ? .75 : 6, top = 64-(mask&8 ? .75 : 2.4);
  const key = 'leaf/'+mask+'/'+index, faces = [];
  function emit(vertices,m='brass') {
    const pts = vertices.map(([x,y,d]) => [snap(right?64-x:x),snap(y),snap(rear?64-d:32+d)]);
    if (right !== rear) pts.reverse();
    for (const [x,y,z] of pts) {
      const reach=(right?64-x:x)-hinge, depth=rear?64-z:z-32;
      assert(y>bottom && y<top && depth>0 && depth<=1,key);
      // During the entire quarter turn the distance towards the meeting
      // stile is reach*cos(a)+depth*sin(a). Its bounds guarantee the leaf
      // never crosses either the jamb or its opposite number.
      assert(reach>0 && Math.hypot(reach,depth)<32-hinge,'Swing clearance: '+key);
    }
    const [a,b,c,d] = pts;
    const u = c.map((v,i)=>v-a[i]), v = d.map((w,i)=>w-b[i]);
    assert(u.some((q,i)=>q*v[(i+1)%3] !== v[i]*u[(i+1)%3]),'Collapsed face in '+key);
    faces.push({pts,m});
  }
  casting(emit,hinge+.055,bottom+.075,31.92,top-.075);
  groups.set(key,faces);
}

for (let mask=0;mask<16;mask++) for (let i=0;i<4;i++) leaf(mask,i);
write(root+'/wine/glazing',groups,q=>q.m==='glass' ?
  {kind:3,uv:[[1,1],[15,1],[15,15],[1,15]]} : uv(q));

// Give Iris a separate atlas entry for ERYDON's crystal pane response.
// Exact 16x16 tint and high-polish dielectric specular swatch.
function tile(suffix,rgba) {
  const pixels=Buffer.alloc(16*65);
  for (let y=0;y<16;y++) for (let x=0;x<16;x++) pixels.set(rgba,65*y+1+x*4);
  const dir=root+'/textures/block/wine';
  fs.mkdirSync(dir,{recursive:true});
  writePng(dir+'/glass'+suffix+'.png',16,pixels);
}
tile('',[160,190,210,20]);
tile('_s',[255,0,0,255]);
tile('_n',[128,128,255,255]);
