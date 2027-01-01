'use strict';
require('../frozen-geometry.cjs')('spiral');

// node tools/spiral/generate.cjs <path to erydon-mod/erydon>
// Import the ERYDON 2.1.6 pivot, off-step and interaction geometry. The
// generated Oikos assets work without ERYDON or a model loader at runtime.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const zlib = require('node:zlib');
const joinery = require('../joinery/erydon.cjs');
const writeMeshes = require('../mesh-writer.cjs');
if (!process.argv[2]) throw Error('Supply the ERYDON source checkout');
const src = path.join(process.argv[2], 'src/main');
const dest = path.join(__dirname, '../../src/main/resources');
const assets = 'assets/oikos/';
const out = path.join(dest, assets, 'spiral');
const read = name => fs.readFileSync(path.join(src, name), 'utf8');
const model = suffix => JSON.parse(read('resources/assets/erydon/models/block/stairs/spiral/stairs_spiral_large'+suffix+'.json'));
const tread = model(''), landing = model('_offstep'), icon = model('_icon');
const {split} = joinery(process.argv[2]);
const java = read('java/com/oliver/erydon/block/StairsSpiralLargeBlock.java');
const groups = new Map();

// ERYDON rotates this source by 90 degrees for north. OIK2's studio
// convention also reflects X and reverses the winding when loading.
for (const [name, source, count] of [['flight',tread,72],['landing',landing,22]]) {
  const original = joinery.faces(source);
  assert.equal(original.length,count);
  const quads = original.flatMap(p => split(p, true)).map(face => ({
    pts: face.map(([x,y,z]) => [4*z,4*y,4*x]).reverse()
  }));
  groups.set(name,quads);
}
writeMeshes(out, groups, () => ({kind:0}), 64.1, true);

function save(name, obj) {
  const file = path.join(dest, name+'.json');
  fs.mkdirSync(path.dirname(file),{recursive:true});
  fs.writeFileSync(file,JSON.stringify(obj,null,2)+'\n');
}

// Plain JSON fallbacks also serve as the source for the inventory model.
// The stone templates use out-of-tile UVs, so give each fallback face an
// atlas-safe rectangle. The terrain path instead projects the actual grain.
function template(elements, display) {
  return {parent:'minecraft:block/block', textures:{particle:'#wood'}, elements:elements.map(e => {
    const size=e.to.map((v,i)=>v-e.from[i]);
    const faces={};
    for (const side of Object.keys(e.faces)) {
      const width = ['east','west'].includes(side) ? size[2] : size[0];
      const height = ['up','down'].includes(side) ? size[2] : size[1];
      faces[side]={texture:'#wood',uv:[0,0,Math.min(16,width),Math.min(16,height)]};
    }
    return {from:e.from, to:e.to, rotation:e.rotation, faces};
  }), display};
}
save(assets+'models/block/spiral/flight',template(tread.elements));
save(assets+'models/block/spiral/capped',template([...tread.elements,...landing.elements]));
save(assets+'models/block/spiral/icon',template(icon.elements,icon.display));
for (const wood of ['oak','walnut','ebony']) {
  const id=wood+'_polished_stairs_spiral_large';
  const textures={wood:'oikos:block/'+wood+'/0'};
  const variants={};
  for (const cap of [false,true]) {
    const name=id+(cap?'_cap':'');
    save(assets+'models/block/'+name, {parent:'oikos:block/spiral/'+(cap?'capped':'flight'), textures});
    for (const [n,side] of ['west','north','east','south'].entries()) {
      variants['cap='+cap+',facing='+side]={model:'oikos:block/'+name,y:n*90};
    }
  }
  save(assets+'blockstates/'+id, {variants});
  save(assets+'models/item/'+id, {parent:'oikos:block/spiral/icon', textures});
  save('data/oikos/loot_table/blocks/'+id, {type:'minecraft:block', pools:[{rolls:1,
    conditions:[{condition:'minecraft:survives_explosion'}],entries:[{type:'minecraft:item',name:'oikos:'+id}]}]});
}

