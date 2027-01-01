'use strict';

// The profiles are in 64ths, centred on X/Z with Y up. All three seats
// finish at 30. Inventory silhouettes use the same joints with fewer rings.
const { PI, cos, sin, hypot } = Math;
const sides = [-1, 1];
const alongY = (x, y, z) => [x, y, z];
const alongX = (u, t, v) => [t, -u, v];
const alongZ = (u, t, v) => [u, -v, t];
const at = (x, y, z) => (u, t, v) => [x + u, y + t, z + v];
const series = (n, fn) => Array.from({length:n}, (_, i) => fn(i));
const mirror = rows => rows.slice(1).reverse().map(([x, ...r]) => [-x, ...r]).concat(rows);

function workshop(icon, place) {
  const mesh = [];
  function face(points, mat = 'wood') {
    mesh.push({pts:points.map(p => place(...p)), mat});
  }
  function rect(a, b, c) {
    if (icon || !c) return [[-a,-b],[a,-b],[a,b],[-a,b]];
    return [[-a+c,-b],[a-c,-b],[a,-b+c],[a,b-c],[a-c,b],[-a+c,b],[-a,b-c],[-a,-b+c]];
  }
  function cap(p, mat) {
    // Even-sided convex rings. Split octagons across their broad flats.
    if (p.length === 4) return face(p, mat);
    face([p[0],p[1],p[2],p.at(-1)], mat);
    if (p.length === 6) return face([p[5],p[2],p[3],p[4]], mat);
    face([p[7],p[2],p[3],p[6]], mat);
    face([p[6],p[3],p[4],p[5]], mat);
  }
  function join(p, q, mat) {
    for (let j=0; j<p.length; j++) {
      const k = (j+1)%p.length;
      face([p[j],q[j],q[k],p[k]], mat);
    }
  }
  // Rows specify height, half width and depth, corner cut, offsets and
  // the material for the band below. Omit caps buried inside a joint.
  function stock(rows, frame = alongY, caps = 3) {
    let last;
    for (const [t,a,b,c=0,x=0,z=0,mat] of rows) {
      const ring = rect(a,b,c).map(([u,v]) => frame(u+x,t,v+z));
      if (last) join(last,ring,mat);
      else if (caps & 1) cap(ring,mat);
      last = ring;
    }
    if (caps & 2) cap(last.reverse(), rows.at(-1)[6]);
  }
  function turned(rows, frame, caps = 0) {
    let last;
    for (const [y,r,mat] of rows) {
      const ring = series(6, i => frame(r*cos(PI*i/3),y,r*sin(PI*i/3)));
      if (last) join(last,ring,mat);
      else if (caps & 1) cap(ring,mat);
      last = ring;
    }
    if (caps & 2) cap(last.reverse(), rows.at(-1)[2]);
  }
  function block(x,y,z,w,h,d) {
    stock([[y,w/2,d/2],[y+h,w/2,d/2]], at(x,0,z));
  }
  function rail(y,t,r,d,back) {
    // The ends are tenoned into posts, leaving four exposed faces.
    stock([[-r,(t-y)/2,d],[r,(t-y)/2,d]],(u,x,v) => back(x,(y+t)/2-u,v),0);
  }
  function apron(profile,z,depth) {
    stock(mirror(profile).map(([x,low,high]) => [x,(high-low)/2,depth,0,-(high+low)/2,z]), alongX, 0);
  }
  // Mitre both faces of a carved strip at each turn in the centreline.
  // The end of an open path can be housed in a post instead of capped.
  function rib(path,width,depth,frame,cut = 0,closed = false,ends = false) {
    const n = path.length;
    const normal = path.map(([x,y],i) => {
      const [a,b] = path[(i+1)%n], d = hypot(x-a,y-b);
      return [(y-b)/d,(a-x)/d];
    });
    const rings = path.map(([x,y],i) => {
      const [a,b] = normal[!closed && i === n-1 ? n-2 : i];
      const [c,d] = normal[!closed && i === 0 ? 0 : (i+n-1)%n];
      const s = 1/(1+a*c+b*d);
      return rect(width/2,depth/2,cut).map(([u,v]) => frame(x+(a+c)*u*s,y+(b+d)*u*s,v));
    });
    for (let i=1; i<n; i++) join(rings[i],rings[i-1]);
    if (closed) join(rings[0],rings.at(-1));
    else if (ends) {
      cap(rings[0].reverse());
      cap(rings.at(-1));
    }
  }
  return {mesh, face, stock, turned, block, rail, apron, rib};
}

