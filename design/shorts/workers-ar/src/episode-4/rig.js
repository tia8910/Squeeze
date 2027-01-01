// drawing kit and the people of the film
export const cv=document.getElementById('c');export let g=cv.getContext('2d');export const setG=x=>{const o=g;g=x;return o};
export const cl=(x,a=0,b=1)=>Math.max(a,Math.min(b,x)),mix=(a,b,k)=>a+(b-a)*k,P=(t,a,b)=>cl((t-a)/(b-a)),S=x=>x*x*(3-2*x),E=x=>1-Math.pow(1-x,3),I=x=>x*x*x,sin=Math.sin,cos=Math.cos,PI=Math.PI;
export const back=(x,k=1.9)=>x<=0?0:x>=1?1:1+(k+1)*Math.pow(x-1,3)+k*Math.pow(x-1,2);
export const spring=(t,f=3,d=5)=>t<=0?0:1-Math.exp(-d*t)*cos(2*PI*f*t); // settles on 1
export const nz=(t,s=0)=>sin(t*1.7+s)*.5+sin(t*2.9+s*2.3)*.3+sin(t*5.3+s*.7)*.2;
export const rng=s=>()=>(s=s*16807%2147483647)/2147483647;
export const lin=(x0,y0,x1,y1,...c)=>{const q=g.createLinearGradient(x0,y0,x1,y1);c.forEach((v,i)=>q.addColorStop(Array.isArray(v)?v[0]:i/(c.length-1),Array.isArray(v)?v[1]:v));return q};
export const rad=(x,y,r,x2,y2,...c)=>{const q=g.createRadialGradient(x2,y2,0,x,y,r);c.forEach((v,i)=>q.addColorStop(Array.isArray(v)?v[0]:i/(c.length-1),Array.isArray(v)?v[1]:v));return q};
export const at=(x,y,r,sx,sy,f)=>{g.save();g.translate(x,y);if(r)g.rotate(r);g.scale(sx,sy??sx);f();g.restore()};
export const fill=(d,c)=>{g.fillStyle=c;g.fill(typeof d==='string'?new Path2D(d):d)};
export const line=(d,c,w)=>{g.strokeStyle=c;g.lineWidth=w;g.lineCap='round';g.lineJoin='round';g.stroke(typeof d==='string'?new Path2D(d):d)};
export const ell=(x,y,a,b,c,r=0)=>{g.fillStyle=c;g.beginPath();g.ellipse(x,y,Math.max(0,a),Math.max(0,b),r,0,7);g.fill()};
export const rr=(x,y,w,h,r,c)=>{g.beginPath();g.roundRect(x,y,w,h,r);if(c){g.fillStyle=c;g.fill()}};
export const glow=(x,y,r,c,a=1)=>{g.save();g.globalAlpha*=a;g.globalCompositeOperation='screen';g.fillStyle=rad(x,y,r,x,y,[0,c],[.35,c.length>7?c:c+'77'],[1,c.slice(0,7)+'00']);g.fillRect(x-r,y-r,2*r,2*r);g.restore()};
// a round limb: dark edge, body, light side
export function limb(x0,y0,x1,y1,b,w,c){const mx=(x0+x1)/2-(y1-y0)*b,my=(y0+y1)/2+(x1-x0)*b,p=new Path2D(`M${x0},${y0} Q${mx},${my} ${x1},${y1}`);line(p,c[2],w);g.save();g.translate(-w*.07,-w*.09);line(p,c[1],w*.78);g.translate(-w*.08,-w*.09);line(p,c[0],w*.42);g.restore()}
const C={z:{b:['#FFF9B8','#FFE04A','#F2A91E','#9A5A08'],h:['#FFE56B','#FFC21F','#D98300']},p:{b:['#FFC2BE','#FF6A66','#DB2440','#7E0A2A'],h:['#8FC0FF','#2F7BFF','#123F9E']},u:{b:['#FFD08A','#FF9A3D','#E8641E','#A8330F'],h:['#FFFFFF','#DDE6F5','#9FB0CF']},k:{b:['#B8FFF0','#3FE0CF','#16A9A6','#0A5F6C'],h:['#FFE56B','#FFC21F','#D98300']},a:{b:['#D3DEFF','#7F9BFF','#4A64E0','#263391'],h:['#FFE56B','#FFC21F','#D98300']},g:{b:['#E4FFB0','#9BE04A','#5BAA25','#2B6512'],h:['#FFB199','#FF6A4D','#C2331F']},e:{b:['#FFF0DC','#F2CFA8','#CF9A74','#8A5544'],h:['#FFE56B','#FFC21F','#D98300']},v:{b:['#F0D6FF','#B884FF','#7E4BE0','#44208F'],h:['#FFE56B','#FFC21F','#D98300']}};
/* w: x,y ground under the feet; s size; f 1 or -1 facing; ph running phase or null; dy lift; sq squash; tilt; la,ra hands; lf,rf feet;
   ey [x,y] look; bl eyelid 0..1; br brow -1 worried .. 1 angry; m mouth 0..1; mood smile -1..1; prop l/r drawn in hand; sit */
