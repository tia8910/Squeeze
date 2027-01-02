const puffC=[...Array(90)].map((_,i)=>({x:(i*397)%1080,v:260+(i*53)%260,o:((i*71)%90)/90,c:['#FF5A4D','#36A0FF','#FFC93C','#3ddc84','#fff'][i%5],r:i}));
function bossNow(t,o={}){const[m,w]=talk(t,'k');return{sc:1,op:.72,lx:0,ly:0,br:-.3,bh:-.05,mo:m,w,s:.3,tw:.35,...o,mo:o.mo??m}}
function absNow(t,o={}){const[m,w]=talk(t,'b');return{op:1,br:.3,bh:.1,mo:m,w,s:-.5,...o}}
let FW=null;const sc0=sc;
const belly=(dx=0,dy=0,k=0)=>({x:548,y:1060,r:400,dx,dy,k});
const chest=(k1,k2)=>[{x:412,y:736,r:170,dy:-26*k1,k:.06+.1*Math.abs(k1)},{x:684,y:736,r:170,dy:-26*k2,k:.06+.1*Math.abs(k2)}];
function scene1(t){const a=S0('a2'),z=mix(mix(4.1,3.7,sm(t/3)),1.62,sm(ramp(t,a-.32,.45))),sk=(t<3.1?Math.sin(t*46)*5*talk(t,'b')[0]:0),j=talk(t,'k')[0],cam=[548+sk/z,mix(1066,1010,sm(ramp(t,a-.32,.45))),z+.07*sm(ramp(t,a,4))];
 bodyDraw(36,cam,[belly(0,j*9,.02+.03*j)]);cell(t);g.drawImage(W,0,0);
 const up=sm(ramp(t,a-.05,.3)),lead=W0('a2',3);if(up>0)boss(t,cam,bossNow(t,{op:.62*up,lx:t>lead+.3&&t<lead+1.6?0:.0,ly:t<lead?.55:-.05,br:-.42,s:.25}));
 const p=jail(t,cam,absNow(t,{op:1,lx:Math.sin(t*3)*.25,ly:t>a?-.5:0,grip:Math.sin(t*30)*(t<3.2?1:.2),bh:.25}));
 thrown(t,'b',p,[540,430]);thrown(t,'k',sc(cam)(548,1165),[540,430])}
