"""The plate cutter in Python, as it was worked out. The app's version is PlateCutter.kt; its ring only settles near where the user put it."""
import numpy as np
from PIL import Image
from collections import deque
def lab(a):
    a=a/255.; a=np.where(a>.04045,((a+.055)/1.055)**2.4,a/12.92)
    x=a@np.array([[.4124,.2126,.0193],[.3576,.7152,.1192],[.1805,.0722,.9505]])/np.array([.9505,1,1.089])
    f=np.where(x>.008856,np.cbrt(x),7.787*x+16/116); return np.stack([116*f[...,1]-16,500*(f[...,0]-f[...,1]),200*(f[...,1]-f[...,2])],-1)
def box(a,r):
    p=np.pad(a,r+1,mode='edge').astype(np.float64); c=p.cumsum(0).cumsum(1); n=2*r+1
    return ((c[n:,n:]-c[:-n,n:]-c[n:,:-n]+c[:-n,:-n])/n/n)[0:a.shape[0]+1,0:a.shape[1]+1][:a.shape[0],:a.shape[1]]
def cc(m):
    H,W=m.shape; lb=np.zeros((H,W),int); n=0; sizes=[0]
    for y in range(H):
        for x in range(W):
            if m[y,x] and not lb[y,x]:
                n+=1; q=[(y,x)]; lb[y,x]=n; s=0
                while q:
                    a,b=q.pop(); s+=1
                    for c,d in((a+1,b),(a-1,b),(a,b+1),(a,b-1)):
                        if 0<=c<H and 0<=d<W and m[c,d] and not lb[c,d]: lb[c,d]=n; q.append((c,d))
                sizes.append(s)
    return lb,np.array(sizes)
def hullfill(m):
    """between the first and last plate pixel of its row and of its column"""
    r=np.logical_or.accumulate(m,1)&np.logical_or.accumulate(m[:,::-1],1)[:,::-1]
    c=np.logical_or.accumulate(m,0)&np.logical_or.accumulate(m[::-1],0)[::-1]
    return r&c
from PIL import ImageDraw
def hull(m):
    y,x=np.nonzero(m); H,W=m.shape; P=[]
    for r in np.unique(y): c=x[y==r]; P+=[(int(c.min()),int(r)),(int(c.max()),int(r))]
    P=sorted(set(P))
    if len(P)<3: return m
    def half(P):
        o=[]
        for p in P:
            while len(o)>1 and (o[-1][0]-o[-2][0])*(p[1]-o[-2][1])-(o[-1][1]-o[-2][1])*(p[0]-o[-2][0])<=0: o.pop()
            o.append(p)
        return o
    h=half(P)[:-1]+half(P[::-1])[:-1]; im=Image.new('L',(W,H)); ImageDraw.Draw(im).polygon(h,fill=1); return np.asarray(im)>0
AN=np.arange(48)*2*np.pi/48; CS,SN=np.cos(AN),np.sin(AN)
def rim(L,tex,start=None):
    """the circle that sits on the plate's edge: a line all the way round, pale and smooth just inside it"""
    H,W,_=L.shape; l=L[...,0]; gx=np.zeros((H,W)); gy=np.zeros((H,W)); gx[:,1:-1]=l[:,2:]-l[:,:-2]; gy[1:-1]=l[2:]-l[:-2]
    ch=np.hypot(L[...,1],L[...,2]); pale=((tex<2.2)&(ch<12)&(l>30)).astype(float); best=(-9,)
    def sc(cx,cy,r):
        x,y=cx+r*CS,cy+r*SN; ok=(x>=1)&(x<W-1)&(y>=1)&(y<H-1); 
        if ok.mean()<.7: return -9
        e=np.zeros(48)
        for dr in (-1.5,0,1.5):
            xi=np.clip((cx+(r+dr)*CS).astype(int),0,W-1); yi=np.clip((cy+(r+dr)*SN).astype(int),0,H-1); e=np.maximum(e,abs(gx[yi,xi]*CS+gy[yi,xi]*SN))
        p=np.zeros(48)
        for q in (.84,.92): p+=pale[np.clip((cy+r*q*SN).astype(int),0,H-1),np.clip((cx+r*q*CS).astype(int),0,W-1)]/2
        return np.where(ok,np.minimum(e/10,1),0).mean()+.55*np.where(ok,p,0).mean()
    m=min(H,W)
    if start: X0,Y0,R0=start; rs=np.arange(.5,1.06,.05)*R0; ys=Y0+np.arange(-9,10,3); xs=X0+np.arange(-9,10,3)
    else: rs=np.arange(.24*m,.56*m,3); ys=np.arange(H*.28,H*.72,4); xs=np.arange(W*.28,W*.72,4)
    for r in rs:
        for cy in ys:
            for cx in xs:
                v=sc(cx,cy,r)-.25*np.hypot(cx-W/2,cy-H/2)/m+.35*r/m
                if v>best[0]: best=(v,cx,cy,r)
    _,cx,cy,r=best
    for st in (2,1):
        for a in (-st,0,st):
            for b in (-st,0,st):
                for c in (-st,0,st):
                    v=sc(cx+a,cy+b,r+c)-.25*np.hypot(cx+a-W/2,cy+b-H/2)/m+.35*(r+c)/m
                    if v>best[0]: best=(v,cx+a,cy+b,r+c)
        _,cx,cy,r=best
    return cx,cy,r
