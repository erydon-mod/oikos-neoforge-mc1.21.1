'use strict';
const fs = require('node:fs');
const path = require('node:path');

// Mount origin at the middle of the wall. +Z points towards the viewer.
// All colours are the existing flat LabPBR metals from the light collection.
module.exports = function drawSwitch(style, id, group) {
  const gothic = style === 'gothic', rocker = style === 'modern';
  const frame = gothic ? 'antique' : rocker ? 'dark' : 'bronze';
  const gold = gothic ? 'bronze' : 'brass';
  const face = (kind, ...pts) => output.push({ kind, pts });
  const label = -12.5;
  const plate = [], toggle = [], down = [];
  let output = plate;
  const circle = n => Array.from({ length:n }, (_, i) => {
    const angle = Math.PI * 2 * i / n;
    return [Math.cos(angle), Math.sin(angle)];
  });
  const rectangle = (x,y) => [[x,-y],[x,y],[-x,y],[-x,-y]];

  // Extrude a CCW outline through a series of (depth, scale, material)
  // sections. A tilt rotates the complete section around the spindle.
  function profile(shape, steps, material, origin=[0,0,0], tilt=0) {
    const c = Math.cos(tilt), s = Math.sin(tilt);
    let last;
    for (const [depth, scale, kind=material] of steps) {
      const ring = shape.map(([x,y]) => [
        origin[0]+x*scale, origin[1]+y*scale*c-depth*s, origin[2]+y*scale*s+depth*c,
      ]);
      // Close the plate where its rim bridges Gothic tracery. The reverse
      // can be seen from the side. Leave the internal parts open.
      if (!last && output === plate && (plate.length === 0 || origin[1] === label && origin[2] === 0)) {
        for (let i=0; i<ring.length/2-1; i++)
          face(frame,ring.at(-1-i),ring.at(-2-i),ring[i+1],ring[i]);
      }
      if (last) last.forEach((p,i) => {
        const j = (i+1) % last.length;
        face(kind, p, last[j], ring[j], ring[i]);
      });
      last = ring;
    }
    const metal = steps.at(-1)[2] || material;
    for (let i=0; i<last.length/2-1; i++)
      face(metal,last[i],last[i+1],last.at(-2-i),last.at(-1-i));
  }

  function screw(x,y,d) {
    profile(circle(10), [[0,.66],[.1,.66],[.25,.51,gold]], 'dark', [x,y,d]);
    const slot = rectangle(.46,.088).map(([u,v]) => [.8*u+.6*v,.8*v-.6*u]);
    profile(slot, [[.24,1],[.29,1]], 'dark', [x,y,d]);
  }

  if (rocker) {
    profile(rectangle(5.3,6.4), [
      [0,1],[.82,1],[1.17,.93,'antique'],[1.17,.74],[1.02,.70,'antique'],[.74,.68,'black']
    ],frame);
  } else if (gothic) {
    const step = circle(16).map(([x,y],i) => {
      const r = [7.62,5.83,4.96,5.83][i%4];
      return [x*r,y*r];
    });
    // Mitred points on the ends of the cross. A recessed line follows
    // the same outline, then returns over the wide central band.
    profile(step, [[0,1],[.62,1,'dark'],[.94,.94],[.94,.9],[.94,.84,'dark'],
      [1.24,.79,'bronze'],[1.24,.42],[1.44,.39]],frame);
    for (const sign of [-1,1]) {
      const lozenge = [[1.08,0],[0,.62],[-1.08,0],[0,-.62]];
      for (const shape of [lozenge, lozenge.map(([x,y])=>[-y,x])]) {
        profile(shape,[[1.22,1],[1.48,1,'dark'],[1.86,.15,gold]],frame,
          shape===lozenge ? [4.37*sign,0,0] : [0,4.37*sign,0]);
      }
    }
    screw(-2.48,2.48,1.235);
    screw(2.48,-2.48,1.235);
  } else {
    profile(circle(24), [[0,6.10],[.8,6.1],[1.12,5.83,gold],[1.12,5.54],
      [.94,5.40,'antique'],[.94,5.16],[1.28,4.95,gold],[1.28,3.07],
      [1.55,2.81],[1.71,2.36,gold]],frame);
    screw(-3.81,0,1.28);
    screw(3.81,0,1.28);
  }
  if (!rocker) {
    profile(circle(gothic ? 8 : 16), [[1.34,2.43],[1.86,2.43],[2.20,2.13,gold],
      [2.27,1.79],[2.67,1.52],[2.46,1.19,'dark']],frame);
  }
  for (output of [toggle,down]) {
    const sign = output===toggle ? 1 : -1;
    if (rocker) {
      const centre=[0,0,1.90], tilt=-.175*sign;
      profile(rectangle(3.28,3.99), [[-1,1],[.54,1],[.88,.91,'antique'],[.897,.86]],
        frame,centre,tilt);
      profile(rectangle(1.53,.32).map(([x,y])=>[x,y+2.07]), [[.87,1],[1,1],[1.03,.87,'brass']],
        'black',centre,tilt);
    } else {
      const pivot=[0,0,2.14], tilt=.48*sign;
      profile(circle(gothic ? 8 : 12), [[-.42,.85],[.34,1.06],[1.31,.83],[2.74,.82],
        [2.87,1.04,gold],[3.39,1.13],[3.61,1.05,gold]],frame,pivot,tilt);
      if (gothic) {
        profile(circle(4), [[3.49,1.54],[4.01,1.72,'dark'],[4.25,1.46,'bronze'],
          [4.25,1.07,'dark'],[5.12,.12,'brass']],frame,pivot,tilt);
      } else {
        profile(circle(12), [[3.38,.96],[4.52,1.21],[4.76,1.17,gold],[4.97,.78],
          [5.03,.34]],frame,pivot,tilt);
      }
    }
  }
  // Include the cast nameplate in terrain only. Preserve the item silhouette.
  group('/idle',toggle);
  group('/pressed',down);
  const zoom = gothic ? 3.78 : rocker ? 4.45 : 4.66;
  group('/icon', [...plate,...toggle], false, ([x,y,z]) => [
    32+(x-32)*zoom, 32+(y-32)*zoom, 32+(z-(rocker ? 62.25 : 60.5))*zoom,
  ]);
  // The inscription fits in a clear 18 by 5 texel field, set in bronze.
  // Profiles follow the top edge from right to left and return below it.
  output = plate;
  const top = gothic ? [[12.94,.22],[11.60,2.25],[10.20,2.54],[9.58,3.57],[2.5,3.57],[.28,3.98]]
            : rocker ? [[12.46,3.31],[-12.46,3.31]]
            : [[12.76,.30],[12.30,1.60],[11.57,2.16],[10.19,2.49],[9.64,3.50],[9.06,3.85]];
  const crown = rocker ? top : top.concat(top.slice().reverse().map(([x,y])=>[-x,y]));
  const cartouche = crown.concat(crown.slice().reverse().map(([x,y])=>[x,-y]));
  // The face must bridge a 1.69 texel raised rib on Gothic dado panels.
  profile(cartouche, [[0,1],[1.38,1,'antique'],[1.68,.972,'bronze'],
    [1.68,.93,rocker?'dark':'brass'],[1.83,.90,'dark'],[2,.884,'bronze']], 'antique', [0,label,0]);
  for (const side of [-1,1]) {
    const x = side * (rocker ? 10.26 : 10.05);
    if (gothic) {
      const diamond = [[.85,0],[0,1.36],[-.85,0],[0,-1.36]];
      profile(diamond,[[1.98,1],[2.11,.87,'dark'],[2.33,.17,'brass']], 'antique', [x,label,0]);
    } else if (rocker) {
      profile(rectangle(.23,2.27),[[1.98,1],[2.07,1]],'antique',[x,label,0]);
    } else {
      screw(x,label,1.99);
    }
  }
  group('',plate);
  // Short mounting feet bridge the panel recess under multi-switch rows.
  output = [];
  profile(rectangle(3.15,3.5),[[-1,1],[0,1]],'dark');
  profile(rectangle(8.7,1.87),[[-1,1],[0,1]],'antique',[0,label,0]);
  group('/feet',output);
  saveModels(id,frame,rocker);
};

