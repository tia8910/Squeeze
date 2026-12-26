import sys; from tts import *; from script import L; from concurrent.futures import ThreadPoolExecutor as X
K=sys.argv[1:]
def f(x):
    k,w,tag,t=x; say(tag+t,"v/"+k); return k,hear(f"v/{k}.mp3")
with X(3) as p:
    for r in p.map(f,[x for x in L if not K or x[0] in K]): print(*r)
print("left",left())
