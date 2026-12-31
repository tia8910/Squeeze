import json,sys
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
DUR=float(sys.argv[1]); vo=np.pad(vo,(0,max(0,int(DUR*SR)-len(vo))))[:int(DUR*SR)]; N=len(vo); fx=np.zeros(N,np.float32); mu=np.zeros(N,np.float32)
def low(x,f): X=np.fft.rfft(x); q=np.fft.rfftfreq(len(x),1/SR); return np.fft.irfft(X/(1+(q/f)**4),len(x))
def boom(d=2.2): t=T(d); return np.sin(2*np.pi*np.cumsum(30+70*np.exp(-t*7))/SR)*np.exp(-t*2.2)+low(rg.standard_normal(len(t)),260)*np.exp(-t*5)*2
def suck(d): t=T(d); n=rg.standard_normal(len(t)); return low(n,900)*(t/d)**3*3+np.sin(2*np.pi*np.cumsum(60+260*(t/d)**2)/SR)*(t/d)**3
def pop(f=420,d=.12): t=T(d); return np.sin(2*np.pi*np.cumsum(f*(1+2.2*t/d))/SR)*np.exp(-t*26)
def boing(d=.55): t=T(d); return np.sin(2*np.pi*np.cumsum(210+90*np.exp(-t*3)*np.sin(2*np.pi*(15-9*t)*t))/SR)*np.exp(-t*7)
def snap(d=.12): t=T(d); n=rg.standard_normal(len(t)); return (n-low(n,900))*np.exp(-t*60)+pluck(50+rg.integers(12),d)[:len(t)]*.6
def rip(d=.7): t=T(d); n=rg.standard_normal(len(t)); g=(rg.random(len(t)//420+1)>.35).repeat(420)[:len(t)]; return (n-low(n,700))*g*np.exp(-t*4)
def slurp(d=.5): t=T(d); n=rg.standard_normal(len(t)); return (low(n,2600)-low(n,700))*np.sin(np.pi*t/d)*(.6+.4*np.sin(2*np.pi*31*t))*3
def step(f=170): t=T(.09); return np.sin(2*np.pi*np.cumsum(f*np.exp(-t*12))/SR)*np.exp(-t*40)+low(rg.standard_normal(len(t)),1800)*np.exp(-t*70)*.5
def bub(a_,b_):
    q=a_
    while q<b_: lay(fx,pop(rg.integers(260,620),.07),q,-33); q+=.09+rg.random()*.2
# a cheeky plucked groove: offbeat strings, walking bass, clap
def groove(a,b,lv=1,roots=(45,45,50,40),st=.155):
    k=0
    while a+k*st<b-.05:
        t=a+k*st;i=k%16;r=roots[(k//16)%4]
        if i in(0,8): lay(mu,K,t,-8)
        if i in(4,12): lay(mu,C,t,-18)
        if i%2==1: lay(mu,H_,t,-30)
        if i in(0,3,6,8,11,14): lay(mu,bass(hz(r-12+(0,7,10,12,7,3)[(0,3,6,8,11,14).index(i)]),.16),t,-13)
        if i in(2,6,10,14): [lay(mu,pluck(r+12+x,.16),t,-21) for x in(0,3,7)]
        if lv>1 and i in(0,3,4,7,8,11,13): lay(mu,pluck(r+24+(0,3,5,7,10,7,3)[(0,3,4,7,8,11,13).index(i)],.22),t,-18)
        k+=1
T1=w("a1",4)+.05; cS=s("a2")-.18; cN=s("a3")-.1; cR=s("b1")-.12; cA=s("u1")-.12; b1_=w("a3",4)+.42; b0=w("a3",3)-.05
groove(.0,T1-.1,2); put("whoosh",.02,-16,.6); lay(fx,pop(500),.06,-10); put("dumbbell",.55,-18,.4); put("dumbbell",1.6,-20,.4)
lay(fx,suck(.75),T1-.7,-11); lay(fx,pop(180,.3),T1,-6); lay(fx,boing(),T1+.12,-15); put("whoosh",T1,-12,.7)
groove(T1+.25,cS-.02,2,(48,48,43,43)); bub(T1+.4,cS); lay(fx,slurp(),T1+.98,-13) if False else None; lay(fx,slurp(.5),3.18,-14); lay(fx,pop(300),s("u0")+.12,-14)
put("whoosh",cS-.1,-16,.6); groove(cS,w("a2",3)-.05,1); q=w("a2",3); lay(fx,riser(b1_-q),q,-13)
for k in range(9): put("heartbeat",q+k*.42*(1-.03*k),-12+k*.4,.35) if q+k*.42<cN else None
import math
def lcg(s_):
    while True: s_=s_*16807%2147483647; yield s_/2147483647
Q_=lcg(31)
for i in range(17):
    B=next(Q_);next(Q_);next(Q_); lay(fx,snap(),b0+(b1_-b0)*(B*.86+.02),-11)
lay(fx,boom(1.8),b1_,-1); lay(fx,rip(),b1_,-5); put("plate",b1_,-10,.9); lay(fx,boing(),b1_+.18,-12)
groove(cR,cA-.03,2,(52,52,50,50),.125)
for k in range(8): lay(fx,step(),cR+k*.15+.05,-12)
lay(fx,boing(.4),cR+1.04,-13); put("whoosh",cR-.08,-13,.5)
lay(fx,pluck(43,.5),cA,-9); lay(fx,pluck(37,.7),cA+.16,-9); groove(cA+.6,min(DUR,s("b2")),1,(40,40,45,45),.17)
cP=s("b2")-.15; cS2=w("b4",3)-.12; cC=s("c1")-.15; cD=s("c2")-.15; cE=s("c3")-.12; cF=s("d1")-.2; cG=s("d2")-.12; cH=s("d3")-.14; cI=s("d4")-.14; cJ=s("k1")-.14; cN2=s("u2")-.06; cK=s("e1")-.25; cL=s("f1")-.55; cM=s("f2")-.14; EN=e("k2")
def ham(q,g_=-15): t=T(.18); lay(fx,(np.sin(2*np.pi*1850*t)+.6*np.sin(2*np.pi*2930*t))*np.exp(-t*34)*.6+low(rg.standard_normal(len(t)),2500)*np.exp(-t*90),q,g_)
def snore(q): t=T(1.0); lay(fx,low(rg.standard_normal(len(t)),700)*np.sin(np.pi*t)**2*(.5+.5*np.sign(np.sin(2*np.pi*27*t)))*2,q,-17)
def siren(d): t=T(d); return np.sin(2*np.pi*np.cumsum(780+240*np.sin(2*np.pi*3.4*t))/SR)*.7
def crunch(q,g_=-9): t=T(.16); n=rg.standard_normal(len(t)); lay(fx,(n-low(n,500))*np.exp(-t*26)*(rg.random(len(t)//260+1)>.4).repeat(260)[:len(t)],q,g_)
if DUR>20:
    groove(cP,w("b3",7)-.05,1,(48,48,43,45),.16); put("whoosh",cP-.08,-18,.5); lay(fx,pop(),w("b2",1),-12)
    for k in range(3): lay(fx,pop(200,.25),cP+.6+k*1.2,-24)
    tb=w("b3",8)-.08; lay(fx,siren(tb-w("b3",7)+.35),w("b3",7),-17); put("whoosh",tb,-12,.7)
    for k in range(4): lay(fx,pop(520+k*90),w("b3",7)+k*.03,-15)
    groove(tb,cS2-.03,2,(45,45,50,52),.125); k=0
    while tb+.1+k*.09<cS2: lay(fx,step(150+25*(k%4)),tb+.1+k*.09,-16); k+=1
    put("scan_lock",cS2,-12); lay(fx,pop(160,.3),cS2,-9); a_,b_=w("b4",4),w("b4",9)-.05
    for k in range(22): lay(fx,tick(k%2==0),a_+(b_-a_)*(k/22)**1.6,-20)
    groove(cS2+.1,cC-.05,1,(40,40,43,45),.17); put("medal",w("b4",9),-14,.9); lay(fx,boom(.7),w("b4",9),-9)
    lay(fx,pluck(45,.5),cC,-10); put("plate",w("c1",1)+.05,-17,.4); lay(fx,pop(700,.08),w("c1",1)+.55,-14); lay(fx,pop(520,.08),w("c1",1)+.72,-18)
    lay(fx,pluck(52,.6),cD,-12); lay(fx,pluck(49,.6),cD+.3,-13); lay(fx,pluck(45,.9),cD+.6,-13); lay(fx,pop(),w("c2",2),-13)
    t=T(1.0); lay(fx,np.sin(2*np.pi*np.cumsum(190+22*np.sin(2*np.pi*6*t))/SR)*np.sign(np.sin(2*np.pi*190*t))*np.sin(np.pi*t)*.5,w("c2",2)+.3,-29)
    lay(fx,boom(1.1),cE,-3); put("record_hit",cE,-11,.8); lay(fx,boing(),cE+.1,-14); t=T(1.0); n=rg.standard_normal(len(t)); lay(fx,(low(n,1500)-low(n,400))*np.sin(np.pi*t)**2*4,w("c3",4)-.05,-13)
    groove(cF,cG-.03,2,(48,48,50,52)); [lay(fx,pop(330+70*k),cF+k*.06,-13) for k in range(5)]
    groove(cG,cH-.03,2,(45,45,50,43)); lay(fx,pluck(76,.4),cG+.02,-12); put("whoosh",cG,-18,.4)
    for k in range(4): lay(fx,pop(260+60*k,.14),w("d2",1)+k*.27+.2,-9); put("plate",w("d2",1)+k*.27+.2,-25,.15)
    for k in range(8): lay(fx,tick(k%2==0),w("d2",5)-.1+k*.18,-17)
    lay(fx,pluck(78,.4),cH+.02,-12); snore(cH+.55); snore(cH+1.45)
    for k,n_ in enumerate((69,72,76,72,69,67)): lay(mu,pluck(n_,.5),cH+k*.32,-17)
    lay(fx,pluck(81,.4),cI+.02,-12); groove(cI,cJ-.03,2,(45,45,48,50))
    k=0
    while cI+.22+k*.225<cJ: ham(cI+.22+k*.225,-17); k+=1
    put("whoosh",w("d4",2)-.15,-14,.5); put("plate",w("d4",2)+.18,-13,.5)
    groove(cJ,cN2-.02,1,(50,50,50,50),.18); put("whoosh",cN2,-15,.4); lay(fx,boom(1.2),cN2+.24,-2); put("plate",cN2+.24,-14,.5); lay(fx,boing(),cN2+.3,-9)
    lay(fx,riser(.5),cK-.45,-18); put("medal",cK+.02,-10,1.5); put("record_hit",cK,-15,1.0); groove(cK+.05,cL-.05,2,(48,53,55,48),.14)
    for k,n_ in enumerate((72,76,79,84)): lay(fx,pluck(n_,.5),w("e1",1)-.05+k*.08,-13)
    lay(fx,pop(120,.35),cL,-5); lay(fx,boom(1.8),cL+.1,-6); [lay(fx,pop(1500,.03),cL+q,-20) for q in(.0,.1,.21,.36,.5)]; ham(cL+.62,-14)
    d=EN-cL+.9; t=T(d); lay(mu,sum(np.sin(2*np.pi*hz(m_)*(1+dt)*t) for m_ in(33,34,40) for dt in(-.003,.003))*np.minimum(1,t/.6)*(.7+.3*np.sin(2*np.pi*.5*t)),cL,-13)
    q=cL+.7; k=0
    while q<EN+.6: put("heartbeat",q,-13+min(4,k*.4),.4); q+=max(.42,.85-k*.04); k+=1
    q=w("f1",4)-.1
    while q<EN+.4: crunch(q,-19 if q<cM else -15); q+=.48
    lay(fx,suck(.55),cM-.5,-12); lay(fx,boom(1.6),cM,-3); put("record_hit",w("f2",2),-14,.8); lay(fx,pop(),w("f2",2),-12)
    lay(fx,boing(),s('k2')-.08,-11); lay(fx,pop(),s('k2'),-11); lay(fx,pop(760,.1),w('k2',1)+.35,-8); lay(fx,pluck(84,.35),w('k2',1)+.4,-11)
    lay(fx,suck(.6),EN+.42,-6); lay(fx,boom(1.6),EN+1.03,-1); crunch(EN+1.02,-3); lay(fx,pop(),EN+1.06,-10); lay(fx,pop(560),EN+1.17,-11)
tail=src[src.index("env=np.convolve"):]; exec(tail)
