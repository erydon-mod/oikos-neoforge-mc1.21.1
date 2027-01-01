'use strict';

// Moulded plywood in final 64ths. The seated surface sweeps down towards
// the back. The backrest turns forward around the ribs on both sides.
module.exports = function shell(icon = false) {
  const mesh = [];
  // Lower the backrest, its spacer and both pins as one unit. The shortened
  // upright blends into the original spine below the backrest.
  const drop = 3;
  // Keep the seat, supports and back in proportion as one narrower chair.
  // The widest point now clears the two corner legs of a single table.
  const narrow = ([x,y,z]) => [32+(x-32)*.875,y,z];
  function face(a, b, c, d, mat = 'wood') {
    mesh.push({pts: [a,b,c,d].map(narrow), mat});
  }
  function panel(back) {
    const across = icon ? [0,.81,1] : [0,.36,.65,.84,.95,1];
    const xs = across.slice(1).reverse().map(x => -x).concat(across);
    const vs = icon ? [-1,0,1] : back ? [-1,-.81,-.38,.34,.82,1] : [-1,-.81,-.55,0,.69,1];
    const w = xs.length-1, h = vs.length-1;
    function point(u, v, layer, edge) {
      const scale = 1-edge;
      if (back) {
        const x = u*(28.57 + 1.19*v - 5.17*Math.abs(v)**7)*scale;
        const y = v*(14.5 - 5.78*u**8)*scale - 1.08*u*u;
        return [32+x, 67.5+y-drop, 55.2 + .32*y - .0112*x*x - .003*y*y + layer];
      }
      // The front rolls down at the knees. The rear corners turn up
      // to cradle the hips without a separate seat pad.
      const x = u*(30.4 - 1.32*v - 7.9*v**6)*scale;
      const z = v*(23.45 - 6.8*u**6)*scale + .85*u*u;
      const lip = Math.max(0,(-z/23.45-.74)/.26);
      const y = 37.55 - .100*z + .0022*x*x + .0025*z*z - 2.95*lip*lip;
      return [32+x,y-layer,24.5+z];
    }
    const grid = (layer, edge) => vs.map(v => xs.map(u => point(u,v,layer,edge)));
    const bevel = icon ? 0 : .014;
    const front = grid(-1.16,bevel), rear = grid(1.16,bevel);
    for (let j=0; j<h; ++j) for (let i=0; i<w; ++i) {
      face(front[j][i], front[j+1][i], front[j+1][i+1], front[j][i+1]);
      face(rear[j][i], rear[j][i+1], rear[j+1][i+1], rear[j+1][i]);
    }
    function outline(rows) {
      return [...rows[0], ...rows.slice(1,h).map(r=>r[w]), ...rows[h].slice().reverse(),
              ...rows.slice(1,h).reverse().map(r=>r[0])];
    }
    // A narrow core of the other timber is visible around the exposed ply.
    const rim = icon ? [front,rear] :
        [front, grid(-.83,0), grid(-.29,0), grid(.29,0), grid(.83,0), rear];
    let a = outline(front);
    for (let k=1; k<rim.length; ++k) {
      const b = outline(rim[k]);
      for (let i=0; i<a.length; ++i) {
        const j = (i+1)%a.length;
        face(a[i],a[j],b[j],b[i],(icon ? !back : k===3) ? 'inlay' : 'wood');
      }
      a = b;
    }
  }
  panel(false);
  panel(true);

  // Sweep a chamfered strip between the flat ends. Each ring is normal
  // to the two adjoining tangents so the ply stays thick around a bend.
  function strip(path, transform, thickness, legs) {
    const radius = thickness/2, cut = .36;
    const rings = path.map(([p,q,r],i) => {
      const [a,b] = path[Math.max(0,i-1)], [c,d] = path[Math.min(path.length-1,i+1)];
      const len = Math.hypot(c-a,d-b);
      const section = icon || path.length === 2 ? [[-r,-radius],[r,-radius],[r,radius],[-r,radius]] :
        [[-r+cut,-radius],[r-cut,-radius],[r,-radius+cut],[r,radius-cut],
         [r-cut,radius],[-r+cut,radius],[-r,radius-cut],[-r,-radius+cut]];
      return section.map(([u,v])=>transform(u, q-(c-a)*v/len, p+(d-b)*v/len, legs && !q));
    });
    for (let k=1; k<rings.length; ++k) {
      const a = rings[k-1], b = rings[k];
      for (let i=0; i<a.length; ++i) {
        const j = (i+1)%a.length;
        face(a[i],b[i],b[j],a[j]);
      }
    }
    for (const ring of [rings[0],rings.at(-1).slice().reverse()]) {
      for (let i=0; i<ring.length/2-1; ++i) face(ring[i],ring[i+1],ring.at(-2-i),ring.at(-1-i));
    }
  }
  for (const front of [true,false]) {
    const height = front ? 34.7 : 32.6;
    const foot = front ? 26.2 : 24.4;
    const start = front ? 4.7 : 54.5;
    const end = front ? 14.1 : 36.2;
    const half = [[foot,0,2.82],[foot-.30,1.27,2.89],[20.1,height-9.5,3.62],
      [18.95,height-5.1,3.91],[17.4,height-2.60,4.14],[15.1,height-.94,4.37],
      [11.65,height,4.48]];
    const rows = icon ? [half[0],half[3],half[6]] : half;
    const arch = rows.map(([x,y,r])=>[-x,y,r]).concat(rows.slice().reverse());
    strip(arch, (u,y,x,floor) => {
      const h = floor ? 0 : y;
      return [32+x,h,end+(start-end)*Math.max(0,1-h/height)-u];
    }, 3.68, true);
  }
  const spine = [[10.4,37.18,4.33],[17,36.7,4.9],[27,35.85,5.1],[36.4,35.61,4.86],
    [42.9,35.21,4.57],[47.2,35.4,4.66],[50.6,37.27,4.94],[52.86,41.34,5.18],
    [54.02,46.9,5.15],[54.84,53.5,4.91],[56.95,61.4,5.32],[59,68,6.2],
    [59.35,69.1,5.54],[59.55,69.7,4.58]]
    .map(([z,y,r])=>[z,y-drop*Math.max(0,Math.min(1,(y-41.34)/(53.5-41.34))),r]);
  const onSpine = (u,y,z)=>[32+u,y-drop,z];
  strip(icon ? [0,3,5,7,9,11].map(i=>spine[i]) : spine,(u,y,z)=>[32+u,y,z],3.52,false);

  // A shallow wooden spacer follows the rake of the backrest, connecting
  // the spine without piercing the sitting face of the moulded shell.
  strip([[54.32,58,4.8],[57.32,67.9,4.8]], onSpine,2.61,false);
  if (!icon) {
    // Two flush pins in the visible rear of the curved spine.
    for (const sign of [-1,1]) {
      const pin = Array.from({length:8},(_,i)=>{
        const a = i*Math.PI/4, y = 64.9+1.05*Math.sin(a);
        return [32+sign*3.25+1.05*Math.cos(a), y-drop, 60.03+.31*(y-64.9)];
      });
      for (let i=0;i<3;i++) face(pin[i],pin[i+1],pin[6-i],pin[7-i],'inlay');
    }
  }
  return mesh;
};
