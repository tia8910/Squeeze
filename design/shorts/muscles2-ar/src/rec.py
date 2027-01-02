import sys; from tts import *; from script import L,D; from concurrent.futures import ThreadPoolExecutor as X
ids=sys.argv[1:]; Q=[x for x in L if not ids or x[0] in ids]
def f(x): say(x[2]+x[3],f"v/{x[0]}",.5 if x[1]=="n" else .3,V=D[x[1]]); return x[0],hear(f"v/{x[0]}.mp3")
with X(2) as p:
    for r in p.map(f,Q): print(*r)
