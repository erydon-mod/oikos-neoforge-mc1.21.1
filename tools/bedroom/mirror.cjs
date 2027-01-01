'use strict';

// Frame and projecting carvings stay within the same 4/64 depth.
// Z=0 is a single continuous silver plane underneath the corner openwork.
module.exports=function mirror(style,{face},columns=1,rows=1,inside=-1){
  const W='wood',V='inlay',G='brass',P='bronze';
  const w=64*columns-3,h=64*rows-3,pi=Math.PI;
  const corners=(d,z)=>[[-w/2+d,1.5+d,z],[w/2-d,1.5+d,z],
    [w/2-d,h+1.5-d,z],[-w/2+d,h+1.5-d,z]];
  function band(a,b,m,loop=true){
    for(let i=0;i<a.length-(loop?0:1);i++){
      const j=(i+1)%a.length;
      face(m,a[i],a[j],b[j],b[i]);
    }
  }
  function moulding(profile){
    if(inside>=0){
      // An exposed diagonal turns a pair of rails back into the same
      // plate. Sweep their actual profile round a 45 degree mitre.
      const sx=inside&1?-1:1,sy=inside&2?-1:1;
      const point=(x,y,z)=>[sx*(x-32),32+sy*(y-32),z];
      const edge=(d,z)=>{
        const path=[point(0,d,z),point(d,d,z),point(d,0,z)];
        return sx===sy?path:path.reverse();
      };
      let previous=edge(1.5,.02);
      const square=[point(0,0,.02),point(1.5,0,.02),point(1.5,1.5,.02),point(0,1.5,.02)];
      face(W,...(sx===sy?square:square.reverse()));
      for(const [d,z,m=W] of profile){
        const next=edge(1.5+d,Math.max(z,.02));
        band(previous,next,m,false);
        previous=next;
      }
      return true;
    }
    let a=corners(0,-2);
    face(W,...a.slice().reverse());
    for(const [d,z,m=W] of profile){
      const b=corners(d,z);
      band(a,b,m);a=b;
    }
    face('mirror',...a);
  }
  // UV axes travel along each rail, then in towards the glass.
  function rails(d,fn){
    const c=corners(d,0);
    for(let i=0;i<4;i++){
      const [x,y]=c[i],[a,b]=c[(i+1)%4],L=Math.hypot(a-x,b-y);
      const u=(a-x)/L,v=(b-y)/L;
      fn((t,r,z)=>[x+t*u-r*v,y+t*v+r*u,z],L,i);
    }
  }
  const around=(n,point)=>Array.from({length:n},(_,k)=>point(k*2*pi/n,k));
  function relief(m,outline,peak){
    for(let i=0;i<outline.length;i++)face(m,outline[i],outline[(i+1)%outline.length],peak);
  }
  if(style==='modern'){
    // A floating sight edge, a fine line of bronze, and paired square keys
    // crossing each mitre. Keep the broad face of the outer rail uninterrupted.
    if(moulding([[0,1.64],[.13,1.77],[1.92,1.77],[2.04,1.65],[2.04,.77],
      [2.36,.77],[2.36,1.09,P],[2.67,1.09,P],[2.67,.77,P],[3.15,.77],
      [3.15,1.21,V],[3.97,1.21,V],[3.97,.55,V],[4.28,.55],
      [4.28,.84],[5.18,.84],[5.18,.28],[5.43,.28,P],[5.43,0,P]]))return;
    rails(0,p=>{
      for(const [t,m] of [[.51,V],[1.09,P]]){
        const len=t===.51?.39:.19;
        const run=t===.51?7.25:4.9;
        const rim=[[t,t],[run,t],[run,t+len],[t+len,t+len],[t+len,run],[t,run]];
        const base=rim.map(([x,y])=>p(x,y,1.77));
        const top=rim.map(([x,y])=>p(x,y,1.835));
        band(base,top,m);
        face(m,top[0],top[1],top[2],top[3]);
        face(m,top[0],top[3],top[4],top[5]);
      }
    });
    return;
  }
  if(style==='georgian'){
    // Ogee outer rail, a sunk frieze for the reliefs, a pearl moulding
    // on the inner edge and a narrow rolled, gilded slip.
    if(moulding([[0,.81],[.32,1.38],[.67,1.56],[1.04,1.49],[1.41,1.09],
      [1.6,.78],[1.86,.63],[2.08,.96,G],[2.45,.96,G],[2.7,.45],
      [6.43,.45],[6.58,.81],[6.81,.81],[6.99,.53],[7.9,.53],[8.11,.92,G],
      [8.34,1.02,G],[8.57,.89,G],[8.78,.38,G],[8.78,0,G]]))return;
    rails(0,(p,L)=>{
      // Nine carved flutes make a scallop shell at each mitre. A scalloped
      // outer lip follows the ridges instead of using a flat fan-shaped decal.
      const tip=(a,r,z)=>p(1.79+r*Math.cos(a),1.79+r*Math.sin(a),z);
      const profile=(t,z)=>Array.from({length:19},(_,j)=>{
        const a=.071+(pi/2-.142)*j/18,crest=j%2;
        const end=7.53+.91*Math.sin(2*a)+crest*.43;
        return tip(a,.43+(end-.43)*t,z+crest*.34*Math.min(1,2*t));
      });
      const layers=[profile(0,1.47),profile(.5,1.56),profile(.94,1.33),profile(1,1.27),profile(1,.05)];
      for(let k=0;k<4;k++)band(layers[k+1],layers[k],k===1?V:k===3?W:G,false);
      for(const i of [0,18]){
        const points=layers.map(a=>a[i]);points.push(tip(i?.5*pi-.071:.071,.43,.08));
        for(let j=1;j<points.length-1;j++)face(W,points[0],points[j],points[j+1]);
      }
      relief(G,around(10,a=>p(1.93+Math.cos(a)*.91,1.93+Math.sin(a)*.91,1.45)),p(1.93,1.93,1.96));
      // Laurel sprays are mirrored around a central compass rose. Whole
      // leaves are inserted as the span changes, preserving the carving scale.
      const firstSpan=L>100?11:0;
      const n=firstSpan?17:Math.max(2,Math.round((L/2-12.6)/4.75));
      for(const dir of [-1,1]){
        const q=(t,v,z)=>p(dir===1?t:L-t,4.565+dir*v,z);
        face(G,q(9.36,-.12,.54),q(L/2-2,-.12,.54),q(L/2-2,.12,.54),q(9.36,.12,.54));
        for(let j=0;j<n;j++)for(const side of [-1,1]){
          const start=j<firstSpan?9.71:firstSpan?62.78:9.71;
          const pitch=j<firstSpan?(62.2-start)/11.12:(L/2-3-start)/(n-firstSpan+.12);
          const t=start+(j<firstSpan?j:j-firstSpan)*pitch;
          const outline=[[0,.12],[.64,.09],[.95,.38],[1.12,1.47],[.8,1.59],[.52,1.5],[.19,.93]]
            .map(([u,v])=>q(t+u*pitch,v*side,.45));
          if(side<0)outline.reverse();
          relief(j%3===0?G:V,outline,q(t+pitch*.56,side*.91,1.16));
        }
      }
      const rose=(s,z)=>around(16,(a,i)=>p(L/2+s*Math.cos(a)*(i%2?1.28:3.12),4.565+s*Math.sin(a)*(i%2?.81:1.84),z));
      band(rose(1,.45),rose(.77,.89),V);
      relief(G,rose(.77,.89),p(L/2,4.565,1.65));
      const beads=Math.round((L-18)/1.32);
      for(let i=0;i<beads;i++){
        const c=9+(i+.5)*(L-18)/beads;
        relief(G,around(6,a=>p(c+.544*Math.cos(a),7.44+.41*Math.sin(a),.53)),p(c,7.44,.94));
      }
    });
    return;
  }
  // Gothic double-roll moulding with raised lozenges and alternating
  // quatrefoils. Match the facets of the doors and the four-poster.
  if(moulding([[0,.55],[.52,1.38],[.87,1.77],[1.22,1.77],[1.88,.74],
    [2.03,1.03],[2.21,1.03,V],[2.39,.34],[6.83,.34],[7.12,.86],
    [7.39,.86,V],[7.61,.39],[8.32,1.51],[8.65,1.51],[9.23,.46],[9.23,0]]))return;
  rails(4.61,(p,L)=>{
    const count=L>100?18:2*Math.round(L/21);
    const position=k=>{
      if(count!==18)return k*L/count;
      const end=(L-64)/2;
      return k<6?k*end/6:k<12?end+(k-6)*64/6:L-(18-k)*end/6;
    };
    for(let k=0;k<count;k++){
      const c=position(k),pitch=position(k+1)-c;
      if(k%2===1){
        const diamond=(a,b,z)=>[p(c+a,0,z),p(c,b,z),p(c-a,0,z),p(c,-b,z)];
        const rim=diamond(pitch*.61,2.14,.34),lip=diamond(pitch*.43,1.73,1.09);
        band(rim,lip,W);
        band(lip,diamond(pitch*.34,1.34,.62),V);
        relief(W,diamond(pitch*.34,1.34,.62),p(c,0,1.41));
        relief(V,diamond(pitch*.19,.83,1.05),p(c,0,1.62));
      }else{
        const factor=k===0?1.58:1;
        const petal=(s,z)=>around(24,(a,j)=>{
          const r=s*factor*[2.17,2.02,1.57,1.19,1.57,2.02][j%6];
          return p(c+r*Math.cos(a),r*Math.sin(a),z);
        });
        band(petal(1,.34),petal(.82,1.28),W);
        band(petal(.82,1.28),petal(.64,.91),V);
        relief(W,petal(.64,.91),p(c,0,1.37));
        const r=.64*factor;
        relief(G,[p(c+r,0,1.23),p(c,r,1.23),p(c-r,0,1.23),p(c,-r,1.23)],p(c,0,1.83));
      }
    }
  });
  // A carved spandrel bridges each upper corner. Roll the arch around a
  // real opening onto the same pane, with pierced quatrefoils in the web.
  for(const side of [-1,1]){
    const origin=w/2-9.23, y=h+1.5-9.23;
    const p=(u,v,z)=>[side*(origin-u),y-v,z];
    function strip(profile,loop=true){
      for(let i=1;i<profile.length;i++){
        const [a,b]=[profile[i-1][0],profile[i][0]];
        const forward=loop ? side>0 : side<0;
        band(forward?a:b,forward?b:a,profile[i][1],loop);
      }
    }
    const reach=18.8;
    const curve=(r,z)=>Array.from({length:19},(_,i)=>{
      const a=pi*i/36;
      // Ease the roll into both rebates without an abrupt end-cap.
      const R=reach+.25+(r-reach-.25)*Math.sin(2*a);
      return p(reach-R*Math.sin(a),reach-R*Math.cos(a),z);
    });
    // Back of the pierced ribs floats a hair in front of the glass.
    const arcs=[[18.99,.075,W],[18.99,.42,W],[18.51,.96,W],[18.2,.96,V],
      [17.87,.74,W],[17.51,1.23,W],[17.23,1.23,W],[16.64,.47,W],[16.64,.075,W]];
    const rings=arcs.map(([r,z,m])=>[curve(r,z),m]);
    strip(rings,false);
    const centre=3.735;
    const outer=(r,z)=>around(32,a=>p(centre+r*Math.cos(a),centre+r*Math.sin(a),z));
    const inner=(s,z)=>around(32,(a,i)=>{
      const r=s*[2.92,2.8,2.46,1.97,1.36,1.97,2.46,2.8][i%8];
      return p(centre+r*Math.cos(a),centre+r*Math.sin(a),z);
    });
    strip([[outer(4.02,.071)],[outer(4.02,.48),W],[outer(3.71,1.41),W],
      [outer(3.51,1.41),V],[outer(3.23,1.12),W],[inner(1,1.12),W],
      [inner(.93,1.29),V],[inner(.85,.58),W],[inner(.85,.071),W]]);
  }
};
