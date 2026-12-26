s=open("../cm/page.html").read(); L=s.split("\n")
def ln(p): return next(l for l in L if l.startswith(p))
def between(a,b): i=s.index(a); return s[i:s.index(b,i)]
head="""<!doctype html><html><meta charset="utf-8"><style>@font-face{font-family:R;src:url(readex_pro.ttf);font-weight:160 700}@font-face{font-family:O;src:url(outfit.ttf);font-weight:100 900}body{margin:0;background:#000}canvas{display:block}</style><canvas id="c" width="1080" height="1920"></canvas>
<script type="module">
import * as T from './three/build/three.module.js';
const J=await(await fetch('tl.json')).json(),TL=J.tl,T0=J.T0,HD=await(await fetch('head.json')).json(),L={};TL.forEach(x=>L[x.id]=x);const w=(i,k)=>L[i].w[k][0],D=L;
const g=document.getElementById('c').getContext('2d');g.direction='rtl';
"""+ln("const cl=")+"\n"+ln("const back=")+"\n"+ln("const cache=")+"""
await Promise.all(['700 50px R','600 50px R','400 50px R','700 50px O','600 50px O','800 50px O','200 50px O','300 50px O'].map(f=>document.fonts.load(f,'سبت 80')));
const I={};I.logo=await img('logo-dark.png');I.badge=await img('badge.svg');I.gym=null;
"""
three=between("const R=new T.WebGL","// calendar")
helpers="\n".join(ln(p) for p in("function txt","const rr","function tag","const grd","function rays","function glow","function phone","let rs=9","const confetti","const floor"))
cap=open("capt.txt").read().replace("(/^Fit،$/.test(q)&&x.id==='f1')","(/^Fit،$/.test(q)&&x.id==='d1')").replace("TL.forEach(x=>{let c=[],n=0;","TL.filter(x=>!['a4','b7'].includes(x.id)).forEach(x=>{let c=[],n=0;").replace("end=t>=L.f1.start-.2,y=end?1300:1452","end=t>=L.d1.start-.2,y=end?(t>L.d2.start-.2?1245:1290):t>=L.a2.w[2][0]-.12&&t<L.c1.start-.12?1650:1500")
i=cap.index("caps.forEach((c,i)=>{c.a=")
cap=cap[:i]+"/*MERGE*/for(let i=caps.length-1;i>0;i--){const a=caps[i-1],b=caps[i];if(a.id===b.id&&b.c.length===1&&!/[،.!؟]$/.test(a.c.at(-1)[0])&&a.c.concat(b.c).map(q=>q[0]).join(' ').length<31){a.c.push(...b.c);caps.splice(i,1)}}\n"+cap[i:]
cap=cap.replace("q.replace('النهارده','النهاردة')","q.replace('وبكره','وبكرة')")
body=open("body.js").read()
open("page.html","w").write(head+three+"\n"+helpers+"\n"+cap+"\n"+body+"\n</script></html>")
