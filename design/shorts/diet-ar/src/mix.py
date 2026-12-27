import json
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
c={k:s(v)-.12 for k,v in dict(a2="a2",b="b1",b2="b2",b3="b3",c="c1",c2="c2",d="d1",d2="d2",e="e1",e2="e2",g="g1",h="h1").items()}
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

A=(33,33,36,31); B_=(33,36,40,38)
rng=np.random.default_rng(3)
def land(t,lv=-9): lay(fx,K,t,lv); lay(fx,bass(hz(40),.12)*np.exp(-T(.12)*14),t,lv)
def noise(t,d,lv,n0,env):
    n=int(d*SR); x=np.convolve(rng.standard_normal(n),np.ones(n0)/n0,"same")*env(np.linspace(0,1,n)); lay(fx,x.astype(np.float32),t,lv)
sizzle=lambda t,d,lv: noise(t,d,lv,2,lambda u:np.minimum(1,np.minimum(u*12,(1-u)*6))*(.75+.25*np.sin(u*d*47)))
def glug(t,d,lv):
    x=t
    while x<t+d: lay(fx,bass(hz(52+int(rng.integers(0,7))),.09)*np.sin(np.linspace(0,np.pi,len(T(.09)))),x,lv); x+=.13
pops=lambda t,lv=-14: lay(fx,pluck(84,.12),t,lv)
funk(.05,c["a2"]-.05,1); se=w("a1",4)-.05
for i in range(3): land(se+i*.12+.26)
tuba(c["a2"],w("a2",9)-.15); l=w("a2",2)-.1; r2=w("a2",9)-.1
for i in range(5): put("plate_on",l+i*.11+.2,-19,.25)
for i in range(9): put("plate_on",r2+i*.10+.2,-18,.25)
lay(fx,riser(w("a2",11)-r2),r2,-20); lay(fx,K,w("a2",11)-.03,-3); funk(w("a2",11)-.03,c["b"]-.03,2,A)
funk(c["b"],c["b2"]-.05,1,A); s1=w("b1",3)-.05; go=w("b1",5)-.05
land(c["b"]+.38); land(s1-.1,-12); pops(s1); pops(s1+.28); glug(go+.35,.6,-13); sizzle(go+.5,c["b2"]-go-.4,-27)
for i in range(14): lay(fx,pluck(72+i,.08),w("b1",7)+i*(w("b1",10)-w("b1",7))/14,-20)
put("medal",w("b1",10),-16,1.2)
glug(w("b2",1)+.5,c["b3"]-w("b2",1)-.6,-15); sizzle(w("b2",1)+.45,c["b3"]-w("b2",1)-.5,-25); lay(fx,riser(c["b3"]-c["b2"]-.3),c["b2"]+.2,-19); tuba(c["b2"],c["b3"]-.05)
funk(c["b3"],c["c"]-.03,2,B_); put("medal",w("b3",1),-16,1); lay(fx,bass(hz(36),.3)*np.exp(-T(.3)*5),w("b3",2),-6)
funk(c["c"],c["c2"]-.03,1,A); land(c["c"]+.36); sizzle(w("c1",2),e("c1")-w("c1",2),-21); funk(c["c2"],c["d"]-.03,1,B_); lay(fx,bass(hz(36),.3)*np.exp(-T(.3)*5),w("c2",3),-8); put("medal",w("c2",6)-.05,-14,1.2)
funk(c["d"],c["d2"]-.03,1,A); land(c["d"]+.34); land(c["d"]+.48); put("medal",w("d1",3),-17,1); lay(fx,bass(hz(36),.3)*np.exp(-T(.3)*5),w("d1",5),-7); funk(c["d2"],c["e"]-.03,2,B_); put("whoosh",w("d2",3)-.1,-14,.6); pops(w("d2",2))
tuba(c["e"],w("e1",6)-.1); a=w("e1",2)-.05
for i in range(4): land(a+i*.30+.26,-8)
n5=w("e1",6)-.05; lay(fx,riser(.7),n5-.7,-18); lay(fx,K,n5,-2); put("plate",n5,-13,1); put("heartbeat",n5+.8,-15,.8); funk(n5,c["e2"]-.03,1,A)
funk(c["e2"],c["g"]-.03,2,B_); land(c["e2"]+.44); sizzle(c["e2"]+.3,1.8,-30); put("medal",w("e2",4),-15,1.2)
funk(c["g"],c["h"]-.02,2,B_); put("shutter",w("g1",1)+.10,-7); put("scan_laser",w("g1",1)+.4,-17,1.2); put("scan_reveal",w("g1",5)-.1,-14,1.4)
funk(c["h"],e("h1")+.9,2,B_); put("record_hit",w("h1",4)-.05,-15,1.6); land(c["h"]+.56); land(c["h"]+.76); lay(mu,K,e("h1")+1.0,-4); put("plate",e("h1")+1.0,-15,1.2)
for x in("b","c","d","e"): put("whoosh",c[x]-.3,-16,.6); put("bell",c[x]+.08,-17,1.2)
for x in("a2","b2","b3","e2","g","h"): put("whoosh",c[x]-.3,-18,.6)
tail=src[src.index("env=np.convolve"):]; exec(tail)
