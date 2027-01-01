'use strict';
const fs = require('node:fs');
const zlib = require('node:zlib');

// Glass, capsule, ink and stock. All islands are aligned to 16 texels, so the
// fourth mip retains the colour and material of each part of each bottle.
const vintages = [
  ['#16372b','#892e3c','#672b32','#ebdab5'],
  ['#485124','#c49848','#2e462e','#efdfbd'],
  ['#653715','#3e3127','#533326','#dac59b'],
  ['#123d33','#384353','#303f51','#f6ebd1'],
].map(row => row.map(hex=>Array.from(Buffer.from(hex.slice(1),'hex'))));
const gold=[214,162,66], cork=[187,139,84];
const {abs,hypot,exp,atan2,cos} = Math;
const scale=(c,n)=>c.map(v=>Math.max(0,Math.min(255,Math.round(v*n))));
const mix=(c,t,a)=>c.map((v,i)=>Math.round(v*(1-a)+t[i]*a));
const shine=(x,s)=>exp(-(x*x)/(s*s));

function sample(u,v) {
  const row=v>>6, [glass,foil,ink,paper]=vintages[row], y=(v%64)+.5, x=u+.5;
  const grain=((u*43+v*71+u*v*11)%17-8)*.006;
  const gilt=(s=1)=>[scale(gold,s),220,255];
  const enamel=(c,s=1)=>[scale(c,s),185,37];
  const smooth=(c,s=1)=>[scale(c,s),245,10];
  if (u<96) {
    // Label the broad faces of the cylinder. A narrow gleam follows the
    // shoulder and heel, leaving dark green glass visible beyond the paper.
    // Centre each crest on the flat facing out from its 45-degree cradle.
    const lateral=(x+42-.75)%42-21;
    const gleam=shine(lateral+14,1.15)+.55*shine(lateral+11,1.6);
    const base=mix(glass,[190,210,177],.32*gleam+.13*shine(y-55,1.2));
    const dx=abs(lateral),dy=abs(y-31);
    const frame=Math.max(dx/11,dy/15,(dx+dy)/23);
    if (frame>1) return smooth(base,1+grain);
    if (frame>.89 || frame>.72 && frame<.79) return gilt(1+grain);
    // A small crest over paired rules, with a different die for each cellar.
    const crest=[
      abs(y-27)+dx,
      hypot(y-27,lateral)*1.2,
      Math.min(dx*2.7+abs(y-27)*.85, dx+abs(y-27)*3.2),
      Math.max(dx,abs(y-27))*1.35
    ][row];
    if (crest<5) return crest<1.7 ? gilt() : enamel(ink);
    if (dx<6 && y>32 && y<34 || dx<4.5 && y>35 && y<36) return enamel(ink);
    return [scale(paper,1+grain),60,8];
  }
  if (u<128) {
    const glint=shine(x-106,1.5)+.5*shine(x-117,1);
    return smooth(mix(glass,[161,194,166],glint*.27),1.04+.2*shine(y-48,4));
  }
  if (u<160) {
    const shineLine=shine(x-136,1.05)+.55*shine(x-149,1.4);
    if (y>46) return smooth(glass);
    if (y>7 && y<10 || y>16 && y<18 || y>40 && y<45) return gilt(.94+.46*shineLine);
    return enamel(foil,.84+.24*shine(y-12,3)+.65*shineLine+.08*grain);
  }
  if (u<192) {
    const a=x-176,b=y-32,r=hypot(a,b);
    if (r>9.45) return enamel(foil);
    if (r>8.1) return gilt();
    if (r>7.5) return enamel(ink);
    const stamp=abs(a)+abs(b);
    if (stamp<1.9 || stamp>=4.4 && stamp<5.45) return [ink,58,5];
    return [scale(cork,1+grain*2),52,7];
  }
  const a=x-224,b=y-32,r=hypot(a,b),angle=atan2(b,a);
  const ring=.6+.23*cos(16*angle);
  const edge=.29*shine(r-21,1.65)*ring+.16*shine(r-12,1.6);
  const light=.52+.35*Math.min(1,r/17)+.27*shine(r-16,4);
  return smooth(mix(glass,[175,201,173],edge),light);
}

function chunk(name, bytes) {
  const result=Buffer.alloc(bytes.length+12);
  result.writeUInt32BE(bytes.length,0);
  result.write(name,4,4,'ascii');
  bytes.copy(result,8);
  let crc=-1;
  for (const byte of result.subarray(4,-4)) {
    crc^=byte;
    for(let i=0;i<8;i++) crc=(crc>>>1)^(crc&1?0xedb88320:0);
  }
  result.writeUInt32BE(~crc>>>0,result.length-4);
  return result;
}

function writePng(file,size,pixels) {
  const header=Buffer.alloc(13);
  header.writeUInt32BE(size,0);
  header.writeUInt32BE(size,4);
  header.set([8,6],8);
  fs.writeFileSync(file,Buffer.concat([
    Buffer.from([137,80,78,71,13,10,26,10]),
    chunk('IHDR',header),chunk('IDAT',zlib.deflateSync(pixels,{level:9})),chunk('IEND',Buffer.alloc(0))
  ]));
}

module.exports = function write(directory) {
  fs.mkdirSync(directory,{recursive:true});
  const pixels = ['','_s','_n'].map(()=>Buffer.alloc(256*1025));
  for(let v=0;v<256;v++) for(let u=0;u<256;u++) {
    const [rgb,smoothness,reflectance]=sample(u,v), i=v*1025+1+u*4;
    pixels[0].set([...rgb,255],i);
    pixels[1].set([smoothness,reflectance,0,255],i);
    pixels[2].set([128,128,255,255],i);
  }
  for(const [i,suffix] of ['','_s','_n'].entries()) {
    writePng(directory+'/palette'+suffix+'.png',256,pixels[i]);
  }
};
module.exports.writePng = writePng;