function scene2(t){const b2=S0('b2'),b3=S0('b3'),c1=S0('c1'),c2=S0('c2'),c3=S0('c3');const close=sm(ramp(t,b3-.25,.35)),in2=sm(ramp(t,c2-.12,.22))*(1-sm(ramp(t,c3-.2,.2))),z=mix(mix(1,1.6,close)+.08*sm(ramp(t,c3-.1,.25)),3,in2),cy=mix(mix(870,1035,close),1045,in2);
 let cr=0;if(t<b3-.05){const q=((t-b2-.1)%.85+.85)%.85/.85;cr=.42*Math.sin(Math.PI*q)**1.5*(t>b2-.75?1:0)}
 const j=talk(t,'k')[0],lg=t>b3&&t<c1-.2?Math.sin((t-b3)*31)*.5+.5:0,cam=[545,cy,z];bodyDraw(36,cam,[belly(0,lg*16+j*7,.02+.05*lg)],cr);
 mat(t);g.save();g.globalAlpha=.5;g.filter='blur(16px) brightness(0)';g.drawImage(W,18,26);g.restore();g.drawImage(W,0,0);
 sc=cm=>(x,y)=>{const u=Math.max(0,1230-y);const X=545+(x-545)*(1+cr*.75*u/1230),Y=u>0?1230-u/(1+cr):y;return sc0(cm)(X,Y)};
 const B=bossNow(t,{op:lg?.35:t>c3-.1?.55:.6,br:lg?.1:-.25,s:lg||t>c3-.1?.9:.35,ly:t>c1&&t<c2?.2:0});boss(t,cam,B);
 const cry=t>b2&&t<b3?1:0,sh2=t>c2&&t<c3;const p=jail(t,cam,absNow(t,{wet:cry||(t>c3?1:0),br:.45,bh:.3,op:1,s:-.8,lx:0,ly:sh2?-.2:0}));
 // the look inside: strong abs, and what lies over them
 const a=sm(ramp(t,W0('c1',2)-.1,.35))*(1-sm(ramp(t,W0('c1',5)-.05,.35)));if(a>0){const S=sc(cam),e=S(547,1000),R=235*z*a;g.save();el(e[0],e[1],R,R*.92);g.clip();const pu=.5+.5*Math.sin(t*9);sc=sc0;bodyDraw(11,[545,cy-30,z],[{x:548,y:930,r:240,k:.05+.09*pu}]);g.fillStyle='#071a3f';g.fillRect(0,0,1080,1920);g.drawImage(W,0,0);g.globalCompositeOperation='multiply';g.fillStyle='rgba(120,190,255,.75)';g.fillRect(0,0,1080,1920);g.globalCompositeOperation='lighter';g.fillStyle=`rgba(40,120,255,${.18+.15*pu})`;g.fillRect(0,0,1080,1920);g.restore();g.strokeStyle='#8fd0ff';g.lineWidth=10;el(e[0],e[1],R,R*.92);g.stroke();g.strokeStyle='rgba(143,208,255,.35)';g.lineWidth=26;el(e[0],e[1],R+16,R*.92+16);g.stroke();
  if(a>.8){solid('البطن بتقوى',540,e[1]+R*.92+75,.78,0,1,...COL.c,800)}}
 sc=sc0;const pl=sm(ramp(t,W0('c1',6)-.05,.25))*(1-sm(ramp(t,c2-.2,.2)));if(pl>0)solid('والكرش مكانه',540,1560,.85*pl,0,pl,...COL.k,800);
 if(t>b2-.1&&t<b3-.1){const n=Math.min(4,Math.floor((t-b2-.1)/.85)),k=((t-b2-.1)%.85);solid(String(196+Math.max(0,n)),890,470,1.25*(1+.35*Math.max(0,1-k/.2)),.08,1,['#fff','#bcd7ff'],'#173a7c',400)}
 thrown(t,'b',p,[540,t<b3?1530:420]);thrown(t,'k',sc0(cam)(548,1165),[540,430]);coach(t,t<b2?1480:345)}
function scene3(t){const d1=S0('d1'),d2=S0('d2'),d3=S0('d3'),d4=S0('d4'),g1=S0('g1');const wide=sm(ramp(t,d2-.25,.35))*(1-sm(ramp(t,d3-.2,.3))),near=(1-sm(ramp(t,d2-.25,.35)))+sm(ramp(t,g1-.15,.25));const z=mix(mix(1.6,.98,wide),2.9,near),cam=[548,mix(mix(1020,830,wide),1055,near),z];
 const j=talk(t,'k')[0],ner=t>d3-.1&&t<d4?1:0,T2=[W0('d2',2),W0('d2',3),W0('d2',5),W0('d2',7)],pk=T2.map(x=>cl((t-x)/.1)*Math.exp(-Math.max(0,t-x)*1.5));
 bodyDraw(36,cam,[belly(ner*Math.sin(t*38)*4,j*8,.02+.03*j),{x:412,y:730,r:170,k:.16*pk[0]},{x:684,y:730,r:170,k:.16*pk[0]},{x:170,y:800,r:170,k:.16*pk[1]},{x:925,y:800,r:170,k:.16*pk[1]}]);gymbg(Math.sin(t*.4)*14,1.05);g.drawImage(W,0,0);const S=sc(cam);
 if(wide>.5){const G2=(x,y,r,a)=>glow(...S(x,y),r*z,a);G2(412,730,190,pk[0]);G2(684,730,190,pk[0]);G2(200,720,190,pk[1]);G2(895,720,190,pk[1]);G2(150,980,150,pk[1]);G2(950,980,150,pk[1]);G2(548,560,230,pk[2]);G2(380,1640,240,pk[3]);G2(720,1640,240,pk[3])}
 boss(t,cam,bossNow(t,ner?{op:1,br:.42,bh:.35,lx:Math.sin(t*7)*.5,s:-.2,sweat:1}:t<d2-.2?{op:.3,br:-.1,s:.3}:t<d3-.2?{op:.85,br:.2,bh:.2,lx:wide?Math.sin(t*2)*.5:0,s:-.1}:{op:.75,br:-.35,ly:.3,s:-.35}));
 const w1=t<d2-.1,p=jail(t,cam,absNow(t,{op:w1?.8:1,br:w1?-.1:.15,bh:.25,lx:w1?Math.sin(t*3.5)*.7:.3,ly:w1?-.35:0,s:w1?-.1:.1}));
 thrown(t,'b',p,[540,450],1.7);thrown(t,'k',S(548,1165),[540,430]);coach(t,wide>.4?1500:345)}
