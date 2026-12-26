import json,subprocess,numpy as np
SR=48000; R="/home/user/Squeeze/app/src/main/res/raw/"; rg=np.random.default_rng(4)
J=json.load(open("tl.json")); T0=J["T0"]; L={x["id"]:x for x in J["tl"]}; vo=np.fromfile("vo.f32",np.float32); N=len(vo)
w=lambda i,k:L[i]["w"][k][0]; s=lambda i:L[i]["start"]; e=lambda i:L[i]["end"]
pcm=lambda f:np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
fx=np.zeros(N,np.float32); mu=np.zeros(N,np.float32); T=lambda d:np.arange(int(d*SR))/SR
def lay(b,p,t,db,norm=True):
    a=max(0,int(t*SR)); p=p/max(1e-3,np.abs(p).max()) if norm else p; z=min(N,a+len(p))
    if z>a: b[a:z]+=p[:z-a]*10**(db/20)
def put(n,t,db,cut=None):
    p=pcm(R+"sfx_"+n+".mp3")
    if cut: p=p[:int(cut*SR)]; k=min(len(p),int(.12*SR)); p[-k:]*=np.linspace(1,0,k)
    lay(fx,p,t,db)
def tick(hi): t=T(.07); return (np.sin(2*np.pi*(2600 if hi else 1900)*t)*.7+rg.standard_normal(len(t))*.35)*np.exp(-t*95)
def kick(): t=T(.42); return np.sin(2*np.pi*np.cumsum(46+110*np.exp(-t*34))/SR)*np.exp(-t*8.5)
def hat(): t=T(.06); n=rg.standard_normal(len(t)); return np.diff(n,prepend=0)*np.exp(-t*70)
def clap(): t=T(.2); return rg.standard_normal(len(t))*np.exp(-t*26)*(1+.6*np.sign(np.sin(2*np.pi*70*t))*(t<.03))
def riser(d): t=T(d); n=rg.standard_normal(len(t)); f=np.fft.rfft(n); return np.sin(2*np.pi*np.cumsum(180*np.exp(t/d*1.9))/SR)*(t/d)**2*.5+np.diff(n,prepend=0)*(t/d)**3*.35
def bass(f,d): t=T(d); x=sum(np.sin(2*np.pi*f*k*t)/k for k in(1,2,3,4)); return np.tanh(x*1.3)*np.minimum(1,t/.01)*np.minimum(1,(d-t)/.05)
hz=lambda m:440*2**((m-69)/12)
def pluck(m,d=.32): t=T(d); return (np.sin(2*np.pi*hz(m)*t)+.5*np.sin(4*np.pi*hz(m)*t)+.25*np.sin(6*np.pi*hz(m)*t))*np.exp(-t*11)
K,H_,C=kick(),hat(),clap()
# 120 beats a minute, so the music and the clock agree: one tick is two beats
def groove(a,b,lv=0,roots=(33,33,29,31)):
    k=0
    while a+k*.25<b-.02:
        t=a+k*.25; bar=(k//16)%4; i=k%16; r=roots[bar]
        if i%4==0 or (lv>1 and i in(10,)): lay(mu,K,t,-6)
        if i%2==1 or lv>1: lay(mu,H_,t,-25 if lv<2 else -22)
        if lv and i%8==4: lay(mu,C,t,-17)
        if i%2==0 or lv>1: lay(mu,bass(hz(r),.21),t,-15 if i%4 else -13)
        if lv and i in(0,3,6,8,11,14): lay(mu,pluck(r+36+(0,3,7,10,7,12)[(0,3,6,8,11,14).index(i)]),t,-20)
        k+=1
go=w("a2",2)-.12
t=T0%0.5+0; groove(T0-9.5 if T0>9.5 else .3,go-.02,1); 
for k in range(int(go)+1,int(T0)-2): pass
lay(fx,riser(T0-(T0-3)),T0-3,-15)
for i in range(3): put("heartbeat",T0-3+i,-20,.8); lay(fx,K,T0-3+i,-6); lay(fx,pluck(69,.4),T0-3+i,-13)
lay(fx,pluck(81,.9),T0,-10); put("whistle",T0+.02,-21,.7); put("plate",T0,-13,1.2)
sn0,sn1=s("b3")-.10,e("b3")+.10
for i in range(30):
    if not sn0-.05<T0+i<sn1: lay(fx,tick(i%2==0),T0+i,-13 if i<20 else -9)
groove(T0,T0+10,0); 
# the snail walks to a tuba of its own
for k,m in enumerate((36,43,39,43,36,43,35,43)):
    q=T(.24); lay(mu,bass(hz(m),.24)*np.exp(-q*5),sn0+.12+k*.40,-9)
    if k%2: lay(mu,pluck(m+36,.2),sn0+.12+k*.40,-17)
lay(fx,tick(True),T0+12,-15); lay(fx,tick(True),T0+13,-15); lay(fx,tick(True),T0+14,-15)
groove(T0+15,T0+20,1); groove(T0+20,T0+29.5,2,(33,36,29,31)); put("bell",T0+15,-13,1.8); put("bell",T0+20,-13,1.6)
for i in range(10): put("heartbeat",T0+20+i,-15,.9)
lay(fx,riser(5),T0+25,-13)
for i in range(5): lay(fx,pluck(69 if i<4 else 74,.35),T0+25+i,-14)
put("bell3",T0+30,-9,2.2); put("cheer",T0+30.1,-14,2.6); put("record_hit",T0+30,-15,1.6)
b0=s("c1")-.12; groove(b0,s("c4")+.45,2,(33,36,40,38)); groove(w("c4",2)-.08,e("d2")+.05,2,(33,36,40,38)); lay(mu,K,e("d2")+.05+.1,-4); put("plate",e("d2")+.12,-15,1.2)
for n in("a2","c2","c3","c4","d1"): put("whoosh",s(n)-.35,-19,.6)
put("whoosh",go-.35,-12,.7); put("plate",go,-15,1); put("whoosh",sn0-.2,-17,.5)
for k in(.0,.13): lay(fx,C,w("a1",2)-.02+k,-17)
put("scan_laser",s("b2"),-24,1.6); put("scan_lock",w("b2",4)-.02,-14); put("scan_lock",w("b1",2),-18)
for k in(2,3,4): lay(fx,tick(True),w("c2",k)-.08,-9)
put("medal",w("c2",6)-.05,-14,1.6); put("bell",cu:=w("c3",5)-.10,-14,1.5); [lay(fx,pluck(84,.3),z-k,-10) for z in(cu,s("c4")-.12) for k in(3,2,1) if z-k>cu or z==cu]
put("whoosh",s("e1")-.35,-19,.6); lay(fx,K,w("e1",5)+.14,-5); put("scan_lock",w("e1",5)+.12,-14); put("whoosh",w("e1",7),-15,.6); put("scan_lock",w("e2",1)+.16,-11); lay(fx,pluck(81,.5),w("e2",1)+.18,-13); put("medal",w("e2",6)-.05,-17,1.4); put("bell",w("e2",7),-17,1.2)
off=w("c4",0)+.52; lay(fx,tick(False),off,-5); lay(fx,K,off,-8); put("scan_lock",w("c4",2)-.08,-10)
for k in range(3): lay(fx,tick(k%2==0),off+.25+k*.25,-14)
put("scan_lock",w("d1",4)-.08,-14); put("whoosh",s("d2")-.35,-19,.6); put("countdown",w("d2",2)-.05,-24,.5); put("record_hit",w("d2",2)-.02,-17,1.4)
env=np.convolve((np.convolve(np.abs(vo),np.ones(4800)/4800,"same")>.008).astype(np.float32),np.ones(7200)/7200,"same")
m=np.tanh(mu*1.1)*(.72-.42*env); x=vo+fx*.62*(1-.25*env)+m*.55; x[-int(.5*SR):]*=np.linspace(1,0,int(.5*SR)); x=np.stack([x,x],1).astype(np.float32); x.tofile("mix.f32")
subprocess.run(f"ffmpeg -v error -y -f f32le -ar {SR} -ac 2 -i mix.f32 -af highpass=f=38,loudnorm=I=-14:TP=-1.2:LRA=9 -ar {SR} mix.wav",shell=True,check=True)
print(subprocess.run("ffmpeg -i mix.wav -af ebur128=peak=true -f null - 2>&1 | tail -14 | grep -E 'I:|Peak:'",shell=True,capture_output=True,text=True).stdout,N/SR,"voice/bed dB",20*np.log10(np.sqrt((vo[env>.9]**2).mean())/np.sqrt(((x[:,0]-vo)[env>.9]**2).mean())))