function georgian(icon = false) {
  const {mesh, face, stock, block, apron, rib} = workshop(icon, (x,y,z) =>
    [32+x, y <= 30 ? y : 30+(y-30)*.93, 32+z]);
  stock(icon ? [[27,17.74,15.89],[30,17.74,15.89]] : [
    [27.11,17.32,15.47,1.15],[27.5,17.74,15.89,1.49],[28.26,17.74,15.89,1.49],
    [28.57,17.4,15.54,1.28],[29.14,17.6,15.77,1.44],[30,16.8,14.91,1.14]
  ],at(0,0,-3));

  for (const s of sides) {
    // Cabriole legs sweep in two directions and widen into slipper feet.
    const leg = [
      [0,14.27,-17.86,1.42,1.93,.85],[.86,14.31,-17.99,1.72,2.22,1.04],
      [1.76,14.18,-17.74,1.47,1.89,.84],[2.27,14.08,-16.84,1.23,1.46,.62],
      [4.94,13.45,-15.75,.98,1.1,.45],[8.26,13.42,-15.55,.94,1.04,.46],
      [11.45,13.91,-16.07,1.05,1.21,.5],[15.91,15.03,-17.41,1.48,1.76,.72],
      [18.11,15.53,-17.92,1.86,2.11,.9],[20.17,15.74,-18.19,2.1,2.27,1.03],
      [21.62,15.63,-18.02,2.21,2.39,1.05],[22.89,15.3,-17.41,2.15,2.36,.87],
      [24.43,14.94,-16.44,1.78,1.87,.37],[27.75,14.94,-16.44,1.78,1.87,.37]
    ];
    const small = [0,3,5,9,13].map(i => leg[i]);
    stock((icon ? small : leg).map(([y,x,z,w,d,c]) => [y,w,d,c,s*x,z]), alongY, 1);
    if (!icon) for (const j of [-1,0,1]) {
      // Three fine reeds fan out over the knee. Sink both ends.
      let last;
      leg.slice(7,13).forEach(([y,x,z,w,d],i) => {
        const a = s*x+.145*i*j, b = z-d, r = i === 0 || i === 5 ? .025 : .11+.024*i;
        const row = [[a-r,y,b+.04],[a,y,b+.04-r*1.28],[a+r,y,b+.04]];
        if (last) for (const k of [0,1]) face([last[k],row[k],row[k+1],last[k+1]]);
        last = row;
      });
    }
    // Rear stiles are continuous from the floor to the ears of the crest.
    const post = [
      [0,14.4,16.54,1.07,1.31],[6,14.12,14.54,1.02,1.27],[13.4,13.84,12.55,1.13,1.35],
      [24,13.69,10.94,1.51,1.76],[30,13.69,10.94,1.51,1.76],[36.2,13.51,11.9,1.27,1.57],
      [44.4,13.16,13.25,1.09,1.39],[50.25,13.33,14.26,1.1,1.37],
      [55.44,14.24,15.12,1.19,1.43],[59.38,15.04,15.74,1.49,1.26],[62.15,15.5,16.21,1.14,1.1]
    ];
    stock((icon ? [0,4,6,10].map(i => post[i]) : post)
      .map(([y,x,z,w,d]) => [y,w,d,.31,x*s,z]), alongY, 1);
    if (!icon) stock([[-16.39,1.13,2.61,0,s*14.96,-25],[-12.47,1.1,2,0,s*14.76,-25.54],
      [0,1.01,1.71,0,s*14.26,-25.85],[7.51,1.08,2.28,0,s*13.94,-25.2],
      [11.05,1.09,2.88,0,s*13.77,-24.79]],alongZ,0);
  }
  if (icon) block(0,23,-3,30,4.28,28);
  else {
    apron([[0,21.96,27.75],[3.44,23.37,27.75],[5.53,23.86,27.75],
      [8.07,23.88,27.75],[10.6,23.15,27.75],[14.78,20.22,27.75]],-16.74,1.19);
    block(0,23.2,10.86,27.52,4.64,2.31);
  }

  const back = (x,y,z) => [x,y,10.94+.164*(y-30)+z];
  // The two halves of the open vase splat meet at both tips of the cutout.
  if (!icon) stock([[29.76,6.03,1.39,.28],[30.94,6.03,1.39,.28],
    [31.3,5.75,1.19,.25],[32.08,5.1,.96,.25]],back,2);
  stock(icon ? [[29.8,4.5,.85],[39.39,4.73,.85]] :
    [[31.91,4.76,.85],[34.72,3.7,.85],[36.37,3.52,.85],[39.39,4.73,.85]],back,0);
  const vase = [[39.39,4.73,0],[42.08,6.39,2.08],[44.12,7.26,3.49],[46.1,7.62,4.12],
    [47.74,7.33,4.18],[49.37,6.5,3.57],[50.3,5.47,2.42],[52.42,4.02,0]];
  for (const s of sides) stock((icon ? [0,2,4,7].map(i => vase[i]) : vase)
    .map(([y,a,b]) => [y,(a-b)/2,.85,0,s*(a+b)/2]),back,0);
  stock(icon ? [[52.42,4.02,.85],[60.3,5.45,.85]] : [
    [52.42,4.02,.85],[54.71,3.32,.85],[56.16,3.43,.85],[57.65,4.11,.85],[60.23,6.52,.85]
  ],back,0);
  const crest = [[0,58.19,66.22],[2.21,58.28,66.02],[4.28,58.69,65.39],[6.04,59.47,64.33],
    [8.44,60.03,63.28],[10.74,60.03,62.78],[12.81,59.47,62.87],[14.62,58.97,63.55],
    [16.38,59.24,63.82],[17.16,60.3,63.02]];
  stock(mirror((icon ? [0,3,5,8] : [0,1,3,4,5,7,8,9]).map(i => crest[i]))
    .map(([x,y,t]) => [x,(t-y)/2,1.51,.31,-(y+t)/2]),(u,t,v) => back(t,-u,v));
  if (!icon) for (const s of sides) {
    const bead = crest.slice(2,-1).map(([x,y]) => [s*x,y+.78]);
    rib(bead,.39,.42,(x,y,z) => back(x,y,z-1.51),0,false,true);
  }
  for (let i=0; i<8; i++) {
    const a = i*PI/4;
    const point = (u,v) => back(cos(a)*u-sin(a)*v,62.13+sin(a)*u+cos(a)*v,-1.57);
    face([point(.45,0),point(1.24,.44),point(i%2 ? 2.59 : 3.41,0),point(1.24,-.44)],'inlay');
  }
  face([[-.38,0],[0,.38],[.38,0],[0,-.38]].map(([x,y]) => back(x,62.13+y,-1.57)),'inlay');
  return mesh;
}