def find(im,W=160,start=None):
    H=round(W*im.height/im.width); a=np.asarray(im.convert('RGB').resize((W,H),Image.BOX),np.float32); L=lab(a)
    l,A,B=L[...,0],L[...,1],L[...,2]; tex=np.sqrt(np.maximum(box(l*l,1)-box(l,1)**2,0)); cx,cy,r=rim(L,tex,start)
    yy,xx=np.mgrid[:H,:W]; R=np.hypot(xx-cx,yy-cy)/r; pm=R<.96; ch=np.hypot(A,B)
    sm=pm&(tex<1.8)&(l>25); w=np.where(R>.6,2.,1.)*np.exp(-ch/10)*(.3+l/100)
    if sm.sum()<30: ref=np.array([80.,0,0])
    else:
        q=np.round(L/np.array([7,4,4])).astype(int); u,inv=np.unique(q[sm],axis=0,return_inverse=True); g=np.bincount(inv.ravel(),w[sm]); ref=u[g.argmax()]*np.array([7,4,4.])
        s=sm&(np.hypot(A-ref[1],B-ref[2])<6)&(abs(l-ref[0])<12); ref=np.median(L[s],0) if s.sum()>20 else ref
    dc=np.hypot(A-ref[1],B-ref[2]); d=dc/7.5+np.maximum(abs(l-ref[0])-15,0)/15+np.maximum(tex-2.6,0)/3
    f=(d>1)&pm; f=box(f.astype(float),1)>.5; edge=R>.86; lb,sz=cc(f)
    for i in range(1,len(sz)):
        k=lb==i; e=edge[k].mean(); c=dc[k].mean()
        if sz[i]<.004*np.pi*r*r or e>.6 or (c<5 and tex[k].mean()<3.2 and abs(l[k].mean()-ref[0])<30): f&=~k
    return f,pm,L,tex
def mbox(a,f,r):
    w=box(f.astype(float),r); return np.where(w>1e-6,box(a*f,r)/np.maximum(w,1e-6),0)
def regions(f,L,tex,K=6,xyw=.30,it=8,near=11.,far=26.):
    H,W=f.shape; yy,xx=np.nonzero(f)
    if len(yy)<20: return []
    core=box(f.astype(float),1)>.95; core=core if core.sum()>40 else f
    # colour from inside the food, spread to its rim, so shadows at the edge do not make a food
    sL=np.stack([mbox(L[...,i],core,3) for i in range(3)],-1); st=mbox(tex,core,3); w=box(core.astype(float),3)>1e-6
    F=np.concatenate([sL[f]*[.5,1,1],st[f][:,None]*1.0,np.stack([xx,yy],1)*xyw*100/W],1)
    cy,cx=np.argwhere(core)[len(np.argwhere(core))//2]; F0=F[w[f]]
    c=[F0.mean(0)]
    for _ in range(K-1):
        d=np.min([((F0-k)**2).sum(1) for k in c],0); c.append(F0[np.argsort(d)[int(.98*len(d))-1]])
    c=np.array(c)
    for _ in range(it):
        a=((F[:,None]-c[None])**2).sum(2).argmin(1); c=np.array([F[a==k].mean(0) if (a==k).any() else c[k] for k in range(len(c))])
    n=len(c); par=list(range(n))
    for i in range(n):
        for j in range(i):
            if np.linalg.norm((c[i]-c[j])[:4])<near and np.linalg.norm(c[i]-c[j])<far:
                ri,rj=par[i],par[j]; par=[rj if q==ri else q for q in par]
    m=np.zeros((H,W),int); m[f]=np.array(par)[a]+1; out=[]; k0=sorted(set(m[f].tolist()))
    sm=np.stack([box((m==k).astype(float),2) for k in k0]).argmax(0); m=np.where(f,np.array(k0)[sm],0)
    for k in k0:
        lb,s=cc(box((m==k).astype(float),2)>.12); q=m==k   # pieces a hair apart are one helping
        for i in range(1,len(s)):
            r=(lb==i)&q
            if r.sum()>max(18,.03*len(yy)): out.append(r)
    return out
def crops(im,rs,ref=(235,235,235),masked=True,pad=.18):
    o=[]; 
    for r in rs:
        H,W=r.shape; k=im.width/W; y,x=np.nonzero(r); s=max(x.max()-x.min(),y.max()-y.min(),W*.12)*(1+2*pad)/2; cx,cy=(x.max()+x.min())/2,(y.max()+y.min())/2
        bx=[int(max(0,cx-s)*k),int(max(0,cy-s)*k),int(min(W,cx+s)*k),int(min(H,cy+s)*k)]; c=im.crop(bx)
        if masked:
            g=box(r.astype(float),2)>.1; M=Image.fromarray((g*255).astype('uint8')).resize(im.size,Image.BILINEAR).crop(bx); c=Image.composite(c,Image.new('RGB',c.size,ref),M)
        o.append(c)
    return o
