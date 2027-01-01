'use strict';
// Model space uses 64 units per metre, +Y up and +Z towards the viewer.
// Every form can be reduced to flat quads and triangles in Oikos's mesh format.
module.exports=function geometry(emit){
  const add=(p,q)=>p.map((v,i)=>v+q[i]),sub=(p,q)=>p.map((v,i)=>v-q[i]), mul=(p,s)=>p.map(v=>v*s);
  const unit=p=>mul(p,1/(Math.hypot(...p)||1)),cross=([x,y,z],[a,b,c])=>[y*c-z*b,z*a-x*c,x*b-y*a];
  function face(m,...pts){
    if(!m||pts.length<3||pts.length>4||!pts.flat().every(Number.isFinite))throw Error([m,...pts].join(' / '));
    emit(m,pts);
  }
  function box(m,x,y,z,w,h,d,rz=0,ry=0,rx=0){
    const p=[],sa=Math.sin(rx),ca=Math.cos(rx),sb=Math.sin(ry),cb=Math.cos(ry),sc=Math.sin(rz),cc=Math.cos(rz);
    for(let k=0;k<8;k++){
      let u=(k&1?.5:-.5)*w,v=(k&2?.5:-.5)*h,r=(k&4?.5:-.5)*d;
      [v,r]=[v*ca-r*sa,v*sa+r*ca];[u,r]=[u*cb+r*sb,r*cb-u*sb];[u,v]=[u*cc-v*sc,v*cc+u*sc];
      p.push([x+u,y+v,z+r]);
    }
    for(const f of [[4,5,7,6],[1,0,2,3],[6,7,3,2],[0,1,5,4],[1,3,7,5],[0,4,6,2]])face(m,...f.map(i=>p[i]));
  }
  function axes(a,b){
    const d=unit(sub(b,a)),u=unit(cross(d,Math.abs(d[2])>.999?[0,1,0]:[0,0,1]));
    return [u,cross(d,u)];
  }
  function skin(m,A,B){
    for(let i=0;i<A.length;i++){const j=(i+1)%A.length;face(m,A[i],A[j],B[j],B[i])}
  }
  function beam(m,a,b,w,d=w){
    const [u,v]=axes(a,b);
    function section(p){
      return [[-1,-1],[1,-1],[1,1],[-1,1]].map(([x,y])=>add(add(p,mul(u,x*w/2)),mul(v,y*d/2)));
    }
    const A=section(a),B=section(b);
    skin(m,A,B);face(m,...A.reverse());face(m,...B);
  }
  function turned(m,rows,n,u,v){
    let prev;
    for(const [p,r] of rows){
      const ring=Array.from({length:n},(_,i)=>{
        const a=(i+.5)*2*Math.PI/n;
        return add(p,add(mul(u,Math.cos(a)*r),mul(v,Math.sin(a)*r)));
      });
      if(prev)skin(m,prev,ring);
      if(!prev||p===rows.at(-1)[0]){
        const end=prev?ring:ring.slice().reverse();
        for(let j=1;j<n-1;j+=2)face(m,end[0],...end.slice(j,j+3));
      }
      prev=ring;
    }
  }
  function rod(m,a,b,r,n=10){turned(m,[[a,r],[b,r]],n,...axes(a,b))}
  function lathe(m,x,z,profile,n=12){turned(m,profile.map(([y,r])=>[[x,y,z],r]),n,[1,0,0],[0,0,-1])}
  function panel(m,path,z,d) {
    // Ear clipping for the concave aprons, pointed arches and drawer pulls.
    const pts=path.slice(), turn=([x,y],[a,b],[c,d])=>(a-x)*(d-y)-(b-y)*(c-x);
    if(pts[0].every((x,i)=>x===pts.at(-1)[i]))pts.pop();
    if(pts.reduce((a,v,i)=>a+turn([0,0],v,pts[(i+1)%pts.length]),0)<0)pts.reverse();
    const loop=pts.map((_,i)=>i), T=[];
    while(loop.length>=3){
      const ear=loop.findIndex((j,n)=>{
        const i=loop.at(n-1),k=loop[(n+1)%loop.length];
        const a=pts[i],b=pts[j],c=pts[k];
        if(turn(a,b,c)<=1e-9)return false;
        if(loop.some(t=>t!==i&&t!==j&&t!==k&&turn(a,b,pts[t])>=-1e-9
          &&turn(b,c,pts[t])>=-1e-9&&turn(c,a,pts[t])>=-1e-9))return false;
        T.push([i,j,k]);
        return true;
      });
      if(ear<0)throw Error('Invalid panel '+JSON.stringify(pts));
      loop.splice(ear,1);
    }
    const section=s=>pts.map(([x,y])=>[x,y,z+d*s]);
    const A=section(-.5),B=section(.5);
    if(d>0)skin(m,A,B);
    for(const [i,j,k] of T){face(m,B[i],B[j],B[k]);if(d>0)face(m,A[k],A[j],A[i])}
  }
  function frame(m,pts,z,w,d,closed=true){
    for(let i=0;i<pts.length-(closed?0:1);i++){
      const a=[...pts[i],z],b=[...pts[(i+1)%pts.length],z];
      if(Math.hypot(...sub(a,b))>1e-6)beam(m,a,b,w,d);
    }
  }
  return {box,beam,rod,lathe,face,panel,frame};
};