const shot=document.createElement('canvas');shot.width=720;shot.height=1040;
function scene4(t){const g3=S0('g3'),g9=S0('g9'),d5=S0('d5'),slap=W0('d5',3);const cam=[548,1240+sp(t,G5+.1,7,4)*14,1.35];
 const suck=sm(ramp(t,g3-.15,.25))*(1-ramp(t,G5,.10)),bl=sp(t,G5,5.5,3.2),j=talk(t,'k')[0];
 const bite=sm(ramp(t,G8+.5,.4))*(1-sm(ramp(t,g9+1,.4)));
 bodyDraw(mix(mix(36,27.5,suck),34.5,sm(ramp(t,SW,.6))),cam,[belly(0,-26*suck+j*7+bl*26,-.10*suck+.13*Math.max(0,bl)+.02+.03*j+sp(t,g9-.18,9,6)*.1)]);gymbg(0,1.1);g.drawImage(W,0,0);const S=sc(cam);
 let B={op:.8,br:-.2,ly:.75,s:-.1};if(t>g3-.15&&t<G5)B={op:1,br:.35,bh:.35,ly:.3+.4*Math.sin(t*5),lx:Math.sin(t*9)*.25,s:-.5,red:cl((t-g3)/5)*.9,sweat:1,mo:t>E0('g3')+.05?0:undefined,w:0};else if(t>=G5&&t<G6)B={op:.45,br:.42,bh:.1,ly:.1,s:-.7,w:.6};else if(t>=G6&&t<S0('g7'))B={op:.9,br:.1,ly:.85,s:-.2};else if(t>=g9-.2&&t<EATS)B={op:1,br:.4,bh:.55,ly:-.05,s:-.6,sweat:1};else if(t>=EATS&&t<d5-.05)B={op:.8,br:-.55,bh:-.1,ly:.3,s:-.5};else if(t>=d5-.05&&t<slap)B={op:.95,br:.35,bh:.2,ly:.85,s:-.4};else if(t>=slap)B={op:t<slap+.3?.15:.9,br:.45,bh:.2,ly:t>SW?.9:.1,s:-.8,sweat:.6};
 if(B.mo===undefined)delete B.mo;B=bossNow(t,B);B.sc=1-.12*suck;boss(t,cam,B);
 const g7=t>S0('g7')-.1&&t<G8,happy=g7||t>SW||t>G8+.6&&t<g9+1;const p=jail(t,cam,absNow(t,{op:1,ly:t>G6?.7:.1,br:happy?.1:.25,bh:happy?.4:.2,s:happy?.9:-.2}));
 if(t>G5&&t<G5+.9){const k=(t-G5)/.9;g.save();g.globalAlpha=1-k;for(let i=0;i<9;i++){const a=(i-4)*.28+Math.PI/2,q=S(548,1168),R=110+k*560;g.fillStyle='rgba(255,255,255,.55)';el(q[0]+Math.cos(a)*R*1.3,q[1]+Math.sin(a)*R*.5,60+70*k,42+50*k);g.fill()}g.restore()}
 const inn=back(ramp(t,S0('g2')-.05,.4)),py=mix(2000,950,inn)+sp(t,G5+.12,8,5)*22+sp(t,slap,9,7)*14,rot=mix(.25,0,inn)+Math.sin(t*1.3)*.008;
 const s=shot.getContext('2d');s.drawImage(c,120,370,840*.86,1040*.86*840/720*.86,0,0,720,1040);
 phone(t,540,py,.95,rot,shot);
 // the cartoon hand that holds it
 if(inn>0){const hy=py+560;for(const d of[-1,1]){g.fillStyle='#f6f8fc';g.strokeStyle='#1a1f2e';g.lineWidth=7;for(let i=0;i<(d>0?4:1);i++){g.beginPath();g.roundRect(d>0?842:150,hy+(d>0?i*66:20),d>0?100:96,d>0?58:150,30);g.fill();g.stroke()}}}
 // taps and hands
 const hand=(a,b,x,y)=>{const k=sm(ramp(t,a,.22))*(1-sm(ramp(t,b,.2)));if(k>0)arm(1130,1750,x,y,-60,120,-.55,true,k)};hand(W0('g6',0)+.2,W0('g6',2)+.55,565,950+.95*400+30);
 if(t>G8+.1&&t<G8+1.5){const k=sm((t-G8-.35)/.8),q=S(548,1060);if(k>0)solid('‎-300',mix(330,q[0],k),mix(1560,q[1]-60,k),mix(1.5,1.9,Math.sin(k*3.14)),-.12*(1-k),1-ramp(t,G8+1.25,.2),['#FF8A4D','#E5261F'],'#7a0f0b',600)}
 const fl=ramp(t,E0('g9')+.12,.42);if(fl>0&&fl<1)burger(mix(1250,790,fl),mix(300,1440,fl*fl)-260*Math.sin(fl*3.14),mix(2.1,.55,fl),fl*6.3);
 if(t>d5&&t<slap+.9){const k=sm(ramp(t,d5,.5))*(1-sm(ramp(t,slap+.02,.16))),wg=Math.sin(t*16)*36*(t>d5+.5&&t<slap?1:0);if(k>0)arm(985,800,420+wg,1470,60,130,-2.5,true,k);const k2=sm(ramp(t,slap-.22,.2))*(1-sm(ramp(t,slap+.35,.2)));if(k2>0)arm(p[0]-20,p[1]+20,470,1420,-90,118,2.6,false,k2);const im=ramp(t,slap-.02,.35);if(im>0&&im<1){g.save();g.globalAlpha=1-im;g.translate(450,1440);g.strokeStyle='#FFD23C';g.lineWidth=16;g.lineCap='round';for(let i=0;i<9;i++){g.rotate(.698);g.beginPath();g.moveTo(80+im*80,0);g.lineTo(140+im*130,0);g.stroke()}g.restore()}}
 if(t>SW+.3){const k=ramp(t,SW+.3,.6);glow(540,1440,520*back(k),.5*(1-k),'60,230,140')}
 thrown(t,'b',p,[540,335],1.6);thrown(t,'k',S(548,1168),[540,335],1.6);coach(t,312)}
