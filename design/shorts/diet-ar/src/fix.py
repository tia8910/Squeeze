import subprocess; from tts import *; from concurrent.futures import ThreadPoolExecutor as X
N={"b3":"الزيت بالمعلقة، مش من الإزازة!","c2":"يعني لو وزنتها بعد الطبخ، احسبها مطبوخة.","d2":"يبقى خُد التفاحة، وسيب العصير.","f1":"خُد صورة لأكلك، و Squeeze Fit هيحسبهولك!"}
def f(x): say(x[1],f"v/{x[0]}",.5); return x[0],hear(f"v/{x[0]}.mp3")
with X(3) as p:
    for r in p.map(f,N.items()): print(*r)
def join(ks,out,gap):
    m=len(ks); i=" ".join(f"-i v/{k}.mp3" for k in ks); c="".join(f"[{j}:a]aresample=44100,apad=pad_dur={gap}[a{j}];" for j in range(m))+"".join(f"[a{j}]" for j in range(m))+f"concat=n={m}:v=0:a=1,loudnorm=I=-15"
    subprocess.run(f'ffmpeg -v error -y {i} -filter_complex "{c}" -b:a 160k {out}',shell=True,check=True)
join(list(N),"voice-fixed-lines.mp3",1.0); join("a1 a2 b1 b2 b3 c1 c2 d1 d2 e1 e2 f1 f2".split(),"voice-diet-2.mp3",.45)
