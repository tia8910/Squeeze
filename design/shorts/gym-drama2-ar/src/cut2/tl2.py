import json,subprocess,numpy as np
SR=48000; R=9.667; G="../drama/e4/"
rd=lambda f:np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
S=dict(s0_2=10.0,s0b_0=29.9,s1_2=35.2,s2_0=56.3,s3_1=64.3,s3b_0=70.9,s3c_0=77.0)
t=80.05; tip=[]
for k in("x1_0","x2_0","x3_0","x4_0","x5_0"): tip.append(round(t,3)); S[k]=t+.2; t+=.2+json.load(open(G+k+".json"))[-1]["end"]+.5
S["s3d_0"]=t+.3; X=dict(R=R,tip=tip,omar=round(t,3)); t=S["s3d_0"]+6.1; X["card"]=round(t,3); t+=2.6; X["office2"]=round(t,3); S["s4_2"]=t+.15; t=S["s4_2"]+9.15; X["mido"]=round(t,3); X["drop"]=X["mido"]; X["end"]=round(t+2.1,3); X["dur"]=round(t+6.5,3)
import os
cw=lambda k:[w[1:] for w in json.load(open(f"w_{k}.json"))]
B,A_,HP,EV,PH,OF,SH=[cw(k) for k in("board","arm","happy","eve","phone","office","shirt")]
K1=[w[1:] for w in json.load(open("../drama/k1.json"))]; N4=cw("n4"); L1=cw("lip1")
each=lambda i,c:[(i+j,i+j,*q) for j,q in enumerate(c)]
grp=lambda i,c,G:[(i+p,i+q,c[p][0],c[q][1]) for p,q in G]
# (voice, film start of the shot, clip start, speed, words to mouths). The clip runs at one steady speed, the voice bends to it.
FIT=[("s0_2",9.667,0,1.08,grp(0,K1,[(0,1),(2,4)])+[(5,9,3.22,4.4)]),("s0_2",13.95,4.5,1,[(10,10,*K1[7]),(11,12,4.92,5.76),(13,17,6.16,7.4)]),("s0_2",17.5,2.5,.85,[(18,18,2.72,2.95),(19,19,2.95,3.25)]),("s0_2",19.95,.4,.85,[(20,23,.58,1.58),(24,27,1.94,2.92)]),
("s0b_0",29.95,.55,.9,[(0,0,.8,1.38),(1,2,1.98,2.68)]),("s0b_0",32.35,0,.8,[(3,3,.2,.48),(4,4,.6,1.02)]),
("s1_2",34.6,0,.85,grp(0,OF,[(0,2),(3,3),(4,4),(5,9)])),("s1_2",41.65,.25,.95,grp(10,SH,[(0,1),(2,3),(4,5),(6,8)])),("s1_2",45.95,2.55,.8,[(19,19,2.72,2.95)]),("s1_2",46.9,.2,.8,grp(20,PH,[(0,2),(3,4),(5,9)])),
("s2_0",57.1,.1,.75,grp(0,B,[(0,2),(3,4),(5,7)])),("s3_1",64.2,4.2,.8,[(0,2,4.35,5.15)]),("s3b_0",70.5,.15,.9,grp(0,A_,[(0,2),(3,6)])),("s3c_0",77.0,1.55,.62,grp(0,EV[3:8],[(0,2),(3,4)])),
("s3d_0",X["omar"],0,.94,grp(0,HP,[(0,1),(2,4),(5,6),(7,9)])),("s4_2",X["office2"],4.05,.9,[(0,2,EV[9][0],EV[11][1]),(3,6,EV[12][0],EV[14][1])]),("s4_2",117.4,0,.87,grp(7,EV,[(0,2),(3,7),(8,8),(9,14)]))]
X["eve2"]=117.4; M={}
for k,a0,c0,r,ws in FIT:
    for i,j,c,d in ws: M.setdefault(k,[]).append((i,j,a0+(c-c0)/r,a0+(d-c0)/r))
def bend(k,x,w):
    a=sorted(M[k]); src=[];dst=[]
    for i,j,p,q in a: src+=[w[i]["start"],w[j]["end"]]; dst+=[p,q]
    for z in range(1,len(src)):
        if src[z]<=src[z-1]: src[z]=src[z-1]+.004
        if dst[z]<=dst[z-1]: dst[z]=dst[z-1]+.004
    print(k,[f"{(dst[z+1]-dst[z])/(src[z+1]-src[z]):.2f}" for z in range(0,len(src),2)])
    lead=min(.12,src[0]); T0=dst[0]-lead; s0=src[0]-lead; x=x[int(s0*SR):]; L=len(x)/SR; sm=[0]+[v-s0 for v in src]; dm=[0]+[v-T0 for v in dst]
    tail=max(.02,L-sm[-1]); end=dm[-1]+tail; x.astype(np.float32).tofile("b.f32"); subprocess.run(["ffmpeg","-v","error","-y","-f","f32le","-ar",str(SR),"-ac","1","-i","b.f32","b.wav"],check=True)
    open("b.map","w").write("\n".join(f"{int(p*SR)} {int(q*SR)}" for p,q in zip(sm[1:],dm[1:]))+"\n")
    subprocess.run(["rubberband","-q","--fine","--formant","--timemap","b.map","-D",str(end),"b.wav","b2.wav"],check=True)
    mp=lambda v:float(np.interp(v-s0,sm+[L],dm+[end]))
    return rd("b2.wav"),T0,[dict(start=mp(q["start"]),end=mp(q["end"])) for q in w]
LV=dict(s3_1=.9,s2_0=.95,s5b_0=.95,s0b_0=.95); n=int(X["dur"]*SR)+SR; hall=np.zeros(n); off=np.zeros(n); W={}
for k,a in S.items():
    x=rd(G+k+".mp3"); w=json.load(open(G+k+".json"))
    if k=="s0b_0": x=x[:int(4.3*SR)]; w=w[:5]
    if k in M: x,a,w=bend(k,x,w)
    x[:240]*=np.linspace(0,1,240); m=min(2400,len(x)//4); x[-m:]*=np.linspace(1,0,m); x*=.13*LV.get(k,1)/np.sqrt((x[np.abs(x)>.02]**2).mean()); x=np.tanh(x*1.15)/1.15
    i=int(a*SR); (off if k in("s1_2","s4_2") else hall)[i:i+len(x)]+=x; W[k]=[[round(a+q["start"],3),round(a+q["end"],3)] for q in w]
v=hall+off; fr=int(X["dur"]*24); e=np.array([np.sqrt((v[int(i*SR/24):int((i+1)*SR/24)]**2).mean()) for i in range(fr)]); e=np.clip(e/.2,0,1)
hall.astype(np.float32).tofile("hall.f32"); off.astype(np.float32).tofile("off.f32"); json.dump(dict(S=S,X=X,W=W,env=[round(float(q),3) for q in e],cw={k:[w[1:] for w in json.load(open(f"w_{k}.json"))] for k in("door","manager","n4","n1","lip1","board","arm","shirt","phone","happy","eve","office")}|{"k1":[w[1:] for w in json.load(open("../drama/k1.json"))]}),open("tl.json","w")); print(X)