function scene5(t){const d6=S0('d6'),d7=S0('d7'),e=E0('d7')+.05;const k=ramp(t,d7+.1,e-d7-.1),fat=t<d7?mix(34.5,30,ramp(t,d6,d7-d6)):mix(30,11,k**1.15),z=mix(1.0,1.72,sm(ramp(t,d7-.15,.4))),ph=(t-d6)*Math.PI/.44,bob=Math.abs(Math.sin(ph))*22*(1-.4*k),cam=[548,mix(820,1010,sm(ramp(t,d7-.15,.4)))+bob/z,z],j=talk(t,'k')[0];
 bodyDraw(fat,cam,[belly(Math.sin(ph)*12*(1-k),Math.cos(ph*2)*12*(1-k)+j*5,.02)]);street(t);g.save();g.translate(540,1900);g.rotate(Math.sin(ph)*.02);g.translate(-540,-1900);g.drawImage(W,0,0);
 const bx=mix(0,138,sm(k*1.25)),by=mix(0,-45,sm(k*1.25)),s=mix(1,.2,sm(k*1.15));const S=sc(cam),p=jail(t,cam,absNow(t,{op:1,br:.05,bh:.4,s:.9,lx:k>.1?.5:0,ly:k>.1?.3:0}));
 if(t<e)boss(t,cam,bossNow(t,{x:548+bx+Math.sin(t*50)*3*k,y:1060+by,sc:s,op:1,br:.45,bh:.3,s:-.7,lx:t<d7?Math.sin(t*3)*.4:0,sweat:1,red:.3,bo:9}));
 if(t>=e-.02){const q=ramp(t,e-.02,.35),w=S(686,1015);g.save();g.globalAlpha=1-q;g.fillStyle='#fff';for(let i=0;i<8;i++){const a=i*.785;el(w[0]+Math.cos(a)*120*q,w[1]+Math.sin(a)*100*q,44*(1-q*.5),40*(1-q*.5));g.fill()}g.restore()}
 g.restore();
 if(t>d6-.1){const st=Math.floor(mix(2140,9860,ramp(t,d6,e-d6)));g.save();g.globalAlpha=sm(ramp(t,d6,.2));g.fillStyle='rgba(8,22,54,.93)';g.beginPath();g.roundRect(330,1480,420,110,55);g.fill();g.strokeStyle='rgba(54,160,255,.55)';g.lineWidth=3;g.stroke();tx(num(st),455,1537,58,'#5DB8FF','center',800);tx('خطوة',655,1535,42);g.restore()}
 thrown(t,'k',S(548+bx,1165+by),[540,420]);coach(t,1385)}
