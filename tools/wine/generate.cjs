'use strict';

// Elevations in 64ths of a block, left to right when facing the bottles.
// North is the cork end at Z=32. Timber takes its UVs after the game rotates it.
const path = require('node:path');
const assert = require('node:assert/strict');
const writeMeshes = require('../mesh-writer.cjs');
const palette = require('./palette.cjs');
const root = path.join(__dirname, '../../src/main/resources/assets/oikos');
const groups = new Map();
const strips = new Map();
const snap = v => Math.round(v*256)/256;
const radius = 3.45; // flat to centre of an octagonal bottle
const board = 1.5;
const half = board/2;
const split = board/Math.SQRT2;
// Sliding panels have their own track at either face of the half-block.
const front = 35.75, rear = 62.75;
const lattice = [-42,-14,14,42];
const bottleLength = 28.65;
const heelZ = 36.45;
// q runs up the bottle from the heel. d runs outwards, towards its label.
const rackPoint = (h,q,d) => [h+(6.3+q+d)*Math.SQRT1_2,heelZ+(q-d)*Math.SQRT1_2];

function group(key,collection=groups,kind=0) {
  const faces = [];
  collection.set(key,faces);
  return (points,uv) => {
    const pts = points.map(p => p.map(snap));
    if (pts.length===3) pts.push(pts[2]);
    assert(pts.length===4 && pts.every(p=>p[2]>=32 && p[2]<=64),key);
    const [a,b,c,d] = pts;
    const u=c.map((v,i)=>v-a[i]), v=d.map((w,i)=>w-b[i]);
    assert(u.some((q,i)=>q*v[(i+1)%3] !== v[i]*u[(i+1)%3]),'Empty face in '+key);
    faces.push({pts,uv,kind});
  };
}

// Mill a continuous channel just inside the front glass, ahead of the dividers.
// The opal diffuser is set back behind the lip. Its two facets face down onto
// the bottles and out into the room. Only these two quads change with power.
const lens=[[59.6,35.46],[59.78,34.4],[60.45,34.1]];
function lightStrip(mask,emit) {
  // The shallow channel runs past the shared stiles. Stop at the outer pair.
  const l=mask&1?0:2.4, r=mask&2?64:61.6, t=mask&8?64-half:61.6;
  const span=([y,z],[h,d])=>[[l,y,z],[l,h,d],[r,h,d],[r,y,z]];
  const back=[t,front], bottom=[lens[0][0],front];
  const lip=[lens.at(-1)[0],33.6], top=[t,33.6];
  emit(span(back,bottom));
  emit(span(bottom,lens[0]));
  emit(span(lens.at(-1),lip));
  emit(span(lip,top));
  if (mask&8) {
    emit(span(top,back));
    // Close a step where the next cupboard has no rack above it.
    for (const x of [l,r]) if (x===0 || x===64) {
      const end=[[x,61.6,33.6],[x,...top],[x,...back],[x,61.6,front]];
      emit(x===0?end.reverse():end);
    }
  }
  // The upper and display tiers share masks, and share the lens meshes too.
  if (strips.has('off/'+mask)) return;
  for (const pose of ['off','on']) {
    const glass=group(pose+'/'+mask,strips,pose==='on'?6:5);
    for (let i=1;i<lens.length;i++) glass(span(lens[i-1],lens[i]));
  }
}

// A stepped plinth and a rolled edge around the exposed sides. Seal the end
// grain even on a run: at a change of height only half the profile may meet.
function mould(emit,a,b,profile,left,right,bottom,top,back=64) {
  for (let i=1; i<profile.length; i++) {
    const [y,z]=profile[i-1], [t,w]=profile[i];
    emit([[a,y,z],[a,t,w],[b,t,w],[b,y,z]]);
    if (left) emit([[a,y,z],[a,y,back],[a,t,back],[a,t,w]]);
    if (right) emit([[b,y,z],[b,t,w],[b,t,back],[b,y,back]]);
  }
  const [y,z]=profile[0], [t,w]=profile.at(-1);
  emit([[a,y,back],[b,y,back],[b,t,back],[a,t,back]]);
  if (bottom) emit([[a,y,z],[b,y,z],[b,y,back],[a,y,back]]);
  if (top) emit([[a,t,w],[a,t,back],[b,t,back],[b,t,w]]);
}

function shelf(emit,l,r,y) {
  mould(emit,l,r,[[y-half,front],[y+half,front]],false,false,true,true,rear);
}

