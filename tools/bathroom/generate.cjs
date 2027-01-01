'use strict';
// All dimensions are in 64ths of a block, facing the open side at Z=0.
// Revolve the whole vessel, including the inside, before cutting at the cell seam.
const path = require('node:path');
const writeMeshes = require('../mesh-writer.cjs');
const {sin, cos, PI} = Math;
const TAU = PI*2;
const WHITE = 0, GLASS = 1, WATER = 2, JET = 3, BRONZE = 4;
const groups = new Map();

function fixture(style, type, icon, joins=0, counter=false) {
  const modern = style === 'modern', gothic = style === 'gothic', period = style === 'georgian';
  const base = [], on = [], off = [], controls = [];
  let mesh = base;
  function face(mat, ...pts) {
    if ((joins&1) && pts.every(p=>p[0]===0)) return;
    if ((joins&2) && pts.every(p=>p[0]===64)) return;
    if ((joins&4) && pts.every(p=>p[2]===0)) return;
    if ((joins&8) && pts.every(p=>p[2]===64)) return;
    mesh.push({mat, pts});
  }

  // The Georgian section is elliptical. Cut the Gothic section on eight
  // planes. Modern porcelain has a continuous radius at each corner.
  function ring(x,y,z,w,d,shape,segments) {
    let points = [];
    if (shape === 'round' || shape === 'georgian') {
      const n = segments || (icon ? 12 : 24);
      for (let i=0; i<n; i++) points.push([w*cos(TAU*i/n), d*sin(TAU*i/n)]);
    } else if (shape === 'box') {
      points = [[-w,-d],[w,-d],[w,d],[-w,d]];
    } else {
      const r = Math.min(w,d)*(shape === 'gothic' ? .49 : .39);
      const n = shape === 'gothic' || icon ? 1 : 4;
      for (let j=0; j<4; j++) {
        const a = j*PI/2;
        for (let i=0; i<=n; i++) {
          const t = a+PI*i/(2*n);
          points.push([(j===0 || j===3 ? w-r : r-w)+r*cos(t),
                       (j<2 ? d-r : r-d)+r*sin(t)]);
        }
      }
    }
    return points.map(([u,v]) => [x+u,y,z+v]);
  }
  function strip(mat,a,b) {
    a.forEach((p,i) => {
      const j=(i+1)%a.length;
      face(mat,p,b[i],b[j],a[j]);
    });
  }
  function cap(mat,row,top=true) {
    const a = top ? row.slice().reverse() : row;
    for (let i=1; i<a.length-1; i+=2) face(mat,a[0],a[i],a[i+1],a[i+2] ?? a[i+1]);
  }
  function form(mat,x,z,shape,sections,n) {
    const rows = sections.map(([y,w,d=w]) => ring(x,y,z,w,d,shape,n));
    cap(mat,rows[0],false);
    for (let i=1; i<rows.length; i++) strip(sections[i][3] ?? mat,rows[i-1],rows[i]);
    cap(mat,rows.at(-1));
  }
  function box(mat,x,y,z,w,h,d) {
    form(mat,x,z,'box',[[y,w/2,d/2],[y+h,w/2,d/2]]);
  }
  function pin(x,y,z,r,h,mat=BRONZE) {
    form(mat,x,z,'round',[[y,r],[y+h,r]],icon ? 4 : 8);
  }
  // A shaped metal bar following a path in the YZ plane. Its rings bisect
  // each bend, so the elbows have no coincident caps.
  function pipe(x,r,points) {
    const rows = points.map(([y,z],i) => {
      const angle = j => Math.atan2(points[j+1][1]-points[j][1],points[j+1][0]-points[j][0]);
      // A downward outlet is +pi, even when its approach is near -pi.
      // Bisect the short turn so the last two rings do not fold inside out.
      const a = angle(Math.max(0,i-1)), b = angle(Math.min(i,points.length-2));
      const t = a + Math.atan2(sin(b-a),cos(b-a))/2;
      return ring(x,y,z,r,r,'round',icon ? 4 : 8).map(([u,v,w]) =>
        [u,y-(w-z)*sin(t),z+(w-z)*cos(t)]);
    });
    cap(BRONZE,rows[0],false);
    for (let i=1; i<rows.length; i++) strip(BRONZE,rows[i-1],rows[i]);
    cap(BRONZE,rows.at(-1));
  }
  function pool(y,z,w,d,shape=style) {
    cap(WATER,ring(32,y,z,w,d,shape));
  }
  function drain(y,z) {
    if (icon) return;
    form(BRONZE,32,z,'round',[[y-.1,2.4],[y+.22,2.4],[y+.46,1.85]],12);
    for (let i=0; i<6; i++) pin(32+1.22*cos(i*PI/3),y+.4,z+1.22*sin(i*PI/3),.27,.22);
  }
  function handle(x,y,z,r=2.5) {
    pin(x,y,z,r,1.3);
    pin(x,y+1,z,1.05,3);
    if (modern) {
      box(BRONZE,x+2,y+3.6,z,7,1.15,2.8);
    } else {
      pin(x,y+3,z,1.45,2);
      box(BRONZE,x,y+3.45,z,7,1.05,1.1);
      box(BRONZE,x,y+3.45,z,1.1,1.05,7);
      if (!icon) pin(x,y+5,z,.92,.35,WHITE);
    }
  }
  // Each mounting foot must bear on the flat ceramic deck. In particular
  // an oval roll can look wide enough at the spout but miss the outer valves.
  function checkFoot(x,y,z,r,square) {
    const deck=base.filter(q=>q.mat===WHITE && q.pts.every(p=>p[1]===y));
    // A two-bay bath straddles a seam. Check each side against its own rim.
    if (type==='bath' && (joins===1 || joins===2)) x+=joins===1 ? -32 : 32;
    function supports(u,v) {
      if (type==='bath' && ((joins===1 && u<0) || (joins===2 && u>64))) return true;
      return deck.some(({pts})=>pts.every(([a,,b],i)=>{
        const [c,,d]=pts[(i+1)%4];
        return (c-a)*(v-b)-(d-b)*(u-a) <= .00001;
      }));
    }
    const samples=square ? 4 : 32;
    for (let i=0;i<samples;i++) {
      const t=TAU*i/samples;
      const dx=square ? (i<2 ? r : -r) : r*cos(t);
      const dz=square ? (i%2 ? r : -r) : r*sin(t);
      if (!supports(x+dx,z+dz)) throw Error('Unsupported tap on '+style+' '+type+' at '+[x+dx,y,z+dz]);
    }
  }
  function tap(y,z,tip,lip,level,spread) {
    const bath = type==='bath';
    const foot = modern ? 2 : bath ? 2.1 : 2.7;
    const valve = bath ? 1.85 : 2.5;
    // Fit both the oval and the straight section of the roll-top deck.
    const valveZ = period && bath ? 119.9 : z;
    if (!icon) {
      checkFoot(32,y,z,foot,modern);
      if (!modern) for (const s of [-1,1]) checkFoot(32+s*spread,y,valveZ,valve,false);
    }
    const rise = lip+3.25;
    if (modern) {
      box(BRONZE,32,y,z,4,rise-y,4);
      box(BRONZE,32,rise-2.2,(z+tip-2)/2,4,2.2,z-tip-2);
      box(BRONZE,32,lip,tip,4,1.05,4);
      box(BRONZE,32,rise+.3,z-1,3.1,1,9);
      pin(32,rise,z,1,.4);
    } else {
      for (const s of [-1,1]) handle(32+s*spread,y,valveZ,valve);
      pin(32,y,z,foot,1.4);
      pipe(32,1.45,[[y+1,z],[rise-2,z],[rise,z-2],[rise+1,z-4],
        [rise+1,tip+3],[rise,tip+1],[rise-1.5,tip],[lip,tip]]);
      pin(32,lip,tip,1.84,1.4);
    }
    mesh=on;
    const stream=[[level,1.1],[lip+.12,1.31]];
    // The raised basin rim coincides with the vertical water texture seam.
    if (type.endsWith('sink') && !counter) stream.splice(1,0,[y,1.1+.21*(y-level)/(lip+.12-level)]);
    form(WATER,32,tip,'round',stream,8);
    mesh=base;
  }
  // Both slopes of each bronze glazing bar meet at a real ridge. Its two
  // edges sit on the glass. There is no flat overlay on either side.
  function lead(edge, inside) {
    for (const hand of [-1,1]) {
      const crest = edge.map(([x,y,z],i) =>
        [x+hand*.48,(y+inside[i][1])/2,(z+inside[i][2])/2]);
      for (let i=0;i<edge.length;i++) {
        const j=(i+1)%edge.length;
        for (const [a,b] of [[edge,crest],[crest,inside]]) {
          const q=[a[i],a[j],b[j],b[i]];
          face(BRONZE,...(hand<0 ? q.reverse() : q));
        }
      }
    }
  }
  // Narrow pointed ribs with an open centre, used on side screens and aprons.
  function lancet(x,y,z,w,h,side=false,screen=false) {
    const row = (inset,relief) => {
      const point=(u,v) => side ? [x+Math.sign(x-32)*relief,y+v,z+u] : [x+u,y+v,z-relief];
      const a=w-inset, b=h-inset*1.5, shoulder=h-w*1.4;
      return [[-a,inset],[-a,shoulder],[-a*.90,shoulder+(b-shoulder)*.38],
        [-a*.56,shoulder+(b-shoulder)*.75],[0,b],[a*.56,shoulder+(b-shoulder)*.75],
        [a*.9,shoulder+(b-shoulder)*.38],[a,shoulder],[a,inset]].map(p=>point(...p));
    };
    const width = Math.min(1.2,w*.25);
    function bead(edge,inside) {
      for(let i=0;i<edge.length;i++) {
        const j=(i+1)%edge.length, q=[edge[i],edge[j],inside[j],inside[i]];
        if (side && x<32) q.reverse();
        face(type==='shower_cubicle' ? BRONZE : WHITE,...q);
      }
    }
    if (screen) {
      lead(row(0,0),row(width,0));
    } else {
      // A raised arris catches the light even on the all-bronze vessels.
      const crest=row(width*.5,width*.34);
      bead(row(0,-.2),crest);
      bead(crest,row(width,-.2));
    }
  }
  function star(x,y,z,r) {
    if (icon) return;

    const p = (i,a) => [x+a*cos(i*PI/8),y+a*sin(i*PI/8),z];
    for (let i=0; i<16; i+=2) {
      face(BRONZE,p(i-1,r*.42),[x,y,z-.7],p(i+1,r*.42),p(i,r));
    }
  }
  function pedestal(y,z,w,d) {
    if (modern) {
      form(WHITE,32,z,style,[[0,w,d],[2,w+.5,d+.5],[y,w+1,d+1]]);
    } else if (period) {
      form(WHITE,32,z,style,[[0,w+4,d+4],[1.5,w+4,d+4],[3,w+2.5,d+2.5],
        [4,w+1,d+1],[6,w,d],[9,w-1,d-1],[y-6,w-.5,d-.5],[y-3,w+1,d+1],[y,w+4,d+4]]);
    } else {
      form(WHITE,32,z,style,[[0,w+4,d+4],[2,w+4,d+4],[4,w+2,d+2],[7,w,d],
        [8,w-1,d-1],[y-5,w-1,d-1],[y-4,w+1,d+1],[y-2,w+1,d+1],[y,w+4,d+4]]);
      if (!icon && y>24) for (const s of [-1,1]) lancet(32+s*w*.26,9,z-d+.86,2,y-15);
    }
  }

  // Replace the joined side of each section with its straight cross-section.
  // At an open seam the floor, lip and water reach the cell edge, with no end cap.
  function bathRow([y,w,d,z=64]) {
    let right, left;
    if (period) {
      const n=icon ? 8 : 24;
      // Broaden the shoulders of the ellipse, then lift only the foot end.
      right=Array.from({length:n+1},(_,i)=>{
        const t=PI*(i/n-.5);
        const u=w*cos(t)*(1+.16*sin(t)**2);
        const v=z+d*sin(t)*(1+.17*cos(t)**2);
        const lift=3*Math.max(0,(45-v)/41)**2*Math.min(1,Math.max(0,(y-32)/4));
        return [32+u,y+lift,v];
      });
      left=right.slice().reverse().map(([x,h,v])=>[64-x,h,v]);
    } else {
      const row=ring(32,y,z,w,d,style);
      right=row.slice(-row.length/4).concat(row.slice(0,row.length/4));
      left=row.slice(row.length/4,3*row.length/4);
    }
    if (joins&1) left=[[0,right.at(-1)[1],z+d],[0,right[0][1],z-d]];
    if (joins&2) right=[[64,left.at(-1)[1],z-d],[64,left[0][1],z+d]];
    return right.concat(period && !joins ? left.slice(1,-1) : left);
  }

  function bath() {
    if (period) {
      for(const s of [-1,1]) for(const t of [-1,1]) {
        if (joins & (s<0 ? 1 : 2)) continue;
        const rows = [[0,18,38,3.5],[1,18,38,4],[3,17.6,37,3.5],
          [5,16.5,36,2.8],[7,15.5,34.8,3.4],[10.6,13.75,32.5,4.2]];
        const feet=rows.map(([y,x,z,r])=>ring(32+s*x,y,64+t*z,r,r,'round',icon ? 6 : 12));
        cap(WHITE,feet[0],false);
        for(let i=1;i<feet.length;i++) strip(WHITE,feet[i-1],feet[i]);
      }
    }
    const profile = period ? [
      [7,18,44],[7.5,20,46],[9,22,48],[12,23.8,50],[16,25,52],
      [23,26.4,55],[29,27.5,57.3],[33.7,28.4,58.8],
      [34.5,29.4,59.8],[35.2,29.95,60.35],[36,30.1,60.5],
      [36.95,29.85,60.25],[37.65,29.25,59.8],[38,28.4,59],
      [38,26,54.9,63],[37.7,25.25,54.3,63],[37,24.65,53.9,63],
      [35.8,24.25,53.7,63],[32,23.9,53.5,63],[24,22.5,51.5,63],
      [17,21,47],[14,19.6,44.8],[12,17.5,42.5],[11,14.5,40]
    ] : [
      [0,26,56],[2,26,56],[4,25,55],
      ...(gothic ? [[4,27,59],[6,29,61],[8,29,61],[9,28,60],[31,28,60],
        [33,29,61],[35,30,62],[38,30,62]] :
        [[4,26,57],[6,28,60],[10,29,61],[36,30,62],[38,29,61]]),
      [38,26,56.5,63],[36,25,55.5,63],[32,24.5,55,63],
      [17,22,49],[12,20,45],[11,17,42]
    ];
    const rows=profile.map(bathRow);
    cap(WHITE,rows[0],false);
    for(let i=1;i<rows.length;i++) strip(WHITE,rows[i-1],rows[i]);
    cap(WHITE,rows.at(-1));
    if (gothic && !icon) {
      for (const x of [25,39]) lancet(x,10,3.87,6.35,20);
      for (const x of [3.87,60.13]) {
        if (joins & (x<32 ? 1 : 2)) continue;
        for (let i=0; i<6; i++) lancet(x,10,29+14*i,6.4,20,true);
      }
    }
    // The complete bath shares a single rear-cell set of fittings. Check
    // every rim profile, but store the common parts only once per style.
    const start=base.length;
    drain(11,94);
    tap(38,period ? 120.45 : 122.25,108,47,32,period ? 7.5 : 8.4);
    if (!icon) {
      for (const [part,faces] of [['tap',base.splice(start)],['jet',on.splice(0)]]) {
        if (joins) continue;
        for (const q of faces) q.pts=q.pts.map(([x,y,z])=>[x,y,z-64]);
        groups.set(style+'_bath/'+part,faces);
      }
    }
    mesh=on;
    const line=rows[profile.findIndex(([y])=>y===32)];
    cap(WATER,line);
  }

  // Move the bowl, taps, drain and water together. Leave the foot on the floor.
  // Fit only the crown of the spout to the exact height, above its outlet.
  function raise(start, lift, lip, height) {
    const moved = base.slice(start).concat(on,off);
    const peak = lip && Math.max(...moved.flatMap(q=>q.pts.map(p=>p[1])));
    for (const q of moved) {
      q.pts=q.pts.map(([x,y,z])=>{
        if (lip && y>lip) y = lip + (y-lip)*(height-lift-lip)/(peak-lip);
        return [x,y===0 ? 0 : y+lift,z];
      });
    }
  }

  function sink(large) {
    const extra=large ? 20 : 0;
    if (!counter) pedestal(52,38,(modern ? 10 : 8)+extra*.2,8);
    const start=base.length;
    const exterior = modern ? [[36,23,19],[39,27,22],[50,28,23],[51,27,22]] :
      period ? [[36,11,10],[37,15,13],[39,19,16],[42,23,19],[46,26,21],
        [48,28,23],[50,28,23],[51,27,22]] :
      [[36,12,10],[40,24,19],[42,26,21],[48,26,21],[49,28,23],[51,28,23]];
    const sections=[...exterior,[51,23,15,36],[50,22,14.6,36],[46,19,13,36],[43,16,11,36],[41,12,9,36]];
    const rows=sections.map(([y,w,d,z=38])=>ring(32,y,z,w+extra,d,style));
    cap(WHITE,rows[0],false);
    for(let i=1;i<rows.length;i++) strip(WHITE,rows[i-1],rows[i]);
    cap(WHITE,rows.at(-1));
    if (gothic && !icon) {
      const count=large ? 7 : 3;
      for(let i=0;i<count;i++) lancet(32+9*(i-(count-1)/2),42.2,16.9,3,5.6);
    }
    drain(41,36);
    tap(51,55,36,57,46,large ? 14 : 9.5);
    mesh=on;
    pool(46,36,19+extra,13);
    if (counter) raise(start,-36);
    else raise(start,13,57,76);
  }

  function sanitary(toilet) {
    const lift=23;
    pedestal(15+lift,31,10,13);
    const bowl=base.length;
    const z=toilet ? 25 : 28;
    const rim = toilet ? 26 : 29;
    form(WHITE,32,z,style,[[10,10,12],[13,13,15],[19,16,18],
      [rim-4,16.5,19],[rim-2,17,20],[rim,17,20],
      [rim,13.5,16],[rim-2,12,15],[17,9,11],[15,7,9]]);
    if (!toilet) {
      form(WHITE,32,50,style,[[0,9,10],[25,12,11],[29,13,11]]);
      drain(15,30);
      tap(29,52,30,35,23,8);
      mesh=on;
      pool(23,z,11,13.6);
      raise(bowl,lift,35,64);
      return;
    }
    form(WHITE,32,52,'modern',[[0,10,8],[27,12,9],[29,12,9]]);
    // Preserve the depth of the moulded lip. The flush button and raised
    // lid both finish at 86. The seat and bidet rim both finish at 52.
    const cover=86-lift-.85;
    form(WHITE,32,53,period ? 'modern' : style,[[27,16,7],[29,18,8],[cover-5,18,8],
      [cover-3,18.5,8.7],[cover-1,18.5,8.7],[cover,17,7.3]]);
    if (gothic && !icon) for (const x of [22,32,42]) lancet(x,30,44.85,4.5,cover-35.8);
    pin(32,cover,53,3,.85);
    const seat = [[26.3,16,19],[29,16,19],[29,11,14],[26.3,11,14]];
    const rows=seat.map(([y,w,d])=>ring(32,y,25,w,d,style));
    rows.forEach((row,i)=>strip(WHITE,row,rows[(i+1)%rows.length]));
    for (const x of [23,41]) box(BRONZE,x,26,42,4,4,5);
    mesh=off;
    form(WHITE,32,25,style,[[29.35,16,19],[31,16,19],[32,15,18]]);
    mesh=on;
    const start=mesh.length;
    form(WHITE,32,25,style,[[29.35,16,17],[31,16,17],[32,15,16]]);
    for (const q of mesh.slice(start)) q.pts=q.pts.map(([x,y,z])=>[x,46+25-z,42+y-29.35]);
    pool(21,z,11,13.4);
    raise(bowl,lift);
  }

  function shower() {
    const left=!!(joins&1), right=!!(joins&2), front=!!(joins&4), back=!!(joins&8);
    function span(mat,y,z,inset,h,d) {
      const min=left ? 0 : inset, max=right ? 64 : 64-inset;
      box(mat,(min+max)/2,y,z,max-min,h,d);
    }
    // The sill, floor and water share the exact same join planes. A joined
    // edge contributes no upright faces, including on a four-way interior tile.
    function tray(y,r) {
      const x0=left ? 0 : 32-r, x1=right ? 64 : 32+r;
      const z0=front ? 0 : 32-r, z1=back ? 64 : 32+r;
      return [[x0,y,z0],[x1,y,z0],[x1,y,z1],[x0,y,z1]];
    }
    const rows=[tray(0,31.8),tray(1.4,31.8),tray(5,31.8),tray(5,28.5),tray(3.65,27.5)];
    cap(WHITE,rows[0],false);
    for (let i=1;i<rows.length;i++) strip(i===1 ? BRONZE : WHITE,rows[i-1],rows[i]);
    cap(WHITE,rows.at(-1));
    if (!icon) {
      mesh=on;
      cap(WATER,tray(4,27.5+(4-3.65)/(5-3.65)));
      mesh=base;
    }
    for (const s of [-1,1]) {
      if (s<0 ? left : right) continue;
      const x=32+30*s, near=front ? 0 : 3.5, far=back ? 64 : 59;
      const mid=(near+far)/2, width=far-near;
      if (!front) box(BRONZE,x,5,2.5,2,122.5,2);
      if (!back) box(BRONZE,x,5,60,2,122.5,2);
      box(BRONZE,x,125.5,mid,2,2,width);
      const pane=[[x,5,near],[x,125.5,near],[x,125.5,far],[x,5,far]];
      face(GLASS,...pane);
      face(GLASS,...pane.reverse());
      if (gothic) {
        for (const z of [near+width/4,far-width/4]) lancet(x,6,z,width/4-.65,118,true,true);
        box(BRONZE,x,5,mid,1.45,120.5,1.25);
      }
      if (period) {
        for(const y of [6,94,119]) box(BRONZE,x,y,mid,1.3,1.5,width);
        if (!front) for(const y of [5,92,118]) pin(x,y,2.5,1.85,3.5);
        for (let i=0;i<4;i++) {
          const z=near+(i+.5)*width/4;
          const diamond=r=>[[x,107,z-width/8+r],[x,119-r,z],
            [x,107,z+width/8-r],[x,95.5+r,z]];
          lead(diamond(0),diamond(1));
        }
      }
    }
    if (!modern && !front) span(BRONZE,125.5,2.5,3,2,2);
    // Only the rear section carries the wet wall and its entire supply.
    if (back) return;
    drain(3.65,30);
    span(WHITE,5,62,1,122.5,3);
    span(BRONZE,125.5,59,3,2,1);
    if (gothic) {
      for (const x of [13,51]) lancet(x,6,60.3,9.35,116);
    }
    if (period) {
      for (const x of [14,50]) star(x,88,60.36,6.3);
      for (const y of [12,108,112]) span(BRONZE,y,60.2,3,1,.6);
    }
    const riser=base.length;
    if (modern) {
      box(BRONZE,32,64,57,2.4,61,2.4);
      box(BRONZE,32,123,42.9,2.4,2.1,25.8);
      box(BRONZE,32,120,30,21,3,21);
    } else {
      pipe(32,1.35,[[64,57],[122,57],[125,54],[125,33],[123,30],[122,30]]);
      form(BRONZE,32,30,style,[[120,11],[121.6,11],[123,6],[124,2]]);
      for(const y of [76,106]) {
        pin(32,y,57,2,2);
        box(BRONZE,32,y,59.5,2,2,2.6);
      }
    }
    // The riser enters the valve body. Leave this end open at the joint
    // so it can also meet the straight riser of a taller shower.
    while (base[riser].pts.every(p=>p[1]===64)) base.splice(riser,1);
    // Keep all valve controls together on the tray section. Their top
    // three units protrude above it even when the shower head moves up.
    if (!icon) mesh=controls;
    box(BRONZE,32,59,58,22,8,5);
    for(const x of [25,39]) {
      box(BRONZE,x,60.5,53,4,5,5);
      box(WHITE,x,61,50,3,4,1);
      if (!modern) box(BRONZE,x,62,49.25,8,1.5,1.5);
    }
    if (icon) return;
    for (const [radius,count,phase] of [[8,8,0],[4,4,PI/4],[0,1,0]]) {
      for(let i=0;i<count;i++) {
        const x=32+radius*cos(phase+i*TAU/count), z=30+radius*sin(phase+i*TAU/count);
        mesh=base;
        pin(x,119.5,z,.64,.5);
        mesh=on;
        form(JET,x,z,'box',[[4,.145],[119.55,.145]]);
      }
    }
  }
  switch (type) {
    case 'shower_cubicle': shower(); break;
    case 'bath': bath(); break;
    case 'sink': sink(false); break;
    case 'large_sink': sink(true); break;
    case 'toilet': sanitary(true); break;
    case 'bidet': sanitary(false); break;
  }
  return {base,on,off,controls};
}

