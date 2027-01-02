import numpy as np,json,subprocess as sp
SR=48000
R='/home/user/Squeeze/app/src/main/res/raw/'
def rd(f,af='anull'): return np.frombuffer(sp.run(['ffmpeg','-v','error','-i',f,'-af',af,'-f','f32le','-ac','1','-ar',str(SR),'-'],capture_output=True).stdout,np.float32).copy()
tl=json.load(open('tl.json')); T={x['id']:x for x in tl}; D=T['f2']['end']+2.6; N=int(D*SR)
vo=np.zeros(N); v=rd('vo.wav'); vo[:min(N,len(v))]=v[:N]
n=int(D*30)+2; o=[]
for i in range(n):
    c=int(i/30*SR); w=vo[max(0,c-1000):c+1400]
    if len(w)<2300: o.append([0,.5]);continue
    w=w*np.hanning(len(w)); e=np.sqrt((w**2).mean()); f=np.abs(np.fft.rfft(w)); q=np.fft.rfftfreq(len(w),1/SR)
    lo=f[(q>250)&(q<900)].sum(); hi=f[(q>1500)&(q<3500)].sum(); o.append([float(e),float(hi/(lo+hi+1e-6))])
o=np.array(o); o[:,0]=np.clip(o[:,0]/np.percentile(o[:,0],95),0,1)**.75; b=o[:,1]; o[:,1]=np.clip((b-np.percentile(b,15))/(np.percentile(b,85)-np.percentile(b,15)),0,1)
o[:,0]=np.convolve(o[:,0],[.2,.6,.2],'same'); json.dump(o.round(3).tolist(),open('lip.json','w'))
# the belly's last line comes from far away
a,b=int((T['f1']['start']-.03)*SR),int((T['f1']['end']+.05)*SR); s=vo[a:b].copy(); vo[a:b]=0
F=np.fft.rfft(s); q=np.fft.rfftfreq(len(s),1/SR); s=np.fft.irfft(F/(1+(q/2600)**4),len(s)); wet=np.zeros(len(s)+SR)
for d,g in((0,.85),(.07,.34),(.15,.25),(.26,.17),(.4,.11),(.58,.07)): k=int(d*SR); wet[k:k+len(s)]+=s*g
vo[a:a+len(wet)]+=wet[:N-a]
m=vo*1.0
mu=rd('../fm/mc.mp3'); g=np.zeros(N); L=len(mu); xf=int(1.5*SR); mu[-xf:]*=np.linspace(1,0,xf); p=0
while p<N:
    k=min(L,N-p); z=mu[:k].copy()
    if p: z[:xf]*=np.linspace(0,1,xf)[:len(z[:xf])]
    g[p:p+k]+=z; p+=L-xf
t=np.arange(N)/SR; lv=np.interp(t,[0,.8,T['f1']['start']-.25,T['f1']['start']],[.04,.10,.11,0]); m+=g*lv
def put(t,s,g=1.):
    i=int(max(0,t)*SR); s=s[:max(0,N-i)]; m[i:i+len(s)]+=s*g
