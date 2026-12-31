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

who=s("a2")-.12; roar=s("a3")-.12; zp=e("a3")+.08; huh=s("a5")-.1; hung=s("b1")-.12; bed=w("b1",6)-.08; take=w("b1",11)-.08; bal=s("b2")-.15; vs=s("b3")-.12; perm=s("b4")-.1; ask=s("c0")-.14; slp=s("c1")-.12; cmp_=w("c1",5)-.08; lift=s("c2")-.12; guard=w("c2",6)-.08; morn=s("c3")-.12; back=w("c3",7)-.1; sign=s("d1")-.12; wet=s("d2")-.18; pump=s("e1")-.14; flood=w("e1",6)-.1; EN=e("e2")
def dark(a,b,g_=-13):
    d=b-a; t=T(d); lay(mu,sum(np.sin(2*np.pi*hz(m_)*(1+dt)*t) for m_ in(33,34,40) for dt in(-.003,.003))*np.minimum(1,t/.15)*(.7+.3*np.sin(2*np.pi*.8*t))*np.minimum(1,(d-t)/.1),a,g_)
def drip(q,g_=-16): lay(fx,pop(rg.integers(700,1300),.08),q,g_)
def wave(d,f=700): t=T(d); return low(rg.standard_normal(len(t)),f)*np.sin(np.pi*t/d)**2*3
dark(.0,zp+.3); lay(fx,boom(1.4),.02,-5)
for k in range(5): crunch(.05+k*.36,-12)
for q in(.3,.9,1.5,2.1,2.7): put("heartbeat",q,-12,.4)
put("whoosh",who-.1,-12,.6); lay(fx,pluck(38,.6),who+.1,-10); lay(fx,suck(.4),roar-.35,-12); lay(fx,boom(2.0),roar,-1); put("record_hit",roar,-13,.8)
t=T(1.3); lay(fx,low(rg.standard_normal(len(t)),420)*(.55+.45*np.sign(np.sin(2*np.pi*23*t)))*np.sin(np.pi*t/1.3)*3,s("a3"),-11)
t=T(.34); n=rg.standard_normal(len(t)); lay(fx,(n-low(n,1500))*(.5+.5*np.sign(np.sin(2*np.pi*np.cumsum(60+260*t/.34)/SR))),zp,-12)
t=T(.7); lay(fx,np.sin(2*np.pi*np.cumsum(420*np.exp(-t*2.6))/SR)*np.exp(-t*2.4),zp+.34,-14); lay(fx,boing(),zp+.62,-13); lay(fx,pop(),zp+.4,-10)
groove(zp+.62,huh-.03,1,(48,48,53,55),.17); lay(fx,boing(.4),huh,-12); put("record_hit",huh,-16,.5)
groove(hung,bed-.03,2,(45,45,50,52),.182)
for k in range(8): q=hung+.18+k*.365; q<bed-.1 and (put("plate",q,-20,.25),lay(fx,step(120),q,-10))
lay(fx,pluck(76,.5),bed,-14); snore(bed+.3); snore(bed+1.1); [lay(mu,pluck(n_,.5),bed+k*.3,-17) for k,n_ in enumerate((69,72,76,72,69))]
groove(take,bal-.03,1,(43,43,48,50),.17); lay(fx,pop(600),w("b1",13)+.2,-9); ham(w("b1",13)+.2,-16)
put("whoosh",bal-.08,-17,.5); groove(bal,w("b2",5)-.05,1,(48,48,50,43),.16)
for k in range(3): lay(fx,step(190),bal+.35+k*.12,-9)
put("medal",w("b2",4),-17,.7); lay(fx,pluck(40,.8),w("b2",5),-9); lay(fx,riser(w("b2",8)-w("b2",6)),w("b2",6),-16)
for k in range(5): lay(fx,step(170-12*k),w("b2",6)+.3+k*.09,-9)
lay(fx,boom(1.1),w("b2",8)+.2,-4); lay(fx,boing(),w("b2",8)+.25,-15)
groove(vs,perm-.03,2,(50,50,53,48),.13); q=vs+.18
while q<perm-.1: ham(q,-17); lay(fx,pop(420,.09),q+.25,-13); q+=.476
lay(fx,boom(.5),w("b4",1)+.1,-7); put("plate",w("b4",1)+.1,-20,.3); [lay(fx,pluck(n_,.4),w("b4",1)+.2+k*.09,-13) for k,n_ in enumerate((72,76,79))]
groove(ask,slp-.03,2,(45,45,48,50),.14)
for k in range(9): q=ask+.4+k*.14; q<slp-.1 and lay(fx,pop(300+40*(k%3),.06),q,-15)
lay(fx,pluck(76,.4),slp+.02,-12); snore(slp+.6); snore(slp+1.5); [lay(mu,pluck(n_,.5),slp+k*.3,-17) for k,n_ in enumerate((69,72,76,72,69,67,64)) if slp+k*.3<cmp_]
groove(cmp_,lift-.03,2,(45,45,50,43),.155); put("whoosh",cmp_-.05,-17,.5); a_=w("c1",9)-.05; b_=w("c1",13)+.3; lay(fx,riser(b_-a_),a_,-17); put("medal",b_-.05,-13,1.0)
for k in range(14): lay(fx,tick(k%2==0),a_+(b_-a_)*k/14,-20)
lay(fx,pluck(78,.4),lift+.02,-12); groove(lift,guard-.03,2,(40,40,43,45),.15); put("dumbbell",lift+.75,-15,.5); put("dumbbell",lift+2.1,-15,.5)
groove(guard,morn-.03,2,(45,48,50,52),.14); a_=w("c2",8)-.05
for k in range(4): lay(fx,pop(170+30*k,.2),guard+.1+k*.3,-13)
lay(fx,boing(),a_+.33,-6); put("whoosh",a_+.35,-10,.7); put("plate",a_+.95,-13,.5)
lay(fx,pluck(81,.4),morn+.02,-12); groove(morn,back-.03,2,(48,53,55,48),.15); [lay(fx,pop(260+60*k,.14),w("c3",1)+k*.3+.2,-10) for k in range(4)]; [lay(fx,pop(1900+300*(k%3),.07),morn+.1+k*.13,-25) for k in range(7)]
groove(back,sign-.03,2,(48,53,55,48),.15); [ham(back+.4+k*.26,-15) for k in range(4)]; put("medal",back+1.3,-15,1.0)
groove(sign,wet-.03,1,(48,48,53,55),.17); t=T(.6); n=rg.standard_normal(len(t)); lay(fx,(n-low(n,3000))*(.5+.5*np.sin(2*np.pi*9*t)),w("d1",3)+.1,-22); put("medal",w("d1",3)+.7,-17,.7)
dark(wet,pump,-15); [drip(wet+.02+k*.17*(1-.02*k)) for k in range(14)]; lay(fx,wave(2.2),wet+.2,-14); lay(fx,pluck(37,.7),w("d2",2)-.05,-9)
groove(pump,flood-.03,1,(40,40,41,41),.15); lay(fx,riser(flood-pump),pump,-12)
for k in range(6): q=pump+.3+k*.36; q<flood-.1 and lay(fx,pop(150+40*k,.3),q,-8)
lay(fx,boom(1.6),flood,-3); lay(fx,wave(1.4,1300),flood,-7); lay(fx,wave(3.2),flood+.6,-13); groove(flood+.1,EN+.35,2,(45,45,46,46),.13); [drip(flood+k*.21,-20) for k in range(16)]
lay(fx,pop(),w("e1",8),-10); lay(fx,boing(),s("e2")-.1,-13); lay(fx,pop(760,.1),w("e2",1)+.35,-8); lay(fx,pluck(84,.35),w("e2",1)+.4,-11)
lay(fx,wave(.9,1600),EN+.3,-2); lay(fx,boom(1.4),EN+.9,-3); lay(fx,pop(),EN+.97,-10); lay(fx,pop(560),EN+1.07,-11); lay(fx,pop(640),EN+1.2,-12); [lay(fx,pop(300+50*k,.12),EN+1.3+k*.17,-20) for k in range(6)]
tail=src[src.index("env=np.convolve"):]; exec(tail)
