import json,re,subprocess,numpy as np
from script import L
SR=48000
# the pause after each line, and how each muscle sounds
G=dict(a1=.22,a2=.50,b1=.20,b2=.22,b3=.50,c1=.30,c2=.22,c3=.55,d1=.28,d2=.25,d3=.35,d4=.18,g1=.22,g2=.55,g3=.25,g4=.25,g5=.35,g6=.35,g7=.2,g8=.25,g9=.75,d4k=.2,d5=1.75,d6=.20,d7=.60,e1=.25,e2=.90,f1=.55,f2=0)
P=dict(n=(1.10,1,0),b=(1.10,1.22,0),k=(1.06,.80,0),c=(1.10,.95,0))
def pcm(f,af): return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-af",af,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
t=.2; out=np.zeros(SR*100,np.float32); tl=[]
for k,who,_,txt in L:
    raw=pcm(f"v/{k}.mp3","anull"); a=json.load(open(f"v/{k}.json")); e=np.abs(raw)>.02*np.abs(raw).max()+.006
    i0=max(0,np.argmax(e)-int(.03*SR)); i1=min(len(raw),len(e)-np.argmax(e[::-1])+int(.10*SR)); T,pi,ch=P[who]
    cut=f"atrim={i0/SR}:{i1/SR},asetpts=PTS-STARTPTS,"
    f=lambda p:pcm(f"v/{k}.mp3",cut+(f"atempo={T}" if p==1 else f"rubberband=tempo={T}:pitch={p}:formant=shifted"))
    p=f(pi)
    if ch:
        for q,g,d in((.80,.8,.012),(1.24,.7,.03)):
            z=f(q); d=int(d*SR); n=min(len(p)-d,len(z)); p[d:d+n]+=g*z[:n]
    n=int(.04*SR); p[:480]*=np.linspace(0,1,480); p[-n:]*=np.linspace(1,0,n); p*=.13/np.sqrt((p[np.abs(p)>.02]**2).mean()); p=np.tanh(p*1.1)/1.1
    s=int(t*SR); out[s:s+len(p)]+=p; w=[];cur="";st=None;last=0
    for c,b,en in zip(a["characters"]+[" "],a["character_start_times_seconds"]+[0],a["character_end_times_seconds"]+[0]):
        if c.isspace():
            if cur.strip() and cur[0]!="[": w.append([round(t+max(0,st-i0/SR)/T,3),round(t+(last-i0/SR)/T,3)])
            cur="";st=None
        else:
            if st is None: st=b
            cur+=c; last=en
    tx=[re.sub('[\u064b-\u0652\u0670\u0640]','',q) for q in txt.split()]; tx=[{'آعد':'قاعد','ع':'على'}.get(q,q) for q in tx]; w=w[-len(tx):]; assert len(tx)==len(w),(k,tx,len(w))
    fr=1600; env=[round(float(np.sqrt((p[i:i+fr]**2).mean())),4) for i in range(0,len(p),fr)]
    tl.append(dict(id=k,who=who,start=round(t,3),end=round(t+len(p)/SR,3),w=w,txt=tx,env=env)); t+=len(p)/SR+G[k]
out=out[:int((t+1.8)*SR)]; out.tofile("vo.f32"); json.dump(tl,open("tl.json","w"),ensure_ascii=False); print("total",len(out)/SR)
for x in tl: print(x["id"],x["start"],x["end"],[y[0] for y in x["w"]])
subprocess.run("ffmpeg -v error -y -f f32le -ar 48000 -ac 1 -i vo.f32 vo.wav",shell=True)

