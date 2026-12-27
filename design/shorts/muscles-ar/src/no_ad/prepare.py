import json,os,sys,numpy as np,subprocess,shutil
v=sys.argv[1]; D="al"+v; os.makedirs(D,exist_ok=True)
for f in ("mv","gym.jpg","logo-dark.png","badge.svg","readex_pro.ttf","outfit.ttf","sheet.sh"):
    if not os.path.lexists(f"{D}/{f}"): os.symlink(f"../al/{f}",f"{D}/{f}")
SR=48000; tl=json.load(open("al/tl.json")); L={x["id"]:x for x in tl}
H=52.05 if v=="A" else 60.0
keep=[x for x in tl if x["id"] not in ("h1","h2")+(("g1","g2") if v=="A" else ())]
h=L["h2"]; t0=H+1.0; o=t0-h["start"]
keep.append({**h,"start":t0,"end":63.72+o,"w":[[a+o,b+o] for a,b in h["w"][:2]],"txt":["علشان","خاطري!"],"env":h["env"][:35]+[0]*4})
json.dump(keep,open(D+"/tl.json","w"),ensure_ascii=False)
vo=np.fromfile("al/vo.f32",np.float32); end=63.72+o+1.9; out=np.zeros(int(end*SR),np.float32)
z=int((H-.08)*SR); out[:z]=vo[:z]; out[z-1200:z]*=np.linspace(1,0,1200)
c=vo[int(62.50*SR):int(63.80*SR)].copy(); k=int(.06*SR); c[-k:]*=np.linspace(1,0,k); a=int((62.50+o)*SR); out[a:a+len(c)]+=c; out.tofile(D+"/vo.f32")
ex='L.h1={start:%f,end:%f,w:[...Array(6)].map(()=>[%f,%f])};'%(H+.12,H+.5,H+.6,H+.8)
if v=="A": ex+='L.g1=L.h1;L.g2=L.h1;'
m=open("al/mix.py").read().replace('\nc={"b"','\nL["h1"]={"start":%f,"end":%f,"w":[[%f,%f]]*6}\n%s\nc={"b"'%(H+.12,H+.5,H+.6,H+.8,'L["g1"]=L["g2"]=L["h1"]' if v=="A" else ""),1)
if v=="A": m="\n".join(l for l in m.split("\n") if not any(q in l for q in('"g1",1','w("g1",4)-.45','for i in(0,2,4)'))) .replace('"g":s("g1")-.1','"g":s("h1")-.12')
open(D+"/mix.py","w").write(m)
b=open("al/body.js").read()
def r(a,c,n=1):
    global b; assert b.count(a)==n,(b.count(a),a); b=b.replace(a,c)
r("function stamp(ok,k,x=240,y=228","function stamp(ok,k,x=240,y=350"); r("tag(s,830,228,74","tag(s,830,350,74")
r("g.translate(540,310)","g.translate(540,372)"); r("{y:400,z:92}","{y:500,z:92}"); r("['بيعد معاك',w('g2',2),850,300","['بيعد معاك',w('g2',2),850,345")
r("window.DUR=L.h2.end+1.5","window.DUR=L.h2.end+1.9")
if v=="A": r("g:L.g1.start-.10","g:L.h1.start-.12")
i=b.index(" else{const q=t-cut.h;"); j=b.index("  // the back has the last word")
b=b[:i]+""" else{const q=t-cut.h;g.drawImage(I.gym,-160-q*8,-40,1400,2000);g.fillStyle='rgba(8,6,10,.66)';g.fillRect(0,0,1080,1920);glow(540,520,820,'rgba(255,120,60,.30)');
  [['أنهي عضلة فيك',430,132,'#fff',.05],['بتشتكي؟',610,190,AMB,.22]].forEach(([s,y,z,c,a])=>{const k=back(P(q,a,a+.35));if(k<=0)return;g.save();g.translate(540,y);g.scale(k,k);g.direction='rtl';g.font=`700 ${z}px R`;g.textAlign='center';g.textBaseline='middle';g.lineJoin='round';g.lineWidth=24;g.strokeStyle='#120C08';g.strokeText(s,0,0);g.fillStyle=c;g.fillText(s,0,0);g.restore()});
  tag('اكتبها في الكومنتات',540,810,72,'#fff','#17120F',back(P(q,.55,.9))*(1+.02*Math.sin(t*6)),-.02);
"""+b[j:]
r("caption(t)};","caption(t);mark()};")
mk=next(l for l in open("fm/body.js") if l.startswith("const mark=")); b=mk+b
open(D+"/body.js","w").write(b)
p=open("al/page.html").read(); old=open("al/body.js").read(); assert old in p
p=p.replace(old,b).replace("const w=(i,k)",ex+"const w=(i,k)",1); open(D+"/page.html","w").write(p)
port="8774" if v=="A" else "8775"; open(D+"/shot.js","w").write(open("al/shot.js").read().replace("8767",port))
