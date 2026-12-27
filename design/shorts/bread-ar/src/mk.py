s=open("../cm/page.html").read().split("\n"); ln=lambda p: next(l for l in s if l.startswith(p))
cap=open("capt.txt").read().replace("TL.forEach(x=>{let c=[],n=0;","TL.filter(x=>x.who==='n').forEach(x=>{let c=[],n=0;").replace("&&x.id==='f1'","&&x.id==='h1'")
i=cap.index("caps.forEach((c,i)=>{c.a=")
cap=cap[:i]+"for(let i=caps.length-1;i>0;i--){const a=caps[i-1],b=caps[i];if(a.id===b.id&&b.c.length===1&&!/[،.!؟]$/.test(a.c.at(-1)[0])&&a.c.concat(b.c).map(q=>q[0]).join(' ').length<31){a.c.push(...b.c);caps.splice(i,1)}}\n"+cap[i:]
cap=cap.replace("/^(من|على|في)$/","/^(من|على|في|زي)$/")
cap=cap.replace("end=t>=L.f1.start-.2,y=end?1300:1452,z=92","end=false,y=1548,z=98").replace("(n>17&&!keep)","(n>17&&!keep&&!/،$/.test(x.txt[i+1]||''))").replace("[،.]$/,''","[،.]+$/,''").replace("hot=c.who==='n'?'#5CC0FF':'#FFC83D'","hot='#5CC0FF'").replace("'#050B18'","'#050B18'")
head="""<!doctype html><html><meta charset="utf-8"><style>@font-face{font-family:R;src:url(readex_pro.ttf);font-weight:160 700}@font-face{font-family:O;src:url(outfit.ttf);font-weight:100 900}body{margin:0;background:#000}canvas{display:block}</style><canvas id="c" width="1080" height="1920"></canvas>
<script type="module">
import * as T from './three/build/three.module.js';
const TL=await(await fetch('tl.json')).json(),L={};TL.forEach(x=>L[x.id]=x);const w=(i,k)=>L[i].w[k][0];
const g=document.getElementById('c').getContext('2d');g.direction='rtl';
"""+ln("const cl=")+"\n"+ln("const back=")+"\n"+ln("const cache=")+"\nawait Promise.all(['700 50px R','600 50px R','400 50px R','700 50px O','600 50px O','800 50px O'].map(f=>document.fonts.load(f,'سبت 80')));\n"
h="\n".join(ln(p) for p in("function txt","const rr","function tag","const grd","function rays","function glow","function phone","let rs=9","const confetti"))
open("page.html","w").write(head+h+"\n"+cap+"\n"+open("body.js").read()+"\n</script></html>")
