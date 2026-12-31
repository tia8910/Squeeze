import json
src=open("../sw/mix.py").read(); a=src.index("SR=48000"); b=src.index("# 120 beats a minute")
exec("import json,subprocess,numpy as np\n"+src[a:b].replace('J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}','L={x["id"]:x for x in json.load(open("tl.json"))}'))
END=e("e5")+.10; DUR=END+2.1; vo=np.pad(vo,(0,max(0,int(DUR*SR)-len(vo))))[:int(DUR*SR)]; N=len(vo); fx=np.zeros(N,np.float32); mu=np.zeros(N,np.float32)
Kc=dict(eye=6.32,n=7.4,p=s("b3")-.12,m=s("c1")-.2,d1=s("d1")-.12,s=s("d2")-.16,d3=s("d3")-.12,d4=s("d4")-.13,back=s("e1")-.12,rep=s("e1")+.95,x=s("e2")-.12)
def low(x,f): X=np.fft.rfft(x); q=np.fft.rfftfreq(len(x),1/SR); return np.fft.irfft(X/(1+(q/f)**4),len(x))
def pad_(ms,d,f=700,sw=.13):   # a wide, breathing chord
    t=T(d); x=sum(np.sin(2*np.pi*hz(m)*(1+dt)*t+m)+.5*np.sin(4*np.pi*hz(m)*(1+dt)*t) + .3*np.sin(6*np.pi*hz(m)*(1-dt)*t) for m in ms for dt in(-.003,0,.0035)); return low(x,f)*(.75+.25*np.sin(2*np.pi*sw*t))*np.minimum(1,t/.7)*np.minimum(1,(d-t)/.7)
