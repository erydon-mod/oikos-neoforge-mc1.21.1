'use strict';
// Native 64ths, as in the chair library. X=0 is the east end of a north
// rail. One leg at its east end becomes all four by horizontal rotation.
const path = require('node:path');
const write = require('../mesh-writer.cjs');
const groups = new Map();
let faces;
function part(name) {
  faces = [];
  groups.set(name, faces);
}
function quad(a,b,c,d,mat='wood') { faces.push({pts:[a,b,c,d],mat}); }

// Cut the stringing into the surface itself. Each pass is a mitred frame
// around the remaining field. At a join the field runs up to the block edge.
function top(mask,corners) {
  part('top/'+(mask+16*corners));
  let l=0, r=64, n=0, s=64;
  for (const [w,mat] of [[3,'wood'],[.65,'inlay']]) {
    const a=l+(mask&8?0:w), b=r-(mask&2?0:w);
    const c=n+(mask&4?0:w), d=s-(mask&1?0:w);
    if (c!==n) quad([l,64,n],[a,64,c],[b,64,c],[r,64,n],mat);
    if (d!==s) quad([l,64,s],[r,64,s],[b,64,d],[a,64,d],mat);
    if (a!==l) quad([l,64,n],[l,64,s],[a,64,d],[a,64,c],mat);
    if (b!==r) quad([r,64,n],[b,64,c],[b,64,d],[r,64,s],mat);
    l=a; r=b; n=c; s=d;
  }
  // Two adjacent neighbours can meet around a missing diagonal. Return
  // the stringing through this cell without drawing over the grain.
  const band=3.65;
  function rectangle(x,z,X,Z,mat) {
    quad([x,64,z],[x,64,Z],[X,64,Z],[X,64,z],mat);
  }
  function corner(x,z) {
    const a=x?64-band:0, b=z?64-band:0;
    const u=x?61:3, v=z?61:3;
    rectangle(x?u:a,z?v:b,x?a+band:u,z?b+band:v);
    rectangle(x?a:u,b,x?u:a+band,b+band,'inlay');
    rectangle(x?u:a,z?b:v,x?a+band:u,z?v:b+band,'inlay');
  }
  if(corners&6) {
    if(corners&4) corner(false,false);
    if(corners&2) corner(true,false);
    rectangle(corners&4?band:l,0,corners&2?64-band:r,band);
    n=band;
  }
  if(corners&9) {
    if(corners&8) corner(false,true);
    if(corners&1) corner(true,true);
    rectangle(corners&8?band:l,64-band,corners&1?64-band:r,64);
    s=64-band;
  }
  rectangle(l,n,r,s);
  quad([0,60,0],[64,60,0],[64,60,64],[0,60,64]);
}
for(let mask=0;mask<16;mask++) {
  const possible=mask & ((mask>>1) | ((mask&1)<<3));
  for(let corners=0;corners<16;corners++) {
    if((corners & possible)===corners) top(mask,corners);
  }
}

// Mill the apron from a section of (height, depth, material) points.
// Ends at corners are mitred. On long edges the section continues uncut.
const profiles = {
  modern: [[64,0],[62.6,0],[62.05,0,'inlay'],[60,0],[59,1.5],[58,4],[58,6],[60,6]],
  georgian: [[64,0],[62,0],[61,1],[60,1],[60,1.4],[58.6,1.4],[58,2.4],
    [57.5,3.5],[52.5,3.5],[52,2.5],[51,2.5],[50,3.5],[50,6],[60,6]],
  gothic: [[64,0],[62.5,0],[61,1.25],[60,1.25],[60,2],[59.25,2],[58.5,1.25],
    [57.5,2],[49.5,2],[48.5,3],[48.5,5.25],[60,5.25]]
};