// faces on the real muscles
function face(t,S,z,ex,y,r,mx,my,R,o){for(const d of[-1,1]){const e=S(mx+d*ex,y);eye(e[0],e[1],r*z,o.op*blink(t,o.bo||0),o.lx||0,o.ly||0,d,o.br,o.bh||0,-r*2.4*z)}const e=S(mx,my);mouth(e[0],e[1],R*z,o.mo,o.w,o.s,0,0)}
function scene6(t){const e1=S0('e1'),e2=S0('e2'),pt=E0('e2')+.05,ti=sm(ramp(t,e2-.3,.35)),z=mix(mix(2.25,2.05,ramp(t,e1,2)),1.62,ti),cam=[548,mix(945,865,ti),z],[m,w]=talk(t,'b'),[n,v]=talk(t,'c'),pa=t>pt?Math.sin((t-pt)*20):0;
 bodyDraw(11,cam,[...chest(pa+sp(t,e2-.15,8,5),-pa),{x:548,y:930,r:220,dy:m*6,k:.03+.05*Math.abs(pa)}]);sky(t);g.drawImage(W,0,0);const S=sc(cam);
 g.save();g.globalCompositeOperation='lighter';g.fillStyle=rg(540,760,900,[[0,`rgba(255,235,170,${.3*(1-ramp(t,e1-.2,1.3))+.05})`],[1,'rgba(0,0,0,0)']]);g.fillRect(0,0,1080,1920);g.restore();
 const wk=sm(ramp(t,e1-.25,.3));face(t,S,z,52,mix(886,925,ti),mix(35,31,ti),548,mix(985,1015,ti),mix(48,42,ti),{op:wk*mix(.35,1,sm(ramp(t,e1+.1,.5))),lx:t>W0('e1',2)&&t<e2-.2?Math.sin(t*5)*.3:0,ly:t>e2-.1&&t<pt?-.8:-.1,br:.05,bh:mix(.35,0,ti),mo:m,w,s:.95});
 if(ti>.2){g.globalAlpha=ti;face(t,S,z,132,728,56,548,792,48,{op:back(ramp(t,e2-.2,.2)),ly:t<pt?.8:0,br:t<pt?.2:.05,bh:.4,mo:n,w:v,s:t>pt?.9:-.1,bo:.8});g.globalAlpha=1}
 // the bars fly off
 const b=ramp(t,e1-.3,.9);if(b<1)for(let i=0;i<4;i++){const q=S(548+(i-1.5)*26,1046);g.save();g.translate(q[0]+(i-1.5)*620*b,q[1]-500*Math.sin(b*2.4)+900*b*b);g.rotate((i-1.5)*7*b);const u=g.createLinearGradient(-10,0,10,0);u.addColorStop(0,'#3d4654');u.addColorStop(.35,'#eef3fa');u.addColorStop(1,'#39404c');g.fillStyle=u;g.beginPath();g.roundRect(-10,-90,20,180,10);g.fill();g.restore()}
 if(t>e1-.2)for(const p of puffC){const k=(t-e1+.2)*.42-p.o*.35;if(k>0&&k<1.3){g.save();g.translate(p.x+Math.sin(t*3+p.r)*40,-60+k*p.v*6.5);g.rotate(t*4+p.r);g.fillStyle=p.c;g.fillRect(-13,-8*Math.cos(t*7+p.r),26,16*Math.cos(t*7+p.r)||1);g.restore()}}
 thrown(t,'b',S(548,985),[540,ti>.5?400:470]);thrown(t,'c',S(548,800),[540,330],1.6)}