def boom(d=2.2): t=T(d); return np.sin(2*np.pi*np.cumsum(30+70*np.exp(-t*7))/SR)*np.exp(-t*2.2)+low(rg.standard_normal(len(t)),260)*np.exp(-t*5)*2
def zap(d=.35): t=T(d); n=rg.standard_normal(len(t)); g=(rg.random(len(t)//600+1)>.45).repeat(600)[:len(t)]; return (n-low(n,2200))*g*np.exp(-t*7)+.5*np.sin(2*np.pi*np.cumsum(3200*np.exp(-t*9)+300)/SR)*np.exp(-t*9)
def spark(d=.16): t=T(d); return np.sin(2*np.pi*np.cumsum(1500+2600*np.exp(-t*40))/SR)*np.exp(-t*34)
def suck(d): t=T(d); n=rg.standard_normal(len(t)); return low(n,900)*(t/d)**3*3+np.sin(2*np.pi*np.cumsum(60+260*(t/d)**2)/SR)*(t/d)**3
def beat(a,b,lv,roots=(33,33,29,36)):
    k=0; st=.15
    while a+k*st<b-.02:
        t=a+k*st;i=k%16;r=roots[(k//16)%4]
        if i in(0,6,10) or(lv>1 and i==13): lay(mu,K,t,-5)
        if i%8==4: lay(mu,C,t,-16)
        if i%2==0 or lv>1: lay(mu,H_,t,-25)
        if i in(0,3,6,10,12): lay(mu,bass(hz(r+(0,0,12,0,7)[(0,3,6,10,12).index(i)]),.15),t,-12)
        if lv>1 and i in(2,5,8,11,14): lay(mu,pluck(r+36+(0,7,12,10,3)[(2,5,8,11,14).index(i)]),t,-21)
        k+=1
# the gym, then the clock stops everything
beat(.0,2.72,1)
for q in(.58,2.5): put("dumbbell",q-.02,-14,.5)
for q in(.1,1.9): put("whoosh",q,-22,.6)
put("dumbbell",1.75,-19,.4); lay(fx,boom(),2.78,-3); lay(fx,suck(.5),2.30,-15); put("timer",2.80,-14,.6)
lay(mu,pad_((33,45,52),Kc["eye"]-2.7),2.8,-10)
for q in(4.45,4.95,5.45): put("heartbeat",q,-13,.45)
put("whoosh",3.25,-15,.7); lay(fx,boom(.8),5.55,-9); lay(fx,suck(1.85),5.55,-5); lay(fx,boom(1.6),7.4,-6)
# inside the head
ins=[(7.4,Kc["p"],(33,45,48,55)),(Kc["p"],Kc["m"],(29,41,48,57)),(Kc["m"],Kc["d1"],(36,43,52,59)),(Kc["x"],END,(32,33,44,51))]
for a_,b_,ch in ins: lay(mu,pad_(ch,b_-a_+.5,520 if a_>40 else 760),a_,-8)
b2=s("b2")-.12
for k in range(17): q=7.75+k*.29+.12*np.sin(k*5); q<b2 and lay(fx,spark(),q,-25+3*np.sin(k*3))
for d in range(5): lay(fx,pluck(74+(0,3,7,10,12)[d],.22),w("b1",2)+d*.62,-15)
lay(fx,zap(.6),b2,-9); lay(fx,boom(1.2),b2,-8)
for k in range(9): q=b2+.12+k*.36; q<Kc["m"]-.1 and (lay(fx,zap(.2),q,-19+k*.5),lay(mu,K,q,-7))
put("whoosh",Kc["p"]-.25,-14,.8); lay(fx,zap(.7),Kc["p"]+.85,-8); lay(fx,boom(1.4),Kc["p"]+.9,-7)
# eight weeks on the stands
put("whoosh",Kc["m"]-.2,-16,.7); beat(Kc["m"]+.02,Kc["d1"]-.05,1,(36,36,33,29)); a_,b_=w("c1",4),w("c2",3)
for k in range(8): lay(fx,tick(k%2==0),a_+(b_-a_)*k/8,-14)
lay(fx,riser(.8),w("c2",4)-.8,-17); put("record_hit",w("c2",4)-.02,-13,1.0); put("plate",w("c2",4),-13,.8); lay(fx,pluck(64,.4),w("c3",0),-12); lay(fx,pluck(57,.5),w("c3",0)+.16,-12)
# how to
beat(Kc["d1"],Kc["s"]-.02,2); put("whoosh",Kc["d1"]-.2,-17,.6); put("scan_lock",w("d1",4)-.08,-15); put("scan_lock",w("d1",6)-.08,-15)
lay(fx,suck(.5),Kc["s"]-.3,-14); lay(mu,pad_((33,45,52,57),Kc["d3"]-Kc["s"]+.3),Kc["s"],-9); q=w("d2",5); lay(fx,riser(.95),q,-13); lay(fx,boom(.9),q+.95,-9); lay(fx,pluck(81,.5),q+.95,-11)
beat(Kc["d3"],Kc["d4"]-.02,2,(29,29,33,33)); put("plate",Kc["d3"]+1.0,-15,.7); put("plate",w("d3",4),-9,1.2); lay(fx,boom(1.0),w("d3",4),-5)
beat(Kc["d4"],Kc["back"]-.05,1); put("whoosh",Kc["d4"]-.2,-18,.6); lay(fx,pluck(76,.25),Kc["d4"]+.9,-14); lay(fx,pluck(81,.3),Kc["d4"]+1.05,-14)
lay(fx,suck(1.05),Kc["back"]-.05,-7); lay(fx,boom(1.2),Kc["rep"],-3); put("timer",Kc["rep"],-11,.6); put("dumbbell",Kc["rep"]+.02,-15,.5)
# the visitor
x0=Kc["x"]; lay(fx,boom(1.6),x0,-6)
t=T(1.5); lay(fx,low(rg.standard_normal(len(t)),500)*np.sin(np.pi*t/1.5)**2*2+np.sin(2*np.pi*np.cumsum(90+60*np.sin(np.pi*t/1.5))/SR)*np.sin(np.pi*t/1.5)**2,45.5,-9)
q=x0+2.6; k=0
while q<END-.25: put("heartbeat",q,-13+min(6,k*.55),.42); q+=max(.40,.95-k*.055); k+=1
for k in range(16):       # wet little pulls as it crawls
    q=50.3+k*.40; t=T(.22); q<END-.2 and lay(fx,low(rg.standard_normal(len(t)),1100+300*np.sin(k))*np.sin(np.pi*t/.22)**2*np.sin(2*np.pi*(22+k)*t),q,-17+k*.35)
t=T(4.2); lay(mu,sum(np.sin(2*np.pi*hz(m)*(1+.012*(t/4.2)**2*np.sin(2*np.pi*5*t))*t) for m in(68,69,75))*(t/4.2)**2,END-4.2,-13)
fx[int(END*SR):]=0; mu[int(END*SR):]=0
lay(fx,suck(.42),END+.03,-9); lay(fx,boom(1.6),END+.43,-2); put("medal",END+.62,-17,1.3); lay(fx,zap(.4),END+.42,-14)
tail=src[src.index("env=np.convolve"):]; exec(tail)
