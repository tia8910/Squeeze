"""Where the plate is on a Nutrition5k picture, from its depth image: stands in for the ring the user lines up."""
import numpy as np,os,json; from PIL import Image; from plate import hull,cc,box
def ring(d):
    z=np.asarray(Image.open(f'n5d/{d}.png')).astype(float); z=z[::4,::4]; H,W=z.shape   # 160x120
    ok=z>0; t=np.median(z[30:90,40:140][ok[30:90,40:140]]); tb=np.percentile(z[ok&(z<t*1.2)],85) if ok.any() else 0
    best=None
    for th in (60,100,150):
        m=ok&(z<tb-th)&(z>tb-1500); m[:, :38]=0; m=box(m.astype(float),1)>.6; lb,s=cc(m)
        if len(s)<2: continue
        i=s[1:].argmax()+1; h=hull(lb==i); a=h.sum(); y,x=np.nonzero(h); r=np.sqrt(a/np.pi)
        c=(x.mean(),y.mean(),r,max(np.ptp(x),np.ptp(y))/2)
        if best is None or (18<r<66 and not 18<best[2]<66): best=c
    return best,(tb,)
