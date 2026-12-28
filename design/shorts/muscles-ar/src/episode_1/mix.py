import json,subprocess,numpy as np
S=open("../sw/mix.py").read(); a=S.index("SR=48000"); b=S.index("# 120 beats a minute")
exec(S[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
M=open("../alC/mix.py").read(); exec(M[M.index("def funk"):M.index('funk(.05,c["b"]')])
B=json.load(open("map.json"))["B"]; c={k:s(i)-.1 for k,i in dict(b="b1",b4="b4",d="d1",d4="d4",e="e1",e3="e3").items()}
# the cold open: only a heart and a rising note, then the music starts with the title
for k in range(4): put("heartbeat",.05+k*.6,-12,.55)
lay(fx,riser(B[1]-.1),.05,-19); lay(fx,K,.02,-4); lay(fx,K,B[1],-2); put("plate",B[1],-13,1.1)
funk(B[1]+.02,c["b"],1)
for x,y,z in(("b","b4","d"),("d","d4","e")): tuba(c[x],c[y]-.05); funk(c[y],c[z]-.02,1); put("whoosh",c[x]-.3,-17,.6); put("bell",c[y]+.06,-15,1.3)
put("countdown",s("e1")+.1,-24,.8); lay(fx,riser(e("e2")-w("e1",1)),w("e1",1),-17)
for k in range(5): put("heartbeat",w("e1",1)+k*.62,-13,.7)
put("bell",w("e3",1)+.3,-13,1.4); funk(c["e3"],B[2]-.02,2); put("cheer",s("e4"),-19,2.6); put("medal",s("e4"),-18,1.5)
for i in("b1","d1"): t=w(i,1); lay(fx,K,t+.1,-5); lay(fx,bass(hz(38),.30)*np.exp(-T(.30)*5),t+.12,-9)
for i in("b2","b3","d2","d3","e2","e4","qb1"): lay(fx,pluck(86,.12),s(i)-.16,-15); put("whoosh",s(i)-.24,-24,.4)
put("plate",w("d4",6),-21,.8)
F=s("b4")+1.0; lay(fx,pluck(81,.2),F,-15); lay(fx,pluck(88,.2),F+1.15,-12); put("scan_lock",F+1.15,-17)   # the follow button
lay(fx,K,B[2],-2); tuba(B[2]+.3,B[3]-.05); put("whoosh",B[3]-.25,-16,.6); funk(B[3],B[4]-.45,2,(33,36,40,38)); lay(mu,K,B[4]-.42,-4)
lay(fx,pluck(88,.2),w("qf1",0)+.62,-10)
exec(S[S.index("env=np.convolve"):].replace("int(.5*SR)","int(.25*SR)"))
