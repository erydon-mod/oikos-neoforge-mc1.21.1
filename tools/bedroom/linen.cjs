// Shaped linen, including a sewn edge and a separate, folded coverlet.
module.exports=function linen({face,box,beam},columns,half,deck,modern){
  const pi=Math.PI,L='linen',T='cloth',D='border',S='stitch';
  function cushion(m,cx,cy,cz,w,h,d,r,angle=0,seam=null,tilt=0){
    const ring=(q,rise)=>{
      let pts=[];
      for(let n=0;n<4;n++){
        const u=(n===0||n===3?1:-1)*(w/2-r),v=(n<2?1:-1)*(d/2-r);
        for(let j=0;j<=4;j++){
          const a=(n+j/4)*pi/2,dx=u*q+Math.cos(a)*r*q,dz=v*q+Math.sin(a)*r*q;
          let y=rise*h;
          const x=dx*Math.cos(angle)-dz*Math.sin(angle),z=dx*Math.sin(angle)+dz*Math.cos(angle);
          pts.push([cx+x,cy+y*Math.cos(tilt)-z*Math.sin(tilt),cz+y*Math.sin(tilt)+z*Math.cos(tilt)]);
        }
      }
      return pts;
    }
    const p=(seam?[[.69,-.5],[.925,-.34],[.989,-.145],[1,-.027],[1,.027],[.989,.145],[.925,.34],[.74,.48]]:[[.96,-.5],[.996,-.39],[1,-.21],[1,.21],[.996,.39],[.96,.5]]).map(a=>ring(...a));
    for(let j=0;j<p.length-1;j++)for(let i=0;i<20;i++){
      let k=(i+1)%20;
      face(j===3&&seam?seam:m,p[j][i],p[j+1][i],p[j+1][k],p[j][k]);
    }
    for(let i=1;i<19;i+=2){
      let a=p[0],b=p.at(-1);
      face(m,a[0],a[i],a[i+1],a[i+2]);face(m,b[0],b[i+2],b[i+1],b[i]);
    }
  }
  const wide=2*half-.2;
  cushion(L,0,deck+5.15,0,wide,10.6,112,3);
  const top=deck+10.45;
  for(let i=0;i<columns;i++){
    const s=Math.sign(i-(columns-1)/2), x=(i-(columns-1)/2)*64-s*2.4;
    const span=columns===1?wide:s===0?64:59.2;
    cushion(L,x,top+6.1,-37,span-5,12.7,31,5.4,s*.035,'piping',.143);
    if(!modern)cushion(D,x,top+6.15,-22,span*.59,9.2,12,3.8,s*.055,T,.55);
  }
  // One uninterrupted blanket follows the mattress over both rails.
  const w=half-.77;
  let section=[[-w-2.4,-5.4],[-w-2.7,.8],[-w-1.6,2.6],[-w,3.2]];
  // Sample a periodic fold at the exact block edges so any two bays
  // can meet without the blanket splitting across a long run.
  for(let x=-32*columns+8;x<w;x+=8)section.push([x,3.45+.24*Math.sin(3*x*pi/32)]);
  section.push([...[w,3.2]],[w+1.6,2.6],[w+2.7,.8],[w+2.4,-5.4]);
  const bands=[[-17,.1,T],[-16,.65,T],[-15,1.84,D],[-12,1.84,D],[-11,1.9,S],[-10.5,1.86,D],[-7,1.75,D],[-6.4,.2,T],[2,.2,T],[26,0,T],[27,.16,S],[28,.19,T],[29,.29,D],[32,.36,D],[33,.28,T],[34,.23,S],[35,.19,T],[47,.05,T],[51,0,T],[54,-.6,T],[55.2,-1.6,T],[55.5,-3,T]];
  const rows=bands.map(([z,b])=>section.map(([x,h])=>[x,top+h+b+.18*Math.cos(x*pi/16+z*.25),z]));
  for(let j=1;j<rows.length;j++)for(let i=0;i<section.length-1;i++){
    let a=rows[j-1],b=rows[j];
    face(bands[j][2],a[i],b[i],b[i+1],a[i+1]);
  }
  for(let row of [rows[0],rows.at(-1)])for(let i=0;i<row.length-1;i++){
    let a=row[i],b=row[i+1],aa=[a[0],Math.min(top-.1,a[1]),a[2]],bb=[b[0],Math.min(top-.1,b[1]),b[2]];
    face(T,a,b,bb,aa);
  }
  for(let k of [0,section.length-1])for(let j=1;j<rows.length;j++){
    let a=rows[j-1][k],b=rows[j][k];
    face(T,a,[a[0]*.954,a[1],a[2]],[b[0]*.954,b[1],b[2]],b);
  }
};