function gothic(icon = false) {
  require('../frozen-geometry.cjs')('chairs');
  const {mesh, face, stock, block, rail, apron, rib} = workshop(icon, at(32,0,32));
  stock(icon ? [[27,17.68,16.02],[30,17.68,16.02]] : [
    [27.03,17.03,15.38,.72],[27.39,17.41,15.76,.91],[28.13,17.41,15.76,.91],
    [28.48,16.99,15.34,.69],[28.87,17.68,16.02,1],[30,17.29,15.62,.84]
  ],at(0,0,-3));
  const back = (x,y,z) => [x,y,10.94+.138*(y-30)+z];
  function diamond(x,y,z,r) {
    face([[x-r,y,z],[x,y+r*1.91,z],[x+r,y,z],[x,y-r*1.91,z]],'inlay');
  }
  for (const s of sides) {
    for (const z of [10.94,-16.35]) {
      const lower = icon ? [[0,1.69],[27.66,1.69]] : [
        [0,1.74],[1.23,1.74],[1.57,1.42],[3.08,1.68],[5.63,1.68],[6.71,1.15],
        [17.58,1.15],[18.15,1.54],[18.72,1.54],[19.17,1.29],[21.48,1.89],
        [22.06,1.69],[27.66,1.69]
      ];
      stock(lower.map(([y,r]) => [y,r,r,0,s*14.68,z]),alongY,1);
      if (z < 0) diamond(s*14.68,24.6,z-1.76,.83);
    }
    block(14.68*s,3.49,-2.71,1.41,1.69,25.32);
    if (!icon) block(14.68*s,23.36,-2.71,2.04,4.48,27.14);
    const post = icon ? [[29.56,1.54],[40.96,1.54]] : [
      [29.56,1.54],[31.25,1.54],[31.94,1.28],[39.74,1.28],[40.09,1.63],[40.74,1.63],
      [41.31,1.13],[42.96,1.41],[43.86,1.41],[46.38,.24]
    ];
    stock(post.map(([y,r]) => [y,r,r,0,s*14.68]),back,2);
  }
  if (icon) block(0,23,-3,30,4.28,28);
  else {
    block(0,3.5,10.94,28.18,1.67,1.43);
    block(0,23.45,10.94,29.37,4.31,2.09);
    apron([[0,22.07,27.62],[3.08,24.57,27.62],[6.08,25.23,27.62],
      [7.62,25.23,27.62],[10.55,24.13,27.62],[14.8,20.23,27.62]],-16.38,1.17);
    diamond(0,25,-17.64,.96);
  }
  // Each lancet has two circular arcs meeting at the apex. A second
  // narrower rib picks out the roll moulding on the large enclosing arch.
  function arch(x,y,r,h,n) {
    const R = (r*r+h*h)/(2*r), a = Math.atan2(h,R-r);
    const p = series(n+1, i => [x+r-R+R*cos(a*i/n),y+R*sin(a*i/n)]);
    return [...p,...p.slice(0,-1).reverse().map(([u,v]) => [2*x-u,v])];
  }
  rail(31.37,34.24,14.3,1.23,back);
  const outer = arch(0,39.82,14.68,22.5,icon ? 3 : 7);
  rib(outer,2.53,2.65,back,.38);
  if (!icon) rib(outer,.85,.59,(x,y,z) => back(x,y,z-1.36),0,false,true);
  for (const s of sides) {
    const x = 6.84*s;
    const ribs = arch(x,36.8,6.84,10.6,icon ? 2 : 5);
    if (s>0) ribs.unshift([x+6.84,33.75]);
    else ribs.push([x-6.84,33.75]);
    rib(ribs,1.69,1.85+s*.06,back);
  }
  stock([[33.87,.97,.99],[36.93,.84,.98],[38.1,.58,.87]],back,2);
  const cy = 52.46;
  if (!icon) rib(series(20,i => [6.54*cos(PI*i/10),cy+6.54*sin(PI*i/10)]),1.43,2.06,back,0,true);
  const lobe = 2.38, r = 3.22, a = PI/4+Math.asin(lobe/Math.SQRT2/r);
  const n = icon ? 3 : 6;
  const foil = series(4,k => series(n,i => {
    const b = k*PI/2, t = b-a+2*a*i/n;
    return [lobe*cos(b)+r*cos(t),cy+lobe*sin(b)+r*sin(t)];
  })).flat();
  rib(foil,icon ? 1.68 : 1.09,1.64,back,0,true);
  stock([[icon ? 57.62 : 58.67,.57,.72],[61.37,.96,.84]],back,0);
  return mesh;
}