// Keep the walkable plates exactly a quarter block apart even where the
// visible treads have tiny separation offsets. The pivot owns all four parts.
function plates(name, dx, dz) {
  const start = java.indexOf('VoxelShape '+name+' = ');
  assert(start >= 0);
  const numbers=java.slice(java.indexOf('shape(',start)+6,java.indexOf(')',java.indexOf('shape(',start)))
    .trim().split(/,\s*/).map(Number);
  assert(numbers.every(Number.isFinite) && numbers.length%6===0);
  const boxes=[];
  for(let i=0;i<numbers.length;i+=6) {
    boxes.push(numbers.slice(i,i+6).map((n,j) => {
      const v=n+[dx,0,dz][j%3];
      return 16*(Math.abs(v-Math.round(v))<1e-7 ? Math.round(v) : v);
    }));
  }
  return boxes;
}
const widths=java.match(/int\[\] halfWidths = \{([^}]+)\}/)[1].split(',').map(Number);
assert.equal(widths.length,20);
const collision=[];
for (const [i,w] of widths.entries()) {
  if (w!==widths[i+1]) collision.push([8-w/4,0,8-(i+1)/4,8+w/4,16,8+(i+1)/4]);
}
for (const [part,dx,dz] of [['A',0,1],['B',0,0],['C',-1,1],['D',-1,0]]) {
  collision.push(...plates('COLLISION_'+part+'_NORTH',dx,dz));
}
const top=plates('OFFSTEP_SECTION_NORTH',0,0);
assert.equal(top.length,4);

// ERYDON HorizontalModelShape uses 32 horizontal cells per block and the
// actual Y extents of the authored bars. Merge contiguous spans before
// serialising. Only these selection boxes include the projecting tread edges.
function selection(elements) {
  const boxes=[];
  let minX=Infinity,minZ=Infinity,maxX=-Infinity,maxZ=-Infinity;
  for (const e of elements) {
    const r=e.rotation;
    assert(!r || r.axis==='y' && !r.rescale);
    const angle=(r?.angle||0)*Math.PI/180, c=Math.cos(angle), s=Math.sin(angle);
    const [cx,,cz]=joinery.rotate(e.from.map((a,i)=>a+e.to[i]),r && {...r,origin:r.origin.map(v=>v*2)});
    const hx=e.to[0]-e.from[0], hz=e.to[2]-e.from[2];
    const ex=Math.abs(c)*hx+Math.abs(s)*hz, ez=Math.abs(s)*hx+Math.abs(c)*hz;
    minX=Math.min(minX,cx-ex);maxX=Math.max(maxX,cx+ex);
    minZ=Math.min(minZ,cz-ez);maxZ=Math.max(maxZ,cz+ez);
    const half=(Math.abs(c)+Math.abs(s))*.5-1e-7;
    const lo=Math.max(-32,Math.floor(cz-ez+1e-7)),hi=Math.min(64,Math.ceil(cz+ez-1e-7));
    let prev;
    for (let x=Math.max(-32,Math.floor(cx-ex+1e-7)); x<Math.min(64,Math.ceil(cx+ex-1e-7)); x++) {
      let start=hi, end=lo;
      for (let z=lo; z<hi; z++) {
        const dx=x+.5-cx,dz=z+.5-cz;
        if (Math.abs(c*dx-s*dz)>=hx+half || Math.abs(s*dx+c*dz)>=hz+half) continue;
        start=Math.min(start,z); end=z+1;
      }
      if(start>=end) continue;
      if (prev && prev[2]===start/2 && prev[5]===end/2 && prev[3]===x/2) prev[3]=(x+1)/2;
      else boxes.push(prev=[x/2,e.from[1],start/2,(x+1)/2,e.to[1],end/2]);
    }
  }
  for (const b of boxes) {
    b[0]=Math.max(b[0],minX/2); b[2]=Math.max(b[2],minZ/2);
    b[3]=Math.min(b[3],maxX/2); b[5]=Math.min(b[5],maxZ/2);
  }
  return boxes;
}
const shapes = {collision,top,flight:selection(tread.elements),capped:selection([...tread.elements,...landing.elements])};
for (const [name,boxes] of Object.entries(shapes)) {
  assert(boxes.every(b=>b[0]<b[3] && b[1]<b[4] && b[2]<b[5]));
  console.log(name,boxes.length,'boxes');
}
fs.writeFileSync(path.join(out,'shapes.json.gz'), zlib.gzipSync(JSON.stringify(shapes), {level:9}));
