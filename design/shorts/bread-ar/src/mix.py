import json
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
c={k:s(v)-.1 for k,v in dict(a2="a2",b="b1",b2="b2",b3="b3",c="c1",c2="c2",d="d1",e="e1").items()}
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
bad=lambda t: lay(fx,bass(hz(36),.3)*np.exp(-T(.3)*5),t,-6)
funk(.0,w("a1",2)-.08,1); land(.06); lay(fx,K,w("a1",2)-.05,-2); put("plate",w("a1",2)-.05,-14,.9); funk(w("a1",2)-.05,c["a2"]-.03,2,A)
q=w("a2",4)-.2; funk(c["a2"],c["b"]-.03,1,A); glug(q+.1,e("a2")-q-.2,-17); pops(w("a2",5))
funk(c["b"],c["b2"]-.03,1,B_); pops(c["b"]+.1); put("medal",w("b1",5)+.2,-15,1.2); put("scan_lock",w("b1",5),-12)
funk(c["b2"],c["b3"]-.03,1,A); land(c["b2"]+.31); land(c["b2"]+.43)
for i in range(8): lay(fx,pluck(72+i,.08),w("b2",1)+i*.06,-20)
pops(w("b2",3)); funk(c["b3"],c["c"]-.03,2,B_); lay(fx,riser(.6),w("b3",3)-.05,-21); put("medal",w("b3",4),-15,1.2)
p1=w("c1",2)-.05; toa=w("c1",5)-.12; po=c["c2"]+.15
funk(c["c"],toa-.03,1,A); land(c["c"]+.3); put("whoosh",p1,-18,.6); lay(fx,K,p1+1.08,-6); put("plate_on",p1+1.05,-14,.3); noise(p1+.2,toa-p1-.3,-29,3,lambda u:np.sin(u*np.pi))
funk(toa,po-.05,1,A); land(toa+.28); lay(fx,K,w("c1",6)+.3,-8); put("scan_lock",w("c1",6)+.28,-12)
for i in range(int((po-w("c1",6)-.5)/.15)): lay(fx,pluck(60,.04),w("c1",6)+.45+i*.15,-25)
put("bell",po,-10,1.2); land(po+.02,-10); funk(po,c["d"]-.03,2,B_)
a0=c["d"]+.05; st=(e("d1")-.35-a0)/16; tuba(c["d"],e("d1")-.1)
for i in range(16): land(a0+i*st+.18,-13); lay(fx,pluck(60+i,.07),a0+i*st+.18,-20)
bad(w("d1",4))
funk(c["e"],e("e1")+.75,2,B_); lay(fx,pluck(88,.2),s("e1")+.55,-10); put("medal",s("e1")+.55,-15,1.2); land(w("e1",4)-.09); lay(mu,K,e("e1")+.8,-5)
for x in("a2","b","b2","c","d","e"): put("whoosh",c[x]-.28,-17,.6)
tail=src[src.index("env=np.convolve"):]; exec(tail)
