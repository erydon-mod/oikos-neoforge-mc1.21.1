'use strict';

const path = require('node:path');
const assert = require('node:assert/strict');
const geometry = require('./geometry.cjs');
const writeMeshes = require('../mesh-writer.cjs');

const groups = new Map();
const fabrics = ['linen','piping','stitch','shade','mirror','bronze',
  ...['modern','georgian','gothic'].flatMap(style=>[style+'_cloth', style+'_border'])];
const kinds = {wood:0, inlay:1, brass:4, ...Object.fromEntries(fabrics.map((m,i)=>[m,5+i]))};
const tile = 64;
const snap = v=>Math.round(v*256)/256;

function trim(vertices, axis, edge, side) {
  const out = [];
  let a = vertices.at(-1);
  for (const b of vertices) {
    const da=side*(a[axis]-edge), db=side*(b[axis]-edge);
    if (da*db < 0) {
      const v=a.map((value,i)=>value+da/(da-db)*(b[i]-value));
      v[axis]=edge;
      out.push(v);
    }
    if (db>=0) out.push(b);
    a=b;
  }
  return out;
}

// Project each material along the dominant normal. The timber UVs are
// reprojected by FurnitureMeshes after rotation to continue the 6×6 grain.
function material({pts,kind}) {
  const [a,b,c,d]=pts;
  const u=c.map((x,i)=>x-a[i]), v=d.map((x,i)=>x-b[i]);
  const normal=u.map((_,i)=>Math.abs(u[(i+1)%3]*v[(i+2)%3]-v[(i+1)%3]*u[(i+2)%3]));
  const axis=normal.indexOf(Math.max(...normal));
  return {kind,uv:pts.map(p=>[p[axis===0?2:0]/4,16-p[axis===1?2:1]/4])};
}

function group(key) {
  if (!groups.has(key)) groups.set(key,[]);
  return groups.get(key);
}

function emit(quads,kind,points) {
  // +Z in the design faces the viewer. The north-facing loader expects
  // depth increasing away from the viewer, hence one winding reversal.
  let p=points.map(pt=>pt.map(snap));
  p=p.filter((a,i)=>a.some((v,j)=>v!==p.at(i-1)[j]));
  for(let i=1;i<p.length-1;i+=2) {
    const pts=[p[0],...p.slice(i,i+3)].reverse();
    if(pts.length===3)pts.push(pts[2]);
    const [a,b,c,d]=pts;
    const u=c.map((x,j)=>x-a[j]),v=d.map((x,j)=>x-b[j]);
    if(u.every((x,j)=>x*v[(j+1)%3]===v[j]*u[(j+1)%3]))continue;
    quads.push({kind,pts});
  }
}

