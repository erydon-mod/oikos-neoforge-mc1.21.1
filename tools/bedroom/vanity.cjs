'use strict';

// Freestanding dressing tables. The silvered glass is a separate wall piece.
// Desktop height is one metre. Keep the turned feet and stretchers low.
module.exports = function vanity(style,g,columns=1) {
  const {box,lathe,rod,face,panel,frame}=g;
  const W='wood', V='inlay', B='brass', S='shade';
  const signs=[-1,1];
  const single=columns===1, half=columns*32;
  // A single has slim outboard legs. Long tables gain deeper end banks
  // and uninterrupted central work surfaces on the same mouldings.
  const span=single?63.6:half*2-12;
  const ends=single?[]:signs;
  const rectangle=(x,y,w,h)=>[
    [x-w/2,y-h/2],[x+w/2,y-h/2],[x+w/2,y+h/2],[x-w/2,y+h/2]
  ];

  // The inlay shares the surface with the wood. A raised band would extend
  // into the lamp's cell and a second coplanar face would flicker.
  function inlaidTop(depth,height,inset,k) {
    const rim=(x,y,z)=>[[-x,y,z],[x,y,z],[x,y,-z],[-x,y,-z]];
    const edge=(d,y=64)=>rim(span/2-d,y,depth/2-d);
    function ring(m,a,b){
      for(let i=0;i<4;i++){
        const j=(i+1)%4;
        face(m,a[i],a[j],b[j],b[i]);
      }
    }
    const bottom=edge(0,64-height), top=edge(0);
    const outer=edge(inset-k/2), inner=edge(inset+k/2);
    ring(W,bottom,top);
    face(W,...bottom.reverse());
    ring(W,top,outer);
    ring(V,outer,inner);
    face(W,...inner);
  }
  function compass(cx,cy,r,z) {
    for (let i=0;i<8;i++) {
      const a=i*Math.PI/4, c=Math.cos(a), s=Math.sin(a);
      const at=(u,v)=>[cx+r*(u*c-v*s),cy+r*(u*s+v*c),z];
      face(V,at(.21,0),at(.39,-.16),at(i%2?.76:1,0),at(.39,.16));
    }
    box(V,cx,cy,z,.24*r,.24*r,.04,Math.PI/4);
  }
  function ringPull(x,y,z,scale) {
    const r=1.81*scale, cy=y-.16*scale;
    rod(B,[x,cy+r,z],[x,cy+r,z+.46],1.06*scale,10);
    rod(B,[x,cy+r,z+.46],[x,cy+r,z+1.51],.54*scale,8);
    const at=i=>[x+r*Math.sin(i*Math.PI/6),cy+r*Math.cos(i*Math.PI/6),z+1.25];
    for (let i=0;i<12;i++) rod(B,at(i),at(i+1),.325*scale,6);
    box(B,x,cy-r,z+1.25,1.16,.75,.74);
  }
  function drawer(x,y,w,h,z) {
    box(W,x,y,z-.72,w,h,1.44);
    frame(W,rectangle(x,y,w-1.38,h-1.38),z+.13,.59,.39);
    frame(V,rectangle(x,y,w-2.73,h-2.73),z+.035,.19,.1);
    ringPull(x,y,z,Math.min(1,h/7));
  }
  if (style==='georgian') {
    // Breakfront dressing chest. The feet are centred under the end
    // stiles. A pair of smaller drawers flank the broad key drawer.
    for (const s of signs) for (const t of signs) {
      const x=(single?29.5:half-14)*s,z=18*t;
      const profile=[
        [0,1.6],[.47,2.05],[1.31,2.05],[2.35,1.44],
        [4.01,1.24],[19.73,1.91],[20.08,2.35],[20.78,2.35],
        [21.49,1.86],[25,1.66],[26.06,2.12],[27.03,2.55],
        [29.8,3.05],[30.87,2.78],[32.32,2.28],[33.21,2.97],[34.35,2.97]
      ];
      lathe(W,x,z,profile.map(([y,r])=>[y*(single?1.36:1)+(y>4.01?10:0),r*(single?.66:1)]),10);
      if(!single)box(W,x,44.73,z,6.5,1.2,6.5);
    }
    for (const s of ends) {
      const x=s*(half-20.5);
      box(W,x,52.77,-1.2,22,15.67,42.5);
      box(W,x,45.58,0,22.8,1.75,44);
      box(W,x,46.76,0,22.5,.68,44.6);
      box(S,x,53.54,20.36,21,13.1,1.05);
      drawer(x,53.56,20.3,12.36,22.22);
      for (const sign of signs) compass(x+sign*6,53.53,2,22.29);
    }
    // Keep the drop handles clear of the join. Two short drawers over
    // the outer bays flank one full-width shallow drawer per middle bay.
    const clear=single?59.4:2*half-63;
    box(W,0,58.69,.04,clear,4.32,44.5);
    box(S,0,58.52,22.35,clear-.14,3.56,.5);
    box(W,0,56.72,.4,clear,.44,47.8);
    drawer(0,58.56,single?58.9:63.58,3.18,24.02);
    for (const sign of signs) compass(sign*24,58.58,1.04,24.08);
    for (const sign of ends) drawer(sign*(half-48),58.56,31.58,3.18,24.02);
    box(W,0,60.21,0,span-5,.88,46.95);
    box(W,0,61.2,0,span-3.39,1.12,48.3);
    box(W,0,61.99,0,span-1.78,.51,49.43);
    inlaidTop(51.5,1.8,2.55,.42);
    return;
  }

  if (style==='modern') {
    // The two shallow pencil drawers share the straight lines, slim legs
    // and inset finger pulls of the bedside. Leave the full width open.
    const top=single?span:span-4, body=top-2;
    for (const sign of signs) for (const z of [-18.75,18.75])
      box(W,sign*(single?29.5:half-13),28,z,3.2,56,3.2);
    box(W,0,58.92,-1.15,body,5.84,43.7);
    box(W,0,56.1,21.83,body,.2,2.26);
    box(S,0,58.92,20.8,body-2.4,5.84,.2);
    for (const s of signs) box(W,(body/2-.6)*s,58.92,21.83,1.2,5.84,2.26);
    for(let i=0;i<columns;i++){
      const a=Math.max(i*64-half,-body/2+1.2)+.23,b=Math.min(i*64+64-half,body/2-1.2)-.23;
      const x=(a+b)/2;
      panel(W,[[a,56.3],[b,56.3],[b,61.52],[x+6.4,61.52],
               [x+6.4,59.89],[x-6.4,59.89],[x-6.4,61.52],[a,61.52]],21.89,1.98);
      box(B,x,60.1,21.85,12.8,.42,1.88);
    }
    box(W,0,62.92,0,top,2.16,48);
    return;
  }

  // The Gothic leg pairs are braced only front to back. Keep the entire
  // centre block clear below the top for the chair and the sitter’s feet.
  for (const s of signs) {
    const x=s*(single?29.5:half-14);
    for (const t of signs) {
      const z=t*18.64;
      const profile=[
        [0,2.78],[2.24,2.78],[3.29,2.06],[27.43,2.06],
        [28.78,2.51],[30.16,3.16],[31.26,3.16],[31.9,2.79],
        [32.38,3.12],[34.16,3.12]
      ];
      lathe(W,x,z,profile.map(([y,r])=>[y*(single?1.33:1)+(y>3.29?10:0),r*(single?.64:1)]),8);
      if(single)box(W,x,56.71,z,4,4.56,4);
      else box(W,x,45.61,z,6.12,4.56,6.12);
    }
    box(W,x,7.2,0,2.33,2.55,36.5);
    box(W,x,8.69,0,2.57,.49,36.5);
  }

  const diamond=(x,y,w,h)=>[[x-w,y],[x,y-h],[x+w,y],[x,y+h]];
  if(single){
    box(W,0,58.64,0,60.5,4.28,44.8);
    box(W,0,56.8,0,62,.6,45.3);
    for(let i=-3;i<=3;i++){
      frame(V,diamond(i*8,58.2,2.38,1.22),22.44,.34,.27);
      panel(V,diamond(i*8,58.2,.95,.51),22.45,.24);
    }
  }
  for (const s of ends) {
    const x=(half-20.73)*s;
    box(W,x,52.32,-1.2,21.5,15.67,42.7);
    box(W,x,44.4,0,22.54,1.57,44.8);
    box(S,x,52.59,20.43,20.78,14.67,.84);
    box(W,x,52.62,21.33,20.08,13.75,1.69);
    frame(W,rectangle(x,52.62,18.37,11.9),22.32,.88,.84);
    for(const side of signs) {
      const cx=x+side*5.3;
      frame(V,diamond(cx,52.62,2.57,4.76),22.29,.47,.36);
      panel(V,diamond(cx,52.62,.94,1.98),22.27,.27);
    }
    box(B,x,54.87,22.54,2.44,2.44,.84,Math.PI/4);
    rod(B,[x,54.86,22.45],[x,54.86,23.93],.61,8);
    lathe(B,x,23.64,[[48.64,.16],[49.89,.75],[51.23,.4],[54.9,.29]],6);
  }
  box(W,0,60.23,0,span-6,1.2,46.8);
  box(W,0,61.11,0,span-4,.63,48.38);
  box(W,0,62.07,0,span-2.43,1.43,49.95);
  inlaidTop(51.64,1.24,2.52,.5);
};
