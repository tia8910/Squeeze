import json,re,subprocess,numpy as np
src=open("audio.py").read(); exec(src[:src.index("out=np.zeros")].replace("from script import L","from script import L\nL=[x for x in L if x[0] not in('e1','e2')]+[('e1','n','','مِش لَازِم تِفْضَل بَاصِص عَلَى السَّاعَة وإِنْتَ بِتِتْمَرَّن.'),('e2','n','','حُطّ السَّمَّاعَة، وSqueeze Fit هَيْعَرَّفَك الوَقْت، ويْشَجَّعَك كَمَان!'),('c3n','n','','بِتِلْعَب HIIT؟ بِيْصَفَّرْلَك قَبْل البْرِيك، وقَبْل مَا تِبْدَأ تَانِي!')]"))
J=json.load(open("tl_v2.json")); vo=np.fromfile("vo_v2.f32",np.float32); C=1335/30   # the first old frame that moves
p,w,tx=load("c3n"); A={x["id"]:x for x in J["tl"]}; s0=A["c3"]["start"]; c4=A["c4"]["start"]; i0=int((s0-.1)*SR); i1=int((c4-.15)*SR)
print("quiet",np.abs(vo[i0-500:i0+500]).max(),np.abs(vo[i1-500:i1+500]).max())
p[:240]*=np.linspace(0,1,240); n=int(.03*SR); p[-n:]*=np.linspace(1,0,n); m=s0+len(p)/SR+.45-c4; z=np.zeros(int(round((c4+m-.15-s0+.1)*SR)),np.float32); z[int(.1*SR):int(.1*SR)+len(p)]=p; vo=np.concatenate([vo[:i0],z,vo[i1:]])
A["c3"].update(end=round(s0+len(p)/SR,3),w=[[round(float(s0+a),3),round(float(s0+b),3)] for a,b in w],txt=tx)
for x in J["tl"]:
    if x["start"]>=c4-.01 and x["id"]!="c3": x["start"]+=m; x["end"]+=m; x["w"]=[[a+m,b+m] for a,b in x["w"]]
new=[]; t=C+.15; seg=[]
for k,g in(("e1",.35),("e2",0)):
    p,w,tx=load(k); p[:240]*=np.linspace(0,1,240); n=int(.03*SR); p[-n:]*=np.linspace(1,0,n)
    W=[[round(t+a,3),round(t+b,3)] for a,b in w]
    if k=="e2": a,b=W[2]; W[2:3]=[[a,round(a+.12,3)],[round(a+.12,3),b]]; tx[2:3]=["و","Squeeze"]
    seg.append((t,p)); e=t+len(p)/SR; new.append(dict(id=k,who="n",start=round(t,3),end=round(e,3),w=W,txt=tx)); t=e+g
N=int(np.ceil((t+.75-C)*30)); d=N/30; c=int(C*SR); print("quiet at the cut",np.abs(vo[c-1500:c+1500]).max(),"new frames",N,d)
out=np.concatenate([vo[:c],np.zeros(int(d*SR),np.float32),vo[c:]])
for s,p in seg: s=int(s*SR); out[s:s+len(p)]+=p
tl=[]
for x in J["tl"]:
    if x["start"]>C: x["start"]+=d; x["end"]+=d; x["w"]=[[round(a+d,3),round(b+d,3)] for a,b in x["w"]]
    tl.append(x)
    if x["id"]=="c1": tl+=new
out.tofile("vo.f32"); json.dump(dict(T0=J["T0"],tl=tl),open("tl.json","w")); open("N","w").write(str(N)); print(len(out)/SR)
for x in new: print(x)
subprocess.run("ffmpeg -v error -y -f f32le -ar 48000 -ac 1 -i vo.f32 vo.wav",shell=True)
