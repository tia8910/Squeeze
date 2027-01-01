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
tea=s("a2")-.1; who=s("a3")-.12; nerve=s("a4")-.3; angry=s("a5")-.1; lift=s("b1")-.12; tired=c0("b1",3); send=c0("b1",5); own=c0("b1",8); gauge=s("b2")-.12; fine=s("c1")-.12; toss=s("c2")-.1; rep=s("d1")-.12; study=c0("d1",9); focus=s("d2")-.12; heavy=s("d3")-.12; hop=s("e1")-.12; calm=s("e2")-.1; door=s("e3")-.25; months=s("f1")-.14; end=c0("f1",7,.1); EN=e("f2")
def dark(a,b,g_=-13):
    d=b-a; t=T(d); lay(mu,sum(np.sin(2*np.pi*hz(m_)*(1+dt)*t) for m_ in(33,34,40) for dt in(-.003,.003))*np.minimum(1,t/.15)*(.7+.3*np.sin(2*np.pi*.8*t))*np.minimum(1,(d-t)/.1),a,g_)
def drip(q,g_=-16): lay(fx,pop(rg.integers(700,1300),.08),q,g_)
def wave(d,f=700): t=T(d); return low(rg.standard_normal(len(t)),f)*np.sin(np.pi*t/d)**2*3

def hiss(a,b,g_=-20):
    d=b-a; t=T(d); n=rg.standard_normal(len(t)); lay(fx,(low(n,3800)-low(n,500))*np.minimum(1,t/.08)*np.minimum(1,(d-t)/.12),a,g_)
def rumble(a,b,g_=-9):
    d=b-a; t=T(d); lay(fx,low(rg.standard_normal(len(t)),110)*4*(.7+.3*np.sin(2*np.pi*13*t))*np.minimum(1,t/.3)*np.minimum(1,(d-t)/.08),a,g_)
def chime(q,ns=(72,76,79),g_=-13): [lay(fx,pluck(n_,.4),q+k*.08,g_) for k,n_ in enumerate(ns)]

