import json,subprocess,re,numpy as np
from script import L
SR=48000; T=1.08; X={k:(w,t) for k,w,_,t in L}
def load(k):
    raw=np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f"v/{k}.mp3","-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32)
    a=json.load(open(f"v/{k}.json")); e=np.abs(raw)>.02*np.abs(raw).max()+.006
    i0=max(0,np.argmax(e)-int(.03*SR)); i1=min(len(raw),len(e)-np.argmax(e[::-1])+int(.10*SR))
    p=np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f"v/{k}.mp3","-af",f"atrim={i0/SR}:{i1/SR},asetpts=PTS-STARTPTS,atempo={T}","-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
    w=[];cur="";st=None;last=0
    for c,b,en in zip(a["characters"]+[" "],a["character_start_times_seconds"]+[0],a["character_end_times_seconds"]+[0]):
        if c.isspace():
            if cur.strip() and cur[0]!="[": w.append([max(0,(st-i0/SR)/T),(last-i0/SR)/T])
            cur="";st=None
        else:
            if st is None: st=b
            cur+=c; last=en
    tx=[re.sub('[\u064b-\u0652\u0670\u0640]','',q) for q in X[k][1].split()]; assert len(tx)==len(w),(k,tx,len(w))
    p*=.13/np.sqrt((p[np.abs(p)>.02]**2).mean()); p=np.tanh(p*1.1)/1.1
    return p,w,tx
out=np.zeros(SR*90,np.float32); tl=[]
def lay(p,t):
    p=p.copy(); p[:240]*=np.linspace(0,1,240); n=int(.03*SR); p[-n:]*=np.linspace(1,0,n); s=int(t*SR); out[s:s+len(p)]+=p; return t+len(p)/SR
def put(k,t):
    p,w,tx=load(k); e=lay(p,t); tl.append(dict(id=k,who="n",start=round(t,3),end=round(e,3),w=[[round(t+a,3),round(t+b,3)] for a,b in w],txt=tx)); return e
def beats(k,ts):   # one word on each second: cut in the quietest spot between the words
    p,w,tx=load(k); env=np.convolve(np.abs(p),np.ones(480)/480,"same"); cut=[0]
    for i in range(len(w)-1):
        a,b=int((w[i][0]+.18)*SR),int((w[i+1][0]+.10)*SR); cut.append(a+int(np.argmin(env[a:b])))
    cut.append(len(p)); W=[]
    for i,t in enumerate(ts):
        q=p[cut[i]:cut[i+1]]; on=np.argmax(np.abs(q)>.03)/SR; e=lay(q,t-on); W.append([round(t,3),round(min(e,t+.9),3)])
    tl.append(dict(id=k,who="n",start=ts[0],end=W[-1][1],w=W,txt=tx))
e=put("a1",.15); e=put("a2",e+.38); e=put("a3",e+.30)
T0=round(e+.35+3,2); beats("a4",[T0-3,T0-2,T0-1,T0])
for k,o in dict(b1=1.7,b2=5.9,b3=11.0,b4=15.0,b5=16.7,b6=20.1).items():
    q=put(k,T0+o); print(k,o,round(q-T0,2))
beats("b7",[T0+25+i for i in range(5)])
e=put("b8",T0+30.12); e=put("c1",e+.30); e=put("c2",e+.35); e=put("c3",e+.35); e=put("c4",e+.40); e=put("d1",e+.45); e=put("d2",e+.35)
out=out[:int((e+1.5)*SR)]; out.tofile("vo.f32"); json.dump(dict(T0=T0,tl=tl),open("tl.json","w"))
print("T0",T0,"total",len(out)/SR)
for x in tl: print(x["id"],x["start"],x["end"],[a for a,_ in x["w"]])
subprocess.run("ffmpeg -v error -y -f f32le -ar 48000 -ac 1 -i vo.f32 vo.wav",shell=True)
from tts import hear; print(hear("vo.wav"))
