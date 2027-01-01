'use strict';
// All dimensions in 64ths. Work in a right-handed frame looking towards the
// wall, with d measured out from it. Convert to OIK1's north view only on write.
const path = require('node:path');
const write = require('../mesh-writer.cjs');
const groups = new Map();
let faces, icon;
function group(name) { faces=[]; groups.set(name,faces); }
const add = (p,q) => p.map((v,i)=>v+q[i]);
const scale = (p,t) => p.map(v=>v*t);
const along = (p,q,t) => add(p,scale(q,t));
const X=[1,0,0], Y=[0,1,0], D=[0,0,1];
function face(a,b,c,d,kind=4) {
  const pts=[d,c,b,a].map(([x,y,z])=>icon ?
    [32+(x-32)*1.65,32+(y-44)*1.65,32+(17.25-z)*1.65] : [x,y,64-z]);
  faces.push({pts,kind});
}

// Rings are CCW when seen from the free end. Facets in the real surface
// catch light as the player walks past. No painted highlights or shadows.
function ring(p,u,v,r,n,flute=0) {
  return Array.from({length:n},(_,i)=>{
    const t=2*Math.PI*i/n, a=r*(1-flute*(1-Math.cos(t*4)));
    return along(along(p,u,Math.cos(t)*a),v,Math.sin(t)*a);
  });
}
function connect(a,b,kind) {
  for(let i=0;i<a.length;i++) {
    const j=(i+1)%a.length;
    face(a[i],a[j],b[j],b[i],kind);
  }
}
function cap(a,kind) {
  const n=a.length;
  for(let i=0;i<n/2-1;i++) face(a[i],a[i+1],a[n-i-2],a[n-i-1],kind);
}
function turn(p,axis,u,v,n,profile,ends=0,kind=4) {
  let last;
  for(const [s,r,flute] of profile) {
    const next=ring(along(p,axis,s),u,v,r,n,flute);
    if(last) connect(last,next,kind);
    else if(ends&1) cap([...next].reverse(),kind);
    last=next;
  }
  if(ends&2) cap(last,kind);
}

// Three escutcheons with the same threaded boss. The back edge is extended
// to meet the actual recess of the wood by PictureLightModel.
function rose(style) {
  const modern=style==='modern', gothic=style==='gothic';
  const profile = icon ? [[0,6],[.85,6],[1.5,5],[1.55,3],[2.7,1.5]] :
    modern ? [[0,5.4],[.66,5.4],[1,5.04],[1,2.1],[1.32,1.8],[2,1.54]] :
    gothic ? [[0,6.25,.121],[.54,6.25,.121],[.95,5.92,.121],
      [1.04,5.40,.12],[.66,5.07,.12],[.66,4.73,.115],[1.25,4.6,.115],
      [1.52,4.11,.09],[1.52,2.66],[2.5,1.6]] :
    [[0,6.22],[.43,6.22],[.8,6.04],[.98,5.68],[.98,5.14],[1.3,4.98],
      [1.46,4.68],[1.44,4.37],[1.05,3.96],[1.05,3.24],
      [1.29,2.92],[1.52,2.86],[1.62,2.65],[2.2,2.18],[2.51,1.48]];
  turn([32,46,0],D,X,Y,icon?12:gothic?32:20,profile);
  turn([32,46,0],D,X,Y,icon?8:12,[[profile.at(-1)[0],profile.at(-1)[1]],
    [2.78,1.48],[2.98,1.23],[3.12,1.23],[3.12,.91],[4.85,.91]]);
  if(!icon && !modern) {
    const r=gothic?3.4:3.61, h=gothic?1.52:1.05;
    for(const dx of [-r,r]) {
      turn([32+dx,46,h],D,X,Y,8,[[-.06,.32],[.14,.32],[.29,.19]],2);
    }
  }
}

