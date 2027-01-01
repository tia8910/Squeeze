import sys; from tts import *; import script as s; from concurrent.futures import ThreadPoolExecutor as X
ids=sys.argv[1:]; Q=[x for x in s.L if not ids or x[0] in ids]; D=dict(n=s.N,u=s.U,k=s.K,p=s.M,z=s.M,b=s.U)
def f(x): say(x[2]+x[3],f"v/{x[0]}",.5 if x[1]=="n" else .25,V=D[x[1]]); return x[0],hear(f"v/{x[0]}.mp3")
with X(4) as p:
    for r in p.map(f,Q): print(*r)
print("left",left())
