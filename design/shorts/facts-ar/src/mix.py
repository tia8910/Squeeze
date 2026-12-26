import json
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
c={"b":s("b1")-.12,"b2":s("b2")-.1,"c":s("c1")-.12,"d":s("d1")-.12,"d2":s("d2")-.12,"e":s("e1")-.12,"e2":s("e2")-.1,"f":s("f1")-.12,"g":s("g1")-.12,"h":s("h1")-.12}
def funk(a,b,lv,roots=(33,33,36,31)):
    k=0; st=.136
    while a+k*st<b-.02:
        t=a+k*st; i=k%16; r=roots[(k//16)%4]
        if i in(0,6,8,14): lay(mu,K,t,-6)
        if i%8==4: lay(mu,C,t,-15)
        if i%2==0 or lv>1: lay(mu,H_,t,-24)
        if i in(0,3,6,8,11,14): lay(mu,bass(hz(r+(0,0,12,0,7,10)[(0,3,6,8,11,14).index(i)]),.13),t,-12)
        if lv and i in(2,5,7,10,13): lay(mu,pluck(r+36+(0,3,7,10,12)[(2,5,7,10,13).index(i)]),t,-19)
        k+=1
def tuba(a,b):  # a sneaky walk while the muscles complain
    for k in range(int((b-a)/.34)):
        q=T(.26); lay(mu,bass(hz((33,40,36,40)[k%4]),.26)*np.exp(-q*5),a+k*.34,-8)
        if k%2: lay(mu,pluck((69,72,70,67)[k//2%4],.16),a+k*.34,-19)
        else: lay(mu,H_,a+k*.34+.17,-27)

STAMP=[s("b3")+.1,e("c2")-.35,e("d2")-.2,e("e2")-.35,e("f3")-.25]
lay(fx,riser(w("a1",4)-.4),.35,-17); lay(fx,K,w("a1",4)-.03,-3); put("plate",w("a1",4)-.05,-13,1); funk(.05,c["b"]-.05,1)
for i in range(5): lay(fx,pluck(72+i*3,.12),.08+i*.12,-15)
A=(33,33,36,31); B_=(33,36,40,38)
tuba(c["b"],c["b2"]-.05); funk(c["b2"],c["c"]-.03,1,A)
funk(c["c"],s("c2")-.25,1,A); tuba(s("c2")-.1,c["d"]-.05)
funk(c["d"],c["d2"]-.03,1,B_); funk(c["d2"],c["e"]-.03,2,B_); funk(c["e"],c["e2"]-.03,1,A)
hit=w("e2",2)-.25; lay(fx,riser(hit-c["e2"]),c["e2"],-19); lay(fx,K,hit,0); lay(fx,bass(hz(31),.5)*np.exp(-T(.5)*5),hit,-4); put("plate",hit,-7,1.6); funk(w("e2",3)-.05,c["f"]-.03,1,A)
wk=w("f1",3)+.2; tuba(c["f"],wk-.05); put("heartbeat",wk-.75,-12,.7); put("scan_reveal",wk-.1,-13,1.4); funk(wk,c["g"]-.03,2,B_)
funk(c["g"],c["h"]-.02,2,B_); mb=w("h2",3)-.05; funk(c["h"],s("h2")-.2,2,B_); lay(fx,riser(mb-w("h2",1)),w("h2",1),-18); funk(mb,e("h2")+.05,2,B_); lay(mu,K,e("h2")+.15,-4); put("plate",e("h2")+.16,-15,1.2)
for x in("b","c","d","e","f"): put("whoosh",c[x]-.3,-16,.6); put("bell",c[x]+.08,-17,1.2)
for x in("b2","d2","e2","g","h"): put("whoosh",c[x]-.3,-18,.6)
for i in range(3): q=w("b1",1)+i*.42; lay(fx,pluck(76,.12),q,-14); lay(fx,bass(hz(38),.25)*np.exp(-T(.25)*6),q+.40,-9)
rng=np.random.default_rng(3)
def blow(t,d,lv):
    n=int(d*SR); x=np.convolve(rng.standard_normal(n),np.ones(14)/14,"same")*np.sin(np.linspace(0,np.pi,n))**.7; lay(fx,x.astype(np.float32),t,lv)
blow(s("b2")+.1,1.0,-20); blow(w("b3",2)-.05,.75,-15); blow(w("h2",1),.95,-21); blow(mb-.45,.75,-17)
for q in STAMP: put("scan_lock",q+.12,-9); lay(fx,K,q+.14,-6)
put("medal",w("b2",2),-17,1.2); put("medal",w("c1",6),-19,1.1); put("shaker",w("c1",2),-20,.8); put("cheer",w("d2",2),-21,2.0)
for i in range(4): lay(fx,pluck((76,80,83,88)[i],.25),w("d2",2)+i*.09,-13)
lay(fx,pluck(88,.3),w("d1",5)-.05,-11); put("heartbeat",w("e1",7),-14,.8); put("chalk",hit+.1,-17,.9)
for i in range(4): put("scan_lock",w("f1",1)-.05+i*.16,-20)
put("cheer",s("f2"),-20,2.2); lay(fx,riser(w("f3",3)-w("f3",2)+.4),w("f3",2)-.3,-19)
put("scan_laser",c["g"]+.5,-17,1.4); put("medal",w("g1",2),-16,1.3); put("scan_lock",w("g1",2)+.25,-14); put("record_hit",w("h1",4)-.05,-17,1.4); put("cheer",mb,-14,2.4); put("medal",mb,-14,1.6)
for x in("c2","f2"): lay(fx,pluck(86,.12),s(x)-.14,-14)
tail=src[src.index("env=np.convolve"):]; exec(tail)
