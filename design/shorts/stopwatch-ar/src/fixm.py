import cv2,numpy as np,json
n=209; G=[cv2.cvtColor(cv2.resize(cv2.imread(f"pl/{k:04d}.jpg"),(540,700)),6) for k in range(1,n+1)]
M=[];Q=[]
for k in range(1,n+1):
    m=cv2.resize(cv2.imread(f"mt_raw/{k:04d}.png",0),(540,700),interpolation=cv2.INTER_AREA).astype(np.float32)/255
    b=cv2.morphologyEx((m>.45).astype(np.uint8),cv2.MORPH_OPEN,cv2.getStructuringElement(2,(27,27)))
    c,l,s,_=cv2.connectedComponentsWithStats(b)
    if c>1: b=(l==1+np.argmax(s[1:,4])).astype(np.uint8)
    keep=cv2.GaussianBlur(cv2.dilate(b,np.ones((13,13))).astype(np.float32),(0,0),2.5); q=float(np.percentile(m[b>0],50)) if b.sum()>20000 else 0
    M.append(m*keep); Q.append(q)
Q=np.array(Q); good=Q>.93; g=np.nonzero(good)[0]; print("bad",[int(i)+1 for i in np.nonzero(~good)[0]])
D=cv2.DISOpticalFlow_create(1); yy,xx=np.mgrid[0:700,0:540].astype(np.float32)
def pull(m,frm,to): f=D.calc(G[to],G[frm],None); return cv2.remap(m,xx+f[...,0],yy+f[...,1],1)
F=[None]*n;B=[None]*n
def run(o,r):
    p=None
    for i in r:
        if p is None: o[i]=M[i] if good[i] else None
        else: w=pull(o[p],p,i); o[i]=.5*M[i]+.5*w if good[i] else w
        if o[i] is not None: p=i
run(F,range(n)); run(B,range(n-1,-1,-1)); H=[]
for i in range(n):
    a=[x for x in(F[i],B[i]) if x is not None]
    if not good[i]: a=[B[i]] if i<g[0] else [F[i]] if i>g[-1] else a
    m=np.clip(sum(a)/len(a),0,1); r=(m>.5).sum(1); y=int(np.argmax(r>24)); x=np.nonzero(m[y:y+35]>.5)[1].mean(); H.append([x*2,y*2])
    # full size edge: the soft shape guides, the picture sharpens
    I=cv2.imread(f"pl/{i+1:04d}.jpg").astype(np.float32)/255; g_=I.mean(2); M2=cv2.resize(m,(1080,1400),interpolation=cv2.INTER_CUBIC); r_=9; bx=lambda z:cv2.blur(z,(r_,r_))
    mi,mp=bx(g_),bx(M2); a_=(bx(g_*M2)-mi*mp)/(bx(g_*g_)-mi*mi+1e-3); b_=mp-a_*mi; o=np.clip(bx(a_)*g_+bx(b_),0,1); cv2.imwrite(f"mt/{i+1:04d}.png",(o*255).astype(np.uint8))
H=np.array(H); 
for c in(0,1): v=np.pad(H[:,c],7,mode="edge"); H[:,c]=np.convolve(v,np.ones(15)/15,"valid")
json.dump(H.round(1).tolist(),open("head.json","w")); print(H[::16].round().tolist())
r=[]
for k in(1,6,12,30,41,60,75,90,110,140,170,209):
    a=cv2.resize(cv2.imread(f"pl/{k:04d}.jpg"),(270,350)); m=cv2.resize(cv2.imread(f"mt/{k:04d}.png",0),(270,350))[...,None]/255; r.append((a*m+np.array([60,200,60])*(1-m)).astype(np.uint8))
cv2.imwrite("M.jpg",np.vstack([np.hstack(r[:6]),np.hstack(r[6:])]))
