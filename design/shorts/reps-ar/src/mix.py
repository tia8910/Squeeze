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
A2,B1,B2,C1,C2,C3,D1,D2,E1=[s(k)-.13 for k in("a2","b1","b2","c1","c2","c3","d1","d2","e1")]; H=w("c3",6); REPS=[1.05,2.05,3.25,4.45,5.66,6.05,6.44,6.80]
def lull(a,b):  # a music box while the arm sleeps
    n=(72,76,79,76,74,77,81,77)
    for k in range(int((b-a)/.42)):
        lay(mu,pluck(n[k%8],.42),a+k*.42,-13)
        if k%4==0: lay(mu,bass(hz((36,41,43,36)[k//4%4]),.5)*np.exp(-T(.5)*4),a+k*.42,-12)
lull(.05,w("a2",0)-.3); lull(e("a2")+.05,B1-.05)
for i,q in enumerate(REPS):
    g=-14 if 2<i+1<5 else 0; lay(fx,pluck(79+i,.14),q-.08,-12+g); put("dumbbell",q-.02,-24+g,.4)
for q in(.25,2.2,6.0): put("whoosh",q,-27,.9)
lay(fx,K,B1+.02,-2); put("plate",B1+.02,-14,.9); tuba(B2,C1-.05); put("bell",B2-.02,-17,.7)
funk(C1,C2-.02,2); put("whoosh",C1-.25,-15,.6)
for i in range(2): q=w("c1",2)-.05+i*.16; lay(fx,pluck((81,88)[i],.35),q,-8); lay(fx,K,q,-6)
tuba(C2,C3-.05); put("scan_lock",w("c2",3)-.1,-15)
lay(fx,riser(H-C3),C3,-13)
for k in range(6): put("heartbeat",C3+.1+k*.5,-11,.45)
put("plate",C3+.05,-17,.7); put("dumbbell",C3+.8,-16,.7)
x0=C3+1.85
for k in range(int((H-x0)/.07)): lay(fx,pluck(76+k%12,.10),x0+k*.07,-17)
lay(fx,K,H,0); put("record_hit",H-.03,-13,1.2); funk(H,D1-.02,2)
put("timer",D1,-13,.9)
for k in range(4): lay(fx,K,D1+.05+k*.24,-4)
funk(D2,E1-.02,1); put("whoosh",D2-.2,-15,.6); put("scan_lock",w("d2",6),-13); put("scan_lock",w("d3",4),-12); put("plate",w("d3",4)+.08,-14,.8)
tuba(E1,Q-.05); lay(fx,bass(hz(38),.30)*np.exp(-T(.30)*5),e("e1")+.05,-9)
funk(Q,Z-.02,2)
for i in("a2","b2","d1","e1"): lay(fx,pluck(86,.12),s(i)-.16,-15); put("whoosh",s(i)-.24,-24,.4)
for i,q in enumerate((Q+.03,Q+.18,Q+.45)): lay(fx,pluck((76,81,69)[i],.3),q,-12)
lay(fx,riser(1.3),Z+.15,-13)
for i,q in enumerate((.04,.16,.28,.40)): lay(fx,pluck((76,81,69,72)[i],.2),Z+q,-13)
put("whoosh",Z+1.05,-13,.6); lay(fx,K,Z+1.5,-3); put("plate",Z+1.5,-12,1.1); put("medal",Z+1.6,-19,1.4)
tuba(Z+.05,Z+1.1); funk(Z+1.5,Z+4.3,2,(33,36,40,38)); lay(mu,K,Z+4.36,-4); put("plate",Z+4.36,-16,.6)
tail=src[src.index("env=np.convolve"):]; exec(tail)
