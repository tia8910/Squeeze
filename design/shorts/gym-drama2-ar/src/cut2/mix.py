import json,subprocess,numpy as np,sys
SR=48000; J=json.load(open("tl.json")); X=J["X"]; W=J["W"]; n=int(X["dur"]*SR); rg=np.random.default_rng(3); D="../drama/"
def rd(f,af="anull"): return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-af",af,"-ac","2","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).reshape(-1,2).copy()
C={}; O={}; fx=np.zeros((n+SR*8,2)); w=lambda k,i:W[k][i][0]; e=lambda k,i:W[k][i][1]
def get(k,pitch=1):
    q=(k,pitch)
    if q not in C:
        x=rd(f"{D}{k if '/' in k else 'fx/'+k}.mp3","anull" if pitch==1 else f"aresample=44100,asetrate={int(44100*pitch)},aresample=48000"); C[q]=x/np.abs(x).max(); m=np.abs(C[q]).max(1); O[q]=np.argmax(m>.3)/SR
    return C[q]
def put(k,t,db=-8,a=0,d=None,pan=0,pitch=1,fade=.05,tail=.25):
    x=get(k,pitch)[int(a*SR):int((a+d)*SR) if d else None].copy(); f=int(fade*SR) if a or fade>.1 else 96; x[:f]*=np.linspace(0,1,f)[:,None]; q=min(len(x),int(tail*SR)); x[-q:]*=np.linspace(1,0,q)[:,None]
    x*=10**(db/20); x[:,0]*=1-max(0,pan)*.7; x[:,1]*=1+min(0,pan)*.7; i=int(max(0,t)*SR); m=min(len(x),len(fx)-i); fx[i:i+m]+=x[:m]
def on(k,t,db=-8,**b):   # the loud moment of the sound lands on t
    get(k,b.get("pitch",1)); o=O[(k,b.get("pitch",1))]; put(k,t-o,db,**b) if t>=o else put(k,0,db,**{**b,"a":o-t,"fade":.01})
F=lambda k:"fx2/"+k
t0=9.667
i=0
while t0+i*12.2<X["dur"]: put("amb",t0+i*12.2,-35,fade=1,tail=1.2); i+=1
# challenge
on(F("stab"),9.72,-13); put(F("crowd"),9.9,-24,d=3.9,fade=.4,tail=.8); on("whoosh",13.95,-17); on("hit",17.5,-11,pitch=.75); put("heart",17.5,-13,d=1.3)
put("laugh",18.9,-20,pan=-.6); put("laugh",19.15,-22,pan=.6,pitch=.92); put(F("crowd"),19.5,-25,d=3.2,fade=.3,tail=.8,pitch=.94)
# the lift: the real room of the clip (breath, strain, steel, hall) with our weight under it
CL={}
def room(path,t,a,d,db,fi=.05,fo=.2):
    x=rd(path)[int(a*SR):int((a+d)*SR)].astype(float).copy(); x/=np.abs(x).max(); f=int(fi*SR); x[:f]*=np.linspace(0,1,f)[:,None]; f=int(fo*SR); x[-f:]*=np.linspace(1,0,f)[:,None]; i=int(t*SR); fx[i:i+len(x)]+=x*10**(db/20)