// Saw the shelves into the uprights. Only the two visible edges and the two
// long faces of each slat are needed. The end cuts sit inside another board.
function grid(emit,l,r,b,t) {
  const vertical = p => emit(p.map(([x,y,z])=>[y,x,z]).reverse());
  for (let i=1; i<5; i++) {
    const c = i*12.8;
    shelf(emit,l,r,c);
    for (let j=0; j<5; j++) {
      const low = j===0 ? b : j*12.8+half;
      const high = j===4 ? t : (j+1)*12.8-half;
      mould(vertical,low,high,[[c-half,front],[c+half,front]],false,false,true,true,rear);
    }
  }
}

function clip(points, distance) {
  const out=[];
  let a=points.at(-1);
  for (const b of points) {
    const da=distance(...a), db=distance(...b);
    if (da*db<0) out.push(a.map((v,i)=>v+(b[i]-v)*da/(da-db)));
    if (db>=0) out.push(b);
    a=b;
  }
  return out;
}

// Clip the two families of 45 degree boards to the actual opening. Break the
// second family at every crossing to avoid any overlapping coplanar faces.
function bins(emit,l,r,b,t) {
  const u = (x,y) => (x-32)+(y-34), v = (x,y) => (x-32)-(y-34);
  // The outer cuts close the corner diamonds. Without them the bottom
  // left and right stacks rest against just one side of the crossed rails.
  const runs = [-64,...lattice.map(c=>c+split)].map((start,i)=>
    [start,i===lattice.length ? 64 : lattice[i]-split]);
  function slat(f,g,c,lo,hi) {
    let p=[[l,b],[r,b],[r,t],[l,t]];
    for (const fn of [(x,y)=>f(x,y)-c+split,(x,y)=>c+split-f(x,y),
                      (x,y)=>g(x,y)-lo,(x,y)=>hi-g(x,y)]) p=clip(p,fn);
    // A mitre may only touch one corner of the opening.
    p=p.filter(([x,y],i)=>p.findIndex(([a,b])=>snap(x)===snap(a) && snap(y)===snap(b))===i);
    if (p.length<3) return;
    const near=p.map(([x,y])=>[x,y,front]), far=p.map(([x,y])=>[x,y,rear]);
    for (let j=1; j<p.length-1; j+=2) {
      emit([near[0],...near.slice(j,j+3)].reverse());
      emit([far[0],...far.slice(j,j+3)]);
    }
    for (let i=0;i<p.length;i++) {
      const j=(i+1)%p.length;
      if (Math.abs(f(...p[i])-f(...p[j]))<1e-6) emit([near[i],near[j],far[j],far[i]]);
    }
  }
  for (const c of lattice) {
    slat(u,v,c,-64,64);
    for (const [a,z] of runs) slat(v,u,c,a,z);
  }
}

// Two open cradles. Each heel bears on a raised toe stop and the underside
// of each bottle touches two sloping crossbars, both housed in the side walls.
function display(emit,l,r) {
  function rail(a,b,section,caps=false) {
    const area=section.reduce((sum,[y,z],i)=>{
      const [s,t]=section[(i+1)%section.length];
      return sum+y*t-z*s;
    },0);
    if (area<0) section=section.slice().reverse();
    const left=section.map(p=>[a,...p]), right=section.map(p=>[b,...p]);
    for (let i=0;i<section.length;i++) {
      const j=(i+1)%section.length;
      emit([left[i],left[j],right[j],right[i]]);
    }
    if (caps) { emit(left.reverse()); emit(right); }
  }
  shelf(emit,l,r,32);
  for (const h of [half,32+half]) {
    const point=(q,d)=>rackPoint(h,q,d);
    const toe=[point(-1.5,-4.8),point(-1.5,.15),point(0,.15),point(0,-radius),
      point(3.5,-radius),point(3.5,-4.8),[h,point(3.5,-4.8)[1]]];
    rail(l,r,toe);
    const low=point(13.5,-4.8), high=point(16.5,-4.8);
    rail(l,r,[low,high,point(16.5,-radius),point(13.5,-radius)]);
    // Two short brackets transfer the high rail onto the shelf beneath.
    for (const x of [22,42])
      rail(x-1,x+1,[[h,low[1]],low,high,[h,high[1]]],true);
  }
}

