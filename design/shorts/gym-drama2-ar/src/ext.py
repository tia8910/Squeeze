import cv2,os,numpy as np,glob,subprocess
from concurrent.futures import ProcessPoolExecutor as X
def up(im):
    im=cv2.resize(im,(1080,1920),interpolation=cv2.INTER_LANCZOS4); b=cv2.GaussianBlur(im,(0,0),3); return cv2.addWeighted(im,1.55,b,-.55,0)
def clip(k):
    c=cv2.VideoCapture(f"v_{k}.mp4"); os.makedirs(f"f/{k}",exist_ok=True); i=0
    while 1:
        ok,im=c.read()
        if not ok: break
        h,w=im.shape[:2]; t=w*16/9
        if t<=h: o=int((h-t)/2); im=im[o:o+int(t)]
        else: u=int(h*9/16); o=(w-u)//2; im=im[:,o:o+u]
        i+=1; cv2.imwrite(f"f/{k}/{i:04d}.jpg",up(im),[1,93])
    return k,i
def tee(i):   # the blue work shirt turns into the black trainer shirt, the card goes away
    im=cv2.imread(f"../drama/f/n5/{i:04d}.jpg"); h=cv2.cvtColor(im,cv2.COLOR_BGR2HSV); H,S,V=cv2.split(h); H=H.astype(int)
    face=int(np.interp(i,[60,75,90,121],[640,760,900,1230]))
    blue=((H>98)&(H<125)&(S>95)&(V>45)).astype(np.uint8)*255; grey=((S<62)&(V>70)&(V<185)).astype(np.uint8)*255; grey[:int(face*.8)]=0; blue[:int(face*.72)]=0
    white=((S<40)&(V>=185)).astype(np.uint8)*255; white[:int(face*1.02)]=0; white[:,:520]=0
    k=lambda n:np.ones((n,n),np.uint8); card=cv2.dilate(cv2.morphologyEx(white,cv2.MORPH_OPEN,k(9)),k(61)) if i<100 else white*0
    m=cv2.GaussianBlur(cv2.morphologyEx(cv2.bitwise_or(blue,grey),cv2.MORPH_CLOSE,k(7)),(0,0),2.2).astype(np.float32)/255
    g=cv2.cvtColor(im,cv2.COLOR_BGR2GRAY).astype(np.float32); d=np.dstack([g*.50,g*.36,g*.30]); o=im*(1-m[...,None])+d*m[...,None]
    o=np.clip(o,0,255).astype(np.uint8)
    if card.any():
        s=cv2.resize(o,(270,480)); sm=cv2.resize(card,(270,480),interpolation=cv2.INTER_NEAREST); s=cv2.inpaint(s,sm,5,cv2.INPAINT_TELEA); s=cv2.resize(s,(1080,1920),interpolation=cv2.INTER_CUBIC); q=cv2.GaussianBlur(card,(0,0),6)[...,None]/255.; o=(o*(1-q)+s*q).astype(np.uint8)
    os.makedirs("f/yt",exist_ok=True); cv2.imwrite(f"f/yt/{i:04d}.jpg",o,[1,93]); return i
if __name__=="__main__":
    with X(4) as p:
        for r in p.map(clip,["door","manager","duo"]): print(r)
        list(p.map(tee,range(58,122)))
    for a in("friends","shirt"): cv2.imwrite(a+"_f.jpg",up(cv2.imread(a+".png")),[1,94])
    s=[cv2.resize(cv2.imread(f"f/yt/{i:04d}.jpg"),(250,444)) for i in(60,68,76,84,92,104,118)]; cv2.imwrite("y.jpg",np.hstack(s))