export function worker(w){for(const k in w)if(w[k]===undefined)delete w[k];const c=C[w.c],B=c.b,H=c.h,u=w.c==='u',o={s:1,f:1,dy:0,sq:0,tilt:0,la:[-118,-165],ra:[118,-165],lf:[-40,0],rf:[40,0],ey:[.3,0],bl:0,br:0,m:0,mood:.5,hb:0,...w};
 if(o.ph!=null){const a=o.ph,A=o.stride??1;o.lf=[-14+78*A*cos(a),-Math.max(0,sin(a))*78*A];o.rf=[14+78*A*cos(a+PI),-Math.max(0,sin(a+PI))*78*A];o.dy+=Math.abs(sin(a))*22*A;if(!w.la)o.la=[-96-60*A*cos(a+PI)*-1,-175-30*A*sin(a)];if(!w.ra)o.ra=[104+60*A*cos(a+PI),-185+34*A*sin(a)];if(w.tilt==null)o.tilt=.13*A;o.hb+=Math.abs(cos(a))*9*A}
 const wd=u?1.22:1,sx=1+o.sq*.5,sy=1-o.sq,BY=-o.dy;g.save();g.translate(o.x,o.y);g.scale(o.s*o.f,o.s);
 if(!o.nosh){g.save();g.globalAlpha=.34*(1-cl(o.dy/300));ell(0,6,120*wd,20,'#1B0420');g.restore()}
 g.rotate(o.tilt);const hip=-92+BY*.92,leg=(x,p,k)=>{limb(x*wd,hip,p[0]*wd,p[1]-20,(p[1]<-8?-.22:-.06)-(k?.03:0),30,k?[B[2],B[2],B[3]]:[B[1],B[2],B[3]]);const lift=p[1]<-12;at(p[0]*wd,p[1]-12,lift?.55*cl(-p[1]/60):0,1,1,()=>{fill('M-26,-16 h34 q34,3 38,28 h-72z',lin(0,-16,0,14,'#6B4A8C','#2B1442'));fill('M-27,8 h73 v7 h-73z','#1A0A2C');g.globalAlpha=.4;line('M-16,-9 h20','#fff',4)})};
 leg(-38,o.lf,1);
 const arm=(x,h,k,side)=>{limb(x*1.17*wd,-184+BY,h[0]*wd,h[1]+BY,(side<0?.26:-.26)*(o.elb??(h[1]<-225?-.9:1)),27,k?[B[2],B[2],B[3]]:[B[0],B[1],B[2]]);const hx=h[0]*wd,hy=h[1]+BY;const pr=side<0?o.lp:o.rp;if(pr){g.save();g.translate(hx,hy);pr();g.restore()}ell(hx,hy,23,21,'#C9B3E6');ell(hx-3,hy-4,19,16,'#F7EEFF');ell(hx+12*side,hy-15,8,12,'#F7EEFF',.5*side)};
 if(!o.lfront)arm(-88,o.la,1,-1);
 g.save();g.translate(0,-80+BY);g.scale(wd*sx,sy);g.translate(0,80);
 const body=new Path2D('M-112,-198 C-120,-300 -62,-356 4,-354 C80,-352 120,-296 113,-200 C108,-122 64,-78 0,-78 C-68,-78 -106,-120 -112,-198Z');if(w.c==='p'){fill('M-74,-330 C-58,-392 -22,-412 0,-486 C22,-412 62,-392 82,-330z',lin(-50,-470,60,-340,'#FF7A74','#E8354C','#B5142F'));line('M-26,-392 Q-10,-410 -3,-440','#ffffffaa',8)};fill(body,rad(0,-215,190,-46,-290,B[0],[.28,B[1]],[.72,B[2]],[1,B[3]]));
 g.save();g.clip(body);g.globalAlpha=.55;line('M108,-300 Q136,-190 60,-92','#FFB0E0',12);g.globalAlpha=.5;line('M-88,-222 C-88,-282 -58,-318 -14,-330','#fff',13);g.globalAlpha=.16;ell(20,-120,110,44,'#fff');
 // the coil a cell keeps inside
 g.globalAlpha=.22;line('M-60,-118 q14,-22 28,0 t28,0 t28,0 t28,0',B[3],8);g.globalAlpha=1;
 if(w.c==='e'){fill('M-120,-150 Q0,-116 120,-150 V-60 H-120z',lin(0,-150,0,-70,'#5A6B9A','#2E3A66'));fill('M-34,-138 L0,-104 L34,-138 L20,-146 H-20z','#fff');fill('M-11,-130 h22 l-4,16 l12,36 l-19,14 l-19,-14 l12,-36z','#E23A4E');rr(46,-122,30,20,3,'#FFF3C4');g.restore()}else{
 // tool belt
 fill('M-130,-128 Q0,-92 130,-128 v26 Q0,-62 -130,-102z','#6B3A1E');fill('M-130,-128 Q0,-92 130,-128 v7 Q0,-85 -130,-121z','#9C5E32');g.restore();rr(-20,-112,40,28,7,'#FFD04D');rr(-11,-105,22,14,4,'#6B3A1E')}
 // face
 const fx=26+o.ey[0]*10,fy=-226+o.ey[1]*7;g.save();g.translate(fx,fy);
 for(const e of[-36,36]){const rx=u?25:30,ry=u?27:37;g.save();g.beginPath();g.ellipse(e,0,rx,ry,0,0,7);g.fillStyle='#fff';g.fill();g.clip();ell(e+o.ey[0]*12,o.ey[1]*14+2,u?12:15,u?13:17,'#1C1030');ell(e+o.ey[0]*12+5,o.ey[1]*14-5,5.5,6,'#fff');ell(e+o.ey[0]*12-5,o.ey[1]*14+8,2.6,2.6,'#ffffffaa');const lid=Math.max(o.bl,u?.30:0);if(lid>0){g.fillStyle=B[1];g.fillRect(e-40,-44,80,lid*84);g.fillStyle=B[3];g.fillRect(e-40,-44+lid*84-4,80,5)}g.globalAlpha=.14;g.fillStyle='#401050';g.fillRect(e-40,-44,80,16);g.restore()}
 const bw=u?15:9,by=-50-(u?-8:4)-(o.br<0?-o.br*12:0),bc=u?'#4A2A1C':B[3];line(`M-60,${by-10*o.br+(o.br<0?8:0)} Q-38,${by-14} -14,${by+15*o.br-(o.br<0?6:0)}`,bc,bw);line(`M14,${by+15*o.br-(o.br<0?6:0)} Q38,${by-14} 62,${by-10*o.br+(o.br<0?8:0)}`,bc,bw);
 // mouth
 const m=cl(o.m),mw=26+(o.mood>0?10*o.mood:2)-m*4,my=52,cu=o.mood*14;const mp=new Path2D(`M${-mw},${my-cu*.5} Q0,${my+cu+(m<.06?0:-6*m)} ${mw},${my-cu*.5} Q${mw*.86},${my+cu+m*64} 0,${my+cu+m*66} Q${-mw*.86},${my+cu+m*64} ${-mw},${my-cu*.5}Z`);
 if(m<.06)line(`M${-mw},${my-cu*.5} Q0,${my+cu*1.3} ${mw},${my-cu*.5}`,'#5A0F2C',7);else{fill(mp,'#5A0F2C');g.save();g.clip(mp);ell(2,my+cu+m*62,24,17,'#FF6F8E');rr(-22,my-cu*.5-10,44,14+m*5,5,'#fff');g.restore()}
 if(u){const j=-m*9+(o.mj||0);at(0,34+j,0,1,1,()=>{ell(2,-14,21,16,B[1]);ell(-3,-19,9,6,B[0]);fill('M0,-6 C-18,-16 -46,-10 -66,14 C-72,22 -80,20 -86,14 C-82,36 -58,42 -36,32 C-18,26 -8,18 0,14 C8,18 18,26 36,32 C58,42 82,36 86,14 C80,20 72,22 66,14 C46,-10 18,-16 0,-6Z',lin(0,-14,0,40,'#7A4A30','#3A1D12'));line('M-14,4 Q-38,4 -58,24 M14,4 Q38,4 58,24','#9A6644',4)})}
 if(w.c==='p')at(0,34-m*7,0,1,1,()=>{line('M0,0 C-14,-12 -34,-6 -44,6 C-54,18 -70,12 -66,-4 M0,0 C14,-12 34,-6 44,6 C54,18 70,12 66,-4','#2A0A18',12)});
 if(w.c==='e'){for(const e of[-36,36]){g.strokeStyle='#2A1830';g.lineWidth=8;g.beginPath();g.ellipse(e,0,37,38,0,0,7);g.stroke();g.globalAlpha=.35;line(`M${e-16},-16 l12,-10`,'#fff',6);g.globalAlpha=1}line('M-4,-4 q4,-6 8,0 M73,-4 L104,-14 M-73,-4 L-104,-10','#2A1830',8)}
 g.restore();
 // helmet
 if(w.c==='e'){const h=(o.hr||0)*60;g.save();g.globalAlpha=.6;ell(-34,-326,30,13,'#fff',-.4);g.restore();for(let i=0;i<4;i++)line(`M-84,${-306+i*9} Q${-20+i*8},${-392+i*9-h} ${78-i*6},${-322+i*5}`,'#5A3428',5);fill('M-112,-238 q-26,-34 -4,-66 q22,14 22,58z M112,-238 q26,-34 4,-66 q-22,14 -22,58z','#5A3428')}else
 if(w.c==='z'){const T=o.zt||0,hy=o.hy||0;for(const[x,l,a]of[[-78,96,-.62],[-46,136,-.34],[-10,162,-.08],[28,150,.16],[64,122,.42],[92,86,.72]]){const k=1+.10*sin(T*38+x);at(x*.92,-312+Math.abs(x)*.34+hy*.4,a+.05*sin(T*31+x),1,k,()=>{fill(`M-24,24 L-15,${-l*.45} L-27,${-l*.5} L2,${-l} L10,${-l*.52} L21,${-l*.56} L26,24z`,'#7A3E06');fill(`M-17,20 L-9,${-l*.42} L-17,${-l*.45} L1,${-l*.86} L5,${-l*.46} L14,${-l*.5} L18,20z`,'#FFB51F')})}g.strokeStyle='#2A1450';g.lineWidth=15;g.beginPath();g.arc(2,-236,112,PI*1.06,PI*1.94);g.stroke();rr(-128,-250,32,62,14,'#2A1450');rr(98,-250,32,62,14,'#2A1450');rr(-122,-240,18,42,9,'#36A0FF');rr(106,-240,18,42,9,'#36A0FF')}else if(w.c==='p')at(-4,-284-(o.hb||0)+(o.hy||0),(o.hr||0)-.04,1,1,()=>{fill('M-104,12 C-112,-66 -58,-92 0,-94 C66,-92 112,-62 106,8 Q0,-22 -104,12Z',lin(0,-94,0,12,H[0],H[1],H[2]));fill('M20,-6 Q120,-26 176,14 Q120,22 30,18z',lin(0,-14,0,22,H[1],H[2]));ell(0,-92,13,9,H[2]);rr(-34,-66,68,42,12,'#fff');fill('M0,-62 Q15,-42 0,-32 Q-15,-42 0,-62','#E5243F');g.globalAlpha=.5;line('M-82,-28 Q-72,-64 -46,-76','#fff',8);g.globalAlpha=1});else
 at(0,-278-(o.hb||0)+(o.hy||0),(o.hr||0),1.02,1,()=>{fill('M-106,6 C-108,-94 -46,-134 12,-132 C78,-130 120,-86 116,0 Z',rad(0,-30,150,-34,-96,H[0],[.42,H[1]],[1,H[2]]));fill('M-14,-130 C-34,-92 -38,-40 -36,-2 L40,-4 C42,-50 36,-94 30,-131Z',lin(0,-130,0,0,H[0],H[1]));g.globalAlpha=.5;line('M-36,-4 C-38,-46 -34,-92 -16,-126 M41,-4 C42,-50 38,-92 31,-126',H[2],4);g.globalAlpha=1;g.save();g.globalAlpha=.75;line('M-84,-40 C-76,-82 -54,-104 -34,-114','#fff',10);g.restore();fill('M-130,16 Q0,-26 160,10 q12,24 -12,25 Q0,-2 -116,38 q-24,-2 -14,-22z',lin(0,-16,0,40,H[0],H[1],H[2]))});
 if(u){at(96,-300,-.5,1,1,()=>{rr(-4,-44,10,58,3,'#FF5A4D');fill('M-4,14 h10 l-5,13z','#F2D3A8')})}
 g.restore();leg(38,o.rf,0);if(o.lfront)arm(-88,o.la,0,-1);arm(88,o.ra,0,1);
 if(o.sweat){for(let i=0;i<3;i++){const q=(o.sweat*1.6+i/3)%1;g.globalAlpha=1-q;at((i-1)*70+(i-1)*70*q,-420-70*q+110*q*q,(i-1)*.6,1,1,()=>fill('M0,-16 Q13,6 0,12 Q-13,6 0,-16','#BDF0FF'))}g.globalAlpha=1}
 g.restore()}