function frame(layer,mask) {
  const emit=group(layer+'/case/'+mask);
  const left=mask&1, right=mask&2, below=mask&4, above=mask&8;
  const l=left?half:2.4, r=64-(right?half:2.4), b=below?half:6, t=above?64-half:61.6;
  if (below) mould(emit,l,r,[[0,front],[half,front]],false,false,false,true);
  else mould(emit,0,64,[[0,32.6],[.55,32],[1.55,32],[2,32.6],[2.32,33.6],
    [4.15,33.6],[4.65,32.4],[5.52,32.4],[6,32.9]],true,true,true,true);
  const edge=[[0,33.2],[.55,32.35],[1.25,32.35],[1.66,33.12],[2.4,33.45]];
  if (above) mould(emit,l,r,[[t,front],[64,front]],false,false,true,false);
  else mould(emit,0,64,edge.map(([x,z])=>[64-x,z]).reverse(),true,true,true,true);
  for (const flip of [false,true]) {
    const join=flip?right:left;
    const side=p=>{
      const upright=p.map(([x,y,z])=>[flip?64-y:y,x,z]);
      emit(flip?upright:upright.reverse());
    };
    mould(side,below?0:b,above?64:t,join?[[0,front],[half,front]]:edge,
      !join,!join,!join,true);
  }
  ({lower:bins,display,upper:grid})[layer](emit,l,r,b,t);
  lightStrip(mask,emit);
}

// One eight-sided bottle uses 24 mantle faces and six end faces. The neck
// bands, handbill, cork and recessed heel are drawn on the packed LabPBR map.
function bottle(emit,x,y,index,variant,tilted) {
  const type=(3*index+variant+Math.floor(index*index/7))%4;
  const reversed=tilted || (index*3+variant)%7===4;
  const angle=i=>(i+.5)*Math.PI/4;
  const setback=1.35+((index*5+variant)%7)*.09;
  const axis=reversed?-1:1;
  const v=type*64;
  const uv=(s,t)=>[s/16,(v+t)/16];
  const size=radius/Math.cos(Math.PI/8);
  function ring(depth,r) {
    const q=reversed?bottleLength-depth:depth;
    return Array.from({length:8},(_,i)=>{
      const d=r*Math.sin(angle(i));
      const yz=tilted?rackPoint(y,q,d):[y+d,32+setback+q];
      return [x+axis*r*Math.cos(angle(i)),...yz];
    });
  }
  function wrap(a,b,s,t) {
    for (let i=0; i<8; i++) {
      const j=(i+1)%8, u=s+(t-s)*i/8, w=s+(t-s)*(i+1)/8;
      emit([a[i],a[j],b[j],b[i]],[uv(u,5),uv(w,5),uv(w,59),uv(u,59)]);
    }
  }
  function end(points,c,w,reverse) {
    const map=points.map((_,i)=>uv(c+w*Math.cos(angle(i)),32+w*Math.sin(angle(i))));
    if(reverse) { points.reverse(); map.reverse(); }
    for(let i=1;i<7;i+=2) emit([points[0],...points.slice(i,i+3)],[map[0],...map.slice(i,i+3)]);
  }
  const mouth=ring(0,1.55), neck=ring(6.5+type*.32,1.29);
  const shoulder=ring(9.4+type*.46,size), base=ring(bottleLength,size);
  wrap(mouth,neck,131,157); wrap(neck,shoulder,101,123); wrap(shoulder,base,6,90);
  end(mouth,176,12,true); end(base,224,27,false);
}

