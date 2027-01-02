import cv2,numpy as np
a=cv2.imread('friends_f.jpg'); X0,Y0,X1,Y1=760,820,1000,1010; yy,xx=np.mgrid[Y0:Y1,X0:X1].astype(np.float32)
line=np.interp(xx,[829,840,850,864,880,898],[866,862.5,860.3,858.6,857,856.2]).astype(np.float32); S=[]
for n in range(13):
    D=15*n/12; u=np.clip(1-((xx-864)/34)**2,0,1)**.75; j=np.exp(-((xx-866)/52)**2); dep=yy-line
    k=np.clip((dep-D*u)/26,0,1); k=k*k*(3-2*k); d=D*(u*(1-k)+j*k)*np.clip((1000-yy)/75,0,1)**.8; d=np.where(dep>0,d,0)
    up=np.where(dep<=0,-.18*D*u*np.clip(1+dep/14,0,1),0)
    sy=np.maximum(yy-d-up,np.where(dep>0,line,0)).astype(np.float32); o=cv2.remap(a,xx,sy,cv2.INTER_CUBIC).astype(np.float32)
    g=(D*u).astype(np.float32); top=line-.18*g; gap=np.clip(np.minimum(yy-top,line+g-yy)+.5,0,1)*np.clip(g/2,0,1)
    f=np.clip((yy-top)/np.maximum(g*1.18,1),0,1); tx=np.clip(1-((xx-864)/24)**2,0,1)
    dark=np.dstack([22+0*xx,20+0*xx,46+0*xx]); th=np.dstack([158+0*xx,170+0*xx,182+0*xx])*(.55+.45*tx)[...,None]; t=(np.clip((.42-f)*6,0,1)*np.clip(tx*3,0,1)*np.clip(g/5,0,1))[...,None]; ins=dark*(1-t)+th*t
    gap=cv2.GaussianBlur(gap.astype(np.float32),(0,0),.9)[...,None]; o=o*(1-gap)+ins*gap; o=np.clip(o,0,255).astype(np.uint8); cv2.imwrite(f'f/man{n:02d}.png',o); S.append(o)
cv2.imwrite('d.jpg',cv2.resize(np.hstack([S[0],S[4],S[8],S[12]]),None,fx=2,fy=2))