// Clip crossing faces once per cell. Preserve winding and use the exact
// same seam on both sides, even for sloping sides of an oval tub.
function clip(quads, axis, second) {
  const result=[];
  for (const {mat,pts} of quads) {
    // A cap exactly on the cut belongs to the solid on its inward side.
    // It must not be emitted again in the adjoining cell.
    if (pts.every(p=>Math.round(p[axis]*256)===64*256)) {
      const u=(axis+1)%3, v=(axis+2)%3;
      const n=(pts[2][u]-pts[0][u])*(pts[3][v]-pts[1][v])
             -(pts[2][v]-pts[0][v])*(pts[3][u]-pts[1][u]);
      if ((n<0)!==second) continue;
    }
    const points=[];
    for (let i=0;i<4;i++) {
      const a=pts[i], b=pts[(i+1)%4];
      if (a===b) continue;
      // Snap cardinal points of the ellipse onto the boundary before
      // classifying. Otherwise sin(pi) can produce a zero-width sliver.
      const u=Math.round((a[axis]-64)*256), v=Math.round((b[axis]-64)*256);
      if (second ? u>=0 : u<=0) points.push(a);
      if (u*v<0) points.push(a.map((p,j)=>j===axis ? 64 : p+(b[j]-p)*(64-a[axis])/(b[axis]-a[axis])));
    }
    if (points.length<3) continue;
    const local=points.map(p=>p.map((v,j)=>j===axis ? Math.max(0,Math.min(64,v-(second?64:0))) : v));
    for (let i=1; i<local.length-1; i+=2) {
      result.push({mat,pts:[local[0],local[i],local[i+1],local[i+2] ?? local[i+1]]});
    }
  }
  return result;
}
// Extrude the actual cut edges of the upper section. This carries the
// leading, lancets, glass, back panel, riser and jets through any number
// of middle cells without repeating a control, shower head or end cap.
function showerMiddle(top) {
  const result=[];
  for (const {mat,pts} of top) {
    for (let i=0;i<4;i++) {
      const a=pts[i], b=pts[(i+1)%4];
      if (a[1]!==0 || b[1]!==0 || (a[0]===b[0] && a[2]===b[2])) continue;
      result.push({mat,pts:[a,b,[b[0],64,b[2]],[a[0],64,a[2]]]});
    }
  }
  return result;
}
for (const style of ['modern','georgian','gothic']) {
  for (const type of ['shower_cubicle','bath','sink','large_sink','toilet','bidet']) {
    const key=style+'_'+type;
    const axis={shower_cubicle:1,bath:2}[type];
    const {base,off}=fixture(style,type,true);
    const icon=base.concat(off);
    const height=type.endsWith('sink') ? 76 : type==='toilet' ? 86 : axis===1 ? 128 : 64;
    if (axis!==undefined || height>64) {
      const scale=64/Math.max(height,type==='large_sink' ? 96 : axis===2 ? 128 : 64);
      for (const q of icon) q.pts=q.pts.map(p=>p.map((v,j)=>
        32+(v-(j===axis ? 64 : j===1 ? height/2 : 32))*scale));
    }
    groups.set(key+'/icon',icon);
    const masks=type==='shower_cubicle' ? 16 : type==='bath' ? 4 : 1;
    for (let joins=0; joins<masks; joins++) {
      for (const counter of type.endsWith('sink') ? [false,true] : [false]) {
        const prefix=key+'/'+(joins ? 'join'+joins+'/' : counter ? 'counter/' : '');
        const {controls,...parts}=fixture(style,type,false,joins,counter);
        for (const [state,quads] of Object.entries(parts)) {
          if (!quads.length) continue;
          // A complete over-height fixture still belongs to one cell. The
          // water projection repeats vertically only at multiples of 64.
          for (const q of quads) {
            const y=q.pts.map(p=>p[1]);
            if (Math.max(...y)>height) throw Error('Too tall: '+prefix);
            if (axis!==1 && q.mat===WATER && Math.min(...y)<64 && Math.max(...y)>64) {
              throw Error('Water crosses a UV tile: '+prefix);
            }
          }
          if (axis===undefined) groups.set(prefix+state,quads);
          else {
            const lower=clip(quads,axis,false), upper=clip(quads,axis,true);
            if (axis===1) {
              if (state==='base') lower.push(...controls);
              groups.set(prefix+state+'3',showerMiddle(upper));
            }
            groups.set(prefix+state,lower);
            groups.set(prefix+state+'2',upper);
          }
        }
      }
    }
  }
}
// FurnitureMeshes reverses each face to orient it in game. Put the
// repeated corner of a clipped triangle last in Indium's vertex order.
for (const mesh of groups.values()) {
  for (const {pts} of mesh) if (pts[2]===pts[3]) {
    pts.pop();
    pts.unshift(pts[0]);
  }
}
writeMeshes(path.join(__dirname,'../../src/main/resources/assets/oikos/bathroom'),groups,({mat})=>{
  const u=mat===BRONZE ? 8 : 2+mat*4;
  return {kind:[2,3,5,6,4][mat],
    uv:[[u-1,7],[u+1,7],[u+1,9],[u-1,9]]};
},32);
