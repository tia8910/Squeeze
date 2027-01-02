import numpy as np,subprocess,json
SR=44100; rng=np.random.default_rng(1)
def rd(f): return np.frombuffer(subprocess.run(f"ffmpeg -v error -i e4/{f}.mp3 -f f32le -ac 1 -ar 44100 -".split(),capture_output=True).stdout,np.float32).copy()
def trim(x,f):
    w=json.load(open(f"e4/{f}.json")); a=0 if f.startswith(('s2','s4b')) else max(0,w[0]['start']-.08); return x[int(a*SR):int(min(len(x)/SR,w[-1]['end']+.35)*SR)]
def room(x,t,wet):   # the gym hall is large, the office is small
    n=int(t*SR); h=rng.normal(size=n)*np.exp(-6.9*np.arange(n)/n); h[:int(.012*SR)]=0; f=np.fft.rfft(h); fr=np.fft.rfftfreq(n,1/SR); f[(fr<200)|(fr>4200)]=0; h=np.fft.irfft(f,n); h/=np.sqrt((h**2).sum())
    N=len(x)+n; y=np.fft.irfft(np.fft.rfft(x,N)*np.fft.rfft(h,N),N); y[:len(x)]+=x/wet; return y*wet
# take, room, level, pause after
P=[("s0_2","g",1,2.6),("s0b_0","g",.95,1.4),("s1_2","o",1,1.3),("s2_0","g",.95,1.1),("s3_1","g",.9,.9),("s3b_0","g",1,1.3),("s3c_0","g",.95,.6),("x1_0","g",.97,.8),("x2_0","g",.97,.8),("x3_0","g",.97,.8),("x4_0","g",.97,.8),("x5_0","g",.97,1.4),("s3d_0","g",1,1.5),("s4_2","o",.95,.35),("s4b_1","g",1,1.9),("s5_1","g",1,1),("s5b_0","g",.95,1.4),("s5c_1","g",1,1.2)]
import sys; CUT=json.loads(sys.argv[1]) if len(sys.argv)>1 else {}
o=np.zeros(SR*150); t=.1
for f,r,g,p in P:
    x=rd(f); x=x[:int(CUT[f]*SR)] if f in CUT else trim(x,f); k=min(600,len(x)//4); x[:200]*=np.linspace(0,1,200); x[-k:]*=np.linspace(1,0,k)
    x=x*(.12*g/np.sqrt((x[np.abs(x)>.02]**2).mean())); y=room(x,1.1,.16) if r=="g" else room(x,.35,.12); y=y/ (.16/.16) ; i=int(t*SR); o[i:i+len(y)]+=y; t+=len(x)/SR+p
o=o[:int(t*SR)]; o=np.tanh(o*1.15)/1.15; o*=min(1,.9/np.abs(o).max()); print(round(t,1),np.abs(o).max())
subprocess.run("ffmpeg -v error -y -f f32le -ar 44100 -ac 1 -i - -b:a 192k ../final/Gym-Worker-episode-2-voices-v8.mp3".split(),input=o.astype(np.float32).tobytes())