const SH=document.createElement('canvas');SH.width=1080;SH.height=1920;
function scene7(t){const f1=S0('f1'),f2=S0('f2'),ef=E0('f1'),rise=sm(ramp(t,f1-.1,1.6)),z=1.16,end=sm(ramp(t,W0('f2',4)-.15,.35));const q=g.createLinearGradient(0,0,0,1920);q.addColorStop(0,'#3a4468');q.addColorStop(.7,'#4a4f70');q.addColorStop(1,'#0c0e18');g.fillStyle=q;g.fillRect(0,0,1080,1920);g.fillStyle=rg(540,760,900,[[0,'rgba(255,206,140,.6)'],[.6,'rgba(160,110,90,.14)'],[1,'rgba(0,0,0,0)']]);g.fillRect(0,0,1080,1920);
 // the shadow on the wall
 const[m,w]=talk(t,'k'),la=t<f1+1.2?Math.sin(t*30)*.5+.5:0,zz=1.36+.08*end,sx=548-Math.sin(t*.9)*10,cam=[sx,1182-mix(1000,0,rise)/zz-la*6,zz];bodyDraw(36,cam,[belly(0,la*14,.06)]);const s=SH.getContext('2d');s.globalCompositeOperation='copy';s.drawImage(W,0,0);s.globalCompositeOperation='source-in';s.fillStyle='#07060c';s.fillRect(0,0,1080,1920);g.save();g.globalAlpha=.9;g.filter='blur(6px)';g.drawImage(SH,0,0);g.restore();
 const S=sc(cam);for(const d of[-1,1]){const e=S(548+d*125,935),o=(t<f1+1.3?.45:.75)*blink(t,.4)*sm(ramp(t,f1+.2,.4));glow(e[0],e[1],170,.7*o,'255,90,30');g.save();g.translate(e[0],e[1]);g.rotate(d*-.0);g.beginPath();g.moveTo(-d*72,18*o+6);g.quadraticCurveTo(0,62*o,d*72,-26*o);g.quadraticCurveTo(d*10,-34*o+14,-d*72,18*o+6);g.fillStyle='#FFB13B';g.fill();g.fillStyle='#200400';el(0,14*o,13,20*o);g.fill();g.restore()}
 {const e=S(548,1130),a=sm(ramp(t,f1+.25,.4)),h=18+m*80;g.save();g.globalAlpha=a;g.translate(e[0],e[1]);g.beginPath();g.moveTo(-190,-26);g.quadraticCurveTo(0,60,190,-26);g.quadraticCurveTo(0,60+h*1.7,-190,-26);g.fillStyle='#FF7A26';g.shadowColor='#ff5a10';g.shadowBlur=40;g.fill();g.restore()}
 // those who were dancing
 const zc=.64,c2=[548,0,zc],tr=t>f1&&t<f2+1?Math.sin(t*44)*2.5:0;bodyDraw(11,[c2[0]+tr,c2[1],c2[2]],[]);g.save();const fl=g.createLinearGradient(0,0,0,0);g.filter='brightness(.72)';g.drawImage(W,0,0);g.restore();
 const S2=sc([c2[0]+tr,c2[1],c2[2]]),sc_=t>f1-.05,lk=t>f1+.9?-.85:0;face(t,S2,zc,132,728,62,548,794,48,{op:1,lx:t<f1+.9?Math.sin(t*6)*.6:0,ly:lk,br:.45,bh:.45,mo:.15,w:.2,s:-.7,bo:.5});face(t,S2,zc,56,928,38,548,1018,46,{op:1,lx:t<f1+.9?-Math.sin(t*6)*.6:0,ly:lk,br:.45,bh:0,mo:.1,w:.3,s:-.8,bo:1.4});
 dim(540,850,520,1350,.6);const sn=1-ramp(t,f1-.28,.25);if(sn>0){g.fillStyle=`rgba(0,0,0,${sn})`;g.fillRect(0,0,1080,1920)}
 if(end>0){const v=g.createLinearGradient(0,760,0,1250);v.addColorStop(0,'rgba(5,11,24,0)');v.addColorStop(1,`rgba(5,11,24,${.96*end})`);g.fillStyle=v;g.fillRect(0,760,1080,1160);g.globalAlpha=end;tx('الحلقة 3',540,1180,50,'#8fd0ff');g.globalAlpha=1;solid('الكرش راجع!',540,1290,1.35*back(end),-.03,end,...COL.k,900);
  const tap=E0('f2')+.35,on2=t>tap,k=back(ramp(t,W0('f2',4)+.1,.3))*(1-.12*Math.exp(-Math.max(0,t-tap)*9)*(on2?1:0));g.save();g.translate(540,1450);g.scale(k,k);g.shadowColor=on2?'rgba(0,0,0,0)':'rgba(255,60,80,.6)';g.shadowBlur=40;g.fillStyle=on2?'#26314a':'#FE2C55';g.beginPath();g.roundRect(-240,-62,480,124,62);g.fill();g.shadowColor='transparent';tx(on2?'✓ تمت المتابعة':'+ متابعة',0,2,58);g.restore();
  const h=sm(ramp(t,tap-.5,.35))*(1-sm(ramp(t,tap+.4,.3)));if(h>0)arm(1120,1850,690,1560-(on2?0:20),-40,130,-.5,true,h)}
 thrown(t,'k',S(548,1130),[540,400],1.8);coach(t)}
