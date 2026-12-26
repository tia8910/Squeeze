import cv2,numpy as np
def load(k): return cv2.imread(f"m/b{k:02d}.png",-1)
def red(a,text=False):
    b=a.copy(); f=b[:,:,:3]
    hsv=cv2.cvtColor(f,cv2.COLOR_BGR2HSV); H,W=f.shape[:2]; yy,xx=np.mgrid[:H,:W]
    zone=((yy<250)&(xx>400)&(xx<680))|((yy>1080)&(yy<1660)&(xx>200)&(xx<880))
    if not text:
        for x0,y0,x1,y1 in((455,95,625,160),(620,1360,860,1490)):
            r=f[y0:y1,x0:x1]; m=((r.min(2)>50)).astype(np.uint8)*255; m=cv2.dilate(m,np.ones((9,9)))
            f[y0:y1,x0:x1]=cv2.inpaint(r,m,7,cv2.INPAINT_TELEA)
        hsv=cv2.cvtColor(f,cv2.COLOR_BGR2HSV)
    cloth=(zone&(hsv[:,:,0]>95)&(hsv[:,:,0]<140)&(hsv[:,:,1]>70)).astype(np.uint8)
    cloth=cv2.morphologyEx(cloth,cv2.MORPH_CLOSE,np.ones((9,9))); m=cv2.GaussianBlur(cloth.astype(np.float32),(0,0),1.3)[:,:,None]
    L=f.astype(np.float32).max(2,keepdims=True); c=np.clip(L*np.array([.42,.62,3.1])+np.array([2,4,16]),0,255)
    b[:,:,:3]=(f*(1-m)+c*m).astype(np.uint8); return b
X0,Y0,X1,Y1=370,40,710,560   # head tile
def head_mask(cy):
    m=np.zeros((1920,1080),np.uint8)
    p=[(370,40),(710,40),(710,300),(672,335),(640,352),(630,385),(608,cy-24),(585,cy-8),(540,cy),(495,cy-8),(472,cy-24),(450,385),(440,352),(408,335),(370,300)]
    cv2.fillPoly(m,[np.array(p,np.int32)],255); return cv2.GaussianBlur(m,(0,0),3)
def heads(a,tag,cy,ly=346):
    H,W=a.shape[:2]; pre=a[:,:,:3].astype(np.float32); yy,xx=np.mgrid[:H,:W].astype(np.float32); hm=head_mask(cy).astype(np.float32)/255
    al=a[:,:,3].astype(np.float32)/255*hm
    for ei,e in enumerate(("n","b","w")):
        src=pre.copy()
        for ex in(494,586):
            if e=="b":   # closed: lid skin comes down over the eye
                y,x=np.mgrid[225:262,ex-34:ex+35].astype(np.float32); w=np.clip(1-((x-ex)/33)**2,0,1); lo=236-6*w*0; hi=246+7*w
                t=np.clip((y-232)/(hi-232),0,1); my=np.where((y>232)&(y<hi),230+3*t,y).astype(np.float32)
                p=cv2.remap(pre,x,my,1); k=np.exp(-((y-hi)/1.7)**2)*np.clip(w*1.6,0,1); p*=(1-.75*k)[:,:,None]
                W=(np.clip((34-np.abs(x-ex))/9,0,1)*np.clip((y-226)/5,0,1)*np.clip((261-y)/5,0,1))[:,:,None]; src[225:262,ex-34:ex+35]=p*W+pre[225:262,ex-34:ex+35]*(1-W)
            if e=="w":   # wide eyes
                y,x=np.mgrid[205:285,ex-46:ex+47].astype(np.float32); r=np.sqrt(((x-ex)/46)**2+((y-245)/40)**2); s=1-.36*np.clip(1-r,0,1)**.7
                src[205:285,ex-46:ex+47]=cv2.remap(pre,ex+(x-ex)*s,245+(y-245)*s,1)
        for d in range(0,8):
            D=d*7.0; dx=np.abs(xx-540); hw=30+2.2*d
            op=np.sqrt(np.clip(1-(dx/hw)**2,0,1))           # how open the mouth is here
            line=ly+0*xx
            jaw=np.clip(1-np.clip((dx-75)/60,0,1),0,1); jaw=jaw*jaw*(3-2*jaw); sh=D*(.5+.5*jaw)
            gap=sh*op; u=yy-line-gap; q=60+sh-gap
            my=np.where(yy<=line,yy,np.where(u<0,line,np.where(u<q,line+u*60/q,yy-sh)))
            c=cv2.remap(src,xx,my.astype(np.float32),1,borderMode=cv2.BORDER_REPLICATE); A=cv2.remap(al,xx,my.astype(np.float32),1)
            if d:
                In=((yy>line)&(yy<line+gap)).astype(np.float32); In=cv2.GaussianBlur(In,(0,0),1.1)[:,:,None]
                v=np.clip((yy-line)/np.maximum(gap,1),0,1)[:,:,None]; mouth=np.array([22,14,46],np.float32)*(1-.35*v)
                teeth=((yy>line+1)&(yy<line+min(3+D*.24,13)*op)&(dx<hw*.78)).astype(np.float32); teeth=cv2.GaussianBlur(teeth,(0,0),1.2)[:,:,None]
                ton=np.clip(1-((dx/(hw*.62))**2+((yy-(line+sh*1.02))/(D*.42+.1))**2),0,1)[:,:,None]; ton=np.clip(ton*3,0,1)
                mouth=mouth*(1-ton)+np.array([92,84,190],np.float32)*ton; mouth=mouth*(1-teeth)+np.array([214,224,232],np.float32)*teeth
                c=c*(1-In)+mouth*In
            o=np.dstack([c,A*255]).clip(0,255).astype(np.uint8)[Y0:Y1,X0:X1]; cv2.imwrite(f"a/{tag}{e}{d}.png",o)
coach=load(0); hero=red(load(9)); cv2.imwrite("a/coach.png",coach); cv2.imwrite("a/hero.png",hero)
heads(coach,"c",438); heads(hero,"h",432)
for k in range(13): cv2.imwrite(f"a/s{k:02d}.png",load(k))
for i in range(5): pass
r=[]
for t in("c","h"):
    for n in("n0","n3","n7","b2","w5"):
        a=cv2.imread(f"a/{t}{n}.png",-1).astype(np.float32); al=a[:,:,3:]/255; r.append((a[:,:,:3]*al+np.array([90,60,30])*(1-al)).astype(np.uint8))
h=[cv2.resize(((x[:,:,:3].astype(np.float32)*(x[:,:,3:]/255.)+np.array([90,60,30])*(1-x[:,:,3:]/255.)).astype(np.uint8)),(292,520)) for x in(coach,hero)]
cv2.imwrite("p.png",np.hstack([h[1]]+[cv2.resize(x,(170,260)) if 0 else x[:, :] for x in r[5:]]+[r[2]]))