function thronos(icon = false) {
  const {mesh, face, stock, turned, block, rail} = workshop(icon, (x,y,z) => [32+.875*x,y,32+.91*z]);
  const back = (x,y,z) => [x,y,17+.1*(y-30)+z];
  // The gold bands are part of the section, so the feet and capitals
  // keep clean edges when the sunlight catches their raised lips.
  for (const s of sides) {
    const x = 19.1*s;
    for (const z of [-17,17]) {
      stock(icon ? [[0,2.38,2.38],[27.91,2.38,2.38]] : [
        [0,2.86,2.72],[1.24,2.86,2.72,0,0,0,'gilt'],[2.5,2.04,2,0,0,0,'gilt'],
        [3.31,2.04,2],[4.03,1.52,1.51],[18.83,2.07,1.9],
        [19.33,2.47,2.24,0,0,0,'gilt'],[20.13,2.47,2.24,0,0,0,'gilt'],
        [20.68,1.99,1.91,0,0,0,'gilt'],[22.09,2.6,2.36],[27.91,2.6,2.36]
      ],at(x,0,z),1);
    }
    if (!icon) {
      // Both ends of each apron rail are buried in the corner posts.
      const across = at(0,0,17*s), side = (u,y,v) => [x-v,y,u];
      rail(22.7,28,17.5,1.76,across);
      rail(22.27,23.15,17.21,2.15,across);
      rail(22.7,28,14.845,1.76,side);
      rail(22.27,23.15,14.725,2.15,side);
      turned([[-19.65,.89,'gilt'],[-19.17,1.18,'gilt']],(u,t,v) => [x+u,24.8-v,t],1);
    }
    if (icon) stock([[29.8,1.72,1.72],[40,1.72,1.72]],at(x,0,-14.85),0);
    else turned([[29.89,2.2],[30.81,2.2],[31.66,1.78],[32.42,1.78,'gilt'],
      [32.84,1.25],[36.67,1.01],[37.29,1.51],[38,1.51,'gilt'],[39.16,1.89]],
      at(x,0,-14.85));
    const arm = icon ? [[-19.5,2.54,1.42],[18,2.4,1.42]] : [
      [-19.5,2.35,1.28,.35,0,-40.56],[-18.61,2.79,1.6,.56,0,-40.47],
      [-15.36,2.79,1.69,.56,0,-40.19],[0,2.12,1.14,.49,0,-39.8],
      [8,2.18,1.19,.49,0,-40.14],[18,2.4,1.68,.49,0,-41.15]
    ];
    stock(arm,(u,t,v) => [x+u,(icon ? 40.3 : 0)-v,t],1);
    if (!icon) turned([[-19.83,.85,'gilt'],[-19.43,1.06,'gilt']],(u,t,v) => [x+u,40.56-v,t],1);
    stock([[29.6,2.16,2.06,.31,x],[57.81,2.28,2.14,.4,x]],back,0);
  }
  if (icon) block(0,22.5,0,41,5.49,37.5);
  stock(icon ? [[27.58,22.36,19.98],[28.13,22.36,19.98],
    [28.73,22.36,19.98,0,0,0,'inlay'],[30,22.36,19.98]] : [
    [27.58,21.86,19.48,.62],[28.13,22.36,19.98,.86],
    [28.73,22.36,19.98,.86,0,0,'inlay'],[29.59,22.36,19.98,.86],[30,22,19.62,.54]
  ]);

  // The seven leaves of the anthemion meet inside the central boss.
  rail(31.49,34.32,17.54,1.52,back);
  const friezeDepth = 1.58;
  rail(49.08,57.56,17.54,friezeDepth,back);
  if (!icon) {
    rail(33.91,34.66,17.54,1.87,back);
    rail(49.37,50.07,17.54,1.96,back);
    rail(56.18,56.88,17.54,1.96,back);
  }
  for (let k=-3; k<=3; k++) {
    const s = k/3, f = Math.abs(s), top = 49.57-3.56*f*f;
    const rows = [
      [34.4+f,.7,.78-.21*f,0,4.25*s],[39.68,1.15,1.04,0,10.31*s],
      [top-2.61,1.69,1.17,0,13.32*s],[top-1.55,1.97,1.24,0,14.34*s],
      [top-.73,1.65,1.12,0,14.71*s],[top,.58,.97,0,14.95*s]
    ];
    stock(icon ? [rows[0],rows[3],rows[5]] : rows,back,2);
  }
  const boss = (u,t,v) => back(u,35.37-.75*v,t);
  if (icon) stock([[-1.98,4.42,3.89],[1.93,4.42,3.89]],boss);
  else {
    turned([[-1.96,3.44],[-1.39,5.14],[1.39,5.14],[1.96,3.44]],boss,3);
    turned([[-2.62,1.19,'gilt'],[-2.25,1.97,'gilt'],[-1.85,1.97,'gilt']],boss,1);
  }

  // One unbroken Greek key. The exit of each turn is the start of the
  // next. Both sides of each corner share a mitre to avoid coincident gold.
  const repeats = icon ? 3 : 4;
  // Return the ends down opposite sides of the frieze. Extend each
  // terminal half a stroke so it finishes flush with the outer edge.
  const halfWidth = .336, halfHeight = .285;
  const base = 51.02, rise = 1.05;
  const path = [[-15,base+4*rise+halfHeight]];
  const turn = [[0,0],[5,0],[5,3],[2,3],[2,2],[4,2],[4,1],[1,1],[1,4],[6,4]];
  for (let i=0; i<repeats; i++) {
    for (const [x,y] of turn) path.push([(i*6+x)*30/(6*repeats)-15,base+y*rise]);
  }
  path.push([15,base-halfHeight]);
  const normals = path.slice(1).map(([x,y],i) => [Math.sign(path[i][1]-y),Math.sign(x-path[i][0])]);
  let last;
  for (const [i,[x,y]] of path.entries()) {
    const [a,b] = normals[i-1] || [0,0], [c,d] = normals[i] || [0,0];
    // Raise the centreline above the rail. The two facets catch the light
    // independently and meet at the same ridge through each corner.
    const depth = icon ? -1.663 : -friezeDepth;
    const p = sides.map(s => back(x+s*(a+c)*halfWidth,y+s*(b+d)*halfHeight,depth));
    if (!icon) p.splice(1,0,back(x,y,-friezeDepth-.14));
    if (last) {
      for (let j=1; j<p.length; j++) face([last[j-1],last[j],p[j],p[j-1]],'gilt');
    } else if (!icon) face([p[2],p[2],p[1],p[0]],'gilt');
    last = p;
  }
  if (!icon) face([last[0],last[0],last[1],last[2]],'gilt');
  // Projecting crown with gold-tipped corner finials.
  stock(icon ? [[57.31,23.43,3.4],[60.19,23.43,3.4]] : [
    [57.31,21.58,2.4,.44],[57.94,22.43,2.83,.56],[58.57,22.43,2.83,.56,0,0,'gilt'],
    [59.17,23.43,3.4,.56,0,0,'gilt'],[60.19,23.43,3.4,.56]
  ],back);
  for (const s of sides) {
    const finial = (x,y,z) => back(x+19.1*s,y,z);
    if (icon) stock([[60,1.81,1.81],[63.78,.41,.41,0,0,0,'gilt']],finial,2);
    else turned([[60,1.97],[61.04,1.22],[61.82,1.67,'gilt'],[62.52,1.48,'gilt'],[63.78,.26,'gilt']],finial,2);
  }
  return mesh;
}

module.exports = {georgian,gothic,thronos};
