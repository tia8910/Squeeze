import sys; from tts import *; from script import L; from concurrent.futures import ThreadPoolExecutor as X
ids=sys.argv[1:]; Q=[x for x in L if not ids or x[0] in ids]
def f(x): say(x[2]+x[3],f"v/{x[0]}",.5); return x[0],hear(f"v/{x[0]}.mp3")
with X(3) as p:
    for r in p.map(f,Q): print(*r)
print("left",left())