room("../kv/bench.mp4",22.7,0,6.0,-3); on("hit",22.85,-9,pitch=.7); on(F("sub"),22.85,-9); put("creak",24.6,-14,d=1.5); put("heart",24.9,-11,d=2.0,pitch=.9)
on(F("sub"),28.3,-5); on("rack",28.45,-5); on(F("ooh"),28.8,-13,pan=.2); put(F("crowd"),28.75,-20,d=1.4,fade=.25,tail=.9)
# title and office
on(F("braam"),34.78,-9,pitch=1.06); on(F("stab"),35.05,-14); on(F("slow"),40.55,-22); put("heart",40.95,-16,d=.9); on(F("door"),40.9,-12,pan=.3)
on(F("cloth"),43.75,-5); on(F("badge"),44.25,-9); put(F("air"),43.5,-16)
put(F("buzz"),47.06,-12,d=1.1)
put(F("clock"),49.6,-21,d=3.4,tail=.8); on("hit",e("s1_2",29)-.45,-9,pitch=.7)
on(F("braam"),54.32,-6); on(F("count"),54.45,-8); on(F("sub"),54.45,-8); put("riser",52.6,-18,a=.6,d=1.9)
# the board
on(F("tap"),57.3,-7); on(F("tap"),57.62,-8); room("../kv/u_wrong.mp4",62.45,.15,1.75,-15); room("../kv/u_wrong.mp4",68.0,4.9,1.1,-13)
on(F("grab"),70.5,-2); on("hit",70.5,-9,pitch=.8); put("heart",70.8,-20,d=3.2,pitch=.85); on(F("cloth"),74.55,-9); put(F("steps4"),75.0,-12,d=1.8)
# the lesson: one sound for each rule
T=X["tip"]
for i,a in enumerate(T): on(F("slow") if i==0 else "whoosh",a+.03,-17,pan=.4-.2*i); on("tick",a+.3,-13,pitch=1+.06*i)
G=lambda t,db=-12,p=1:on(F("okk"),t,db,pitch=p); B=lambda t,db=-14:on(F("bad"),t,db)
put("slide",w("x1_0",1),-14,pan=-.4); put("slide",w("x1_0",1)+.06,-14,pan=.4); put("glove",w("x1_0",6),-14); G(w("x1_0",8)+.1)
put(F("inhale"),w("x2_0",1)+.1,-11); on(F("cloth"),w("x2_0",3),-15); B(w("x2_0",5)-.5); on(F("spine"),w("x2_0",5)+.3,-9); G(w("x2_0",5)+.62,-12,1.06)
put(F("air"),w("x3_0",1),-14); put("creak",w("x3_0",5),-20,d=1.2,pitch=.9); G(w("x3_0",8)+.45,-14,1.12)
G(w("x4_0",4)+.1,-14,1.12); B(w("x4_0",6)+.2); on("stomp",w("x4_0",6),-13); on("whoosh",e("x4_0",8)-.05,-17); G(e("x4_0",8)+.2,-12,1.18)
on("stomp",w("x5_0",1)+.1,-9); B(w("x5_0",5)+.25); put("creak",w("x5_0",5),-16,d=.5); on(F("load"),w("x5_0",7)+.35,-14,d=1.0); on("stomp",w("x5_0",7)+.72,-11); G(w("x5_0",7)+.95,-12,1.24)
put("rep",X["omar"]+.1,-9,d=1.6); on(F("count"),X["omar"]+2.0,-13); put(F("ooh"),X["omar"]+2.1,-24)
for i in range(5): on("tick",X["card"]+.28+i*.13,-13,pitch=1+.07*i,pan=.4-.2*i)
on(F("badge"),X["card"]+1.1,-10)
# evening
on(F("door"),X["office2"]+.05,-20,pan=-.4); put(F("clock"),X["office2"]+.3,-27,d=5);
# the look, then the question
on(F("sub"),X["drop"]+.03,-7); put("heart",X["drop"]+.1,-7,d=1.9,pitch=.85); put(F("suck"),X["end"]-.75,-9,d=.75,tail=.02)
E=X["end"]; on(F("braam"),E+.02,-2); on(F("sub"),E+.02,-5); on("tick",E+.9,-12); on("ding",E+2.2,-6)
# voices: the hall is large, the office is small
def rev(x,sec,wet):
    N=int(sec*SR); t=np.arange(N)/SR; o=[]
    for c in range(2):
        ir=rg.standard_normal(N)*np.exp(-t*6.5/sec); ir[:int(.012*SR)]=0; f=np.fft.rfftfreq(N,1/SR); ir=np.fft.irfft(np.fft.rfft(ir)/(1+(f/3800)**2)*(f/(f+180)),N); ir/=np.sqrt((ir**2).sum()); M=len(x)+N; k=1<<int(np.ceil(np.log2(M))); o.append(np.fft.irfft(np.fft.rfft(x,k)*np.fft.rfft(ir,k),k)[:len(x)]*wet+x)
    return np.stack(o,1)
H=np.fromfile("hall.f32",np.float32).astype(float); Q=np.fromfile("off.f32",np.float32).astype(float); a,b=int(T[0]*SR),int(X["omar"]*SR); les=H.copy(); les[:a]=0; les[b:]=0
vo=(rev(H-les,.8,.16)+rev(les,.35,.07)+rev(Q,.28,.12))[:n]; dry=(H+Q)[:n]
mu=np.zeros((n+SR*6,2))
def cue(k,t,a,d,db,fi=.03,fo=.5,pts=None):
    x=rd(f"{D}fx2/{k}.mp3")[int(a*SR):int((a+d)*SR)].astype(float); x/=np.sqrt((x**2).mean()); m=len(x); g=np.ones(m); f=int(fi*SR); g[:f]*=np.linspace(0,1,f); f=int(fo*SR); g[-f:]*=np.linspace(1,0,f)
    if pts: g*=10**(np.interp(np.arange(m)/SR+t,*pts)/20)
    i=int(t*SR); m=min(m,len(mu)-i); mu[i:i+m]+=(x*g[:,None]*.085*10**(db/20))[:m]
