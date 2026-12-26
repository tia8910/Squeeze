import sys; from tts import *; from script import L
from concurrent.futures import ThreadPoolExecutor
only=sys.argv[1].split(",") if len(sys.argv)>1 else [x[0] for x in L]
print("chars",sum(len(t) for k,w,g,t in L if k in only))
def one(x):
    k,w,g,t=x; say(g+t,"v/"+k); d=subprocess.run(["ffprobe","-v","error","-show_entries","format=duration","-of","csv=p=0",f"v/{k}.mp3"],capture_output=True,text=True).stdout.strip()
    return k,d[:5],hear(f"v/{k}.mp3")
with ThreadPoolExecutor(3) as p:
    for r in p.map(one,[x for x in L if x[0] in only]): print(*r,sep=" | ")
print("left",left())
