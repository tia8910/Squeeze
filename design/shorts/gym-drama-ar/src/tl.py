import json,re,subprocess,numpy as np
SR=48000; W=json.load(open("dA_w.json"))
def pcm(f,af="anull"): return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-af",af,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
A=pcm("au/dA.mp3")
# dialogue lines: id, speaker, caption, first word, last word in the recording
D=[("a1","s","اشتغل وإنت ساكت يالا!",0,3),("b1","s","ميت كيلو يا زياد يلا ورّينا نفسك",4,10),("b2","z","ده كتير عليّا يا كوتش",11,15),("b3","s","تقيل عليك؟ يبقى روّح نام في بيتكم",16,22),("c1","z","شيلوا البار! حد يشيل البار!",23,27),("c2","s","محدّش يقرّب منه! سيبوه يتعلّم الأدب",28,34),("c3","s","وإنت مالك إنت؟ هتعلّمنا البنش؟!",35,39),("d0","y","خمس غلطات كانوا هيضيّعوا كتفه",40,44),("e1","s","إنت... إنت مين يا عم؟!",45,49),("f1","z","من اليوم ده وأنا عارف إن ده مش عامل عادي",50,59),("f2","z","بس مين اللي شاطب اسمه؟",60,64),("f3","z","تابعونا عشان اللي حصل بعد كده ما يتصدّقش",65,72)]
L={}
for k,who,tx,i,j in D:
    a=W[i]["start"]-.05; b=min(W[j]["end"]+.14,(W[j+1]["start"]-.02) if j+1<len(W) else 99); w=[[x["start"]-a,x["end"]-a] for x in W[i:j+1]]
    if k=="c2": w=[[w[0][0],w[1][1]]]+w[2:]
    L[k]=dict(who=who,txt=tx.split(),w=w,p=A[int(a*SR):int(b*SR)].copy())
T=dict(d1="واحد إيدك واسعة على البار خلّيها أوسع من كتافك بشويّة بس",d2="اتنين ضُم كتافك لورا وثبّتهم على البنش",d3="تلاتة رجلك ثابتة على الأرض ما تترفعش",d4="أربعة انزل بالراحة لو مش قادر تتحكّم فيه يبقى مش وزنك",d5="خمسة لو بتلعب لوحدك اظبط مساند الأمان تحت مستوى صدرك بحاجة بسيطة")
TP=1.07
for k,tx in T.items():
    r=pcm(f"v/{k}.mp3"); a=json.load(open(f"v/{k}.json")); e=np.abs(r)>.02*np.abs(r).max()+.006; i0=max(0,np.argmax(e)-1400); i1=len(e)-np.argmax(e[::-1])+4800
    p=pcm(f"v/{k}.mp3",f"atrim={i0/SR}:{i1/SR},asetpts=PTS-STARTPTS,atempo={TP}"); w=[];cur="";br=0
    for c,s,en in zip(a["characters"]+[" "],a["character_start_times_seconds"]+[0],a["character_end_times_seconds"]+[0]):
        if c=="[": br=1
        if br: br=c!="]"; continue
        if c.isspace():
            if cur: w.append([max(0,st-i0/SR)/TP,(la-i0/SR)/TP])
            cur=""
        else:
            if not cur: st=s
            cur+=c; la=en
    L[k]=dict(who="y",txt=tx.split(),w=w,p=p)
for k in("a1","b1","b2","b3","c1","c2","c3","e1","f1","f2"): L.pop(k)
S=dict(d0=31.68); t=34.75; TIP=[]
for k in T: S[k]=t+.25; TIP.append(round(t,3)); t+=len(L[k]["p"])/SR+.75
X=dict(tip=TIP,reps=round(t,3)); t+=4.95; X["shock"]=round(t,3); t+=1.55; X["dare"]=round(t,3); t+=4.95; X["end"]=round(t,3); S["f3"]=t+.55; X["dur"]=round(S["f3"]+len(L["f3"]["p"])/SR+2.3,3)
out=np.zeros(int(X["dur"]*SR)+SR,np.float32); dry=out.copy(); tl=[]
for k,l in L.items():
    assert len(l["txt"])==len(l["w"]),(k,len(l["txt"]),len(l["w"])); p=l["p"]; p[:480]*=np.linspace(0,1,480); p[-1200:]*=np.linspace(1,0,1200); p*=.14/np.sqrt((p[np.abs(p)>.02]**2).mean()); p=np.tanh(p*1.15)/1.15; i=int(S[k]*SR); (dry if k[0]=="f" else out)[i:i+len(p)]+=p
    tl.append(dict(id=k,who=l["who"],start=round(S[k],3),end=round(S[k]+len(p)/SR,3),txt=l["txt"],w=[[round(S[k]+a,3),round(S[k]+b,3)] for a,b in l["w"]]))
tl.sort(key=lambda x:x["start"]); # sound that came with the speaking shots: file, start in film, from, to
CL=[("n1",1.4,.3,2.6),("n2",5.6,0,6),("n3",15.2,0,2.6),("n4",17.8,.0,3),("lip1",28.27,.05,3.28),("n5",X["dare"],0,2.5)]
clip=np.zeros_like(out)
for k,at,a,b in CL:
    p=pcm(k+".mp4",f"atrim={a}:{b},asetpts=PTS-STARTPTS,highpass=f=70"); p*=.14/np.sqrt((p[np.abs(p)>.03]**2).mean()); p[:960]*=np.linspace(0,1,960); p[-4800:]*=np.linspace(1,0,4800); p=np.tanh(p*1.15)/1.15; i=int(at*SR); clip[i:i+len(p)]+=p
y=pcm("au/y1.mp3"); y*=.15/np.sqrt((y[np.abs(y)>.03]**2).mean()); c=int(.64*SR); D0=X["dare"]+2.5
for p,at in((y[int(.1*SR):c].copy(),D0+.1),(y[c:int(1.72*SR)].copy(),D0+.70)):
    p[:240]*=np.linspace(0,1,240); p[-480:]*=np.linspace(1,0,480); i=int(at*SR); out[i:i+len(p)]+=p
np.save("vclip.npy",clip); json.dump(dict(L=tl,X=X),open("tl.json","w"),ensure_ascii=False); np.save("vroom.npy",out); np.save("vdry.npy",dry); print(X); [print(x["id"],x["start"],x["end"]) for x in tl]