// At an inner elbow both rails stop at the block boundary. The matching
// section in the adjoining top fills the return, mitred on the diagonal.
function insideCorner(style) {
  part(style+'/return');
  const profile=profiles[style];
  for(let i=1;i<profile.length;i++){
    const [y,z]=profile[i-1], [h,d,m]=profile[i];
    // Zero-depth rows have no width. The first bevel has a triangular
    // return on either side. The underside at y=60 already spans the cell.
    if((z===0 && d===0) || (y===60 && h===60)) continue;
    const points=[[0,y,z],[z,y,z],[d,h,d],[0,h,d]];
    quad(...points,m);
    quad(...points.reverse().map(([x,y,z])=>[z,y,x]),m);
  }
}

function rail(style,ends) {
  part(style+'/rail'+ends);
  const profile=profiles[style];
  for(let i=1;i<profile.length;i++){
    if(style==='gothic' && i>=8) break;
    const [y,z]=profile[i-1], [h,d,m]=profile[i];
    const left=t=>ends&1?t:0, right=t=>ends&2?64-t:64;
    quad([left(z),y,z],[right(z),y,z],[right(d),h,d],[left(d),h,d],m);
  }
  if(style==='gothic') arcade(ends);
}

// A continuous, open arcade. Each springing falls on a third of a block,
// including the block seam. Only the two outermost openings shorten to
// make room for a square capital. The reveal under the arch is real wood.
function arcade(ends) {
  const stations = [[0,48.5],[2.35,48.5],[2.35,50.5],[3.65,52.25],
      [5.65,52.55],[6,54],[8,55.05],[32/3,56.25]];
  // Duplicate the profile from each side up to the pointed crown.
  for(let bay=0;bay<3;bay++){
    for(const right of [false,true]) {
      const foot=(bay+Number(right))*64/3;
      const corner=right?(foot===64 && (ends&2)):(foot===0 && (ends&1));
      const sign=right?-1:1;
      function point(i,z,dy) {
        const [x,y]=stations[i];
        const offset=!corner?x:i===0?z:5.7+(x-2.35)*(32/3-5.7)/(32/3-2.35);
        return [foot+sign*offset,y+dy,z];
      }
      function strip(a,b,c,d) {
        quad(...(right?[b,a,d,c]:[a,b,c,d]));
      }
      for(let i=1;i<stations.length;i++){
        const a=point(i-1,2,1), b=point(i,2,1);
        const c=point(i-1,3,0), d=point(i,3,0);
        const e=point(i-1,5.25,0), f=point(i,5.25,0);
        if(a[0]!==b[0]) {
          strip([a[0],57.5,2],[b[0],57.5,2],b,a);
          strip(e,f,[f[0],60,5.25],[e[0],60,5.25]);
        }
        strip(a,b,d,c);
        strip(c,d,f,e);
      }
    }
  }
  // Split each lozenge across its two bays at a straight joint.
  for(let i=0;i<=3;i++) {
    const x=i*64/3;
    if((x===0 && (ends&1)) || (x===64 && (ends&2))) continue;
    // A short flat at either flank keeps both halves proper quadrilaterals.
    const t=[x,55.65,1.87], b=[x,50.85,1.87];
    if(x!==64) quad(t,[x+1.18,53.55,1.87],[x+1.18,52.95,1.87],b,'inlay');
    if(x!==0) quad(t,b,[x-1.18,52.95,1.87],[x-1.18,53.55,1.87],'inlay');
  }
}

