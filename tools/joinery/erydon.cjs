'use strict';

// Convert the original authored faces and the corresponding interaction shapes.
// Geometry here uses ERYDON's 16 units, +X to the viewer's right and +Z towards
// the viewer. Keep all fractional offsets, including projecting caps and crests.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');

function rotate(point, rotation) {
  if (!rotation) return point;
  const o = rotation.origin;
  let [x,y,z] = point.map((v,i) => v-o[i]);
  for (const axis of ['x','y','z']) {
    const angle = rotation.axis === axis ? rotation.angle : rotation[axis];
    if (!angle) continue;
    const c = Math.cos(angle*Math.PI/180), s = Math.sin(angle*Math.PI/180);
    if (axis === 'x') [y,z] = [y*c-z*s, y*s+z*c];
    if (axis === 'y') [x,z] = [x*c+z*s,-x*s+z*c];
    if (axis === 'z') [x,y] = [x*c-y*s, x*s+y*c];
  }
  return [x+o[0],y+o[1],z+o[2]];
}

// ErydonRawModelLoadingPlugin also accepts explicit vertices for mitres and
// non-rectangular faces. The element's enclosing box is not their geometry.
function faces(model, name = 'model') {
  function checkGroup(group) {
    assert(!group.rotation, 'New group rotation needs importing');
    for (const child of group.children || []) checkGroup(child);
  }
  for (const group of model.groups || []) checkGroup(group);
  const result = [];
  for (const [index, element] of model.elements.entries()) {
    const {from:[x,y,z],to:[u,v,w],rotation} = element;
    assert(!rotation?.rescale);
    const box = {
      north:[[u,y,z],[x,y,z],[x,v,z],[u,v,z]],
      south:[[x,y,w],[u,y,w],[u,v,w],[x,v,w]],
      west: [[x,y,z],[x,y,w],[x,v,w],[x,v,z]],
      east: [[u,y,w],[u,y,z],[u,v,z],[u,v,w]],
      up:   [[x,v,z],[x,v,w],[u,v,w],[u,v,z]],
      down: [[x,y,w],[x,y,z],[u,y,z],[u,y,w]]
    };
    for (const [side,face] of Object.entries(element.faces)) {
      if (Object.hasOwn(face, 'erydon_normal_offset') && face.erydon_normal_offset !== 0) {
        throw Error(name + ' element ' + index + '/' + side + ': legacy erydon_normal_offset ' +
            face.erydon_normal_offset + ' cannot be imported. Use the fitted surface mesh.');
      }
      result.push((face.erydon_vertices || box[side]).map(p => rotate(p,rotation)));
    }
  }
  return result;
}

const turn = ([x,y,z]) => [16-x,y,16-z];
const turnBox = ([x,y,z,u,v,w]) => [16-u,y,16-w,16-x,v,16-z];
const empty = () => ({faces:[],boxes:[]});
const spandrel = require('./spandrel.cjs');
function material(source, points) {
  if (source.inlay) points.inlay = true;
  return points;
}

function clip(points,axis,boundary,sign) {
  if (!points.length) return [];
  let previous = points.at(-1);
  const out = [];
  for (const point of points) {
    const inside = sign*(point[axis]-boundary) >= 0;
    if (inside !== (sign*(previous[axis]-boundary) >= 0)) {
      const t = (boundary-previous[axis])/(point[axis]-previous[axis]);
      out.push(point.map((v,i) => i===axis ? boundary : previous[i]+t*(v-previous[i])));
    }
    if (inside) out.push(point);
    previous = point;
  }
  return out;
}

function normal(a,b,c) {
  const [x,y,z] = b.map((v,i)=>v-a[i]), [u,v,w] = c.map((n,i)=>n-a[i]);
  return [y*w-z*v,z*u-x*w,x*v-y*u];
}

const area = (a,b,c)=>Math.hypot(...normal(a,b,c));

// Same stretch, cut planes and exterior Gothic crown exemption as
// WideArchLayout, WideArchQuads and WideArchShapes.
function extend(out, source, column, row, width, height, x, y, gothic, body) {
  const sx = width/3, sy = body || height===1 ? 1 : Math.min(sx,height/2);
  const tx = a => (a+16*column)*sx-16*x;
  const ty = b => 16+(b-16*row-16)*sy+16*y;
  for (const face of source.faces) {
    let p = face.map(([a,b,c]) => [tx(a),ty(b),c]);
    p = clip(clip(clip(p,0,0,1),0,16,-1),1,0,1);
    if (!(gothic && y===0 && !body)) p = clip(p,1,16,-1);
    if (p.length === 4) {
      if (area(p[0],p[1],p[2])+area(p[0],p[2],p[3]) >= 2.56e-8) out.faces.push(material(face,p));
    } else for (let i=1; i+1<p.length; i++) {
      if (area(p[0],p[i],p[i+1]) >= 2.56e-8) out.faces.push(material(face,[p[0],p[i],p[i+1],p[i+1]]));
    }
  }
  for (const [a,b,c,d,e,f] of source.boxes) {
    const left=Math.max(0,tx(a)), right=Math.min(16,tx(d));
    const bottom=Math.max(0,ty(b)), top=Math.min(16,ty(e));
    if (right>left && top>bottom) out.boxes.push([left,bottom,c,right,top,f]);
  }
}

