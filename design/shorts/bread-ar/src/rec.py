import subprocess,sys; from tts import *; from script import L; from concurrent.futures import ThreadPoolExecutor as X
ids=sys.argv[1:]; Q=[x for x in L if not ids or x[0] in ids]
def f(x): say(x[3],f"v/{x[0]}",.5); return x[0],hear(f"v/{x[0]}.mp3")
with X(3) as p:
    for r in p.map(f,Q): print(*r)
m=len(L); i=" ".join(f"-i v/{x[0]}.mp3" for x in L); c="".join(f"[{j}:a]aresample=44100,apad=pad_dur=0.4[a{j}];" for j in range(m))+"".join(f"[a{j}]" for j in range(m))+f"concat=n={m}:v=0:a=1,loudnorm=I=-15"
subprocess.run(f'ffmpeg -v error -y {i} -filter_complex "{c}" -b:a 160k voice-bread.mp3',shell=True,check=True)