function build(style,part,width,height,depth,icon=false) {
  const prefix=style+'/'+part+'/';
  const mirror=part==='mirror';
  const size=[width,height,depth];
  const scale=part==='bed'?.397:part==='vanity'?.94:1;
  const paneMask=(x,y)=>(x>0?1:0)|(x+1<width?2:0)|(y>0?4:0)|(y+1<height?8:0);
  function output(name,points){
    const kind=kinds[name==='cloth'||name==='border'?style+'_'+name:name];
    assert(Number.isInteger(kind), name);
    const face=points.map(([x,y,z])=>[x+32*width,y,(mirror?62:32*depth)-z]);
    if(icon)emit(group(prefix+'icon'),kind,face.map(([x,y,z])=>[
      32+(x-32*width)*scale,32+(y-(part==='bed'?76:part==='bedside'?20:32))*scale,
      32+(z-(mirror?62:32*depth))*scale]));
    // Clip only spanning polygons, preserving non-planar cloth triangles.
    const range=size.map((n,i)=>{
      const v=face.map(p=>p[i]/tile);
      const first=Math.max(0,Math.min(n-1,Math.floor(Math.min(...v))));
      return [first,Math.min(n-1,Math.max(first,Math.ceil(Math.max(...v))-1))];
    });
    const spans=range.some(([a,b])=>a!==b);
    const pieces=spans&&kind!==kinds.mirror&&face.length===4?[face.slice(0,3),[face[0],face[2],face[3]]]:[face];
    for(let x=range[0][0];x<=range[0][1];x++)
      for(let y=range[1][0];y<=range[1][1];y++)
        for(let z=range[2][0];z<=range[2][1];z++){
          const lane=width===1?'single':x===0?'left':x===width-1?'right':'middle';
          const role=mirror?paneMask(x,y):part==='bed'?lane+'/'+(z?'head':'foot')+'/'+y:lane;
          for(let poly of pieces) {
            const origin=[x*tile,y*tile,z*tile];
            for(let i=0;i<3;i++)if(range[i][0]!==range[i][1]){
              poly=trim(trim(poly,i,origin[i],1),i,origin[i]+tile,-1);
            }
            if(poly.length>=3)emit(group(prefix+role),kind,poly.map(p=>p.map((v,i)=>v-origin[i])));
          }
        }
  }
  const draw=require('./'+part+'.cjs');
  if(part==='bedside'&&width>1) {
    // Continue the drawers and mouldings to the edge. Keep the original
    // foot widths, stile profiles and round brass pulls. Clip the top
    // overhangs internally so only the outside ends retain their returns.
    for(let i=0;i<width;i++){
      const left=i>0,right=i+1<width;
      const add=style==='gothic'?12.7:12;
      const start=left?-add:0,end=right?add:0;
      const centre=(start+end)/2, scale=(end-start)/30;
      const warp=x=>x+centre+scale*Math.max(-15,Math.min(15,x));
      draw(style,geometry((name,pts)=>{
        const shelf=style!=='georgian'&&pts.every(p=>p[1]>3&&p[1]<9)
          &&pts.every(p=>Math.abs(p[0])>15);
        let face=pts.map(([x,y,z])=>{
          const ring=style==='georgian'&&name==='brass';
          const anchor=Math.abs(x)>8?Math.sign(x)*10.6:0;
          let u=ring?warp(anchor)+x-anchor:warp(x);
          if(shelf&&((x<0&&left)||(x>0&&right)))u=Math.sign(x)*33;
          return [u,y,z];
        });
        if(left)face=trim(face,0,-32,1);
        if(right&&face.length)face=trim(face,0,32,-1);
        if(face.length<3||left&&face.every(p=>p[0]===-32)||right&&face.every(p=>p[0]===32))return;
        // Clipping a sloped profile can add a fifth vertex.
        const shifted=face.map(([x,y,z])=>[x+(i-(width-1)/2)*64,y,z]);
        if(shifted.length<=4)output(name,shifted);
        else for(let j=1;j<shifted.length-1;j++)output(name,[shifted[0],shifted[j],shifted[j+1]]);
      }));
    }
  }else draw(style,geometry(output),width,height);
}

for(const style of ['modern','georgian','gothic']) {
  build(style,'bed',1,3,2,true);
  build(style,'bed',3,3,2);
  // A middle sleeper has no foot post between the mattress and canopy.
  group(style+'/bed/middle/foot/1');
  for(const part of ['vanity','bedside']){
    build(style,part,1,1,1,true);
    build(style,part,3,1,1);
  }
  // Each axis can be a complete rail or its start, middle or end.
  // The four source rectangles together produce all 16 edge masks.
  for(const w of [1,3])for(const h of [1,3])build(style,'mirror',w,h,1,w===1&&h===1);
}
assert.equal(groups.size,3*(24+4+4+16+4));
for (const style of ['modern','georgian','gothic']) {
  for (let corner=0;corner<4;corner++) {
    const joint=group(style+'/mirror/return'+corner);
    const g=geometry((name,pts)=>emit(joint,kinds[name],pts.map(([x,y,z])=>[x+32,y,62-z])));
    require('./mirror.cjs')(style,g,1,1,corner);
  }
}
writeMeshes(path.resolve(__dirname,'../../src/main/resources/assets/oikos/bedroom'),groups,material);