module.exports = function source(root) {
  const read = name => fs.readFileSync(path.join(root,'src/main',name),'utf8');
  const json = name => JSON.parse(read('resources/assets/erydon/'+name+'.json'));
  const boxes = json('interaction_shapes/columns_surrounds');
  const details = json('interaction_shapes/alcove_georgian').parts;
  const georgian = json('interaction_shapes/arch_georgian').components;
  const modern = read('java/com/oliver/erydon/block/ModernSurroundBlock.java');
  const components = new Map();
  let faceCount = 0;
  function component(form, style, suffix, reverse=false) {
    if (form==='surround' && style==='gothic') style='gothic_ornate';
    const family = form+'_'+style, key = family+'/'+suffix;
    const id = key+(reverse ? '_turned':'');
    if (components.has(id)) return components.get(id);
    if (reverse) {
      const src = component(form,style,suffix);
      const result = {id, faces:src.faces.map(face=>material(face,face.map(turn))), boxes:src.boxes.map(turnBox)};
      components.set(id,result);
      return result;
    }
    if (form === 'arch' || form === 'alcove' || form === 'surround') {
      require('../frozen-geometry.cjs')('joinery');
    }
    const raw = form==='alcove' || (form==='arch' && style!=='modern');
    const dir = (raw ? 'authoring_models' : 'models')+'/block/'+form+
        (form==='alcove' ? '' : '/'+style);
    const model = json(dir+'/'+family+'_'+suffix);
    let shape = boxes[key];
    if (suffix==='icon') shape=[];
    else if (form==='alcove') {
      if (suffix==='single_back') shape = [[0,0,0,16,16,2]];
      if (suffix.includes('detail')) shape = []; // supplied per span below
    }
    else if (form==='arch' && style==='georgian') shape=georgian[suffix];
    else if (form==='surround') {
      shape=boxes[style+'/'+suffix];
      if (style==='modern') {
        // ERYDON's Modern surround defines its boxes directly in Java.
        const method='makeModern'+suffix.split('_').map(word=>word[0].toUpperCase()+word.slice(1)).join('')+'Shape() {';
        const body=modern.split(method)[1].split('}')[0];
        shape=[...body.matchAll(/VoxelShapes\.cuboid\(([^)]+)\)/g)].map(m=>m[1].split(',').map(v=>Number(v)*16));
        assert((shape.length || body.includes('return VoxelShapes.empty()')) &&
            shape.every(b=>b.length===6 && b.every(Number.isFinite)),method);
      }
    }
    assert(shape,key);
    const result = {id,faces:!model.elements && !shape.length ? [] : faces(model, id),boxes:shape};
    if (form==='arch' && style==='gothic') spandrel(suffix,result.faces);
    faceCount+=result.faces.length;
    components.set(id,result);
    return result;
  }

  function arch(style,w,h,x,y) {
    const part=(name,turn=false)=>component('arch',style,name,turn);
    if (style==='georgian') {
      // Georgian is indexed from the other end of the player's facing axis.
      if (y < Math.ceil(w/3)) {
        const role = w>3 && h===1 ? 'short_top' : 'top_row'+y;
        return [part('width'+w+'_'+role+'_column'+(w-1-x),true)];
      }
      const prefix=y===h-1 ? 'base_' : 'middle_';
      const parts=[];
      if (x===0) parts.push(part(prefix+'right',true));
      if (x===w-1) parts.push(part(prefix+'left',true));
      return parts;
    }
    if (w===1) return [...(y ? [] : [part('corner_small',true)]),part('side_small',true),part('side_small')];
    if (w===2) return [...(y ? [] : [part('corner_medium',x===0)]),part('side_medium',x===0)];
    if (w===3) {
      if (x===1) return y===0 ? [part('top_large')] : [];
      const side=part('side_large',x===0);
      if (y>1) return [side];
      const corner=h===1 ? 'medium' : y===0 ? 'large_upper' : 'large_lower';
      return [part('corner_'+corner,x===0),side];
    }
    const rows = Math.min(h,Math.ceil(2*w/3)), body=y>=rows;
    const id='arch_'+style+'/wide_'+w+'_'+(body?'body':rows+'_'+y)+'_'+x;
    if (!components.has(id)) {
      const result = {id,...empty()};
      for (const column of [0,1,2]) {
        const rowCount=body || rows===1 ? 1 : 3;
        for (let row=0;row<rowCount;row++) {
          for (const piece of arch(style,3,3===rowCount?3:1,column,body?2:row)) {
            extend(result,piece,column,row,w,rows,x,body?0:y,style==='gothic',body);
          }
        }
      }
      components.set(id,result);
    }
    const result=components.get(id);
    return result.faces.length || result.boxes.length ? [result] : [];
  }

  function surround(style,w,h,x,y,hearth) {
    const part=name=>component('surround',style,name);
    if (x!==0 && x!==w-1) {
      if (y===0) return [part(h===1?'short_mantel':'mantel')];
      return y===h-1 && hearth ? [part('hearth')] : [];
    }
    const outer=h===1?'short_jamb':y===0?'corbel':y===h-1?'plinth':'shaft';
    const handed=w>1 && style!=='georgian';
    const parts=[part(outer+(handed ? x===0?'_lh':'_rh' : ''))];
    if (w>1) {
      if (y===0) parts.push(part((h===1?'short_':'')+'mantel_stub_'+(x===0?'rh':'lh')));
      else if (y===h-1 && hearth) parts.push(part('hearth_stub_'+(x===0?'lh':'rh')));
    }
    return parts;
  }

  function alcove(style,w,h,x,y) {
    const part=name=>component('alcove',style,name);
    const side=x===0?'left':x===1 && w===3?'center':'right';
    const prefix=w===3?'triple_':w===2?'double_':'';
    const span=w===1?'single':w===2?side:prefix+side;
    const role=y===0?'top':y===h-1?'base':'middle';
    const parts=[part('single_back')];
    if (style!=='georgian' || y!==0) parts.push(part(w===1?'single_sides':prefix+'side_'+side));
    if (y===0) parts.push(part(w===1?'single_top':prefix+'top_'+side));
    else if (style==='georgian') {
      const detail=prefix+role+'_detail_';
      if (x===0) parts.push(part(detail+'left'));
      if (x===w-1) parts.push(part(detail+'right'));
    }
    if (style==='georgian') parts.push({id:'detail/'+role+'/'+span,faces:[],boxes:details[role][span]});
    return parts;
  }

  // Split projecting surfaces at grain tile boundaries. Keep the actual
  // overshoot instead of clamping the face itself to the block's outline.
  function split(face,allAxes=false) {
    let n = normal(...face);
    if (!Math.hypot(...n)) n=normal(face[0],face[2],face[3]);
    const main=n.map(Math.abs).indexOf(Math.max(...n.map(Math.abs)));
    let pieces = [face];
    for (const axis of [0,1,2]) if (allAxes===true || axis!==main) {
      for (const edge of [0,16]) {
        pieces=pieces.flatMap(p=>p.some(a=>a[axis]<edge) && p.some(a=>a[axis]>edge)
            ? [clip(p,axis,edge,-1),clip(p,axis,edge,1)] : [p]);
      }
    }
    const output = [];
    for (let piece of pieces) {
      piece=piece.filter((v,i)=>v.some((a,k)=>Math.abs(a-piece.at(i-1)[k])>1e-7));
      if (piece.length===4 && area(...piece)+area(piece[0],piece[2],piece[3])>1e-8) output.push(piece);
      else for (let i=1;i+1<piece.length;i++) if (area(piece[0],piece[i],piece[i+1])>1e-8)
        output.push([piece[0],piece[i],piece[i+1],piece[i+1]]);
    }
    // A tile seam may add triangles, but cannot change the visible area.
    const measure = p => area(...p)+area(p[0],p[2],p[3]);
    const expected = measure(face);
    const difference = Math.abs(output.reduce((sum,p)=>sum+measure(p),0)-expected);
    assert(difference <= 2e-6*Math.max(1,expected), 'Geometry changed at a wood tile seam: '+difference);
    return face.inlay ? output.map(p=>material(face,p)) : output;
  }

  return {arch,surround,alcove,split,icon:(form,style)=>component(form,style,'icon'),stats:()=>({
    sources:[...components.keys()].filter(id=>!id.endsWith('_turned') && !id.includes('/wide_')).length,faceCount
  })};
};

// Shared reader for the Georgian wall components, including rotated cuboids.
module.exports.faces = faces;
module.exports.rotate = rotate;
