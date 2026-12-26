import json,subprocess,numpy as np
SR=48000; R="/home/user/Squeeze/app/src/main/res/raw/"; rg=np.random.default_rng(4)
TL={x["id"]:x for x in json.load(open("tl.json"))}; vo=np.fromfile("vo.f32",np.float32); N=len(vo)
w=lambda i,k:TL[i]["w"][k][0]; s=lambda i:TL[i]["start"]; e=lambda i:TL[i]["end"]
def pcm(f): return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).copy()
fx=np.zeros(N,np.float32); mu=np.zeros(N,np.float32)
def lay(b,p,t,db):
    a=max(0,int(t*SR)); p=p/max(1e-3,np.abs(p).max()); z=min(N,a+len(p)); 
    if z>a: b[a:z]+=p[:z-a]*10**(db/20)
def put(n,t,db,cut=None):
    p=pcm(R+"sfx_"+n+".mp3")
    if cut: p=p[:int(cut*SR)]; k=min(len(p),int(.12*SR)); p[-k:]*=np.linspace(1,0,k)
    lay(fx,p,t,db)
T=lambda d: np.arange(int(d*SR))/SR
def tone(f,d,a=.01,r=.08,h=(1,.6,.45,.3,.2,.1)):
    t=T(d); f=np.broadcast_to(f,t.shape); ph=2*np.pi*np.cumsum(f)/SR; x=sum(k*np.sin(ph*(i+1)) for i,k in enumerate(h)); return x*np.minimum(1,t/a)*np.minimum(1,(d-t)/r)
def horn(ns,ds):      # the sad "wah wah"
    o=[]
    for i,(n,d) in enumerate(zip(ns,ds)):
        t=T(d); last=i==len(ns)-1; f=n*(1+(.018*np.sin(2*np.pi*6*t) if last else 0)-(.05*(t/d)**2 if last else .02*t/d))
        x=tone(f,d,.03,.09,(1,.9,.8,.6,.45,.3,.2)); c=.5-.5*np.cos(2*np.pi*np.minimum(1,t/(d*.75))); y=np.zeros_like(x); z=0
        for j in range(len(x)): z+=(.03+.13*c[j])*(x[j]-z); y[j]=z
        o.append(y)
    return np.concatenate(o)
def boing(): t=T(.55); return np.sin(2*np.pi*np.cumsum(180+160*np.sin(2*np.pi*13*t)*np.exp(-3*t)+t*120)/SR)*np.exp(-6*t)
def popc(f=520): t=T(.11); return np.sin(2*np.pi*np.cumsum(f*(1+3*t/.11))/SR)*np.exp(-28*t)
def scratch():
    t=T(.42); f=900+1700*np.abs(np.sin(2*np.pi*3.4*t)); n=rg.standard_normal(len(t)); return (np.sin(2*np.pi*np.cumsum(f)/SR)*.4+n*.5)*np.abs(np.sin(2*np.pi*3.4*t))*np.exp(-2*t)
def cricket(d): t=T(d); return np.sin(2*np.pi*4300*t)*(np.sin(2*np.pi*32*t)>0)*((t%.55)<.2)
def pluck(f,d=.5,b=.5):
    n=int(SR/f); x=rg.uniform(-1,1,n); x=np.convolve(np.r_[x,x[:4]],np.ones(5)/5,"valid"); o=np.empty(int(d*SR)); L=len(x)
    for i in range(0,len(o),L):
        k=min(L,len(o)-i); o[i:i+k]=x[:k]; x=.5*(x+np.roll(x,1))*.992
    return o*np.exp(-T(d)*3.2)[:len(o)]
hz=lambda m:440*2**((m-69)/12)
# a tiptoe tune: plucked strings, a tuba under them, a click on the off beat
beat=60/126; C={}
def note(m,d=.5):
    if m not in C: C[m]=pluck(hz(m),d)
    return C[m]