def zapp(q,d=.5,g_=-10):
    t=T(d); n=rg.standard_normal(len(t)); lay(fx,(n-low(n,1200))*(rg.random(len(t)//300+1)>.45).repeat(300)[:len(t)]*np.exp(-t*5)+.5*np.sign(np.sin(2*np.pi*100*t))*np.exp(-t*6),q,g_)
def creak(q,d=.9,g_=-14):
    t=T(d); f=95+55*np.sin(2*np.pi*1.1*t); lay(fx,np.sign(np.sin(2*np.pi*np.cumsum(f)/SR))*np.sin(2*np.pi*np.cumsum(f*6.3)/SR)*np.sin(np.pi*t/d)*(.6+.4*np.sin(2*np.pi*17*t)),q,g_)
# the quake
rumble(0,nerve+.3,-12); lay(fx,boom(1.6),.9,-7); [lay(fx,step(rg.integers(80,200)),.9+k*.24+rg.random()*.1,-13) for k in range(14)]; groove(.9,tea-.05,2,(45,45,46,46),.125)
put("record_hit",tea,-16,.5); ham(tea+.42,-12); lay(fx,pop(500),tea+.42,-10); [lay(mu,pluck(n_,.4),tea+.1+k*.16,-15) for k,n_ in enumerate((60,64,67,72))]
lay(fx,boom(.8),who,-5); [lay(fx,step(rg.integers(100,220)),who+.03+k*.06,-9) for k in range(7)]; groove(who+.1,nerve-.03,1,(40,40,43,41),.14)
t=T(.36); lay(fx,np.sin(2*np.pi*np.cumsum(1900-1300*t/.36)/SR)*np.sin(np.pi*t/.36),nerve,-15); zapp(nerve+.33,.8,-6); lay(fx,boom(1.3),nerve+.34,-3); put("record_hit",nerve+.34,-12,.7)
put("record_hit",angry,-15,.5); lay(fx,boing(.45),w("a5",1),-12); zapp(angry+.1,.5,-19); zapp(angry+.7,.4,-19)
# why it shakes
groove(lift,tired-.03,1,(40,40,43,41),.15); put("dumbbell",lift+.1,-12,.6); [lay(mu,pluck(n_,.5),tired+.08+k*.2,-12) for k,n_ in enumerate((57,55,53,52,50))]
groove(send,own-.03,2,(50,50,53,48),.115); [lay(fx,step(140+20*(k%3)),send+.08+k*.085,-13) for k in range(12)]; zapp(send,.25,-16)
groove(own,gauge-.03,2,(45,45,46,46),.13); [lay(fx,pop(220+70*(k%4),.15),own+.05+k*.155,-11) for k in range(int((gauge-own-.1)/.155))]; creak(own+.1,.7,-18); creak(own+.85,.6,-18); lay(fx,boing(.35),w("b1",11),-14)
groove(gauge,fine-.03,1,(40,40,41,43),.15); lay(fx,riser(w("b2",5)-w("b2",2)+.3),w("b2",2)-.2,-12)
for k in range(16): q=w("b2",2)-.1+k*(.16-.005*k); q<fine-.1 and lay(fx,tick(k%2==0),q,-16)
put("medal",w("b2",6),-18,.5)
rumble(fine,toss,-17); 
for k in range(9): q=fine+.05+k*.37; q<toss-.15 and put("heartbeat",q,-9,.35)
lay(fx,riser(toss-fine-.2),fine+.1,-14)
groove(toss,rep-.03,2,(50,53,50,46),.115); [lay(fx,boing(.3),toss+.05+k*.38,-15) for k in range(6)]; [lay(fx,step(rg.integers(110,230)),toss+.1+k*.21,-10) for k in range(10)]
# three secrets
lay(fx,pluck(76,.4),rep+.02,-12); groove(rep,study-.03,2,(45,45,48,50),.15); f_=w("d1",4)-.1; [lay(fx,pop(330+45*k,.1),rep+.2+(f_-rep-.2)*(k+1)/8,-12) for k in range(8)]; lay(fx,pop(900),f_+.05,-12); lay(fx,pop(900),f_+.25,-12); put("plate",w("d1",7),-14,.4); lay(fx,boom(.5),w("d1",7),-7)
groove(study,focus-.03,2,(45,45,50,43),.155); put("whoosh",study-.05,-17,.5); lay(fx,riser(w("d1",16)-w("d1",13)),w("d1",13),-15); chime(w("d1",16)+.02)
lay(fx,pluck(81,.4),focus+.02,-12); groove(focus,heavy-.03,2,(48,53,55,48),.15); lay(fx,pop(),w("d2",6)-.08,-9); chime(w("d2",6)+.02,(79,84),-14); lay(fx,boing(.4),w("d2",8),-13); [lay(fx,pop(360+70*k,.1),w("d2",11)+.08+k*.24,-10) for k in range(5)]
lay(fx,pluck(84,.4),heavy+.02,-12); a_=w("d3",10)-.06; groove(heavy,a_-.03,1,(40,40,41,43),.16); rumble(heavy,a_,-18); lay(fx,boom(.6),heavy+.1,-9); put("dumbbell",w("d3",8),-11,.6); lay(fx,suck(.25)[::-1],a_,-11); lay(fx,pop(),a_+.05,-7); groove(a_+.1,hop-.03,2,(48,53,55,48),.15); chime(a_+.3)
# all together
rumble(hop,w("e1",6),-16); lay(fx,riser(w("e1",6)-hop-.05),hop,-11); [(lay(fx,boom(.5),w("e1",i),-4),creak(w("e1",i),.35,-15)) for i in(4,5)]
a_=w("e1",6)-.04; lay(fx,boom(1.5),a_,-1); put("whoosh",a_,-9,.7); put("record_hit",a_+.02,-11,.8); chime(a_+.1,(72,76,79,84),-10)
[lay(mu,pluck(n_,.7),calm+k*.22,-12) for k,n_ in enumerate((60,64,67,72,76))]
q=L["e2"]["end"]+.02; lay(fx,boom(1.6),q+.18,-2); [lay(fx,step(rg.integers(80,220)),q+.08+k*.05,-7) for k in range(14)]
dark(door,months,-13); creak(door+.3,1.0,-17); [lay(mu,pluck(n_,.9),door+.25+k*.55,-13) for k,n_ in enumerate((69,68,69,65,64))]; lay(fx,pluck(37,.7),w("e3",6),-10)
groove(months,w("f1",4)-.05,1,(45,45,43,41),.17); [put("whoosh",months+.4+k*.2,-20,.2) for k in range(6)]; lay(fx,pop(),w("f1",4),-10); lay(fx,pop(430),w("f1",6),-10); dark(w("f1",4),end,-16)
dark(end,EN+.2,-13); groove(end+.1,EN+.1,1,(45,45,46,46),.15); [(lay(fx,step(95),end+.3+k*1.257,-3),lay(fx,step(95),end+.44+k*1.257,-5)) for k in range(3)]
lay(fx,pop(),w("f1",9),-10); lay(fx,boing(),s("f2")-.1,-14); lay(fx,pop(760,.1),w("f2",1)+.35,-8); lay(fx,pluck(84,.35),w("f2",1)+.4,-11)
creak(EN+.12,.6,-9); lay(fx,riser(.5),EN+.2,-10); lay(fx,boom(1.6),EN+.7,-5); [lay(mu,pluck(n_,1.2),EN+.7+k*.07,-7) for k,n_ in enumerate((60,67,72,76,79,84))]; lay(fx,pop(),EN+.74,-10); lay(fx,pop(560),EN+.84,-11); lay(fx,pop(640),EN+.96,-12)
n0=int(.75*SR); fx[:n0]*=np.linspace(.0,.25,n0); mu[:n0]*=.0
tail=src[src.index("env=np.convolve"):]; exec(tail)
