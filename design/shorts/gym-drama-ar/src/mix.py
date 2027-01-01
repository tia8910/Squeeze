import json,subprocess,numpy as np
SR=48000; J=json.load(open("tl.json")); X=J["X"]; L={x["id"]:x for x in J["L"]}; n=int(X["dur"]*SR); rg=np.random.default_rng(3)
def rd(f,af="anull"): return np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f,"-af",af,"-ac","2","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32).reshape(-1,2).copy()
C={}; fx=np.zeros((n+SR*8,2)); w=lambda k,i:L[k]["w"][i][0]
def put(k,t,db=-8,a=0,d=None,pan=0,pitch=1,fade=.05,tail=.25):
    q=(k,pitch)
    if q not in C:
        x=rd(f"fx/{k}.mp3","anull" if pitch==1 else f"asetrate={int(44100*pitch)},aresample=48000"); C[q]=x/np.abs(x).max()
    x=C[q]; x=x[int(a*SR):int((a+d)*SR) if d else None].copy(); f=int(fade*SR) if a or fade>.1 else 96; x[:f]*=np.linspace(0,1,f)[:,None]; e=min(len(x),int(tail*SR)); x[-e:]*=np.linspace(1,0,e)[:,None]
    x*=10**(db/20); x[:,0]*=1-max(0,pan)*.7; x[:,1]*=1+min(0,pan)*.7; i=int(max(0,t)*SR); m=min(len(x),len(fx)-i); fx[i:i+m]+=x[:m]
def onset(k,thr=.3):
    x=rd(f"fx/{k}.mp3"); m=np.abs(x).max(1); return np.argmax(m>thr*m.max())/SR
O={k:onset(k) for k in("towel","hit","plate","rack","mop","coin","freeze","slide","bone","phone","glove","whoosh","stomp","tick","wrong","ding")}; print({k:round(v,2) for k,v in O.items()})
on=lambda k,t,*a,**b:put(k,t-O[k],*a,**b) if t>=O[k] else put(k,0,*a,**{**b,"a":O[k]-t,"fade":.01})
# room bed under the whole story
for i in range(7): put("amb",i*12.5,-34,fade=1,tail=1.2)
# 1 the towel
on("towel",.62,-3); on("hit",.66,-7); put("gasp",.95,-18); on("hit",3.85,-8,pitch=.8); on("whoosh",3.7,-15)
# 2 the weight
on("whoosh",5.6,-17); put("heart",9.3,-15,d=2.3,fade=.4)
# 3 the bar sticks
on("whoosh",11.6,-15); on("plate",11.75,-16,pitch=.9); put("creak",11.7,-8); put("strain",11.95,-10,d=2.3); on("stomp",14.1,-8); on("hit",14.12,-10,pitch=.75); put("creak",14.2,-10,pitch=.85); put("strain",14.15,-11,a=1,d=1.05); put("heart",14.15,-7,d=3.6,pitch=1.25)
# 4 the phone
on("phone",18.35,-12); put("laugh",19.2,-16,pan=-.4); put("laugh",17.9,-21,pan=.5,pitch=.93)
# 5 he puts the mop down and walks
on("hit",20.82,-8,pitch=.7); on("mop",21.6,-5); put("steps",21.95,-4,d=1.85); put("riser",20.35,-13,a=.6,d=3.3)
# 6 the lift
on("glove",25.4,-6); put("creak",25.55,-12,d=1); on("rack",26.22,-1); on("hit",26.22,-4); put("breath",26.45,-11,pan=.2)
on("whoosh",28.27,-14); on("hit",31.5,-10,pitch=.8)
# 7 the five tips
for i,a in enumerate(X["tip"]): on("freeze",a+.04,-10); on("whoosh",a+.1,-17,pan=.5-.25*i); on("tick",a+.3,-13,pitch=1+.05*i)
on("wrong",w("d1",2),-15); put("slide",w("d1",5)-.05,-13); on("tick",w("d1",5)+.42,-11,pitch=1.2)
put("glove",w("d2",1),-12); on("bone",w("d2",3)+.15,-5); on("stomp",w("d2",4)+.2,-4); on("hit",w("d2",4)+.2,-19,pitch=1.2)
on("stomp",w("d3",1)+.05,-2,pan=-.5); on("stomp",w("d3",1)+.2,-2,pan=.5); on("plate",w("d3",1)+.12,-26,pitch=.5); on("wrong",w("d3",5),-16)
put("breath",w("d4",1),-19,d=1.6); on("wrong",w("d4",8),-15)
on("slide",w("d5",5)+.12,-5,pan=-.5); on("slide",w("d5",5)+.24,-6,pan=.5,pitch=1.05); on("tick",w("d5",8)+.1,-11)
# 8 three clean reps
r=X["reps"]; on("whoosh",r,-14)
for i,b in enumerate((1.75,3.2,4.55)): put("rep",r+b-1.25,-8,d=1.4); on("tick",r+b,-9,pitch=1+.12*i); on("hit",r+b,-17+2*i,pitch=1.1+.1*i)
# 9 the dare
s=X["shock"]; on("hit",s,-7,pitch=.7); put("heart",s+.1,-7,d=1.5,pitch=.9,tail=.1)
d=X["dare"]; put("glove",d+1.1,-7); put("glove",d+1.75,-8,pitch=.85); on("towel",d+2.3,-20,pitch=.8); put("heart",d+1.6,-13,d=2.9,pitch=.85); put("riser",d+1.4,-15,a=.3,d=3.5); on("hit",d+4.14,-6,pitch=.7)
E=X["end"]; on("rack",E+.1,-9,pitch=.9); on("hit",E+.1,-5,pitch=.75); on("hit",E+.32,-9); on("tick",w("f3",0),-12); on("ding",w("f3",0)+.9,-5); on("hit",L["f3"]["end"]+.08,-6,pitch=.65)
# room reverb for the voices on set; the story teller stays dry
def rev(x,sec,wet):
    N=int(sec*SR); t=np.arange(N)/SR; o=[]
    for c in range(2):
        ir=rg.standard_normal(N)*np.exp(-t*6.5/sec); ir[:int(.012*SR)]=0; F=np.fft.rfft(ir); f=np.fft.rfftfreq(N,1/SR); F*=1/(1+(f/3800)**2)*(f/(f+180)); ir=np.fft.irfft(F,N); ir/=np.sqrt((ir**2).sum()); M=len(x)+N; k=1<<int(np.ceil(np.log2(M))); o.append(np.fft.irfft(np.fft.rfft(x,k)*np.fft.rfft(ir,k),k)[:len(x)]*wet+x)
    return np.stack(o,1)
