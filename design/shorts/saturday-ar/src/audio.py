import json,subprocess,numpy as np
from script import L
SR=48000
G=dict(a1=.12,a2=.55,b1=.40,b2=.35,b3=.45,c1=.30,c2=.35,c3=.28,c4=.75,d1=.25,d2=.30,d3=.35,d4=.95,e1=.30,e2=.30,e3=.35,e4=.35,e5=.40,e6=.55,f1=.75,f2=.40,f3=0)
def pcm(f,af=None):
    r=subprocess.run(["ffmpeg","-v","error","-i",f]+(["-af",af] if af else [])+["-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout
    return np.frombuffer(r,np.float32).copy()
t=.25; out=np.zeros(SR*90,np.float32); tl=[]
for k,who,_,txt in L:
    raw=pcm(f"v/{k}.mp3"); a=json.load(open(f"v/{k}.json")); th=.02*np.abs(raw).max()+.006
    e=np.abs(raw)>th; i0=max(0,np.argmax(e)-int(.03*SR)); i1=min(len(raw),len(e)-np.argmax(e[::-1])+int(.10*SR))
    T=1.08 if who=="n" else 1.12
    af=f"atrim={i0/SR}:{i1/SR},asetpts=PTS-STARTPTS,"+(f"atempo={T}" if who=="n" else f"rubberband=tempo={T}:pitch=1.19:formant=shifted")
    p=pcm(f"v/{k}.mp3",af); n=int(.04*SR); p[:480]*=np.linspace(0,1,480); p[-n:]*=np.linspace(1,0,n); p*=.13/np.sqrt((p[np.abs(p)>.02]**2).mean()); p=np.tanh(p*1.1)/1.1
    s=int(t*SR); out[s:s+len(p)]+=p
    w=[];cur="";st=None;last=0
    for c,b,en in zip(a["characters"]+[" "],a["character_start_times_seconds"]+[0],a["character_end_times_seconds"]+[0]):
        if c.isspace():
            if cur.strip() and cur[0]!="[": w.append([round(t+max(0,st-i0/SR)/T,3),round(t+(last-i0/SR)/T,3)])
            cur="";st=None
        else:
            if st is None: st=b
            cur+=c; last=en
    import re
    txts=[re.sub('[\u064b-\u0652\u0670\u0640]','',q) for q in txt.split()]
    if "el" in txts:   # the voice reads "el gym" with the right j; the caption shows it in Arabic
        i=txts.index("el"); w[i:i+2]=[[w[i][0],w[i+1][1]]]; txts[i:i+2]=["الجيم"+txts[i+1][3:]]
    assert len(txts)==len(w),(k,len(txts),len(w))
    fr=1600; env=[round(float(np.sqrt((p[i:i+fr]**2).mean())),4) for i in range(0,len(p),fr)]
    tl.append(dict(id=k,who=who,start=round(t,3),end=round(t+len(p)/SR,3),w=w,txt=txts,env=env)); t+=len(p)/SR+G[k]
out=out[:int((t+2.3)*SR)]; out.tofile("vo.f32"); json.dump(tl,open("tl.json","w"))
print("total",len(out)/SR)
for x in tl: print(x["id"],x["start"],x["end"],[y[0] for y in x["w"]])
