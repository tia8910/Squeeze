import cv2,numpy as np,json,sys,os
i,n=int(sys.argv[1]),int(sys.argv[2]); cv2.setNumThreads(1)
d=json.load(open("tl.json")); T0=d["T0"]; L={x["id"]:x for x in d["tl"]}
A=int((L["a2"]["w"][2][0]-.3)*30); B=int((L["c1"]["start"]+.3)*30)
S=lambda x:x*x*(3-2*x); cl=lambda x:min(1,max(0,x))
def pos(t):
    h=t-T0
    if h<0: return 13+4*cl((h+7)/7)
    if h<30:   # it moves with the clock: a push on each second, then almost still
        k=int(h); f=h-k; q=k+.45*f+.55*(1-(1-f)**3); return 17+101*q/20 if q<20 else 118+76*(q-20)/10
    return 194-60*S(cl((h-30)/2.4))
os.makedirs("pf",exist_ok=True); os.makedirs("pm",exist_ok=True); C={}
def src(k):
    if k not in C:
        if len(C)>6: C.pop(next(iter(C)))
        im=cv2.imread(f"pl/{k+1:04d}.jpg"); m=cv2.imread(f"mt/{k+1:04d}.png",0); C[k]=(im,m,cv2.resize(cv2.cvtColor(im,6),(540,700)))
    return C[k]
D=cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM); F={}
def flow(a,b):
    if (a,b) not in F:
        if len(F)>6: F.clear()
        F[a,b]=cv2.resize(D.calc(src(a)[2],src(b)[2],None),(1080,1400))*2
    return F[a,b]
gy,gx=np.mgrid[0:1400,0:1080].astype(np.float32)
for q in range(A+i,B,n):
    p=min(208,pos(q/30)); k=min(207,int(p)); f=p-k; a,b=src(k),src(k+1)
    if f<.02: im,m=a[0].astype(np.float32),a[1].astype(np.float32)
    else:
        u,v=flow(k,k+1),flow(k+1,k)
        W=lambda s,fl,r:cv2.remap(s,gx+fl[...,0]*r,gy+fl[...,1]*r,cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE).astype(np.float32)
        im=W(a[0],v,f)*(1-f)+W(b[0],u,1-f)*f; m=W(a[1],v,f)*(1-f)+W(b[1],u,1-f)*f
    m=np.clip((m/255-.15)/.7,0,1)*255
    cv2.imwrite(f"pf/{q:05d}.jpg",im,[1,90]); cv2.imwrite(f"pm/{q:05d}.webp",np.dstack([im,m]).clip(0,255).astype(np.uint8),[cv2.IMWRITE_WEBP_QUALITY,88])
print(A,B)
