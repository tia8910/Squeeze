const rg=(x,y,r,st,fx=0,fy=0)=>{const q=g.createRadialGradient(x+fx,y+fy,0,x,y,r);st.forEach(([k,c])=>q.addColorStop(k,c));return q};
const el=(x,y,a,b,r=0)=>{g.beginPath();g.ellipse(x,y,Math.max(a,.1),Math.max(b,.1),r,0,7)};
// one eye: o how open, lx ly look, br brow angle, bh brow height; the lids are the skin above it
function eye(x,y,r,o,lx,ly,side,br,bh,src,wet=0){
 const rx=r,ry=r*1.12;
 g.save();g.globalCompositeOperation='multiply';g.fillStyle=rg(x,y+r*.08,r*1.75,[[0,'#8d5a42'],[.55,'#b58468'],[.72,'#dfbfa9'],[1,'#fff']]);el(x,y+r*.08,r*1.75,r*1.75);g.fill();g.restore();
 g.save();el(x,y,rx,ry);g.clip();
 g.fillStyle=rg(x,y,r*1.15,[[0,'#fffdf8'],[.62,'#f6efe6'],[.88,'#d6bfae'],[1,'#a77c68']],-r*.2,-r*.25);g.fillRect(x-r*2,y-r*2,r*4,r*4);
 g.strokeStyle='rgba(200,60,50,.28)';g.lineWidth=r*.022;for(let i=0;i<5;i++){const a=side*.5+i*.32-1+(side<0?Math.PI:0);g.beginPath();g.moveTo(x+Math.cos(a)*r,y+Math.sin(a)*r*1.1);g.quadraticCurveTo(x+Math.cos(a+.15)*r*.85,y+Math.sin(a+.1)*r*.9,x+Math.cos(a)*r*.68,y+Math.sin(a+.05)*r*.75);g.stroke()}
 const ix=x+lx*r*.42,iy=y+ly*r*.42,ir=r*.47;g.fillStyle=rg(ix,iy,ir,[[0,'#3a1d08'],[.45,'#6e3b12'],[.8,'#a9661f'],[.93,'#5d300c'],[1,'#2a1405']]);el(ix,iy,ir,ir);g.fill();
 g.strokeStyle='rgba(255,205,130,.25)';g.lineWidth=ir*.05;for(let i=0;i<18;i++){const a=i*.349;g.beginPath();g.moveTo(ix+Math.cos(a)*ir*.55,iy+Math.sin(a)*ir*.55);g.lineTo(ix+Math.cos(a)*ir*.88,iy+Math.sin(a)*ir*.88);g.stroke()}
 g.fillStyle='#0b0502';el(ix,iy,ir*.5,ir*.5);g.fill();g.fillStyle='rgba(255,255,255,.95)';el(ix-ir*.34,iy-ir*.4,ir*.24,ir*.2,-.5);g.fill();g.fillStyle='rgba(255,255,255,.55)';el(ix+ir*.36,iy+ir*.4,ir*.11,ir*.11);g.fill();
 if(wet){g.fillStyle='rgba(190,225,255,.6)';g.beginPath();g.ellipse(x,y+ry,rx*.95,ry*(.18+.14*wet),0,Math.PI,0);g.fill()}
 // lids
 const lid=(top)=>{const e=top?mix(ry*1.02,-ry*1.05,o):mix(ry*.9,ry*1.05,1),t=br*side*(top?.55:0);g.save();g.beginPath();
  if(top){g.moveTo(x-rx*1.3,y-ry*1.6);g.lineTo(x+rx*1.3,y-ry*1.6);g.lineTo(x+rx*1.3,y+e*.55+t*rx);g.quadraticCurveTo(x,y+e*(e>0?1.35:1.28),x-rx*1.3,y+e*.55-t*rx)}
  else{g.moveTo(x-rx*1.3,y+ry*1.6);g.lineTo(x+rx*1.3,y+ry*1.6);g.lineTo(x+rx*1.3,y+ry*.5);g.quadraticCurveTo(x,y+ry*(1.36-.35*(1-o)),x-rx*1.3,y+ry*.5)}
  g.clip();g.drawImage(W,0,src);
  g.globalCompositeOperation='multiply';g.fillStyle=rg(x,y,r*1.25,[[0,top?'#fff4ea':'#f3dccb'],[.6,top?'#f0d6c4':'#e2c0aa'],[1,'#b98b72']],-r*.3,-r*.5);g.fillRect(x-r*2,y-r*2,r*4,r*4);g.globalCompositeOperation='source-over';g.restore();
  if(top){g.save();g.lineCap='round';g.strokeStyle='rgba(40,14,6,.85)';g.lineWidth=r*.075;g.beginPath();g.moveTo(x-rx*1.3,y+e*.55-t*rx);g.quadraticCurveTo(x,y+e*(e>0?1.35:1.28),x+rx*1.3,y+e*.55+t*rx);g.stroke();g.strokeStyle='rgba(30,8,0,.22)';g.lineWidth=r*.24;g.globalCompositeOperation='multiply';g.translate(0,r*.14);g.stroke();g.restore()}};
 lid(false);lid(true);g.restore();
 g.strokeStyle='rgba(70,26,12,.75)';g.lineWidth=r*.05;el(x,y,rx,ry);g.stroke();
 // brow: short hairs along a curve
 g.save();g.translate(x,y-ry*1.3-bh*r);g.rotate(br*side);g.lineCap='round';const n=64;for(let i=0;i<n;i++){const k=i/(n-1)*2-1,bx=k*r*.98,by=-Math.cos(k*1.25)*r*.3+r*.08,h=((i*7919)%13)/13;g.strokeStyle=h>.6?'#3a1e0f':'#1e0e07';g.lineWidth=r*.055;const th=r*(.27-.13*Math.abs(k));for(const o of[-.5,.05,.5]){g.beginPath();g.moveTo(bx,by+th*o+th*.25);g.lineTo(bx+side*r*(.14+.06*h),by+th*o-th*(.35+.3*h));g.stroke()}}g.restore();
}
// the mouth: o open, w wide, s smile (+) or sad (-), tw lifts one corner
function mouth(x,y,R,o,w,s,tw=0,rot=0){
 g.save();g.translate(x,y);g.rotate(rot);const a=R*mix(.62,1.02,w),h=R*(.05+o*.8),cu=-s*R*.34,L=[-a,cu-tw*R*.22],Q=[a,cu+tw*R*.22],up=-h*.42+s*R*.1,dn=h*.95+s*R*.16;
 const path=(e=0)=>{g.beginPath();g.moveTo(L[0]-e,L[1]);g.bezierCurveTo(-a*.55,up-e*1.1,-a*.14,up-e*1.25,0,up+R*.03-e*.9);g.bezierCurveTo(a*.14,up-e*1.25,a*.55,up-e*1.1,Q[0]+e,Q[1]);g.bezierCurveTo(a*.62,dn+e*1.35,-a*.62,dn+e*1.35,L[0]-e,L[1]);g.closePath()};
 g.save();g.globalCompositeOperation='multiply';g.fillStyle=rg(0,h*.3,R*1.55,[[0,'#a06a52'],[.5,'#cd9f86'],[.8,'#f0dccf'],[1,'#fff']]);g.scale(1,.72);el(0,h*.3,R*1.55,R*1.55);g.fill();g.restore();
 const e=R*.115;path(e);const q=g.createLinearGradient(0,up-e*1.4,0,dn+e*1.4);q.addColorStop(0,'#a3573f');q.addColorStop(.25,'#8c4331');q.addColorStop(.55,'#9d4f3c');q.addColorStop(.8,'#d38a70');q.addColorStop(1,'#934733');g.fillStyle=q;g.fill();g.strokeStyle='rgba(75,25,14,.55)';g.lineWidth=R*.022;g.stroke();
 g.save();path(0);g.clip();g.fillStyle=rg(0,h*.35,R*1.1,[[0,'#260405'],[.6,'#45090b'],[1,'#6d1a17']]);g.fillRect(-R*2,-R*2,R*4,R*4);
 if(h>R*.1){const ty=cu*.35+up*.55,tw2=a*.74,th=Math.min(R*.25,h*.42);g.fillStyle='#fbf6ec';g.beginPath();g.moveTo(-tw2,ty-R*.4);g.lineTo(tw2,ty-R*.4);g.lineTo(tw2*.96,ty+th*.55);g.quadraticCurveTo(0,ty+th*1.35,-tw2*.96,ty+th*.55);g.fill();g.strokeStyle='rgba(150,120,100,.45)';g.lineWidth=R*.014;for(let i=-3;i<=3;i++){g.beginPath();g.moveTo(i*tw2/3.6,ty-R*.4);g.lineTo(i*tw2/3.7,ty+th*(1.15-.06*i*i));g.stroke()}
  g.fillStyle=rg(0,dn*.98,R*.72,[[0,'#f07f83'],[.6,'#d9565f'],[1,'#a83540']],0,-R*.16);el(0,dn*1.02,a*.58,R*.36);g.fill();g.strokeStyle='rgba(120,20,35,.45)';g.lineWidth=R*.025;g.beginPath();g.moveTo(0,dn*1.02-R*.3);g.lineTo(0,dn);g.stroke();
  const sd=g.createLinearGradient(0,up,0,up+R*.3);sd.addColorStop(0,'rgba(30,0,0,.6)');sd.addColorStop(1,'rgba(30,0,0,0)');g.fillStyle=sd;g.fillRect(-R*2,up-R,R*4,R*1.3)}
 g.restore();
 g.strokeStyle='rgba(255,225,205,.55)';g.lineWidth=R*.035;g.lineCap='round';g.beginPath();g.moveTo(-a*.3,dn+e*.35);g.quadraticCurveTo(0,dn+e*.72,a*.3,dn+e*.35);g.stroke();
 g.strokeStyle='rgba(85,32,18,.6)';g.lineWidth=R*.035;for(const[p,d]of[[L,-1],[Q,1]]){g.beginPath();g.arc(p[0]+d*e*.5,p[1],R*.13,d<0?2:-1.1,d<0?4.2:1.1);g.stroke()}
 g.restore()}
