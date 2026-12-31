import sys,cv2,numpy as np; from arm import *
cv2.setNumThreads(1); S=lambda x:(lambda v:v*v*(3-2*v))(min(1,max(0,x)))
def out(i,n):
    o=cv2.resize(i.astype(np.float32),(1080,1920),interpolation=cv2.INTER_LANCZOS4); o=o+(o-cv2.GaussianBlur(o,(0,0),1.7))*.65; cv2.imwrite(f"cs/{n}.jpg",o.clip(0,255).astype(np.uint8),[1,94])
def fr(A,t):
    t=min(max(t,0),len(A.ks)-1); i=round(t); d=abs(t-i); o=A.at(min(t,len(A.ks)-1-1e-4)); k=S(1-d/.10); return o*(1-k)+R(A.ks[i])*k
def rep(t):  # where the weight is: 1 low, 0 high
    for a,b,u,v in((0,.60,1,0),(.60,.85,0,0),(.85,1.75,0,1),(1.75,1.85,1,1),(1.85,2.5,1,0)):
        if t<=b: return u+(v-u)*S((t-a)/(b-a))
    return 0
job=sys.argv[1]
if job=="t":
    A=Arm(["B1","B4","B5"]); C=Arm(["A1","A4"]); o=[cv2.resize(x[500:1280,150:720],(570,780)) for x in(fr(A,.35),fr(A,.75),fr(A,1.4),fr(C,.4),fr(C,.8))]; cv2.imwrite("t/z.jpg",np.hstack(o))
if job=="a": A=Arm(["A1","A4"]); [out(fr(A,rep(max(0,i/30-.10))),f"a{i:03d}") for i in range(84)]
if job=="b": A=Arm(["B1","B4","B5"]); [out(fr(A,rep(i/30)),f"b{i:03d}") for i in range(84)]
if job=="l": A=Arm(["B1","B4","B5"]); [out(fr(A,1.9*S((i-34)/82)),f"l{i:03d}") for i in range(119)]
if job=="g":   # the upper arm swells in two beats
    b=R("B1"); yy,xx=np.mgrid[0:1280,0:720].astype(np.float32); u,v=(xx-232)/125,(yy-842)/210; r=np.sqrt(u*u+v*v); w=np.clip(1-r,0,1); w=w*w*(3-2*w)
    for i in range(34):
        k=.10*S(i/9)+.13*S((i-16)/9)+.03*np.sin(i*.9)*np.exp(-max(0,i-9)*.2); m=1-k*w; out(cv2.remap(b,(232+(xx-232)*m).astype(np.float32),(842+(yy-842)*(1-k*.45*w)).astype(np.float32),cv2.INTER_CUBIC),f"g{i:03d}")
    for k in("A3","B3","B6","C1","C2"): out(R(k),k)
