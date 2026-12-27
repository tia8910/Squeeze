# the silent question and our own ending after the last line; the back says thanks in its approved voice
import json,numpy as np
SR=48000; tl=[x for x in json.load(open("tl.json")) if x["id"]!="z1"]; L={x["id"]:x for x in tl}; e=next(x for x in json.load(open("../al/tl.json")) if x["id"]=="e4")
Q=round((L["e3"]["end"]+.35)*30)/30; K=round((Q+2.3)*30)/30; a=e["w"][3][0]; o=K+2.35-a; i=int((a-e["start"])*30)
tl.append({"id":"z1","who":"b","start":a+o,"end":e["end"]+o,"w":[[x+o,y+o] for x,y in e["w"][3:]],"txt":e["txt"][3:],"env":e["env"][i:]}); json.dump(tl,open("tl.json","w"),ensure_ascii=False)
v=np.fromfile("vo.f32",np.float32); src=np.fromfile("../al/vo.f32",np.float32); out=np.zeros(int((K+5)*SR),np.float32); n=min(len(v),int(K*SR)); out[:n]=v[:n]
c=src[int((a-.04)*SR):int((e["end"]+.12)*SR)].copy(); f=int(.03*SR); c[:f]*=np.linspace(0,1,f); c[-f:]*=np.linspace(1,0,f); p=int((a-.04+o)*SR); out[p:p+len(c)]+=c; out.tofile("vo.f32")
json.dump(dict(Q=Q,K=K),open("cut.json","w")); print(Q,K,K+5)