export const tea=(t)=>()=>{at(16,-26,0,1.15,1,()=>{g.globalAlpha=.92;fill('M-19,-30 Q-13,0 -17,28 h34 Q13,0 19,-30z',lin(0,-30,0,28,'#E0702A','#7A1E08'));g.globalAlpha=.75;fill('M-20,-40 L-19,-28 h38 l1,-12z','#fff8');line('M-14,-26 Q-10,0 -13,20','#ffffffaa',4);g.globalAlpha=1;ell(0,30,28,6,'#EDE3FF');for(let i=0;i<3;i++){const q=(t*.6+i/3)%1;g.globalAlpha=.5*sin(q*PI);line(`M${-10+i*10},${-46-q*46} q${10*sin(t*3+i)},-12 0,-26`,'#fff',6)}g.globalAlpha=1})};
// muscle fibre as a round tube
export function tube(y,w,c,{x0=-300,x1=2700,a=30,k=.0021,ph=0,st=54,hi=.5,cap=null}={}){const f=x=>y+a*sin(x*k+ph),path=d=>{const p=new Path2D();for(let x=x0;x<=x1;x+=40)x===x0?p.moveTo(x,f(x)+d):p.lineTo(x,f(x)+d);return p},ln=(d,c,lw)=>{g.strokeStyle=c;g.lineWidth=lw;g.lineCap='butt';g.lineJoin='round';g.stroke(path(d))};
 ln(0,c[3],w);ln(-w*.05,c[2],w*.86);ln(-w*.10,c[1],w*.62);ln(-w*.17,c[0],w*.30);
 g.strokeStyle=c[3];for(let x=x0;x<=x1;x+=st){const q=f(x);g.globalAlpha=.30;g.lineWidth=st*.20;g.beginPath();g.moveTo(x,q-w*.49);g.quadraticCurveTo(x+w*.13,q,x,q+w*.49);g.stroke();g.globalAlpha=.13;g.lineWidth=st*.42;g.beginPath();g.moveTo(x+st*.5,q-w*.49);g.quadraticCurveTo(x+st*.5+w*.13,q,x+st*.5,q+w*.49);g.stroke()}
 g.globalAlpha=hi;g.strokeStyle='#fff';g.lineWidth=w*.045;g.lineCap='round';g.setLineDash([260,70,36,420]);g.stroke(path(-w*.34));g.setLineDash([]);g.globalAlpha=hi*.6;ln(w*.44,'#FF9AD0',w*.03);g.globalAlpha=1;return f}