// Keep the post and its foot within the first 4.75 units until clear
// of the chair seat, then open the capital into the corner of the apron.
function leg(style,sections) {
  part(style+'/leg');
  let previous;
  for(const [y,r,centre=3,cut=.586] of sections) {
    const a=r*(1-cut);
    const ring=[[-a,-r],[a,-r],[r,-a],[r,a],[a,r],[-a,r],[-r,a],[-r,-a]]
      .map(([x,z])=>[x+centre,y,z+centre]);
    if(previous) {
      for(let i=0;i<8;i++) {
        const j=(i+1)%8;
        quad(ring[i],ring[j],previous[j],previous[i]);
      }
    } else {
      quad(ring[0],ring[1],ring[2],ring[7]);
      quad(ring[7],ring[2],ring[3],ring[6]);
      quad(ring[6],ring[3],ring[4],ring[5]);
    }
    previous=ring;
  }
  const p=previous;
  quad(p[7],p[2],p[1],p[0]);
  quad(p[6],p[3],p[2],p[7]);
  quad(p[5],p[4],p[3],p[6]);
}
leg('modern',[[0,1.13,1.45],[.65,1.29,1.61],[45,1.75,3],[55,2.15,3.45],[59.25,2.6,3.9]]);
leg('georgian',[[0,1.18],[.85,1.56],[2.1,1.56],[3,1.12],[4.6,1.06],[5.1,1.34],
  [6,1.13],[32,1.66],[33,1.38],[34,1.72],[35,1.72],[36,1.25],[37,1.25],
  [39,1.7],[42,1.75],[44,1.44],[45,1.44],[46.5,2.25],[47.5,2.3,3.25,.16],[50,2.3,3.25,.16],[50.75,1.7,3.9,.16]]);
leg('gothic',[[0,1.75,3,.25],[3,1.75,3,.25],[4.5,1.5,3,.5],
  [43.5,1.5,3,.5],[45,1.75],[47,2.5,3.45,.25],[48.2,2.5,3.45,.25],[49.5,1.8,3.75,.2]]);

part('georgian/ornament');
// Reeded frieze and a central fan of eight contrasting marquetry leaves.
for(const [l,r] of [[7,27],[37,57]]) {
  for(const h of [54,56]) {
    quad([l,h+.45,3.5],[r,h+.45,3.5],[r,h,2.85],[l,h,2.85]);
    quad([l,h,2.85],[r,h,2.85],[r,h-.45,3.5],[l,h-.45,3.5]);
  }
}
for(let i=0;i<8;i++) {
  const p=(k,r)=>[32+Math.sin(k*Math.PI/4)*r,55+Math.cos(k*Math.PI/4)*r,3.39];
  quad(p(i,.28),p(i-.45,1),p(i,2.35),p(i+.45,1),'inlay');
}
for (const style of Object.keys(profiles)) {
  for(let i=0;i<4;i++) rail(style,i);
  insideCorner(style);
}
// The coffee table keeps the full bay spacing and stringing. A thinner top
// and a shallower apron leave room for individually turned, sturdier legs.
for (const [name, quads] of [...groups]) {
  if (name.endsWith('/leg')) continue;
  groups.set('coffee/'+name, quads.map(({mat,pts})=>({
    mat, pts:pts.map(([x,y,z])=>[x,32-(64-y)*.75,z])
  })));
}
leg('coffee/modern',[[0,1.64,2.05],[.8,1.86,2.36],[18.5,2.2,3.15],
  [24,2.52,3.45],[28.75,2.7,3.65]]);
leg('coffee/georgian',[[0,1.85],[.55,2.22],[1.65,2.25],[2.4,1.75],[3.15,1.55],[3.65,1.8],
  [4.2,1.63],[12.3,1.94],[13,1.7],[13.8,2.12],[14.6,2.12],[15.25,1.68],[16,1.58],
  [17.2,2.1],[18.2,2.27],[19,1.7],[19.4,1.7],[20,2.54,3.2],[20.6,2.65,3.2,.16],
  [21.5,2.65,3.2,.16],[22.2,2.25,3.45,.16]]);
leg('coffee/gothic',[[0,2.32,3.05,.22],[1.8,2.32,3.05,.22],[2.9,1.93,3.05,.45],
  [15.4,1.93,3.05,.45],[16.25,2.2],[18,2.65,3.25,.22],[20.125,2.65,3.25,.22],[21.125,2.1,3.5,.2]]);

write(path.join(__dirname,'../../src/main/resources/assets/oikos/tables'),groups,
  q=>({kind:q.mat==='inlay'?1:0,uv:[[0,0],[0,0],[0,0],[0,0]]}));
