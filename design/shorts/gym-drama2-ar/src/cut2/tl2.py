import json,subprocess,numpy as np
SR=48000; R=9.667; G="../drama/e4/"
rd=lambda f:np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
S=dict(s0_2=10.0,s0b_0=29.9,s1_2=35.2,s2_0=56.3,s3_1=64.3,s3b_0=70.9,s3c_0=77.0)
t=80.05; tip=[]
for k in("x1_0","x2_0","x3_0","x4_0","x5_0"): tip.append(round(t,3)); S[k]=t+.2; t+=.2+json.load(open(G+k+".json"))[-1]["end"]+.5
S["s3d_0"]=t+.3; X=dict(R=R,tip=tip,omar=round(t,3)); t=S["s3d_0"]+6.1; X["card"]=round(t,3); t+=2.6; X["office2"]=round(t,3); S["s4_2"]=t+.15; t=S["s4_2"]+9.15; X["mido"]=round(t,3); S["s4b_1"]=t-.2; t=S["s4b_1"]+4.75; X["dawn"]=round(t,3); X["light"]=round(t+.7,3); X["friends"]=round(t+3.3,3); S["s5_1"]=X["friends"]+.45; t=S["s5_1"]+2.5; X["smile"]=round(t,3); S["s5b_0"]=t+1.05; t=S["s5b_0"]+4.55; X["drop"]=round(t,3); X["door"]=round(t+1.15,3); S["s5c_1"]=X["door"]+1.55; t=S["s5c_1"]+2.85; X["end"]=round(t+.95,3); X["dur"]=round(t+.95+4.4,3)
LV=dict(s3_1=.9,s2_0=.95,s5b_0=.95,s0b_0=.95); n=int(X["dur"]*SR)+SR; hall=np.zeros(n); off=np.zeros(n); W={}
for k,a in S.items():
    x=rd(G+k+".mp3"); w=json.load(open(G+k+".json"))
    if k=="s0b_0": x=x[:int(4.3*SR)]; w=w[:5]
    x[:240]*=np.linspace(0,1,240); m=min(2400,len(x)//4); x[-m:]*=np.linspace(1,0,m); x*=.13*LV.get(k,1)/np.sqrt((x[np.abs(x)>.02]**2).mean()); x=np.tanh(x*1.15)/1.15
    i=int(a*SR); (off if k in("s1_2","s4_2") else hall)[i:i+len(x)]+=x; W[k]=[[round(a+q["start"],3),round(a+q["end"],3)] for q in w]
v=hall+off; fr=int(X["dur"]*24); e=np.array([np.sqrt((v[int(i*SR/24):int((i+1)*SR/24)]**2).mean()) for i in range(fr)]); e=np.clip(e/.2,0,1)
hall.astype(np.float32).tofile("hall.f32"); off.astype(np.float32).tofile("off.f32"); json.dump(dict(S=S,X=X,W=W,env=[round(float(q),3) for q in e],cw={k:[w[1:] for w in json.load(open(f"w_{k}.json"))] for k in("door","manager","n4","n1","lip1","board","arm","shirt","phone","happy","eve","office")}|{"k1":[w[1:] for w in json.load(open("../drama/k1.json"))]}),open("tl.json","w")); print(X)
