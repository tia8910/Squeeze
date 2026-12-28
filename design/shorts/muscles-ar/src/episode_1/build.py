import json,numpy as np
SR=48000; rd=lambda d:json.load(open(f"../{d}/tl.json")); V={d:np.fromfile(f"../{d}/vo.f32",np.float32) for d in("alC","fm")}
# source, first and last frame (30 a second), prefix for the ids
SEG=[("alC",1091,1166,"o"),("alC",2,382,""),("alC",681,1382,""),("fm",292,396,"q"),("fm",1431,1567,"q")]
fr=[];out=[];tl=[]
for d,a,b,p in SEG:
    o=(len(fr)-a)/30
    for x in rd(d):
        if x["start"]>=a/30-.05 and x["end"]<=b/30+.05:
            y=dict(x,id=p+x["id"],start=x["start"]+o,end=x["end"]+o,w=[[u+o,v+o] for u,v in x["w"]]); tl.append(y)
    c=V[d][a*1600:b*1600].copy(); c=np.pad(c,(0,(b-a)*1600-len(c))); f=int(.012*SR); c[:f]*=np.linspace(0,1,f); c[-f:]*=np.linspace(1,0,f); out.append(c)
    fr+=[[("a/" if d=="alC" else "b/")+f"{i+1:05d}.jpg",i/30,d] for i in range(a,b)]
np.concatenate(out).tofile("vo.f32"); json.dump(tl,open("tl.json","w"),ensure_ascii=False)
B=[0]; [B.append(B[-1]+(b-a)/30) for _,a,b,_ in SEG]; B=[B[0],B[1],B[3],B[4],B[5]]; json.dump({"fr":fr,"B":B},open("map.json","w"))
print(B,[(x["id"],round(x["start"],2),round(x["end"],2)) for x in tl])