function saveModels(id,metal,rocker) {
  const root = path.join(__dirname,'../../src/main/resources/');
  const write = (file,obj) => fs.writeFileSync(path.join(root,file+'.json'),JSON.stringify(obj,null,2)+'\n');
  const json = (file,obj) => write('assets/oikos/'+file,obj);
  const item = 'oikos:'+id, model = 'oikos:block/'+id;
  const variants = {};
  for (const powered of [false,true]) {
    const suffix = powered ? '_pressed' : '';
    for (const [i,side] of ['north','east','south','west'].entries()) {
      variants['facing='+side+',powered='+powered] = {model:model+suffix,y:i*90};
    }
    // Static cuboids for resource viewers. Distinct model ids also force
    // the vanilla section rebuild when the operating part is pressed.
    const faces = Object.fromEntries(['up','down','north','south','west','east']
      .map(side=>[side,{texture:'#particle'}]));
    const dy = powered ? .25 : -.25;
    json('models/block/'+id+suffix, {
      parent:'minecraft:block/block', textures:{particle:'oikos:block/lights/'+metal},
      elements:[
        {from:[6.5,6.5,15.5],to:[9.5,9.5,16],faces},
        {from:[4.75,3.875,15.5],to:[11.25,5.875,16],faces},
        rocker ? {from:[7,7,15.16],to:[9,9,15.5],faces}
          : {from:[7.63,7.62+dy,14.25],to:[8.37,8.38+dy,15.5],faces}
      ],
    });
  }
  json('blockstates/'+id,{variants});
  json('models/item/'+id,{parent:model,display:{gui:{rotation:[9,166,0],translation:[0,0,0],scale:[1,1,1]}}});
  write('data/oikos/loot_table/blocks/'+id,{type:'minecraft:block',pools:[
    {rolls:1,conditions:[{condition:'minecraft:survives_explosion'}],entries:[{type:'minecraft:item',name:item}]}
  ]});
}
