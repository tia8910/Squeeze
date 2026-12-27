import json
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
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
J=json.load(open("cut.json")); Q,Z=J["Q"],J["K"]
c={"b":s("b1")-.14,"b4":s("b4")-.1,"c":s("c1")-.14,"c4":s("c4")-.1,"d":s("d1")-.14,"d5":s("d5")-.1,"e":s("e1")-.12,"e2":s("e2")-.08,"e3":s("e3")-.1}
tuba(.05,c["b"]-.05)
for x,y,z in(("b","b4","c"),("c","c4","d"),("d","d5","e")): tuba(c[x],c[y]-.05); funk(c[y],c[z]-.02,1); put("whoosh",c[x]-.3,-14,.7); put("whoosh",c[x]+.25,-18,.5); put("bell",c[y]+.06,-16,1.2)
funk(c["e3"],Q-.02,2); tuba(Q,Z-.02); lay(fx,K,Q,-5)
f0=w("a1",2)+.25
for i in range(3): put("whoosh",f0*i/3+.02,-22,.4)
for i,q in enumerate((f0,f0+.16)): lay(fx,pluck((76,81)[i],.3),q,-10)
lay(fx,K,f0,-4)
for i in("b2","b3","b5","c2","c3","d2","d3","d4"): lay(fx,pluck(86,.12),s(i)-.16,-15); put("whoosh",s(i)-.24,-24,.4)
def stamp(q): lay(fx,K,q+.15,-1); put("plate",q+.15,-12,.8); put("medal",q+.22,-20,1.0)
stamp(e("b4")-.35); sh=w("c4",6)-.04; lay(fx,K,sh,-2); put("plate",sh,-14,.4); stamp(sh+.1); stamp(e("d5")-.4)
put("scan_lock",w("b4",3)-.05,-15); put("scan_lock",w("c4",3),-15); put("scan_lock",w("d5",3)-.05,-15); put("scan_lock",w("d5",5),-16)
put("dumbbell",w("d5",1),-17,.8); put("plate",w("d4",5),-18,.8); lay(fx,bass(hz(38),.30)*np.exp(-T(.30)*5),w("d1",3)+.35,-9)
lay(fx,riser(c["e2"]-w("e1",1)),w("e1",1),-17)
for i in range(3): q=w("e2",i)+.05; lay(fx,K,q+.12,0); put("plate",q+.12,-13,.6)
put("scan_lock",w("e3",0),-16); put("scan_lock",w("e3",4),-16)
for i,q in enumerate((Q+.03,Q+.18,Q+.45)): lay(fx,pluck((76,81,69)[i],.3),q,-12)
lay(fx,riser(1.3),Z+.15,-13)
for i,q in enumerate((.04,.16,.28,.40)): lay(fx,pluck((76,81,69,72)[i],.2),Z+q,-13)
put("whoosh",Z+1.05,-13,.6); lay(fx,K,Z+1.5,-3); put("plate",Z+1.5,-12,1.1); put("medal",Z+1.6,-19,1.4)
tuba(Z+.05,Z+1.1); funk(Z+1.5,Z+4.3,2,(33,36,40,38)); lay(mu,K,Z+4.36,-4); put("plate",Z+4.36,-16,.6)
tail=src[src.index("env=np.convolve"):]; exec(tail)
