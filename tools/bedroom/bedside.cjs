'use strict';

// Oikos bedside pieces. Coordinates are in 64ths, with the front at +Z.
// A level 5/8-block surface leaves room for the whole foot of a lamp.
module.exports = function bedside(style, g) {
  const { box, face, panel, rod, lathe } = g;
  const W = 'wood', I = 'inlay', B = 'brass', S = 'shade';
  const sides = [-1, 1], tau = 2 * Math.PI;
  const range = (n, f) => Array.from({length: n}, (_, i) => f(i));
  const diamond = (x, y, w, h) => [[x - w, y], [x, y - h], [x + w, y], [x, y + h]];
  const rect = (w, a, b) => [[-w,a],[w,a],[w,b],[-w,b]];

  // Swept bead with mitred intersections follows the Gothic arches.
  function frame(mat, outline, z, w, depth) {
    const n = outline.length;
    const normal = outline.map(([x,y],i) => {
      const [a,b] = outline[(i+1)%n];
      const length = Math.hypot(a-x,b-y);
      return [(b-y)/length,(x-a)/length];
    });
    const section = [[.5,-.5],[.5,.25],[.31,.5],[-.31,.5],[-.5,.25],[-.5,-.5]];
    const rings = outline.map(([x,y],i) => {
      let [a,b] = normal[(i+n-1)%n], [c,d] = normal[i];
      const scale = w / Math.max(.28,1+a*c+b*d);
      return section.map(([t,v])=>[x+t*(a+c)*scale,y+t*(b+d)*scale,z+depth*v]);
    });
    for(let i=0; i<n; ++i) {
      let u = rings[i], v = rings[(i+1)%n];
      for(let j=1;j<u.length;j++) face(mat,u[j-1],v[j-1],v[j],u[j]);
    }
  }

  if (style === 'modern') {
    // Four square legs, a low shelf, and one flush drawer under a slab top.
    for (const x of [-17.2,17.2]) for (const z of [-14.2,14.2])
      box(W,x,12.6,z,2.7,25.2,2.7);
    box(W,0,7.25,0,31.72,1.58,31.1);
    box(W,0,31.6,-1.15,40,12.8,31.7);
    box(W,0,25.76,15.83,40,1.12,2.26);
    for (const x of [-19.43,19.43]) box(W,x,32.16,15.83,1.14,11.68,2.26);
    box(S,0,32.16,14.8,37.72,11.68,.2);
    // The square notch exposes a recessed brass finger pull.
    panel(W,[[-18.52,26.64],[18.52,26.64],[18.52,37.66],[5.6,37.66],
             [5.6,35.94],[-5.6,35.94],[-5.6,37.66],[-18.52,37.66]],15.89,1.98);
    box(B,0,36.15,15.85,11.2,.42,1.88);
    box(W,0,39,0,42,2,36);
    return;
  }

  if (style === 'georgian') {
    // Use one bow for every drawer, rail and moulding. Stepped horizontal
    // sections carry the curve around the top and the skirt.
    const bow = x => 17.2 - .0078*x*x;
    function sweep(sections, back, mat = W) {
      const rings = sections.map(([y, half, d]) => {
        let p = range(9, i => {
          let x = (i-4)*half/4;
          return [x, y, bow(x)+d];
        });
        return [...p, [half,y,back-d], [-half,y,back-d]];
      });
      for (let i=1; i<rings.length; ++i) {
        let u = rings[i-1], v = rings[i];
        for (let j=0; j<u.length; ++j) {
          let k=(j+1)%u.length;
          face(mat,u[j],u[k],v[k],v[j]);
        }
      }
      for (let top of [false, true]) {
        let ring = top ? rings.at(-1) : rings[0];
        for (let i=0; i<8; i++) {
          const [a,b]=[ring[i],ring[i+1]];
          const q = [a,b,[b[0],b[1],ring[9][2]],[a[0],a[1],ring[9][2]]];
          face(mat,...(top?q:q.reverse()));
        }
      }
    }
    // Four carved bracket feet. Each ogee meets its return at the corner.
    const foot = [[0,0],[3.25,0],[3.8,.52],[3.5,1.42],[3.7,2.38],[4.4,2.99],
      [5.6,3.25],[7.8,3.25],[8.6,3.57],[9.25,4.28],[9.45,5.7],[0,5.7]];
    for (let s of sides) {
      for (let z of [12.92,-15.3]) {
        panel(W,foot.map(([u,y])=>[s*(19.7-u),y]),z,2.56);
        box(W,s*18.5,2.83,z+(z>0?-2.16:2.16),2.4,5.66,1.8);
        box(W,s*18.5,4.68,z+(z>0?-5.52:5.52),2.4,2.04,5.1);
      }
    }
    sweep([[5.5,21,.8],[6.25,21,.8],[7.02,20,0],[7.55,20,0]],-17);
    sweep([[7.55,20,-1.44],[35.68,20,-1.44]],-18.44);
    for (let s of sides) {
      box(W,s*19.24,21.6,12.88,1.55,28.1,2.88);
      box(W,s*19.14,21.62,14.29,.58,28.15,.57);
    }
    // Thin cockbead at the edges of the graduated drawer fronts.
    for (let [lo,hi] of [[7.75,17.67],[18.04,27.05],[27.42,35.43]]) {
      sweep([[lo,18.05,-.31],[lo+.42,18.4,.08],[hi-.42,18.4,.08],[hi,18.05,-.31]],10.9);
      const y=(hi+lo)/2;
      for (let s of sides) {
        const x=s*10.6, d=bow(x);
        rod(B,[x,y+1.36,d-.26],[x,y+1.36,d+.5],1.02,8);
        rod(B,[x,y+1.36,d+.5],[x,y+1.36,d+1.41],.53,8);
        // A rolled hanging ring with the bevel carried around its rim.
        const ring = (i,r,z) => {
          const t = tau*i/12;
          return [x + (1.5+r)*Math.cos(t),y-.42+(1.69+r)*Math.sin(t),d+z];
        };
        const sec=[[-.235,.74],[.235,.74],[.235,1.04],[.12,1.22],[-.235,1.22]];
        for(let i=0;i<12;i++) for(let k=0;k<sec.length;k++) {
          let a=sec[k], b=sec[(k+1)%sec.length];
          face(B,ring(i,...a),ring(i+1,...a),ring(i+1,...b),ring(i,...b));
        }
      }
      if (lo<27) {
        panel(B,diamond(0,y,.87,1.3),17.39,.27);
        box(S,0,y,17.57,.41,1.12,.18);
      } else {
        for(let i=0;i<8;i++) {
          let a=i*tau/8;
          const p=(u,v)=>[u*Math.cos(a)-v*Math.sin(a),y+v*Math.cos(a)+u*Math.sin(a)];
          panel(I,[p(.48,0),p(1,-.43),p(i%2?2.04:2.8,0),p(1,.43)],17.3,.18);
        }
        panel(I,diamond(0,y,.37,.37),17.3,.18);
      }
    }
    sweep([[35.68,20,-.15],[36.18,20,-.15],[36.7,20.37,.12],[37.5,20.37,.12]],-17);
    for(let i=-6; i<=6; i++) {
      const x = i * 3;
      box(W,x,36.79,bow(x)+.29,1.56,1.38,.94,0,Math.atan(.0156*x));
    }
    sweep([[37.5,20.7,.5],[38.24,22,1.55],[39.53,22,1.55],[40,21.45,1.01]],-17);
    return;
  }

  if (style !== 'gothic') throw Error('Unknown bedside style ' + style);
  // Four chamfered standards, a low stretcher shelf and a pierced apron.
  for (let x of [-17.1,17.1]) for (let z of [-14.2,14.2]) {
    lathe(W,x,z,[[0,1.94],[1.13,1.94],[1.75,1.5],[10.55,1.5],
      [11.25,1.88],[13.4,1.88],[14,1.62]],8);
  }
  box(W,0,4.93,0,37.2,1.73,31.4);
  box(W,0,4.15,0,36.6,.53,30.7);
  function arch(x,y,r,h) {
    const radius = (r*r+h*h)/(2*r), a = Math.atan2(h,radius-r);
    const left=range(5, i=>[x-r+radius*(1-Math.cos(a*i/4)),y+radius*Math.sin(a*i/4)]);
    return [...left,...left.slice(0,-1).reverse().map(([u,v])=>[2*x-u,v])];
  }
  for(let i=-1;i<=1;i++) {
    let x = i*10.4;
    panel(W,[[x-5.2,14],[x-5.2,10.4],...arch(x,10.4,4.78,2.91),
        [x+5.2,10.4],[x+5.2,14]],14.13,1.56);
  }
  for(let x of [-5.2,5.2]) {
    panel(W,diamond(x,11.36,1.55,1.97),14.85,1.6);
    panel(I,diamond(x,11.36,.67,1.08),15.63,.27);
  }
  box(W,0,14.47,0,40.5,1.7,34.8);
  box(W,0,15.57,0,39,.74,33);
  box(W,0,26.3,-1.28,38.6,20.9,30.4);
  box(S,0,26.3,14.4,33.1,20.95,1.6);
  for (let s of sides) {
    box(W,17.77*s,26.3,14.73,3.06,20.9,2.17);
    box(W,17.76*s,26.3,16.07,1.6,20.9,.91);
    for(let y of [17.2,35.4]) box(W,17.76*s,y,16.2,2.25,1.19,1.25);
    for(let y of [17.52,35.07]) box(W,s*19.43,y,-1.1,.86,1.15,27.48);
    for(let z of [-14.25,12.05]) box(W,s*19.43,26.3,z,.86,17.25,1.15);
  }
  box(W,0,26.25,15.4,31.67,19.96,1.46);
  frame(W,rect(15.13,16.94,35.56),16.54,1.14,1.32);
  for(let s of sides) {
    let x=s*8.75;
    frame(W,[[x-4.89,18.64],...arch(x,26.12,4.89,7.94),[x+4.89,18.64]],16.5,.88,1.23);
    frame(W,diamond(x,24.42,2.65,4.68),16.39,.7,.81);
    frame(I,diamond(x,24.42,2.65,4.68),16.83,.48,.2);
    panel(I,diamond(x,24.42,1.1,2.04),16.19,.19);
  }
  frame(W,range(16,i=>[3.06*Math.cos(i*tau/16),31.4+3.06*Math.sin(i*tau/16)]),16.56,.64,1.04);
  // Join the four lobes continuously at their circle intersections.
  const r=1.26, d=1.035, a=tau/8+Math.asin(d/Math.SQRT2/r);
  const foil = range(4,i=> {
    const b=i*tau/4;
    return range(6,j=>[d*Math.cos(b)+r*Math.cos(b-a+j*a/3),
      31.4+d*Math.sin(b)+r*Math.sin(b-a+j*a/3)]);
  }).flat();
  frame(W,foil,16.5,.58,.93);
  frame(I,foil,16.98,.34,.17);
  // Small drop on the opening side, with two brass knuckle hinges opposite.
  for(let y of [20.4,32.23]) rod(B,[-16.01,y-1.34,17],[-16.01,y+1.34,17],.47,8);
  panel(B,diamond(14.57,26.24,.98,1.76),17.21,.33);
  rod(B,[14.57,26.25,17.31],[14.57,26.25,18.91],.48,8);
  panel(B,[[14.57,26.4],[15.21,23.58],[14.57,22.61],[13.93,23.58]],18.92,.64);
  box(W,0,37.24,0,39.4,1.2,33.8);
  box(W,0,38.06,0,40.66,.68,35.08);
  box(W,0,39.15,0,42,1.7,36.6);
};
