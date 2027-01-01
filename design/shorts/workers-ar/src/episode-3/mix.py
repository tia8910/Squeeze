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
def ham(q,g_=-15): t=T(.18); lay(fx,(np.sin(2*np.pi*1850*t)+.6*np.sin(2*np.pi*2930*t))*np.exp(-t*34)*.6+low(rg.standard_normal(len(t)),2500)*np.exp(-t*90),q,g_)
def snore(q): t=T(1.0); lay(fx,low(rg.standard_normal(len(t)),700)*np.sin(np.pi*t)**2*(.5+.5*np.sign(np.sin(2*np.pi*27*t)))*2,q,-17)
def siren(d): t=T(d); return np.sin(2*np.pi*np.cumsum(780+240*np.sin(2*np.pi*3.4*t))/SR)*.7
def crunch(q,g_=-9): t=T(.16); n=rg.standard_normal(len(t)); lay(fx,(n-low(n,500))*np.exp(-t*26)*(rg.random(len(t)//260+1)>.4).repeat(260)[:len(t)],q,g_)


c0=lambda k,i,d=.08:w(k,i)-d
who=s("a2")-.12; boat=s("a3")-.12; we=s("a4")-.1; work=s("b1")-.12; pull=c0("b1",6); swell=c0("b1",12); xray=s("b2")-.12; mir=s("c1")-.12; tell=s("c2")-.1; defl=s("c3")-.12; ask=s("d0")-.14; lite=s("d1")-.12; bars=c0("d1",5); eat=s("d2")-.12; store=c0("d2",7); shape=s("d3")-.12; grow=c0("d3",6); bill=s("e1")-.12; what=s("e2")-.08; shake=s("e3")-.3; trem=s("f1")-.14; end=c0("f1",6,.1); EN=e("f2")
def dark(a,b,g_=-13):
    d=b-a; t=T(d); lay(mu,sum(np.sin(2*np.pi*hz(m_)*(1+dt)*t) for m_ in(33,34,40) for dt in(-.003,.003))*np.minimum(1,t/.15)*(.7+.3*np.sin(2*np.pi*.8*t))*np.minimum(1,(d-t)/.1),a,g_)
def drip(q,g_=-16): lay(fx,pop(rg.integers(700,1300),.08),q,g_)
def wave(d,f=700): t=T(d); return low(rg.standard_normal(len(t)),f)*np.sin(np.pi*t/d)**2*3

def hiss(a,b,g_=-20):
    d=b-a; t=T(d); n=rg.standard_normal(len(t)); lay(fx,(low(n,3800)-low(n,500))*np.minimum(1,t/.08)*np.minimum(1,(d-t)/.12),a,g_)
def rumble(a,b,g_=-9):
    d=b-a; t=T(d); lay(fx,low(rg.standard_normal(len(t)),110)*4*(.7+.3*np.sin(2*np.pi*13*t))*np.minimum(1,t/.3)*np.minimum(1,(d-t)/.08),a,g_)
def chime(q,ns=(72,76,79),g_=-13): [lay(fx,pluck(n_,.4),q+k*.08,g_) for k,n_ in enumerate(ns)]
# the flood
lay(fx,boom(.5),.0,-12); hiss(.75,boat,-25); lay(fx,wave(2.0,1200),.9,-16); lay(fx,wave(2.2),1.4,-13); groove(.75,boat-.03,2,(45,45,46,46),.125)
for k in range(10): drip(.8+k*.25,-20)
put("whoosh",who-.08,-13,.6); lay(fx,pluck(38,.6),who+.05,-10)
# the plumber sails in: everything calms down
put("whoosh",boat-.1,-12,.7); lay(fx,wave(1.4,900),boat,-12); groove(boat+.12,we-.05,1,(48,53,55,48),.2); [lay(mu,pluck(n_,.5),boat+.1+k*.2,-15) for k,n_ in enumerate((60,64,67,72,76))]
put("record_hit",we,-13,.6); lay(fx,boing(.45),we+.05,-11)
# work and what it leaves
groove(work,pull-.03,2,(45,45,50,52),.17)
for k in range(5): ham(work+.28+k*.698,-17)
for k in range(11): q=w("b1",3)-.05+k*.13; lay(fx,pop(rg.integers(240,420),.11),q,-13)
lay(fx,boing(.35),w("b1",5),-13)
groove(pull,swell-.03,1,(43,43,41,40),.16); [lay(fx,pop(300+50*k),pull+.08+k*.07,-13) for k in range(4)]
q=w("b1",8)+.1
while q<swell-.15: lay(fx,slurp(.42),q,-11); q+=.36
lay(fx,riser(w("b1",13)-swell+.05),swell,-10); lay(fx,boom(1.9),w("b1",13)+.05,-1); lay(fx,boing(),w("b1",13)+.12,-8); lay(fx,wave(.8,1500),w("b1",13)+.05,-9)
# seen through
groove(xray,mir-.03,1,(48,48,50,43),.17); lay(fx,wave(1.1,900),xray+.2,-13); lay(fx,pop(),w("b2",3)-.03,-9); lay(fx,pop(520),w("b2",5),-11); lay(fx,riser(.2),w("b2",5)+.2,-14); lay(fx,boom(.4),w("b2",5)+.42,-10)
# the mirror
lay(fx,boom(1.2),mir,-7); put("medal",mir+.05,-12,1.2); groove(mir+.05,tell-.05,2,(52,52,55,57),.13); chime(mir+.15,(76,79,83,88),-14); lay(fx,boom(.8),w("c1",3),-7)
put("record_hit",tell-.02,-9,.7); lay(fx,pop(200,.2),tell+.03,-6); lay(fx,wave(.9,1500),tell+.05,-13); lay(fx,pluck(37,.6),tell+.05,-11)
for k in range(12): lay(fx,tick(k%2==0),defl+.08+k*.085,-17)
a_=w("c3",3)-.1; t=T(.85); n=rg.standard_normal(len(t)); lay(fx,(low(n,2600)-low(n,300))*(.6+.4*np.sign(np.sin(2*np.pi*np.cumsum(46-30*t/.85)/SR)))*np.exp(-t*1.6),a_,-9); [lay(mu,pluck(n_,.5),a_+k*.19,-13) for k,n_ in enumerate((60,59,58,57))]
# three secrets
groove(ask,lite-.03,2,(45,45,48,50),.14); [lay(fx,pop(300+60*k),ask+.05+k*.05,-13) for k in range(4)]; chime(w("d0",2),(76,81),-13)
lay(fx,pluck(76,.4),lite+.02,-12); groove(lite,bars-.03,2,(40,40,43,45),.15); put("dumbbell",lite+.8,-17,.4)
q=w("d1",3)
while q<bars-.05: lay(fx,tick(True),q,-15); q+=.14
groove(bars,eat-.03,2,(45,45,50,43),.155); put("whoosh",bars-.05,-17,.5)
for a_,b_,n_ in((w("d1",6),w("d1",9)+.15,3),(w("d1",12),w("d1",16)+.3,12)):
    for k in range(n_): lay(fx,pop(260+38*k,.12),a_+(b_-a_)*(k+1)/n_,-9 if n_==3 else -12)
    (chime(b_+.02) if n_==3 else (lay(fx,boing(),b_+.05,-11),lay(fx,boom(.6),b_,-10)))
lay(fx,pluck(81,.4),eat+.02,-12); groove(eat,store-.03,2,(48,53,55,48),.15); [lay(fx,step(f),q,-6) for q,f in((w("d2",2)+.08,120),(w("d2",4)+.08,170),(w("d2",4)+.26,190))]
groove(store,shape-.03,2,(48,53,55,57),.15); [lay(fx,step(110+10*k),w("d2",8)-.05+k*.13,-7) for k in range(5)]; [drip(w("d2",11)+.12+k*.08,-11) for k in range(5)]; chime(w("d2",12),(79,84),-14)
lay(fx,pluck(84,.4),shape+.02,-12); groove(shape,grow-.03,1,(43,43,48,50),.16); t=T(.5); lay(fx,np.sign(np.sin(2*np.pi*60*t))*rg.standard_normal(len(t))*np.sin(np.pi*t/.5),w("d3",2)-.1,-25); lay(fx,boom(.6),w("d3",4)+.12,-4); put("plate",w("d3",4)+.12,-19,.3)
groove(grow,bill-.03,2,(48,50,52,55),.14)
for k in range(5): lay(fx,pluck((60,64,67,72,76)[k],.4),grow+.4+k*(w("d3",15)-grow-.3)/4,-11); lay(fx,step(150),grow+.35+k*(w("d3",15)-grow-.3)/4,-10)
lay(fx,pop(),w("d3",11),-11); lay(fx,pop(520),w("d3",13),-11); put("medal",w("d3",15)+.1,-14,1.0)
# the bill and the shake
groove(bill,what-.05,1,(48,53,55,48),.19); lay(fx,suck(.9)[::-1],bill,-17); a_=w("e1",5)-.1; [lay(fx,tick(k%2==0),a_+k*.035,-15) for k in range(16)]; put("medal",a_+.6,-11,.8)
put("record_hit",what,-13,.6); lay(fx,boing(.4),what+.04,-13)
rumble(L["e2"]["end"]-.05,trem,-8); dark(shake,trem,-14); lay(fx,boom(1.6),shake,-3)
for k in range(9): lay(fx,step(rg.integers(80,190)),shake+.15+k*.23+rg.random()*.08,-11)
lay(fx,pluck(37,.7),w("e3",3),-9)
rumble(trem,end,-15); lay(fx,riser(end-trem),trem,-11)
for k in range(10): q=trem+.1+k*(.30-.013*k); q<end and put("heartbeat",q,-10,.3)
lay(fx,boom(1.8),end,-2); rumble(end,EN+.4,-11); groove(end+.1,EN+.2,2,(45,45,46,46),.125); [lay(fx,step(rg.integers(80,190)),end+k*.31+rg.random()*.1,-13) for k in range(12)]
lay(fx,pop(),w("f1",8),-10); lay(fx,boing(),s("f2")-.1,-13); lay(fx,pop(760,.1),w("f2",1)+.35,-8); lay(fx,pluck(84,.35),w("f2",1)+.4,-11)
lay(fx,suck(.3),EN+.2,-8); lay(fx,boom(2.0),EN+.5,0); [crunch(EN+.5+k*.09,-9-2*k) for k in range(4)]; lay(fx,pop(),EN+.66,-10); lay(fx,pop(560),EN+.76,-11); lay(fx,pop(640),EN+.88,-12); [lay(fx,step(rg.integers(120,260)),EN+1.0+k*.2,-20) for k in range(6)]
n0=int(.75*SR); fx[:n0]*=np.linspace(.0,.25,n0); mu[:n0]*=.0
tail=src[src.index("env=np.convolve"):]; exec(tail)
