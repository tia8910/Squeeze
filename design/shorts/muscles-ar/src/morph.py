import cv2,numpy as np,sys
def rd(n):
    f=cv2.imread(f"mv/{n}.webp",-1).astype(np.float32); f[...,:3]*=f[...,3:]/255; return f
def wr(o,n):
    a=o[...,3:].clip(0,255); c=np.where(a>1,o[...,:3]*255/np.maximum(a,1),0).clip(0,255); cv2.imwrite(f"mv/{n}.webp",np.dstack([c,a]).astype(np.uint8),[cv2.IMWRITE_WEBP_QUALITY,92])
def mls(p,q,N=121):   # where each place of the new picture comes from: joints at q go back to p
    y,x=np.mgrid[0:640:N*1j,0:640:N*1j]; V=np.stack([x,y],-1)[...,None,:]; w=1/(((q-V)**2).sum(-1)**1.25+4); W=w.sum(-1,keepdims=True)
    qs=(w[...,None]*q).sum(-2)/W; ps=(w[...,None]*p).sum(-2)/W; qh=q-qs[...,None,:]; ph=p-ps[...,None,:]
    a=(w*(qh*ph).sum(-1)).sum(-1); b=(w*(qh[...,0]*ph[...,1]-qh[...,1]*ph[...,0])).sum(-1); n=np.sqrt(a*a+b*b)+1e-9; c,s=a/n,b/n; mu=(w*(qh**2).sum(-1)).sum(-1); k=np.clip(n/mu,.8,1.25); c,s=c*k,s*k
    d=V[...,0,:]-qs; r=np.stack([c*d[...,0]-s*d[...,1],s*d[...,0]+c*d[...,1]],-1)+ps
    return cv2.resize(r.astype(np.float32),(1440,1440),interpolation=cv2.INTER_CUBIC)*2.25
def run(na,nb,A,B,out,n):
    fa,fb=rd(na),rd(nb); A,B=np.float64(A),np.float64(B)
    for i in range(1,n):
        t=i/n; Q=A+(B-A)*t; ma,mb=mls(A,Q),mls(B,Q); a=cv2.remap(fa,ma[...,0],ma[...,1],cv2.INTER_CUBIC); b=cv2.remap(fb,mb[...,0],mb[...,1],cv2.INTER_CUBIC)
        k=np.clip((t-.38)/.24,0,1); k=k*k*(3-2*k); wr(a*(1-k)+b*k,f"{out}{i}")
j=sys.argv[1]
if j=="s": run("sh00","sb",[(335,0),(275,42),(352,55),(302,75),(385,130),(72,168),(235,160),(343,203),(352,290),(430,220),(430,292),(458,350),(312,425),(418,447),(302,470),(345,480),(408,520),(385,610),(408,638),(350,600)],
 [(318,86),(248,130),(330,145),(275,165),(370,218),(55,248),(222,237),(348,293),(370,365),(430,270),(470,352),(505,410),(325,395),(415,478),(263,430),(305,440),(380,520),(390,610),(415,632),(290,570)],"ms",8)
if j=="p": run("pa","pb",[(165,72),(85,143),(210,145),(145,215),(225,165),(330,240),(160,250),(230,325),(345,370),(350,540),(310,570),(165,380),(150,500),(80,530),(405,275),(480,320),(520,365),(625,425),(560,485),(320,350)],
 [(125,236),(40,315),(160,312),(115,385),(190,300),(310,370),(165,400),(230,435),(420,410),(370,540),(310,570),(175,450),(155,500),(90,530),(370,322),(450,345),(510,400),(622,418),(560,475),(340,445)],"mp",6)
if j=="c":   # the bar moves too fast for the shutter: only what moves is smeared, along its path
    for i in range(9):
        a,b=rd(f"ca{i:02d}"),rd(f"cb{i:02d}"); d=cv2.GaussianBlur((np.abs(a-b).max(2)>26).astype(np.float32),(0,0),9); m=np.clip((d-.25)*2.2,0,1)[...,None]
        for n,f,sg in(("x",a,-1),("y",b,1)):
            L=170; k=np.zeros((2*L+1,1),np.float32); k[L:]=1 if sg<0 else 0; 
            if sg>0: k[:L+1]=1
            k/=k.sum(); s=cv2.filter2D(f,-1,k,borderType=cv2.BORDER_CONSTANT); u=np.maximum(m,np.clip(cv2.GaussianBlur((s[...,3]-f[...,3]>6).astype(np.float32),(0,0),5),0,1)[...,None]); wr(f*(1-u)+(s*.78+f*.22)*u,f"c{n}{i:02d}")
