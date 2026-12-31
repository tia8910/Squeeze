import cv2,numpy as np
R=lambda k:cv2.imread(f"g/{k}.jpg").astype(np.float32); Mt=lambda k:cv2.imread(f"g/{k}_m.png",0).astype(np.float32)/255
#   elbow, mid forearm, wrist, hand, left head, right head, top of left head, bottom of right head
PT=dict(B1=[(155,555),(205,470),(250,410),(285,375),(238,358),(308,385),(240,325),(308,415)],
B4=[(125,570),(200,505),(265,475),(302,445),(258,432),(325,455),(258,397),(325,487)],
B5=[(115,592),(185,560),(250,568),(305,560),(265,542),(332,555),(265,507),(332,590)],
A1=[(120,565),(185,515),(235,455),(265,432),(215,410),(293,443),(215,378),(293,474)],
A4=[(105,570),(170,560),(240,545),(275,538),(228,520),(290,540),(228,488),(290,573)])
PT={k:np.array(v,np.float32)*2 for k,v in PT.items()}
def hull(k,g=30):
    p=PT[k]; m=np.zeros((1280,720),np.float32); a=np.uint8(m)
    cv2.line(a,tuple(int(v) for v in p[0]+(p[1]-p[0])*.35),tuple(map(int,p[1])),255,92); cv2.line(a,tuple(map(int,p[1])),tuple(map(int,p[3])),255,84)
    cv2.fillConvexPoly(a,cv2.convexHull(np.int32([p[4]+d for d in((-48,-44),(48,-52),(52,44),(-44,60))]+[p[5]+d for d in((-40,-40),(46,-44),(48,40),(-36,48))])),255)
    a=cv2.dilate(a,np.ones((g,g),np.uint8)); return cv2.GaussianBlur(a,(0,0),7).astype(np.float32)/255
def mls(p,q,N=81):   # similarity warp: the picture whose joints are p, drawn with joints at q
    x,y=np.meshgrid(np.linspace(0,719,N),np.linspace(0,1279,N)); V=np.stack([x,y],-1)[:,:,None]; w=1/(((q-V)**2).sum(-1)+60)**1.6; W=w.sum(-1,keepdims=True)
    qs=(w[...,None]*q).sum(2)/W; ps=(w[...,None]*p).sum(2)/W; qh=q-qs[:,:,None]; ph=p-ps[:,:,None]; mu=(w*(qh**2).sum(-1)).sum(-1)
    a=(w*(qh*ph).sum(-1)).sum(-1)/mu; b=(w*(qh[...,0]*ph[...,1]-qh[...,1]*ph[...,0])).sum(-1)/mu; d=V[:,:,0]-qs
    o=np.stack([a*d[...,0]-b*d[...,1],b*d[...,0]+a*d[...,1]],-1)+ps; return cv2.resize(o.astype(np.float32),(720,1280),interpolation=cv2.INTER_CUBIC)
class Arm:
    def __init__(s,ks):
        s.ks=ks; s.im={k:R(k) for k in ks}; s.h={k:hull(k) for k in ks}; a,z=ks[0],ks[-1]; s.a={k:s.h[k]*np.clip(Mt(k)*1.15-.08,0,1) for k in ks}
        ha,hz=hull(a,62)[...,None],hull(z,62)[...,None]; s.P=s.im[a]*(1-ha)+s.im[z]*ha   # a still plate of what is behind the arm
        both=ha*hz; yy,xx=np.mgrid[0:1280,0:720].astype(np.float32); u=PT[a][3]-PT[a][0]; u/=np.hypot(*u); q=np.clip(((yy-PT[a][0][1])*u[0]-(xx-PT[a][0][0])*u[1]-52)/16+.5,0,1)[...,None]   # under the raised arm the first picture shows the shirt, over it the last one does
        s.P=s.P*(1-both)+(s.im[a]*q+s.im[z]*(1-q))*both; s.big={k:hull(k,62) for k in ks}
    def at(s,t):   # 0 .. len-1
        i=min(len(s.ks)-2,int(t)); k=t-i; A,B=s.ks[i],s.ks[i+1]; p,q=PT[A],PT[B]
        # the forearm turns about the elbow, the weight stays upright
        ang=lambda v:np.arctan2(v[1],v[0]); e=p[0]*(1-k)+q[0]*k; c=[e]
        for j in range(1,8):
            u,v=p[j]-p[0],q[j]-q[0]; da=(ang(v)-ang(u)+np.pi)%(2*np.pi)-np.pi; r=np.hypot(*u)*(1-k)+np.hypot(*v)*k; an=ang(u)+da*k; c.append(e+np.array([np.cos(an),np.sin(an)])*r)
        c=np.array(c); base=s.im[A]*(1-k)+s.im[B]*k; x=np.maximum(s.big[A],s.big[B])[...,None]; base=base*(1-x)+s.P*x
        def L(K,P): m=mls(P,c); al=cv2.remap(s.a[K],m,None,1,borderValue=0)[...,None]; return cv2.remap(s.im[K],m,None,cv2.INTER_CUBIC,borderMode=1),al
        ia,aa=L(A,p); ib,ab=L(B,q); g=k*k*(3-2*k); al=aa*(1-g)+ab*g; col=(ia*aa*(1-g)+ib*ab*g)/np.maximum(al,1e-3); return np.clip(base*(1-al)+col*al,0,255)
if __name__=="__main__":
    b,a=Arm(["B1","B4","B5"]),Arm(["A1","A4"]); S=lambda i:cv2.resize(i.astype(np.uint8),(360,640))
    cv2.imwrite("t/f.jpg",np.vstack([np.hstack([S(b.at(t)) for t in(0,.33,.66,1,1.5)]),np.hstack([S(a.at(t)) for t in(0,.25,.5,.75,1)])]))
