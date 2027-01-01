const fs = require("fs");
const sharp = require("sharp");
const rnd = x=>Math.round(x*100)/100;
const hex=x=>'#'+x;
let type,defs,base;
function begin(t){type=t;defs='';base=''}
function shape(t,d,c,b=''){base+='<'+t+' '+d+' fill="'+(c.startsWith('@')?'url(#sw'+type+c.slice(1)+')':hex(c))+'" '+b+'/>'}
function poly(p,c,b){shape('polygon','points="'+p.map(x=>x.map(rnd).join(',')).join(' ')+'"',c,b)}
function path(d,c,b){shape('path','d="'+d+'"',c,b)}
function ellipse(x,y,w,h,c,b=''){shape('ellipse','cx="'+x+'" cy="'+y+'" rx="'+w+'" ry="'+h+'"',c,b)}
function grad(id,c,x=1,y=0){
 const cols=c.split(' ')
 let stops = cols.map((col,i)=>'<stop offset="'+rnd(i/(cols.length-1))+'" stop-color="'+hex(col)+'"/>').join('')
 defs+='<linearGradient id="sw'+type+id+'" x1="0" y1="0" x2="'+x+'" y2="'+y+'">'+stops+'</linearGradient>'
}
function end(){
 let svg='<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96" viewBox="0 0 96 96"><defs>'+defs+'</defs>'+base+'</svg>';
 const dir=__dirname+"/../../src/main/resources/assets/oikos/textures/gui/";
 fs.mkdirSync(dir,{recursive:true});
 sharp(Buffer.from(svg)).png().toFile(dir+type+"_switch.png");
}
function plate(x,y,rx,ry,n=20,start=0){
 return Array.from({length:n},(_,i)=>{let angle=Math.PI*2*(i+start)/n;return [x+rx*Math.cos(angle),y+ry*Math.sin(angle)]});
}
function bevel(outer,inner,ts,flip=false){
 const n=outer.length;
 const cols=ts.split(" ");
 for(let i=0;i<n;i++){
 let j=(i+1)%n, c=cols[Math.round((flip? n/2:0)+i)*cols.length/n|0]; c=cols[(Math.floor((i+.5)*cols.length/n)+(flip?cols.length/2:0))%cols.length];
 let p=[outer[i],outer[j],inner[j],inner[i]];
 poly(p,c,'stroke="'+hex(c)+'" stroke-width=".32"');
 }
}
function inset(points,x,y,k){return points.map(([a,b])=>[x+(a-x)*k,y+(b-y)*k])}
function offset(points,x,y){return points.map(([a,b])=>[a+x,b+y])}
const shine='8c532c 6c351c 522510 794023 a66a3a d18b4b ba7640 985127 724021 b27742 e5ac63 ffdc88 fff1b4 fff8d7 ffe295 f2b457 d89840 b56724 fdc570 d59341';
const edge='7c4a1f 47240b 2d1506 41210c 80481c 945220 9d5c2f 6c3918 602d0c 8f5022 ecad59 f9c477 ffd078 fff7b4 ffd478 c18537 95521c bb813e 9d6223 80461a';
function screw(x,y,gold,angle=30){
 base+='<g transform="translate('+x+' '+y+') rotate('+angle+')">';
 poly(plate(0,.6,4.4,4.6,10),'f5c578','opacity=".55"');
 poly(plate(0,0,4.25,4.25,10),'47230f');
 poly(plate(0,0,3.46,3.5,10),gold?'@s':'@pin');
 poly([[-3.46,-.8],[3.46,-.8],[3.46,.9],[-3.46,.9]],'44200d');
 poly([[-2.84,.72],[2.84,.72],[2.68,1.14],[-2.63,1.14]],'ffd787');
 base+='</g>';
}
function georgian(){
 begin('georgian');
 grad('side','b87226 efb863 8c4616 c07b30 84451b 54260e 562709 884418 311306',.3,.95);
 grad('ring','e59a42 fdc65c b76a21 945417 e0a854 f5cb70 9b591c',.99,.25);
 grad('gold','c78435 f7bb55 fbd682 d28a38 b46728 97551f c5833b eebb6a',.93,.45);
 grad('s','fffada ffbf56 9d551e 68330f',0,1);
 grad('collar','d88326 9c561c e1902f ffe393 ffc461 974d19 532208 e19838');
 grad('tip','6e3617 a35322 d8882d ffd264 fff8c4 e89e44 a55e2b');
 const x=44,y=50;
 const face=(r,c,u=x,v=y)=>poly(plate(u,v,r*.923,r),c);
 let back =plate(x+6,y-4,37.5,40.5);
 poly(back,'3e1b08','stroke="#261505" stroke-width="1"');
 poly(plate(x+5.5,y-4,37.4,39.85),'@side');
 let outer=plate(x,y,37.25,40.4);
 poly(outer,'6e3410');
 bevel(outer,plate(x,y,35.2,38),shine);
 face(38,'@ring');
 face(36.4,'673212');
 bevel(plate(x,y,33.5,36.4),plate(x,y,31.5,33.9),edge,true);
 face(34,'81431b');
 let dome=plate(x-1.5,y+1.5,28.4,30.8)
 bevel(plate(x,y,31.45,34),dome,shine);
 poly(dome,'@gold');
 let m=x-1.5,v=y+1.5;
 face(29.5,'@gold',m,v);
 screw(m-22.5,v,true,37); screw(m+22.5,v,true,-35);
 // Socket
 poly(plate(m+2,v+3,16.5,17.2,16),'431906','opacity=".65"');
 face(17.6,'572806',m,v);
 bevel(plate(m,v,15.9,17.4),plate(m-1,v+1,13.5,14.4),edge);
 face(14.55,'@collar',m-1,v+1);
 face(13.5,'48200a',m-2.7,v+2.2);
 bevel(plate(m-2.7,v+2.2,12.3,13.3),plate(m-2.7,v+2.2,10.1,10.8),shine);
 face(10.75,'2c1507',m-2.7,v+2.2);
 face(8.55,'@s',m-2.7,v+2.2);
 // Turned brass dolly
 base+='<g transform="translate(39 54) rotate(23)">';
 path('M-5 0 L2 -2 L5 -1 L16 22 L15 27 L10 30 L2 28Z','351708','opacity=".66"');
 path('M-5 -1 L-3 -3 L4 -3 L5.5 0 L5 8 L7 16 L-7 16 L-5 8Z','@collar');
 poly([[-6,8],[5.2,8],[6.1,10.4],[3,11],[-5,11],[-6.2,10]],'602e0e');
 poly([[-6,7.8],[-2,7],[3,7],[6,8.3],[4,9],[-4,9]],'ffdf89');
 path('M-7 12 L-4 11 L5 11 L7.5 12.8 L9 21 L6.4 24 L-6.6 24 L-9.2 21Z','@collar');
 path('M-5 11 L-2 11 L-2.5 20 L-6.6 21Z','ffefac');
 path('M-9 20 L-5 18.5 L4.5 18.5 L9 20 L9 23 L6 26 L1 27.6 L-5 26.4 L-9 23Z','6f3612');
 path('M-9 20.5 L-6.5 18.9 L-2 18 L5 18.7 L9 21 L7 24 L1 26 L-4 25 L-8 23Z','@tip');
 path('M-8.5 20 L-3 17.8 L4 18.4 L7 19.7 L0 19.5 L-5 20.5Z','ffefab');
 base+='</g>';
 end();
}
georgian()
function gothic(){
 begin('gothic');
 grad('back','8b5d2d 9a6941 3a2112 533522 71421e 41210a 6c442c 221105',.15,.86);
 grad('base','a37a4b 694028 3e2a20 59351d 82512f 54341d 312011',.53,.97);
 grad('band','e4bb78 9a6731 6c411e e8b86a d49548 86521f a9673a',.35,.76);
 grad('face','6b4021 95663c 714828 3c271b 603c23 4f351f',.7,.7);
 grad('petal','1b130e 382417 624226 2b1c14',.5,.93);
 grad('pin','f3d389 daab5a 7d4820 613514',.15,.85);
 grad('knob','5e3b24 85542c dbb161 ffe4a1 cd8e43 71391a 442919 945525',.98,.16);
 const o=[[45,6],[57,17],[57,22],[65,22],[72,30],[72,37],[83,49],[72,61],[72,69],[65,76],[57,76],[57,81],[45,92],[33,81],[33,76],[25,76],[18,69],[18,61],[7,49],[18,37],[18,30],[25,22],[33,22],[33,17]];
 const inside=k=>inset(o,45,49,k);
 const high='dbad65 b9884b e9bc72 855125 543215 6b461e 55321b 5d391e 4c2d13 6c421e 4c2e17 613e1b 744725 93612d 89582d b78948 906738 b58244 e6b560 b88c53 e1ad56 f9d68f b3844e f5d086';
 const low='b37b38 7c4f26 8a6346 613c20 452512 573419 5b3319 412112 301e0f 462512 452517 4c2913 6d3d20 88532c 784420 8d6239 553821 6e4726 935a29 825635 99662e c48c49 905f32 d59d5e';
 poly(offset(o,6,-4),'@back','stroke="#22130b" stroke-width="1"');
 poly(offset(o,4,-2),'@back');
 poly(offset(o,2,-1),'@back');
 poly(o,'@base');
 bevel(o,inside(.91),high);
 poly(inside(.91),'251307');
 bevel(inside(.86),inside(.81),low,true);
 poly(inside(.81),'@face');
 // Raised quatrefoil arcade
 const arch="M45 17 L55 28 L55 35 L63 35 L72 40 L79 49 L72 58 L63 63 L55 63 L55 70 L45 81 L35 70 L35 63 L27 63 L18 58 L11 49 L18 40 L27 35 L35 35 L35 28Z";
 path(arch,'@petal','stroke="#31180a" stroke-width="4"');
 path(arch,'@petal','stroke="url(#swgothicband)" stroke-width="1.9"');
 for(let j=0;j<4;j++){
 base+='<g transform="rotate('+(j*90)+' 45 49)">';
 path("M45 22 L51 30 L51 34 L48 38 L42 38 L39 34 L39 30Z",'1e1009','stroke="#9b6b37" stroke-width="1"');
 path("M45 23 L47.8 30 L45 34.5 L42.2 30Z",'@band');
 path("M45 23 L45 34.5 L42.2 30Z",'ffd894');
 base+='</g>';
 }
 screw(29,32,false,30); screw(61,66,false,35);
 for(let [x,y] of [[61,32],[29,66]]){
  poly(plate(x,y,3.6,3.6,4),'311b10');
  poly(plate(x,y,2.6,2.6,4),'@pin');
 }
 let p=plate(44,48,15.7,16.4,12,.5);
 poly(offset(p,1.3,2.2),'22130c');
 poly(p,'@band');
 bevel(p,inset(p,44,48,.82),high);
 poly(inset(p,44,48,.82),'392210');
 poly(plate(43.2,48.8,11.5,12.5,12,.5),'@face');
 poly(plate(42.4,48.2,9,10,10),'170f0a');
 poly(plate(41.5,48,7.4,7.8,10),'@pin');
 // Hanging drop handle with amber inlay
 base+='<g transform="translate(41 47) rotate(18)">';
 path("M-4 0 L7 0 L9 12 L16 21 L12 32 L6 38 L-4 22 L0 12Z",'180e08','opacity=".73"');
 path("M-5 0 L0 -3 L5 0 L4 10 L9 17 L9 22 L0 35 L-9 22 L-9 17 L-4 10Z",'@knob','stroke="#462412" stroke-width="1"');
 path("M-6 7 L6 7 L6 11 L-6 11Z",'@pin');
 path("M0 10 L8 18 L8 22 L0 34 L-8 22 L-8 18Z",'@pin','stroke="#623515" stroke-width="1"');
 path("M0 13 L6.5 20 L0 30 L-6.5 20Z",'201507');
 path("M0 16 L3.8 20 L0 26 L-3.8 20Z",'eeb05a');
 path("M0 16 L3.8 20 L0 26Z",'92501e');
 path("M0 16 L0 20 L-3.8 20Z",'ffebb1');
 base+='</g>';
 end();
}
function modern(){
 begin('modern');
 grad('outer','855730 412817 4c2a17 2a1c15',.06,.93);
 grad('face','996c45 754d2d 503322 684327 784928',.86,.59);
 grad('rim','efc888 d8a869 7f4a1d ab7138 f7c47a',.82,.85);
 grad('rock','67412c 5d422f 483329 3a2c24 432d1c 38271b',.74,.73);
 grad('lower','361f0e 593618 84592e 653e22',.63,.56);
 grad('pilot','eaad55 ffeec0 ffe499 cf8a45',.96,.0);
 // Bronze rim
 poly([[13,14],[20,8],[82,8],[82,83],[76,89],[13,89]],'21150f');
 poly([[13,14],[20,8],[82,8],[76,14]],'b68452');
 poly([[13,14],[20,8],[46,8],[32,14]],'d7a66c');
 poly([[76,14],[82,8],[82,82],[76,89]],'@outer');
 // Faceplate
 poly([[13,14],[76,14],[76,89],[13,89]],'@face');
 poly([[13,14],[76,14],[74,16.4],[15.4,16.4]],'@rim');
 poly([[13,14],[15.4,16.4],[15.4,86.6],[13,89]],'b57841');
 poly([[76,14],[76,89],[73.6,86.6],[73.6,16.4]],'452612');
 poly([[13,89],[76,89],[73.6,86.6],[15.4,86.6]],'392317');
 // Inner frame
 poly([[21,22],[68,22],[68,81],[21,81]],'@rim');
 poly([[21,22],[68,22],[66,24],[23,24],[23,79],[21,81]],'29170c');
 poly([[23,24],[66,24],[66,79],[23,79]],'100c08');
 // Rocker, actual dimensions include a bevel across width
 poly([[26,26],[63,26],[63,76],[26,77],[21,59]],'291911');
 poly([[59,34],[63,26],[63,74],[59,79]],'@lower');
 poly([[21,32],[26,26],[63,26],[59,32]],'@rim');
 poly([[21,32],[59,32],[59,79],[21,79]],'@rock');
 poly([[21,32],[59,32],[57.7,33.6],[22.5,33.6]],'d49c5b');
 poly([[21,32],[22.5,33.6],[22.5,76.4],[21,79]],'a37444');
 poly([[21,79],[59,79],[57.7,76.8],[22.5,76.8]],'2c1b0f');
 poly([[59,32],[57.7,33.6],[57.7,76.8],[59,79]],'372317');
 // Thin polished pilot inset
 poly([[30,39],[51,39],[51,44.4],[30,44.4]],'2d1c0c');
 poly([[31,40],[50,40],[50,43.4],[31,43.4]],'@pilot');
 end()
}
gothic();modern();