// a thin cartoon arm with a white glove. pt: pointing
function arm(x0,y0,x1,y1,bend,s,rot,pt,k){if(k<=0)return;x1=mix(x0,x1,k);y1=mix(y0,y1,k);const mx=(x0+x1)/2+bend*k,my=(y0+y1)/2+Math.abs(bend)*.35*k;g.save();g.lineCap='round';g.shadowColor='rgba(0,0,0,.45)';g.shadowBlur=22;g.shadowOffsetY=12;
 for(const[w,c]of[[s*.34,'#3b1a0d'],[s*.26,'#c07c58'],[s*.09,'#efbd9b']]){g.lineWidth=w;g.strokeStyle=c;g.beginPath();g.moveTo(x0,y0);g.quadraticCurveTo(mx,my,x1,y1);g.stroke();g.shadowColor='transparent'}
 g.translate(x1,y1);g.rotate(rot);const z=s*mix(.3,1,back(k));g.scale(z,z);g.lineWidth=.07;g.strokeStyle='#1a1f2e';g.lineJoin='round';const wf=()=>{const q=g.createLinearGradient(-.6,-.6,.5,.7);q.addColorStop(0,'#fff');q.addColorStop(.6,'#eef1f7');q.addColorStop(1,'#b6bfd2');return q};g.fillStyle=wf();
 const cap=(a,b,cx,cy,w)=>{g.lineCap='round';g.strokeStyle='#1a1f2e';g.lineWidth=w+.13;g.beginPath();g.moveTo(a,b);g.lineTo(cx,cy);g.stroke();g.strokeStyle='#f6f8fc';g.lineWidth=w;g.stroke()};
 cap(-.05,0,-.42,-.3,.27);if(pt){cap(0,-.3,.02,-1.02,.27);cap(.25,-.25,.3,-.42,.27);cap(.45,-.1,.46,-.25,.25)}else{cap(-.18,-.35,-.3,-.95,.26);cap(.1,-.4,.1,-1.08,.27);cap(.36,-.3,.48,-.88,.25)}
 g.lineWidth=.07;g.strokeStyle='#1a1f2e';g.fillStyle=wf();g.beginPath();g.ellipse(.1,-.05,.52,.5,0,0,7);g.fill();g.stroke();g.beginPath();g.roundRect(-.34,.34,.86,.27,.13);g.fill();g.stroke();g.restore()}