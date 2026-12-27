s=open("../cm/page.html").read().split("\n"); ln=lambda p: next(l for l in s if l.startswith(p))
cap=open("capt.txt").read().replace("TL.forEach(x=>{let c=[],n=0;","TL.filter(x=>x.who==='n').forEach(x=>{let c=[],n=0;").replace("&&x.id==='f1'","&&false")
i=cap.index("caps.forEach((c,i)=>{c.a=")
cap=cap[:i]+"for(let i=caps.length-1;i>0;i--){const a=caps[i-1],b=caps[i];if(a.id===b.id&&b.c.length===1&&!/[،.!؟]$/.test(a.c.at(-1)[0])&&a.c.concat(b.c).map(q=>q[0]).join(' ').length<31){a.c.push(...b.c);caps.splice(i,1)}}\n"+cap[i:]
a="end=t>=L.f1.start-.2,y=end?1300:1452,z=92"; assert a in cap
cap=cap.replace(a,"end=false,y=1560,z=98").replace("hot=c.who==='n'?'#5CC0FF':'#FFC83D'","hot='#FFB52E'").replace("'#050B18'","'#120C08'")
head="""<!doctype html><html><meta charset="utf-8"><style>@font-face{font-family:R;src:url(readex_pro.ttf);font-weight:160 700}@font-face{font-family:O;src:url(outfit.ttf);font-weight:100 900}body{margin:0;background:#000}canvas{display:block}</style><canvas id="c" width="1080" height="1920"></canvas>
<script type="module">
const TL=await(await fetch('tl.json')).json(),L={};TL.forEach(x=>L[x.id]=x);const w=(i,k)=>L[i].w[k][0];
const g=document.getElementById('c').getContext('2d');g.direction='rtl';
"""+ln("const cl=")+"\n"+ln("const back=")+"\n"+ln("const cache=")+"\nawait Promise.all(['700 50px R','600 50px R','400 50px R','700 50px O','600 50px O','800 50px O'].map(f=>document.fonts.load(f,'سبت 80')));\n"
h="\n".join(ln(p) for p in("function txt","const rr","function tag","const grd","function rays","function glow","let rs=9","const confetti"))
b=open("../al/body.js").read(); cutb=lambda a,z:b[b.index(a):b.index(z)]
eng=cutb("const mk=()=>","const cut={b:")+cutb("let C={x:540","function stamp")+"\n"+cutb("function stamp","const curl=(")
def r(a,c):
    global eng
    assert eng.count(a)==1,(eng.count(a),a); eng=eng.replace(a,c)
r("A.globalCompositeOperation='source-over';A.clearRect","if(s.pre)s.pre(k);A.globalCompositeOperation='source-over';A.clearRect")
r("spk.col===BLU?'#0A50FF':spk.col","spk.col===BLU?'#0A50FF':spk.col")
r("s.x.who==='r'||s.x.who==='y'?'#1b1206':'#fff'","col!==RED?'#0b1a30':'#fff'")
r("s.x.id==='e4'?GRN","s.x.id==='zz'?GRN")
r("g.addColorStop" if 0 else "q.addColorStop(1,'rgba(10,6,4,.86)');g.fillStyle=q;g.fillRect(0,1380,1080,540)","q.addColorStop(.75,'rgba(8,5,4,.97)');q.addColorStop(1,'rgba(8,5,4,1)');g.fillStyle=q;g.fillRect(0,1380,1080,540)")
r("const tx=(X-cx)/fit,ty=(Y-y)/fit,","const F=Y<y?-1:1,tx=(X-cx)/fit,ty=(Y-y)/fit,")
r("g.moveTo(bx-38,H/2-6)","g.moveTo(bx-38,F*(H/2-6))"); r("mix(H/2,ty,.55),tx,ty)","mix(F*H/2,ty,.55),tx,ty)"); r("mix(H/2,ty,.45),bx+38,H/2-6)","mix(F*H/2,ty,.45),bx+38,F*(H/2-6))")
r("sy(wy(s,sp.v))-.62*sp.ry/480*s.s*C.z,o)","sy(wy(s,sp.v))+(o.up?.8:-.62)*sp.ry/480*s.s*C.z,o)")
r("s.a=s.c[0][1]-.10;s.b=n&&n.x===s.x?n.c[0][1]-.10:s.x.end+.22;","const nx=TL[TL.indexOf(s.x)+1];s.a=Math.max(s.c[0][1]-.10,s.x.start-.05);s.b=n&&n.x===s.x?n.c[0][1]-.10:Math.min(s.x.end+.22,nx?nx.start-.13:99);")
r("x=240,y=228,r=-.10","x=215,y=318,r=-.10"); r("const q=mix(1.9,1,E(cl(k)))","const q=.80*mix(1.9,1,E(cl(k)))"); r("tag(s,830,228,74","tag(s,850,318,68")
r("sy:mix(960,1190,k)","sy:mix(960,spk&&spk.sy||1190,k)")
p=open("../alC/page.html").read(); e=p[p.index(" else{ // our own ending"):]; e=e[:e.index("\n caption(t);if(")] if "\n caption(t);if(" in e else e[:e.index("\n caption(t)")]
for x,y in(("آه يا ضهري!","رجّعوا دوري!"),("تعبت!","مش أنا!"),("وأنا مالي؟","ارحموني!"),("سيبوني نايمة!","أنا بريء!"),("'الرجل'","'الرقبة'"),("'البطن'","'الكتف'")):
    assert e.count(x)==1,x; e=e.replace(x,y)
BODY=open("body.js").read().replace("//ENGINE",eng).replace("//ENDING",e)
open("page.html","w").write(head+h+"\n"+cap+"\n"+BODY+"\n</script></html>")