// Swept tube along a quadratic bow. A pair of narrow raised bands follows
// the local tangent at each end of the arm.
function bow() {
  const path=icon ? [0,.2,.4,.6,.8,1] :
    [0,.065,[.078,.8],[.096,.8],[.108,.58],.13,.22,.32,.42,.52,.62,.72,.82,.89,
     [.902,.66],[.918,.66],[.927,.52],1];
  let last;
  for(const step of path) {
    const [t,r]=Array.isArray(step)?step:[step,icon?.7:.5];
    const centre=[32,46+15*t-17.6*t*t,5.6+24.9*t];
    const dy=15-35.2*t, len=Math.hypot(24.9,dy);
    const next=ring(centre,X,[0,24.9/len,-dy/len],r,icon?6:8);
    if(last) connect(last,next);
    last=next;
  }
}
function joint(y,d) {
  const p=[32,y,d];
  turn(p,X,Y,D,icon?8:12, icon?[[-1.65,1.2],[1.65,1.2]] :
    [[-1.4,.94],[-1.17,1.17],[-.86,1.17],[-.71,.97],[.71,.97],
      [.86,1.17],[1.17,1.17],[1.4,.94]],3);
  if(!icon) {
    for(const s of [-1,1]) {
      turn(p,scale(X,s),Y,scale(D,s),8,
        [[1.36,.56],[1.74,.56],[1.82,.36],[2.18,.34],[2.29,.18]],2);
    }
  }
}
function neck() {
  turn([32,0,30.5],Y,D,X,icon?8:12,icon?[[40.1,1.5],[42.8,.8]] :
    [[40.12,1.62],[40.64,1.62],[40.83,1.4],[40.83,1.18],
     [41.08,1.18],[41.26,.92],[42.5,.71],[42.83,.78]]);
}

// A double-ended lampholder under the arm. Frosted candle bulbs taper
// outwards, with both bellies just inside the rolled lower edge.
function candles(x=32) {
  const centre=[x,37.54,30.5], n=icon?4:8;
  if(!icon) turn([x,38.25,30.5],Y,D,X,6,[[0,.8],[1.7,.8]]);
  turn(centre,X,Y,D,n,icon ? [[-3,.98],[3,.98]] :
    [[-3.05,.84],[-2.85,1.06],[-2.36,1.06],[-2.27,.93],
     [2.27,.93],[2.36,1.06],[2.85,1.06],[3.05,.84]],3);
  const glass=icon ? [[2.96,.73],[5.2,1.46],[9,1.31],[14.42,.14]] :
    [[2.98,.68],[3.72,.73],[5.22,1.29],[6.64,1.41],[8.24,1.38],
     [10.12,1.08],[13.66,.31],[14.42,.10]];
  for(const sign of [-1,1]) turn(centre,scale(X,sign),Y,scale(D,sign),n,glass,2,2);
}

// Closed metal envelope. Rolled crown, sloped front and gently flared end cheeks.
function shade(large) {
  const offset=large?18:0;
  let lower;
  for(const [y,back,front,w] of [
    [36,26.5,34.5,18],[36.25,26.58,34.33,17.66],[36.8,26.75,33.82,17.25],
    [38.83,27.08,32.2,16.42],[39.58,27.47,31.46,16.14],
    [40.04,28.1,30.94,15.93],[40.31,28.79,30.14,15.75]
  ]) {
    const upper=[[32-w-offset,y,back],[32+w+offset,y,back],[32+w+offset,y,front],[32-w-offset,y,front]];
    if(lower) {
      for(let i=0;i<4;i++) {
        const j=(i+1)%4;
        face(lower[i],upper[i],upper[j],lower[j]);
      }
    }
    lower=upper;
  }
  face(...lower.reverse());
  // Return over the lip and up inside the shade. The lining and ceiling
  // are solid bronze so the bulbs are visible only through the opening.
  let rim=[[14-offset,36,26.5],[50+offset,36,26.5],[50+offset,36,34.5],[14-offset,36,34.5]];
  const lining=icon ? [[36,16.71,27.26,33.74],[39.25,15.58,27.83,31.35]] :
    [[36,16.71,27.26,33.74],[36.59,16.35,27.53,33.35],
     [38.55,15.92,27.77,32.07],[39.45,15.55,28.15,31.16]];
  for(const [y,w,back,front] of lining) {
    const inner=[[32-w-offset,y,back],[32+w+offset,y,back],[32+w+offset,y,front],[32-w-offset,y,front]];
    connect(rim,inner);
    rim=inner;
  }
  face(...rim);
  // A second holder, with the same sized bulbs and flared cheeks.
  if (large) {
    candles(14);
    candles(50);
  } else candles();
}
function fitting(large=false) {
  bow();
  joint(46,5.6);
  joint(43.4,30.5);
  neck();
  shade(large);
}
for(const style of ['georgian','modern','gothic']) {group(style);rose(style);}
group('fitting');
fitting();
group('large');
fitting(true);
icon=true;
group('icon');
rose('georgian');
fitting();
write(path.join(__dirname,'../../src/main/resources/assets/oikos/lights'), groups,
  ({kind})=>({kind,uv:[[1,1],[15,1],[15,15],[1,15]]}),4);

require('./fixtures.cjs');