x=rd("score.mp3").astype(float); x/=np.sqrt((x[np.abs(x).max(1)>.01]**2).mean()); a=9.667; k=min(len(x),n-int(a*SR)); g=10**(np.interp(np.arange(k)/SR+a,[9.6,21.9,22.7,23,28.5,28.7,29.0,31,34.6,70.45,70.6,77,80,106,115,140.6,141,147.2,151.6],[-60,-60,0,0,2,-14,-10,-3,-1,0,-5,-2,0,1,-1,0,-1,3,2])/20); mu[int(a*SR):int(a*SR)+k]+=x[:k]*g[:,None]*.085
y=x[int(46.6*SR):int(59.6*SR)].copy(); y/=np.sqrt((y**2).mean()); f=int(.15*SR); y[:f]*=np.linspace(0,1,f)[:,None]; f=int(.7*SR); y[-f:]*=np.linspace(1,0,f)[:,None]; mu[int(a*SR):int(a*SR)+len(y)]+=y*.085*10**(0/20)
q0=int(X["drop"]*SR); f=int(.25*SR); mu[q0-f:q0]*=np.linspace(1,0,f)[:,None]; mu[q0:]=0
for t0_,a0,d0,db in((X["drop"],131.0,2.05,-3),(X["end"],137.5,5.3,2)):
    y=x[int(a0*SR):int((a0+d0)*SR)].copy(); f=int(.03*SR); y[:f]*=np.linspace(0,1,f)[:,None]; y[-f*4:]*=np.linspace(1,0,f*4)[:,None]; i=int(t0_*SR); k=min(len(y),len(mu)-i); mu[i:i+k]+=y[:k]*.085*10**(db/20)
env=np.abs(dry); hop=480; m=len(env)//hop; q=env[:m*hop].reshape(m,hop).max(1); z=np.zeros(m); v=0
for i in range(m): tg=min(1,q[i]/.05); v+=(tg-v)*(.35 if tg>v else .035); z[i]=v
duck=np.interp(np.arange(n),np.arange(m)*hop,z)
fx=fx[:n]*.5*10**(-4*duck/20)[:,None]; mu=mu[:n]*10**(-9*duck/20)[:,None]
s0=int(9.667*SR)
bed=fx+mu
# shots taken out after the user saw the film: (start, end, sound cut)
def cut(y,fs):
    for a,b in reversed(CUT):
        i,j,f=int(round(a*SR)),int(round(b*SR)),int(fs*SR); u=np.linspace(0,1,f)[:,None]; y=np.concatenate([y[:i-f//2],y[i-f//2:i-f//2+f]*np.cos(u*np.pi/2)+y[j-f//2:j-f//2+f]*np.sin(u*np.pi/2),y[j-f//2+f:]])
    return y
CUT=[(719/24,831/24),(1103/24+.1,1126/24+.1),(1344/24+.15,1370/24+.15)]
ratio=round(20*np.log10(np.sqrt((vo[duck>.8]**2).mean()/(bed[duck>.8]**2).mean())),1)
vo=cut(vo,.03); bed=cut(bed,.2); n=len(vo); x=vo*1.0+bed
fo=np.ones(n); f=int(.5*SR); fo[-f:]=np.linspace(1,0,f); x*=fo[:,None]; bed*=fo[:,None]
x=np.tanh(x*1.45)/1.0*.80
r=rd("../final/Gym-Worker-episode-2-recap.mp4")[:s0].astype(float); rr=np.sqrt((r[np.abs(r).max(1)>.02]**2).mean()); print("recap rms",round(rr,3),"film rms",round(float(np.sqrt((x[s0:][np.abs(x[s0:]).max(1)>.02]**2).mean())),3)); x[:s0]=0; x[:len(r)]+=r
print("peak dB",round(20*np.log10(np.abs(x).max()),2),"voice/bed dB while speaking",ratio)
for nm,y in(("mix",x),("bed",np.tanh(bed*1.45)*.8)):
    subprocess.run(["ffmpeg","-v","error","-y","-f","f32le","-ar",str(SR),"-ac","2","-i","-",nm+".wav"],input=y.astype(np.float32).tobytes())
