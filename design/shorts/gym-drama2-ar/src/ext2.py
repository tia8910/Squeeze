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
    K=[49,60,68,76,84,92,104,121]; cy=np.interp(i,K,[570,600,680,800,890,1010,1180,1300]); hw=np.interp(i,K,[190,205,245,270,310,350,430,480]); cx=np.interp(i,K,[515,525,530,530,520,500,520,540]); face=cy
    Y,Xg=np.mgrid[0:1920,0:1080]; keep=(((Xg-cx)/hw)**2+((Y-(cy-hw*1.15))/(hw*1.32))**2)<1     # head and beard stay as filmed
    low=Y>cy-hw*.75
    blue=((H>95)&(H<130)&(S>70)&low&~keep).astype(np.uint8)*255; grey=((S<95)&(V>55)&low&~keep&~(((H<24)|(H>165))&(S>34))).astype(np.uint8)*255
    white=((S<40)&(V>=185)).astype(np.uint8)*255; white[:int(face*1.02)]=0; white[:,:520]=0
    k=lambda n:np.ones((n,n),np.uint8); card=cv2.dilate(cv2.morphologyEx(white,cv2.MORPH_OPEN,k(9)),k(61)) if i<100 else white*0
    m=cv2.GaussianBlur(cv2.morphologyEx(cv2.bitwise_or(blue,grey),cv2.MORPH_CLOSE,k(13)),(0,0),2.2).astype(np.float32)/255
    g=cv2.cvtColor(im,cv2.COLOR_BGR2GRAY).astype(np.float32); d=np.dstack([g*.50,g*.36,g*.30]); o=im*(1-m[...,None])+d*m[...,None]
    o=np.clip(o,0,255).astype(np.uint8)
    if card.any():
        s=cv2.resize(o,(270,480)); sm=cv2.resize(card,(270,480),interpolation=cv2.INTER_NEAREST); s=cv2.inpaint(s,sm,5,cv2.INPAINT_TELEA); s=cv2.resize(s,(1080,1920),interpolation=cv2.INTER_CUBIC); q=cv2.GaussianBlur(card,(0,0),6)[...,None]/255.; o=(o*(1-q)+s*q).astype(np.uint8)
    os.makedirs("f/yt",exist_ok=True); cv2.imwrite(f"f/yt/{i:04d}.jpg",o,[1,93]); return i
if __name__=="__main__":
    with X(4) as p: list(p.map(tee,range(49,122)))
    s=[cv2.resize(cv2.imread(f"f/yt/{i:04d}.jpg"),(250,444)) for i in(60,68,76,84,92,104,118)]
    d=[cv2.resize(cv2.imread(f"f/duo/{i:04d}.jpg")[300:900],(200,111)) for i in range(4,141,4)]
    while len(d)%8: d.append(d[0]*0)
    import math
    g=np.vstack([np.hstack(d[j:j+8]) for j in range(0,len(d),8)]); y=np.hstack(s); g=cv2.resize(g,(1750,int(g.shape[0]*1750/g.shape[1]))); cv2.imwrite("y.jpg",np.vstack([y,g]))
