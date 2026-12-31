# 15 to 30 frames a second with optical flow, a soft bloom, then up to 1080x1920
import cv2,numpy as np,sys,os,glob
d,n=sys.argv[1],int(sys.argv[2]); os.makedirs('up/'+d,exist_ok=True); cv2.setNumThreads(2)
dis=cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM); rd=lambda i:cv2.imread(f'{d}/{i:04d}.png')
def warp(a,f,k):
    h,w=f.shape[:2]; x,y=np.meshgrid(np.arange(w,dtype=np.float32),np.arange(h,dtype=np.float32)); return cv2.remap(a,x-f[...,0]*k,y-f[...,1]*k,cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE)
def mid(a,b):
    A,B=(cv2.cvtColor(x,cv2.COLOR_BGR2GRAY) for x in(a,b)); f=dis.calc(A,B,None); g=dis.calc(B,A,None); return cv2.addWeighted(warp(a,f,.5),.5,warp(b,g,.5),.5,0)
def fin(a,i):
    a=cv2.resize(a,(1080,1920),interpolation=cv2.INTER_LANCZOS4).astype(np.float32)/255
    s=cv2.GaussianBlur(a,(0,0),1.6); a=a+(a-s)*.55
    l=np.clip((a.max(2,keepdims=True)-.62)/.38,0,1); q=cv2.resize(a*l,(270,480),interpolation=cv2.INTER_AREA); b=cv2.GaussianBlur(q,(0,0),6)*.55+cv2.GaussianBlur(q,(0,0),26)*.5; a=1-(1-np.clip(a,0,1))*(1-np.clip(cv2.resize(b,(1080,1920)),0,1)*.75)
    cv2.imwrite(f'up/{d}/{i:04d}.jpg',np.clip(a*255+np.random.default_rng(i).normal(0,1.6,a.shape[:2])[...,None],0,255).astype(np.uint8),[1,93])
p=None
for i in range(0,n,2):
    if not os.path.exists(f'{d}/{i:04d}.png'): break
    c=rd(i)
    if p is not None and not os.path.exists(f'up/{d}/{i-1:04d}.jpg'): fin(mid(p,c),i-1)
    if not os.path.exists(f'up/{d}/{i:04d}.jpg'): fin(c,i)
    p=c
print(d,len(glob.glob(f'up/{d}/*.jpg')))