const CUTS=[0,S0('b1')-.22,S0('d1')-.3,S0('g2')-.12,S0('d6')-.28,E0('d7')+.38,S0('f1')-.28,1e9],SC=[scene1,scene2,scene3,scene4,scene5,scene6,scene7];
window.render=async t=>{let i=0;while(t>=CUTS[i+1])i++;const H=.15,nx=CUTS[i+1]-t,pv=t-CUTS[i];let k=-1,a=i,b=i;if(i<5&&nx<H){k=.5-.5*nx/H;b=i+1}else if(i>0&&i<6&&pv<H){k=.5+.5*pv/H;a=i-1}
 if(k<0){g.save();SC[i](t);g.restore()}else{k=sm(k);const y=k*1920;for(const[n,o]of[[a,-y],[b,1920-y]]){g.save();g.beginPath();g.rect(0,o,1080,1920);g.clip();g.translate(0,o);SC[n](t);g.restore()}const s=document.createElement('canvas');s.width=135;s.height=240;s.getContext('2d').drawImage(c,0,0,135,240);for(let n=-3;n<=3;n++){g.globalAlpha=.3*Math.sin(k*Math.PI);g.drawImage(s,0,n*55,1080,1920)}g.globalAlpha=1}
 const v=g.createLinearGradient(0,1920,0,1640);v.addColorStop(0,'rgba(4,3,8,.8)');v.addColorStop(1,'rgba(4,3,8,0)');g.fillStyle=v;g.fillRect(0,1640,1080,280);const u=g.createLinearGradient(0,0,0,300);u.addColorStop(0,'rgba(4,8,20,.72)');u.addColorStop(1,'rgba(4,8,20,0)');g.fillStyle=u;g.fillRect(0,0,1080,300);
 g.save();g.globalAlpha=.92;g.shadowColor='rgba(0,0,0,.6)';g.shadowBlur=10;const lh=44,lw=lh*logo.width/logo.height;g.font='600 34px O';g.direction='ltr';g.textAlign='left';const tw=g.measureText('Squeeze Fit').width,x0=540-(lw+12+tw)/2;g.drawImage(logo,x0,150,lw,lh);g.fillStyle='#fff';g.textBaseline='middle';g.fillText('Squeeze Fit',x0+lw+12,174);g.restore();
 const ta=sm(ramp(t,.1,.3))*(1-sm(ramp(t,2.95,.25)));if(ta>0){g.globalAlpha=ta;tx('العضلات بتتكلم · الحلقة 2',540,245,40,'#ffd98a','center',600);g.globalAlpha=1}};
window.snap=q=>c.toDataURL('image/jpeg',q);window.DUR=DUR;window.ready=true;
