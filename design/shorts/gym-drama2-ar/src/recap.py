import numpy as np,subprocess
SR=48000
def bp(x):
    f=np.fft.rfft(x); h=np.fft.rfftfreq(len(x),1/SR); f[(h<500)|(h>3500)]=0; return np.fft.irfft(f,len(x))
SEG=[(15.458,17.083),(18.292,20.833),(24.25,26.0),(68.125,70.292),(70.792,72.375)]
dry=np.fromfile('dry.f32',np.float32); N=sum(round((b-a)*24) for a,b in SEG); L=int(N/24*SR); v=np.zeros(L); bed=np.zeros(L); rng=np.random.default_rng(3); cuts=[]; t=0
for a,b in SEG:
    n=round((b-a)*24); x=dry[int(a*SR):int(a*SR)+int(n/24*SR)].copy(); x[:480]*=np.linspace(0,1,480); x[-960:]*=np.linspace(1,0,960); i=int(t*SR); v[i:i+len(x)]+=x; cuts.append(t); t+=n/24
T=np.arange(L)/SR
bed+=.035*(np.sin(2*np.pi*55*T)+.6*np.sin(2*np.pi*55.4*T)+.4*np.sin(2*np.pi*82.4*T))*(.6+.4*T/T[-1])
for k in np.arange(0,T[-1]-.3,.75):   # heart beat
    for d,g in((0,.16),(.2,.1)):
        i=int((k+d)*SR); n=min(int(.22*SR),L-i); q=np.arange(n)/SR; bed[i:i+n]+=g*np.sin(2*np.pi*(48*q+4*(1-np.exp(-q*30))))*np.exp(-q*18)
for c in cuts:
    i=int(c*SR); n=min(int(.9*SR),L-i); q=np.arange(n)/SR; bed[i:i+n]+=.3*np.sin(2*np.pi*(42*q+6*(1-np.exp(-q*12))))*np.exp(-q*5)*np.minimum(1,q*200)
i=int(cuts[2]*SR); n=int(1.7*SR); q=np.arange(n)/SR; w=bp(rng.normal(size=n)); bed[i:i+n]+=.10*w*(q/1.7)**2   # riser under the rescue
e=np.exp(-((np.maximum(0,T-(T[-1]-.08)))/.02)); m=(v*1.05+bed)*e; m=np.tanh(m*1.2)/1.2; m*=.8/np.abs(m).max(); m.astype(np.float32).tofile('mix.f32'); bed.astype(np.float32).tofile('bed.f32')
open('l.txt','w').write(''.join(f"file '../drama/out/{int(round(a*24))+k:05d}.jpg'\nduration {1/24}\n" for a,b in SEG for k in range(round((b-a)*24))))
subprocess.run("""ffmpeg -v error -y -r 24 -f concat -safe 0 -i l.txt -i lab.png -f f32le -ar 48000 -ac 1 -i mix.f32 -filter_complex""".split()+["[0:v]eq=saturation=.62:contrast=1.06[a];[a][1:v]overlay,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p[v]"]+"-map [v] -map 2:a -r 24 -c:v libx264 -preset veryfast -crf 19 -c:a aac -b:a 256k -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart -shortest ../final/Gym-Worker-episode-2-recap.mp4".split()); print(N/24,[round(c,2) for c in cuts])