room=np.load("vroom.npy")[:n+SR].astype(float); cl=np.load("vclip.npy")[:n+SR].astype(float); dry=np.load("vdry.npy")[:n+SR].astype(float)
tip=np.ones(len(room)); i0,i1=int(X["tip"][0]*SR),int(X["reps"]*SR); tr=room.copy(); tr[:i0]=0; tr[i1:]=0; st=room-tr
vo=(rev(st,.55,.20)+rev(tr,.35,.09)+rev(dry,.8,.10)+rev(cl,.5,.07))[:n]
mu=np.zeros((n+SR*4,2))
def cue(k,t,a,d,db,fi=.05,fo=.5,pts=None):
    x=rd(f"fx/{k}.mp3")[int(a*SR):int((a+d)*SR)].astype(float); x/=np.sqrt((x**2).mean()); m=len(x); g=np.ones(m); f=int(fi*SR); g[:f]*=np.linspace(0,1,f); f=int(fo*SR); g[-f:]*=np.linspace(1,0,f)
    if pts: g*=10**(np.interp(np.arange(m)/SR+t,*pts)/20)
    i=int(t*SR); m=min(m,len(mu)-i); mu[i:i+m]+=(x*g[:,None]*.075*10**(db/20))[:m]
E0=X["end"]; R0=X["reps"]; S0=X["shock"]; T0=X["tip"][0]
cue("m1",.6,.3,22.3,-1,fi=.5,fo=2.4,pts=([0,3.7,5.7,11.6,14.1,17.8,20.8,21.1,23],[-3,-1,-4,0,3,-1,1,-8,-10]))
cue("m2",26.23,0,8.6,4,fi=.01,fo=1.6,pts=([26,28.1,28.4,35],[0,0,-5,-5]))
cue("m3",T0-.1,0,S0-T0+.15,-1,fi=.25,fo=.06,pts=([33,R0-.3,R0,R0+1.5,S0],[-3,-3,2,4,6]))
cue("m1",S0+.1,14,E0-S0-.1,0,fi=.3,fo=.12,pts=([S0,X["dare"],X["dare"]+2.3,X["dare"]+2.5,E0],[-2,-1,0,-5,2]))
cue("m2",E0+.1,0,X["dur"]-E0-.1,2,fi=.01,fo=1.6)
mu=mu[:n]
def env(x,a=.02,r=.30):
    e=np.abs(x).max(1); h=480; b=np.array([e[i:i+h].max() for i in range(0,len(e),h)]); o=np.zeros(len(b)); v=0
    for i,q in enumerate(b): v=q if q>v*1 and False else v+(q-v)*(1-np.exp(-.01/(a if q>v else r))); o[i]=v
    return np.interp(np.arange(len(x)),np.arange(len(b))*h,o)
e=np.clip(env(vo)/.12,0,1); mu*=(1-.58*e)[:,None]; f=fx[:n]*(1-.42*e)[:,None]
# big hits push the music down for a moment
k=np.clip(env(f,.005,.25)/.6,0,1); mu*=(1-.45*k)[:,None]
def st_lufs(x):
    x.astype(np.float32).tofile("t/x.f32"); o=subprocess.run("ffmpeg -f f32le -ar 48000 -ac 2 -i t/x.f32 -af ebur128=peak=true -f null -",shell=True,capture_output=True,text=True).stderr.split("Summary")[-1]; return float(o.split("I:")[1].split("LUFS")[0])
print("vo",st_lufs(vo),"mu",st_lufs(mu),"fx",st_lufs(f))
y=vo*1.25+mu+f*.62; 
def lim(y,c=.84):
    e=np.abs(y).max(1); h=96; b=np.array([e[i:i+h].max() for i in range(0,len(e),h)]); g=np.minimum(1,c/np.maximum(b,1e-6)); g=np.array([g[max(0,i-3):i+4].min() for i in range(len(g))]); v=1; o=[]
    for q in g: v=q if q<v else v+(q-v)*.03; o.append(v)
    return np.clip(y*np.interp(np.arange(len(y)),np.arange(len(o))*h,o)[:,None],-c,c)
for _ in range(3): q=10**((-14-st_lufs(lim(y)))/20); y*=q
y=lim(y); y.astype(np.float32).tofile("t/m.f32"); subprocess.run("ffmpeg -v error -y -f f32le -ar 48000 -ac 2 -i t/m.f32 mix.wav",shell=True); print("final",st_lufs(y),np.abs(y).max())
