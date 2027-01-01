'use strict';

// node tools/railings/wall.cjs <erydon-mod/erydon source root>
// ERYDON 2.1.6. The packed components are standalone at runtime.
const fs=require('node:fs');
const path=require('node:path');
const assert=require('node:assert/strict');
const source=require('../joinery/erydon.cjs');
const write=require('../mesh-writer.cjs');
if(!process.argv[2]) throw Error('Supply the root of the ERYDON source checkout');
const er=source(process.argv[2]);
const groups=new Map();
let files=0, originalFaces=0, error=0;
function read(name,flight=false) {
  const folder=flight?'authoring_models':'models';
  const file=path.join(process.argv[2], 'src/main/resources/assets/erydon',
    folder,'block/wall/georgian/wall_georgian_'+name+'.json');
  const model=JSON.parse(fs.readFileSync(file,'utf8'));
  files++;
  return model.elements.flatMap((element, index)=>{
    const {rotation,from,to}=element;
    const centre=source.rotate(from.map((v,i)=>(v+to[i])/2),rotation);
    const rail=Math.abs(to[2]-from[2])>8;
    const slope=rotation.axis==='x'&&rotation.angle!==0;
    const halfWidth=Math.min(3,Math.abs(to[0]-from[0])/2);
    const faces=source.faces({elements:[element]}, file + '[' + index + ']');
    originalFaces+=faces.length;
    return faces.map(pts=>({pts,centre,rail,slope,halfWidth}));
  });
}

// FurnitureMeshes stores a mirrored X axis. Keep the original fractional
// position of every moulding and cut only at whole-block grain boundaries.
function add(name,faces,dy=0) {
  const quads=[];
  for(const {pts} of faces) {
    for(const part of er.split(pts.map(([x,y,z])=>[x,y+dy,z]),true)) {
      const points=part.map(([x,y,z])=>[64-4*x,4*y,4*z]).reverse();
      for(const point of points) for(const v of point)
        error=Math.max(error,Math.abs(Math.fround(v/64)-v/64));
      quads.push({pts:points});
    }
  }
  assert(quads.length>0,name);
  groups.set('wall/'+name,quads);
}
const post=read('post'), pier=read('pier'), stub=read('pier_stub');
const side=read('side'), diagonal=read('side_diagonal');
add('icon',read('icon'));

// GeorgianWallSlopeGeometry.columnEnd and GeorgianWallOblique.northZ.
// Extend only the four long courses. Preserve the original spindle widths.
const courses=side.filter(f=>f.rail);
const column=courses.filter(f=>!f.pts.slice(0,3).every(p=>p[2]>8))
  .map(f=>({pts:f.pts.map(([x,y,z])=>[x,y,z>8?0:-5])}));
function oblique(hand) {
  const t=-hand*Math.atan(.5), c=Math.cos(t), s=Math.sin(t), length=Math.sqrt(5)*8;
  return side.filter(f=>!f.rail||!f.pts.slice(0,3).every(p=>p[2]===f.pts[0][2]))
    .map(f=>({pts:f.pts.map(([x,y,z])=>{
      const u=x-8;
      const v=f.rail?(z<8?-length:-2):f.centre[2]<4?z-length:z-8-length/2;
      return [8+c*u+s*v,y,8+c*v-s*u];
    })}));
}
for (const [name,faces] of Object.entries({post,pier,stub,side,diagonal,column,
    right:oblique(1),left:oblique(-1)})) {
  add(name,faces);
  add(name+'_half',faces,-8);
}

// Extra branches leave the centre upright to the flight or junction.
function branch(faces,diagonal,rise,through) {
  const dx=diagonal?Math.SQRT1_2:0,dz=diagonal?-Math.SQRT1_2:-1;
  const distance=([x,y,z])=>(x-8)*dx+(z-8)*dz;
  return faces.filter(f=>f.rail||distance(f.centre)>4).map(f=>!f.rail?f:
    {pts:f.pts.map(p=>{
      const [x,y,z]=p,d=distance(p),trim=Math.max(0,(through?0:f.halfWidth)-d);
      return [x+trim*dx,y+(d<4?rise:0),z+trim*dz];
    })});
}
for(const [name,faces] of [['level',side],['corner',diagonal]]) {
  add(name,branch(faces,faces===diagonal,0,false));
  for(const rise of [-4,0,4]) add(name+rise,branch(faces,faces===diagonal,rise,true));
}
for (const [name,dy] of [['27_lower',4],['27_upper',-4],['45',0]]) {
  const faces=read(name,true);
  add(name,faces);
  add(name+'_joint',faces.filter(f=>f.slope||f.centre[2]<4||f.centre[2]>12));
  if(dy) add('pier'+dy,pier,dy);
}
for(const incline of ['45','27']) for(const up of [true,false]) {
  const role=incline==='45'?'':up?'_lower':'_upper';
  const name=incline+role+(up?'_onramp':'_offramp');
  const faces=read(name,true);
  add(name,faces);
  // At shared landings each incline contributes exactly one half. Shallow
  // transitions finish at the far edge, so retract only their level end.
  const arm=faces.filter(f=>f.slope||(up?f.centre[2]<4:f.centre[2]>12))
    .map(f=>!f.slope||incline==='45'?f:{pts:f.pts.map(([x,y,z])=>
      [x,y,up?z>8?z-8:z:z<8?z+8:z])});
  add(name+'_arm',arm);
  if(name==='27_upper_offramp') add('filler',faces.filter(f=>!f.slope&&f.rail&&f.centre[2]<-4));
}
assert(error<1.2e-7);
write(path.join(__dirname,'../../src/main/resources/assets/oikos/railings/wall'),
      groups,()=>({kind:0}),80,true);
console.log({files,originalFaces,groups:groups.size,error});
