import json
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
c={"b":s("b1")-.1,"b4":s("b4")-.1,"c":s("c1")-.1,"c5":s("c5")-.1,"d":s("d1")-.1,"d4":s("d4")-.1,"e":s("e1")-.1,"e3":s("e3")-.05,"f":s("f1")-.1,"g":s("g1")-.1,"h":s("h1")-.12}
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
funk(.05,c["b"],1)
for x,y,z in(("b","b4","c"),("c","c5","d"),("d","d4","e")): tuba(c[x],c[y]-.05); funk(c[y],c[z]-.02,1); put("whoosh",c[x]-.3,-17,.6); put("bell",c[y]+.06,-15,1.3)
put("countdown",s("e1")+.1,-24,.8); lay(fx,riser(e("e2")-w("e1",1)),w("e1",1),-17)
for k in range(5): put("heartbeat",w("e1",1)+k*.62,-13,.7)
put("bell",w("e3",1)+.3,-13,1.4); funk(c["e3"],c["f"]-.02,2); put("cheer",s("e4"),-19,2.6); put("medal",s("e4"),-18,1.5)
tuba(c["f"],c["g"]-.05); x0,x1=w("f1",2),w("f1",5)+.1
for k in range(int((x1-x0)/.09)): lay(fx,tick(k%2==0),x0+k*.09,-20)
put("timer",x1,-17,.9)
funk(c["g"],c["h"]-.02,2,(33,36,40,38)); funk(c["h"],e("h2")+.05,2,(33,36,40,38)); lay(mu,K,e("h2")+.15,-4); put("plate",e("h2")+.16,-15,1.2)
for i,t in enumerate((.05,.42,.80)): lay(fx,pluck((76,81,69)[i],.3),t,-11)
for i in("b1","c1","d1"): t=w(i,0 if 0 else 1); lay(fx,K,t+.1,-5); lay(fx,bass(hz(38),.30)*np.exp(-T(.30)*5),t+.12,-9)      # wrong
for i in("b2","b3","c2","c4","d2","d3","e2","e4","f2","h2"): lay(fx,pluck(86,.12),s(i)-.16,-15); put("whoosh",s(i)-.24,-24,.4)
for i in range(4): put("scan_lock",w("g1",1)-.05+i*.05,-22)
put("whoosh",w("g1",4)-.45,-14,.7); put("plate",w("g1",4)+.05,-17,1)
for i in(0,2,4): put("scan_lock",w("g2",i)-.05,-15)
put("whoosh",c["h"]-.3,-15,.6); put("record_hit",w("h1",4)-.05,-17,1.4); put("plate",w("c5",0)+.35,-19,.8); put("plate",w("d4",6),-21,.8)
tail=src[src.index("env=np.convolve"):]; exec(tail)
