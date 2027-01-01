'use strict';
require('../frozen-geometry.cjs')('joinery');

// node tools/joinery/generate.cjs <path to erydon-mod/erydon>
// ERYDON 2.1.6, 61583e5ee3a2052ea73b09710760cb8359c0be04.
// The checked-in meshes and section tables are standalone at runtime.
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');
const assert = require('node:assert/strict');
const geometry = require('../bedroom/geometry.cjs');
const writeMeshes = require('../mesh-writer.cjs');
const blind = require('./blind.cjs');
if (!process.argv[2]) throw Error('Supply the root of the ERYDON source checkout');
const er = require('./erydon.cjs')(process.argv[2]);
const directory = path.join(__dirname,'../../src/main/resources/assets/oikos/joinery');
const groups = new Map(), designs = {};
let peakError = 0, quads = 0, boxes = 0;

// Shared OIK2 loader uses 64 units per block, looking at the north face.
function quad(points,kind=points.inlay ? 1 : 0,scale=4) {
  const pts = points.map(([x,y,z])=>[scale*x,scale*y,64-scale*z]).reverse();
  if (pts.length===3) pts.push(pts[2]);
  for (const p of pts) for (const value of p) {
    peakError=Math.max(peakError,Math.abs(Math.fround(value/64)-value/64));
  }
  quads++;
  return {kind,pts};
}

// The lighting shader needs the central opaque core of the arch, not every
// carved edge of the physics mesh. Merge equal runs in consecutive rows.
function shadows(boxes,form) {
  const niche=form==='alcove', mantel=form==='surround';
  const output=niche?[[0,0,0,16,16,2]]:[];
  const z=mantel?1:8, near=niche?2:mantel?0:1, far=mantel?3:15;
  for (let y=0;y<16;y+=2) {
    let start=-1;
    const row=boxes.filter(b=>b[1]<=y+1 && y+1<b[4] && b[2]<=z && z<b[5]);
    for (let x=0;x<=16;x++) {
      const filled=x!==16 && row.some(b=>b[0]<=x+.5 && x+.5<b[3]);
      if (filled && start===-1) start=x;
      if (!filled && start!==-1) {
        const old=output.find(b=>b[0]===start && b[3]===x && b[4]===y && b[2]===near);
        if (old) old[4]=y+2;
        else output.push([start,y,near,x,y+2,far]);
        start=-1;
      }
    }
  }
  return output;
}

for (const style of ['modern','georgian','gothic']) for (const form of ['arch','alcove','surround']) {
  const name=style+'_'+form, limit=form==='arch'?6:3;
  const sections=[], ids=new Map(), lookup=[];
  const icon=er.icon(form,style);
  groups.set(name+'/icon',icon.faces.flatMap(er.split).map(face=>quad(face)));
  // Save one section number, never the Cartesian product of width, column,
  // row and height. Shorter rows and all repeated body sections share slots.
  for (let w=1;w<=limit;w++) for (let h=1;h<=limit;h++) {
    for (let x=0;x<w;x++) for (let y=0;y<h;y++) for (const hearth of [true,false]) {
      const parts=er[form](style,w,h,x,y,hearth);
      const key=parts.map(p=>p.id).join(',');
      if (!ids.has(key)) {
        const meshes=[];
        for (const piece of parts) if (piece.faces.length) {
          if (!groups.has(piece.id)) groups.set(piece.id,piece.faces.flatMap(er.split).map(face=>quad(face)));
          meshes.push(piece.id);
        }
        const collision=parts.flatMap(p=>p.boxes);
        boxes+=collision.length;
        assert(collision.every(b=>b.length===6 && b.every(Number.isFinite)));
        ids.set(key,sections.length);
        sections.push({meshes,collision,shadow:shadows(collision,form)});
      }
      const id=ids.get(key);
      const slot=((((w-1)*limit+h-1)*limit+x)*limit+y)*2+(hearth?0:1);
      lookup[slot]=id;
    }
  }
  for (let i=0;i<lookup.length;i++) lookup[i]??=0;
  designs[name]={limit,sections,lookup};
  console.log(name,sections.length,'sections');
}

for (const position of ['closed','tilted','raised']) for (const head of [0,1]) {
  const items=[];
  blind(geometry((m,points)=>items.push(quad(points,m==='wood'?0:1,1))),position,head);
  groups.set('blind/'+position+head,items);
}
writeMeshes(directory,groups,q=>({kind:q.kind}),40,true);
fs.writeFileSync(path.join(directory,'sections.json.gz'),
    zlib.gzipSync(Buffer.from(JSON.stringify(designs)),{level:9}));
console.log({...er.stats(),quads,boxes,groups:groups.size,peakError});