mel=[[72,None,75,None,79,78,79,None],[80,None,77,None,74,None,71,None],[72,None,75,79,84,None,83,None],[79,78,77,74,72,None,None,None]]
bas=[[36,43],[41,43],[36,43],[43,36]]
def tune(a,b,tr=0,bright=False):
    t=a;k=0
    while t<b-.05:
        bar=(k//8)%4; i=k%8; m=mel[bar][i]
        if m: lay(mu,note(m+tr+(4 if bright and (m%12)==3 else 0) - (3 if bright and (m%12)==3 else 0)),t,-15)
        if i%4==0: lay(mu,tone(hz(bas[bar][i//4]+tr),.19,.012,.07,(1,.5,.25,.1)),t,-12)
        if i%4==2:
            lay(mu,note(60+tr),t,-21); lay(mu,note(64+tr if bright else 63+tr),t,-21); lay(mu,rg.standard_normal(1500)*np.exp(-np.arange(1500)/220),t,-30)
        t+=beat/2;k+=1
# hero fanfare, then he retires
epic=pcm(R+"story_music_epic.mp3"); lay(mu,epic[int(12*SR):int((12+s("a2")-.1)*SR)]*np.r_[np.linspace(0,1,int(.1*SR)),np.ones(int((s("a2")-.2)*SR)-int(.1*SR)*0)][:int((s("a2")-.1)*SR)] if 0 else epic[int(12*SR):int((12+s("a2")-.1)*SR)],0,-11)
lay(fx,scratch(),s("a2")-.18,-12); lay(fx,horn([233,220,208,196],[.30,.30,.30,.95]),e("a2")-.55,-14)
tune(s("b1")-.1,s("b2")-.15,0,True); tune(s("b3")-.05,w("b3",5)-.1,0,True); tune(w("b3",9)-.05,s("d4")+.1)
tune(s("e1")+.1,s("e2")-.1); 
rise=pcm(R+"story_music_rise.mp3"); a,b=s("e2")-.1,s("e5")-.2; p=rise[int(24*SR):int((24+b-a)*SR)]; p[-int(.4*SR):]*=np.linspace(1,0,int(.4*SR)); lay(mu,p,a,-13)
tune(s("e5"),s("f1")-.2); a=s("f1")-.15; b=s("f2")-.25; p=epic[int(20*SR):int((20+b-a)*SR)]; p[-int(.25*SR):]*=np.linspace(1,0,int(.25*SR)); lay(mu,p,a,-11); tune(s("f2"),s("f3")-.15); p=epic[int(20*SR):int((20+2.2+1.4)*SR)]; p[-int(1.3*SR):]*=np.linspace(1,0,int(1.3*SR)); lay(mu,p,s("f3")+.1,-12)
for t,d in((.08,-10),(s("b2")-.02,-9)): put("plate",t,d,1.2)
put("whoosh",w("a1",5)-.3,-15); put("medal",w("a1",6),-19,1.6); put("plate",w("a2",1)-.03,-10,1.0)
for i in("c1","c3","d1","d3","e6"): put("whoosh",s(i)-.28,-21,.5)
lay(fx,popc(),w("b1",5),-13); lay(fx,popc(640),w("b1",6),-13)
put("cheer",s("b3")-.1,-20,1.6); lay(fx,horn([294,277],[.35,.8]),w("b3",7)-.1,-21); lay(fx,boing(),w("b3",9),-15)
put("heartbeat",s("c2")+.1,-15); lay(fx,boing(),w("c4",1)+.05,-13); lay(fx,popc(420),w("c4",1)+.2,-15)
put("record_hit",w("d2",0)-.1,-17,1.3); put("shutter",w("d4",0)+.10,-9); put("whoosh",w("d4",1)-.02,-10); lay(fx,cricket(1.45),e("d4")-.35,-21)
lay(fx,popc(300),w("e1",9),-14); put("medal",w("e1",9),-19,1.4)
put("shutter",w("e2",3)-.03,-11); put("scan_laser",w("e2",3)+.15,-21,1.6); put("scan_lock",w("e2",9),-13)
lay(fx,boing(),s("e3"),-17); put("plate_on",w("e4",1)-.05,-13); put("scan_reveal",w("e4",4),-20,1.6)
lay(fx,popc(700),w("e5",1),-13); lay(fx,boing(),w("e5",1)+.12,-17); put("chalk",w("e6",2),-15,.4); put("scan_lock",w("e6",2)+.12,-12)
put("plate_on",s("f1")-.12,-12); put("scan_lock",w("f1",4)-.08,-14); lay(fx,popc(380),s("f2")-.28,-13); put("plate",w("f3",0)-.05,-9,1.2); put("whistle",w("f3",1)-.05,-19)
env=np.convolve((np.convolve(np.abs(vo),np.ones(4800)/4800,"same")>.008).astype(np.float32),np.ones(7200)/7200,"same")
m=mu*(.62-.34*env); x=vo*1.0+fx*.7*(1-.25*env)+m*.72; x=np.stack([x,x],1).astype(np.float32); x.tofile("mix.f32")
subprocess.run(f"ffmpeg -v error -y -f f32le -ar {SR} -ac 2 -i mix.f32 -af highpass=f=55,loudnorm=I=-14:TP=-1.2:LRA=9 -ar {SR} mix.wav",shell=True,check=True)
print(subprocess.run("ffmpeg -i mix.wav -af ebur128=peak=true -f null - 2>&1 | tail -14 | grep -E 'I:|Peak:'",shell=True,capture_output=True,text=True).stdout,N/SR, "voice/bed dB",20*np.log10(np.sqrt((vo[env>.9]**2).mean())/np.sqrt(((x[:,0]-vo)[env>.9]**2).mean())))