function contents(layer,variant) {
  const emit=group(layer+'/wine/'+variant), filled=[];
  const add=(x,y)=>{
    assert(filled.every(([a,b])=>Math.hypot(a-x,b-y)>=2*radius-1e-5),'Intersecting bottles');
    bottle(emit,x,y,filled.length,variant,layer==='display');
    filled.push([x,y]);
  };
  if (layer==='display') {
    const rows=[[61,47],[55,29],[45,59],[31,54],[43,62],[59,53]][variant];
    rows.forEach((bits,j)=>{
      for (let i=0;i<6;i++) if (bits&(1<<i)) add(8+i*9.6,j*32+half);
    });
  } else if (layer==='upper') {
    // Irregular runs of filled cells leave true open passages in every row.
    const rows=[[29,13,23,6,18],[23,26,10,27,12],[11,28,19,13,26],[30,9,11,22,21],
      [21,14,25,19,7],[27,6,17,30,22]][variant];
    rows.forEach((bits,j)=>{
      for(let i=0;i<5;i++) if(bits&(1<<i)) {
        const offset = i===0?.5:i===4?-.5:((j*5+i+variant)%3-1)*.65;
        add((i+.5)*12.8+offset,j*12.8+half+radius);
      }
    });
  } else {
    // The two lower contacts and every pair of bottles meet on the diagonal
    // flats of their octagons. Similar triangles fix all four centre positions.
    const centres=[[18,20],[46,20],[32,34],[18,48],[46,48]];
    const stacks=[[4,3,2,0,3],[3,2,4,2,1],[4,0,3,3,2],[2,4,0,3,3],
      [2,3,4,3,0],[3,4,2,1,2]][variant];
    const d=radius*Math.SQRT2, seat=14-split-d;
    centres.forEach(([x,y],i)=>{
      const sign=(i+variant)%2?1:-1;
      for(const [dx,dy] of [[0,0],[sign*d,d],[-sign*d,d],[0,d*2]].slice(0,stacks[i]))
        add(x+dx,y-seat+dy);
    });
    if (variant%2===0) for (const x of [32-radius,32+radius]) add(x,6+radius);
    else add(30,6+radius);
  }
  assert(filled.length<=15);
}

// Check contacts against the actual clipped, quantised faces. Looking only at
// the intended grid misses cut-off diagonals at the edges of the bottom row.
const sub=(a,b)=>a.map((v,i)=>v-b[i]);
const dot=(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2];
const cross=([x,y,z],[a,b,c])=>[y*c-z*b,z*a-x*c,x*b-y*a];
function surface({pts}) {
  const [a,b,c,d]=pts, n=cross(sub(c,a),sub(d,b)), length=Math.hypot(...n);
  const normal=n.map(v=>v/length);
  return (point,direction)=>dot(normal,direction)>.999 && Math.abs(dot(normal,sub(point,a)))<.01 &&
    pts.every((p,i)=>{
      const edge=sub(pts[(i+1)%4],p);
      return dot(cross(edge,sub(point,p)),normal)>=-.01*Math.hypot(...edge);
    });
}
function checkSupports(layer,mask,variant) {
  const frame=groups.get(layer+'/case/'+mask), wine=groups.get(layer+'/wine/'+variant);
  assert(frame.length+wine.length+strips.get('on/'+mask).length<=600);
  assert(wine.every(({pts})=>pts.every(([, ,z])=>z>33 && z<63)));
  assert(wine.every(({pts})=>pts.every(([,y])=>y<lens[0][0])));
  const seats=frame.map(surface), s=Math.SQRT1_2;
  for (let i=0;i<wine.length;i+=30) {
    const body=wine.slice(i+16,i+24);
    const centre=j=>[0,1,2].map(axis=>body.reduce((sum,{pts})=>sum+pts[j][axis],0)/8);
    const requireContact=(p,n)=>assert(seats.some(hit=>hit(p,n)),
      'Unsupported '+layer+' '+mask+'/'+variant+', bottle '+i/30+' at '+p);
    const [x,y,z]=centre(3);
    if (layer==='display') {
      const [dx,dy,dz]=sub(centre(0),[x,y,z]);
      assert(dx===0 && dy>0 && Math.abs(dy-dz)<.01);
      requireContact([x,y-1.5*s,z+1.5*s],[0,s,s]);
      for(const q of [1.75,15]) requireContact([x,y+(q-radius)*s,z+(q+radius)*s],[0,s,-s]);
    } else if (layer==='upper' || y<10) {
      requireContact([x,y-radius,48],[0,1,0]);
    } else {
      for (const sign of [1,-1]) requireContact([x-sign*radius*s,y-radius*s,48],[sign*s,s,0]);
      seats.push(...body.map(surface)); // Only supported bottles can take the next row.
    }
  }
}

for (const layer of ['lower','display','upper']) {
  for (let i=0;i<6;i++) contents(layer,i);
  for (let mask=0;mask<16;mask++) if (!!(mask&4)===(layer!=='lower')) {
    frame(layer,mask);
    for (let i=0;i<6;i++) checkSupports(layer,mask,i);
  }
}
const full=[[0,0],[16,0],[16,16],[0,16]];
writeMeshes(root+'/wine',groups,({uv})=>uv?{kind:2,uv}:{kind:0,uv:full});
writeMeshes(root+'/wine/strips',strips,({kind})=>({kind,uv:full}));
palette(root+'/textures/block/wine');
