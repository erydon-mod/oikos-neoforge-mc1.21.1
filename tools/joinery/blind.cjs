'use strict';

// A closed run has one continuous wooden face. Keep the seven raised seams,
// cords and their silhouettes, without a pair of hidden caps at every joint.
module.exports = function blind({box,face},position,head) {
  if(head) {
    box('wood',32,62,5,64,4,10);
    face('inlay',[0,60.575,10.05],[64,60.575,10.05],[64,61.125,10.05],[0,61.125,10.05]);
  }
  if(position==='raised') {
    if(head)box('wood',32,59,5,64,2,9);
    return;
  }
  const closed = position==='closed', h = head ? 60 : 64;
  if(closed) {
    box('wood',32,h/2,5,64,h,.7);
    for(let y=8;y<=56;y+=8) {
      const a=x=>[x,y-.28,5.35], b=x=>[x,y,5.78], c=x=>[x,y+.28,5.35];
      face('wood',a(0),a(64),b(64),b(0));
      face('wood',b(0),b(64),c(64),c(0));
      face('wood',a(0),b(0),c(0));
      face('wood',c(64),b(64),a(64));
    }
  } else {
    // The front edge slopes down. Keep half the pitch clear: 8 sin(a) + .7 cos(a) = 4.
    const angle = Math.asin(4/Math.hypot(8,.7))-Math.atan(.7/8);
    for(let i=0;i<(head?7:8);i++)box('wood',32,i*8+4,5,64,.7,8,0,0,angle);
  }
  for(const x of [7,57])box('inlay',x,h/2,closed?5.96:5,.52,h,.42);
};