def tn(d): return np.arange(int(d*SR))/SR
def boing(f0,f1,d): x=tn(d); f=f1+(f0-f1)*np.exp(-x*9)+30*np.sin(2*np.pi*13*x)*np.exp(-x*5); return np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-x*9)
def pop(f): x=tn(.09); return np.sin(2*np.pi*np.cumsum(f*(1+2*x/.09))/SR)*np.exp(-x*45)
def nz(d,k,s=1): x=np.random.default_rng(s).normal(size=int(d*SR)); return np.convolve(x,np.ones(k)/k,'same')
def whoosh(d): x=nz(d,24); return x*np.sin(np.linspace(0,np.pi,len(x)))**2
def slide(f0,f1,d): x=tn(d); f=f0*(f1/f0)**(x/d); return np.sin(2*np.pi*np.cumsum(f)/SR)*np.minimum(1,(d-x)*20)*np.minimum(1,x*40)
def clang(d=.5): x=tn(d); return sum(a*np.sin(2*np.pi*f*x)*np.exp(-x*k) for f,a,k in((523,.4,9),(1130,.35,12),(1987,.25,15),(3120,.15,22)))
def thud(d=.35): x=tn(d); return np.sin(2*np.pi*np.cumsum(42+70*np.exp(-x*22))/SR)*np.exp(-x*9)
def fx(f,t,g,mx=9): put(t,rd(R+f+('' if '.' in f else '.mp3'))[:int(mx*SR)],g)
S=lambda k:T[k]['start']; E=lambda k:T[k]['end']
W=lambda k,i:T[k]['w'][i][0]
for d in(.05,.9,2.2): put(d,clang(),.16)
put(S('a2')-.15,thud(),.55); put(S('a2')-.12,boing(150,70,.4),.2)
put(S('b1')-.3,whoosh(.35),.8)
for i in range(5): put(S('b2')+.1+i*.85,thud(.2),.3); put(S('b2')+.1+i*.85,pop(300+40*i),.18)
for i in range(6): put(S('b3')+.05+i*.2,boing(190-i*8,90,.2),.13)
put(S('c1')+1.6,slide(300,1100,.5),.05); put(S('c2')-.05,slide(900,260,.5),.07); put(S('c3')-.15,thud(.2),.3)
for i,x in enumerate((W('d2',2),W('d2',3),W('d2',5),W('d2',6))): put(x,pop(420+110*i),.3)
put(S('d3')-.1,boing(500,240,.25),.06)
put(S('g2')-.1,whoosh(.4),.9); fx('sfx_scan_lock',W('g2',1)+.3,.18,1.2)
put(S('g3')-.34,slide(260,900,.3),.035); fx('sfx_shutter',E('g3')+.02,.35,1); fx('sfx_scan_laser',S('g4'),.07,3.2)
put(W('g5',0)+.75,thud(.5),.3); put(W('g5',0)+.1,nz(.6,10)*np.exp(-tn(.6)*5),.15); put(E('g5')-.02,boing(260,80,.5),.22)
put(W('g6',1),pop(500),.3); put(W('g6',2)+.25,pop(700),.3)
for i in range(22): put(W('g6',5)+i*.05,pop(600+i*25),.07)
fx('sfx_record_hit',E('g6')-.05,.15,1.5)
put(S('g8'),whoosh(.5),.8); put(S('g9')-.22,thud(.2),.45)
put(E('g9')+.15,whoosh(.35),.9); put(E('g9')+.5,thud(.25),.5); put(S('d4k')-.25,slide(500,1200,.22),.05)
put(W('d5',3)-.05,nz(.06,3)*np.exp(-tn(.06)*60),.6); put(W('d5',3)-.05,pop(900),.3)
put(E('d5')+.15,whoosh(.3),.8); put(E('d5')+.42,pop(700),.35); fx('sfx_medal',E('d5')+.45,.16,1.3)
for i in range(13): put(S('d6')+i*.44,thud(.14),.14)
put(S('d7'),slide(900,240,3.0),.018); put(E('d7')+.05,pop(900),.5); put(E('d7')+.12,slide(700,1800,.35),.06)
fx('sfx_scan_reveal',S('e1')-.25,.2,2.6); put(S('e2')-.12,boing(600,300,.35),.13)
fx('sfx_cheer',E('e2')-.35,.3,1.5); put(S('f1')-.28,thud(.6),.8); put(S('f1')-.25,nz(5.2,400)*np.hanning(int(5.2*SR)),.55)
fx('sfx_heartbeat',S('f1')+.9,.25,3.4)
for i,x in enumerate((0,.28,.56)): put(E('f1')+.05+x*.6,thud(.2),.55)
put(W('f2',4),pop(560),.3); fx('sfx_bell',E('f2')+.25,.14,1.6)
m=np.tanh(m*1.08); m*=.9/np.abs(m).max(); m[-24000:]*=np.linspace(1,0,24000); m.astype(np.float32).tofile('mix.f32'); print('D',round(D,2),'rms voice',np.sqrt((vo[abs(vo)>.01]**2).mean()))
