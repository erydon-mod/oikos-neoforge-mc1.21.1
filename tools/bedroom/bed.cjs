'use strict';
// Two metres from head to foot. Each extra column adds a full sleeping place.
module.exports=function bed(style,g,columns=1){
 const {box,beam,rod,lathe,face,panel,frame}=g;
 const W='wood',I='inlay',B='brass',L='linen',T='cloth',S='stitch',D='border';
 const pi=Math.PI,C=Math.cos,F=Math.sin,seq=(n,f)=>Array.from({length:n},(_,i)=>f(i));
 const H=32*columns,modern=style==='modern',geo=style==='georgian';
 // Each end and each repeat must have complete panels and motifs. Keep
 // the post clearance at the two outside edges only.
 function bays(margin, count) {
   return seq(columns,i=>{
     const start=i*64-H+(i===0?margin:0),end=(i+1)*64-H-(i===columns-1?margin:0);
     const total=typeof count==='function'?count(end-start):count;
     const pitch=(end-start)/total;
     return seq(total,j=>[start+(j+.5)*pitch,pitch]);
   }).flat();
 }
 const half=H-4.6,deck=modern?17:geo?23:22;
 const cap=(m,x,y,z,a,b,thickness=.27)=>panel(m,[[x,y+b],[x+a,y],[x,y-b],[x-a,y]],z,thickness);
 function star(x,y,z,r){
   for(let i=0;i<8;i++){
     const a=i*pi/4,h=i%2?r*.8:r,pt=(u,v)=>[x+u*C(a)-v*F(a),y+u*F(a)+v*C(a)];
     panel(I,[pt(r*.12,0),pt(r*.38,-r*.137),pt(h,0),pt(r*.38,r*.137)],z,.13)
   }
   cap(B,x,y,z+.02,r*.158,r*.158,.13);
 }
 function crown(path,z,width,depth,m=W){
   // Bevelled moulding following a continuous curve, with mitred corners.
   const rings=path.map(([x,y],i)=>{
     const a=path[Math.max(0,i-1)],b=path[Math.min(path.length-1,i+1)],l=Math.hypot(b[0]-a[0],b[1]-a[1]);
     return [[-.5,-.5],[.5,-.5],[.5,.28],[.34,.5],[-.34,.5],[-.5,.28]].map(([u,v])=>[x-(b[1]-a[1])/l*u*width,y+(b[0]-a[0])/l*u*width,z+v*depth]);
   });
   for(let i=1;i<rings.length;i++) for(let j=0;j<6;j++){
     const k=(j+1)%6;
     face(m,rings[i-1][j],rings[i-1][k],rings[i][k],rings[i][j]);
   }
   for(let i of [0,rings.length-1]){
     const ring=i?rings[i]:rings[i].slice().reverse();
     face(m,...ring.slice(0,4));face(m,ring[0],...ring.slice(3));
   }
 }
 // Continuous rails, recessed platform, and a fine bead under the side.
 box(W,0,deck-3,0,H*2-6,5.8,114);
 for(let sign of [-1,1]){
   box(W,sign*(H-3.8),deck-4,0,4.9,8,116);
   box(W,sign*(H-1.26),deck-6.9,0,.38,.54,116);
   box(I,sign*(H-1.31),deck-1.42,0,.26,.38,116);
 }
 if(modern){
   // The feet, four posts and top rails share one square section.
   const P=H-2.7,Z=61.3,top=137;
   for(let k of [-1,1]){
     for(let j of [-1,1])box(W,k*P,top/2,j*Z,4.1,top,4.1);
     box(W,k*P,top-2.06,0,4.08,4.08,2*Z-4);
     box(W,0,top-2.06,k*Z,P*2-4,4.08,4.08);
     box(W,0,deck-4.1,k*Z,2*P-3.9,8.2,4.02);
   }
   // A single flat panel set back from the posts with a fine shadow line.
   box(W,0,41.6,-Z,2*P-3.96,40.8,2.9);
   box(W,0,19.0,-Z,2*P-3.96,4.1,2.8);
   box(W,0,63.6,-Z,2*P-3.96,2.44,3.4);
   box(W,0,deck-.66,0,2*H-9,.92,118.5);
 }else if(geo){
   // Reeded posts, a tapered shaft between turned collars and acorn finials.
   const P=H-4.55,Z=59.5;
   for(let s of [-1,1])for(let t of [-1,1]){
     const x=s*P,z=Z*t;
     box(W,x,19,z,6.8,10,6.8);
     lathe(W,x,z,[[.7,1.65],[2,2.25],[3.6,2.2],[4.3,1.6],[10.4,2.9],[12,3.2],[13.9,2.5],[14.4,3.5],[15.1,3.5]],12);
     lathe(B,x,z,[[0,1.98],[1.35,1.98]],12);
     lathe(W,x,z,[[23,3.6],[24,3.55],[25,2.64],[27,3.14],[28,2.53],[37,3],[38,3.52],[39.4,3.52],
       [40.1,2.6],[42,2.4],[43,3.23],[44,3.56],[46,3.56],[49,2.98],[51,2.44],[52,2.98],[53,2.98],[54,2.54],[126,1.84],
       [127,2.37],[128,2.37],[129,1.91],[130,2.68],[132,3.26],[133,3.36],[134,2.62],[135,3.45],[136.7,3.55]],12);
     for(let i=0;i<10;i++){
       let a=i*pi/5;
       rod(W,[x+2.48*C(a),53,z+2.48*F(a)],[x+1.78*C(a),126.8,z+1.78*F(a)],.29,4);
     }
     for(const [y,r] of [[38.65,3.62],[52.3,3.06],[127.4,2.48]])lathe(B,x,z,[[y-.29,r],[y+.29,r]],12);
     box(W,x,139,z,7.08,5.7,7.08);
     lathe(W,x,z,[[141.52,3.35],[142.26,3.5],[143,2.24],[144.35,1.56],[145.3,2.26],[146.8,2.78],[148.4,2.56],[150.3,1.32],[151.1,.63]],12);
     lathe(B,x,z,[[144.98,2.52],[145.62,2.6]],12);
     lathe(B,x,z,[[150.21,1.42],[151.37,.86],[151.98,.27]],12);
   }
   // Four rails leave the tester open. Fine brass bead beneath the cornice.
   for(const [m,y,h,d] of [[W,136.32,1.21,5.2],[W,138.77,3.75,4.06],[B,137.39,.45,4.32],[W,140.84,.68,5.46],[W,141.6,.95,6.75]]){
     for(const k of [-1,1]){
       box(m,0,y,k*Z,2*P-6.8,h,d);
       box(m,k*P,y,0,d,h,2*Z-6.8);
     }
   }
   const r=H-5;
   const bow=columns>1?seq(49,i=>{
     const x=Math.max(-r,Math.min(r,(i-24)*4));
     return [x,76+9.3*C(pi*x/64)**4-2.8*F(pi*x/64)**6];
   }).filter(([x],i,a)=>!i||x!==a[i-1][0]):seq(35,i=>{
     const u=(i-17)/17,t=Math.abs(u);
     return [r*u,76+9.3*C(t*pi*.5)**4-4.2*Math.exp(-((t-.84)**2)/.012)];
   });
   panel(W,[[-r,19],...bow,[r,19]],-59.7,4.65);
   crown(bow,-59.3,3.4,6.5);
   crown(bow.map(([x,y])=>[x,y-2.4]),-56.8,1,1.7);
   const inner=bow.slice(3,-3).map(([x,y])=>[x,y-7.5]);
   const outer=[[inner[0][0],41],...inner,[inner.at(-1)[0],41]];
   frame(W,outer,-56.85,2,1.88);
   frame(I,outer,-55.86,.33,.24);
   const cy=61;
   for(const [x] of bays(0,1)){
     const w=columns===1?11.2:16;
     frame(I,[[x,cy+13],[x+w,cy],[x,cy-13],[x-w,cy]],-57.2,.47,.44);
     star(x,cy,-57.16,7.1);
     if(columns>1)for(const s of [-1,1])cap(I,x+s*21,cy,-57.14,1.3,1.1);
   }
   // The foot is low enough for the turned-down counterpane to remain visible.
   box(W,0,25.1,59.55,2*r,20.8,4.7);
   box(W,0,34.75,59.55,2*r,2.1,6.4);
   box(W,0,15.8,59.55,2*r,1.9,5.65);
   box(I,0,33.37,61.94,2*r,.39,.35);
   for(const [x,pitch] of bays(9,1)){
     const h=pitch/2-2;
     const p=[[x-h+2,18.6],[x+h-2,18.6],[x+h,20.6],[x+h,29.7],[x+h-2,31.7],[x-h+2,31.7],[x-h,29.7],[x-h,20.6]];
     frame(W,p,62.25,1.35,1.03);star(x,25.1,62,4.55);
     for(let s of [-1,1])cap(I,x+s*10.5,25.1,62,3.8,.8);
   }
 }else{
   // The panelled back, octagonal show posts and low crested tester take
   // their proportions from the English oak four-poster V&A W.12-1943.
   const r=H-4.6,Z=59.6;
   const arch=(x,y,rise,span)=>{
     const rad=(span*span+rise*rise)/(2*span),theta=Math.atan2(rise,rad-span);
     const left=seq(10,i=>[x-span+rad*(1-C(i*theta/9)),y+rad*F(i*theta/9)]);
     return [...left,...left.slice(0,-1).reverse().map(([a,b])=>[2*x-a,b])];
   };
   // A small blind quatrefoil with pointed leaves cut into the raised field.
   const quatre=(x,y,z,radius)=>{
     const points=seq(4,k=>seq(6,i=>{
       const a=k*pi/2,b=a+pi*(i/6-.5);
       return [x+radius*(C(a)+C(b))*.5,y+radius*(F(a)+F(b))*.5];
     })).flat();
     frame(W,points,z,.98,1.12);
     for(let k=0;k<4;k++){
       const a=k*pi/2,at=(dx,dy)=>[x+radius*(C(a)*dx-F(a)*dy),y+radius*(F(a)*dx+C(a)*dy),z+.07];
       face(I,at(.12,0),at(.42,-.16),at(.79,0),at(.42,.16));
     }
     cap(B,x,y,z+.12,radius*.12,radius*.12,.16);
   };
   for(const side of [-1,1])for(const end of [-1,1]){
     const x=side*r,z=end*Z;
     box(W,x,1.32,z,8.62,2.64,8.62);
     box(W,x,3.36,z,7.94,1.56,7.94);
     box(W,x,10.05,z,6.94,12,6.94);
     lathe(W,x,z,[[15,4.38],[16.6,4.38],[17.8,3.55],[37.45,3.55],[38.1,4],[39.2,4],
       [40.34,3.46],[95,3.46],[96,4.11],[100,4.11],[101,3.38],[133,3.38],[134.85,4.39],[136.8,4.39]],8);
     for(const y of [5,38.54,98,135.46])lathe(B,x,z,[[y-.31,y<6?3.96:4.18],[y+.31,y<6?3.96:4.18]],8);
     // Long chamfered stiles with a pair of carved lozenge stops.
     for(const k of [-1,1]){
       box(W,x+1.06*k,68,z+3.16,.39,53,.48);
       box(W,x+side*3.16,68,z+k*1.06,.48,53,.39);
     }
     cap(I,x,98,z+3.86,1.3,1.68,.24);
     box(W,x,141,z,7.93,9.05,7.93);
     box(W,x,146.38,z,8.46,1.85,8.46);
     lathe(W,x,z,[[147.3,3.87],[148.2,3.67],[149.18,2.47],[151.55,2.1],[154.5,.32]],8);
     lathe(B,x,z,[[153.65,1.04],[154.75,.39]],8);
   }
   // A carved frieze all round the open tester, with a saw-pierced crest.
   for(const side of [-1,1])for(const across of [true,false]){
     const halfRail=(across?r:Z)-3.9;
     const xyz=(a,y,d)=>across?[a,y,side*(Z+d)]:[side*(r+d),y,a];
     const rail=(y,h,w)=>box(W,...xyz(0,y,0),across?2*halfRail:w,h,across?w:2*halfRail);
     rail(141.26,7.98,4.4);rail(137.2,1.15,5.84);rail(145.7,1.49,5.47);rail(146.95,1.46,7.1);
     const count=Math.round(halfRail*.19),step=2*halfRail/count;
     const frieze=across?bays(H-halfRail,w=>Math.round(w/10.5)):seq(count,i=>[(i+.5)*step-halfRail,step]);
     for(const [x,pitch] of frieze){
       const diamond=[[0,3.2],[pitch*.452,0],[0,-3.2],[-pitch*.452,0]].map(([u,v])=>xyz(x+u,141.3+v,2.39));
       for(let j=0;j<4;j++)beam(W,diamond[j],diamond[(j+1)%4],.77,.77);
       const corners=[[0,1.79],[1.35,0],[0,-1.79],[-1.35,0]].map(([u,v])=>xyz(x+u,141.3+v,2.28));
       face(I,...corners);
       for(let k of [-1,1]){
         const d=x+k*pitch*.25;
         const ring=[[-1.91,0],[-1.02,1.45],[0,2.88],[1.02,1.45],[1.91,0]];
         const a=ring.map(([u,v])=>xyz(d+u,147.62+v,-.68));
         const b=ring.map(([u,v])=>xyz(d+u,147.62+v,.68));
         face(W,a[0],a[1],a[3],a[4]);face(W,a[1],a[2],a[3]);
         face(W,b[4],b[3],b[1],b[0]);face(W,b[3],b[2],b[1]);
         for(let t=0;t<4;t++)face(W,a[t],a[t+1],b[t+1],b[t]);
       }
     }
   }
   // Stacked tiers of framed oak panels. Carving sits on a solid field,
   // with a continuous horizontal rail between upper and lower registers.
   box(W,0,68.4,-Z,r*2,101.6,4);
   for(const [y,h,d] of [[39.4,3.1,5.4],[73,4.33,5.4],[107.85,3.86,5.5],[117.87,3.3,5.64],[120.03,1.77,7.16]]){
     box(W,0,y,-Z,r*2,h,d);
     box(W,0,y-h*.47,-56.75,2*r,.67,.86);
   }
   const rect=(x,y,w,h)=>[[x-w,y-h],[x+w,y-h],[x+w,y+h],[x-w,y+h]];
   for(let level=0;level<2;level++){
     const fields=bays(H-r+3.45,level&&columns===1?1:2);
     const cy=level===0?56.07:90.47,fh=level===0?14.6:15;
     for(let j=0;j<fields.length;j++){
       const [x,step]=fields[j],w=step*.5-1.6;
       if(j)box(W,x-step/2,cy,-57.35,2.46,2*fh+1.98,2.22);
       frame(W,rect(x,cy,w,fh),-56.99,1.41,2.13);
       frame(W,rect(x,cy,w-1.4,fh-1.43),-57.16,.81,1.36);
       if(!level){
         const cut=w-2.65;
         const path=[[x-cut,44.5],[x-cut,60.7],[x-cut*.62,60.7],[x-cut*.62,64.2],[x,68.4],
                     [x+cut*.62,64.2],[x+cut*.62,60.7],[x+cut,60.7],[x+cut,44.5]];
         frame(W,path,-56.88,1.08,1.72,false);
         frame(W,[[x,47.3],[x+cut*.55,55.45],[x,64.34],[x-cut*.55,55.45]],-56.92,1.11,1.54);
         cap(I,x,55.6,-57.41,2.09,4.87,.48);
       }else{
         const X=Math.min(w-2.95,15.65);
         frame(W,[[x,cy-12.25],[x+X,cy],[x,cy+12.25],[x-X,cy]],-56.96,1.68,1.53);
         quatre(x,cy,-57.07,Math.min(X*.6,8.41));
         for(const k of [-1,1])for(const s of [-1,1])
           cap(W,x+k*(w-5.04),cy+8.19*s,-57.12,1.62,2.67,1.27);
       }
     }
   }
   for(const [x] of bays(8,w=>Math.round(w/10.5))){
     frame(W,[[x,110.1],[x+3.8,113],[x,115.9],[x-3.8,113]],-56.98,.78,1.18);
   }
   box(W,0,25.9,59.75,r*2,20.8,4.6);
   box(W,0,36.6,59.75,r*2,2.2,6.5);
   box(W,0,15.8,59.75,r*2,2.1,5.84);
   for(const [x,pitch] of bays(H-r+3,2)){
     const u=pitch/2-1;
     const framePts=[[x-u,18.6],...arch(x,23,10,u),[x+u,18.6]];
     frame(W,framePts,62.4,1.6,1.2);
     frame(I,[[x,30.5],[x+5.1,25],[x,19.4],[x-5.1,25]],62.23,.63,.4);
     cap(I,x,25,62.23,1.8,3.1);
   }
 }
 require('./linen.cjs')(g,columns,half,deck,modern);
};
