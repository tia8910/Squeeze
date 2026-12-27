import cv2,numpy as np
def P(l,x0,y0): return np.array([((x0+x/2.6)*4,(y0+y/2.6)*4) for x,y in l],np.int32)
def ell(c,r): return cv2.ellipse2Poly((int(c[0]*4),int(c[1]*4)),(int(r[0]*4),int(r[1]*4)),0,0,360,2)
def bar(a,b,h,x0,y0):
    a,b=np.float64(a),np.float64(b); n=(b-a)/np.hypot(*(b-a)); n=np.array([-n[1],n[0]])*h/2; return P([a+n,b+n,b-n,a-n],x0,y0)
bench=[P([(80,64),(95,60),(430,70),(780,50),(860,70),(990,62),(1008,75),(1005,110),(940,145),(938,180),(140,128),(140,95),(82,92)],60,320),P([(168,128),(215,132),(150,318),(118,320)],60,320),P([(100,315),(200,295),(205,330),(120,365)],60,320),P([(853,172),(905,178),(945,355),(890,358)],60,320),P([(830,400),(890,355),(945,350),(945,315),(1000,305),(1003,340),(1028,350),(1020,380),(985,375),(930,416),(835,416)],60,320)]
S=dict(
 ra=("ct/ra","up/ra",[((146.9,358),(45,56.5))],[((345.4,315.4),(32.3,37.6))],[P([(31,262),(45,250),(235,203),(258,215),(256,250),(55,297),(33,285)],50,270),bar((362,203),(765,121),17,50,270)]),
 rb=("ct/rb","up/rb",[((151.2,231.2),(44.4,52.6))],[((338.5,230.4),(33.3,36.8))],[P([(80,224),(95,215),(240,210),(268,220),(268,258),(95,260),(82,248)],50,140),bar((365,232),(745,232),15,50,140)]),
 ba=("../fm/ct/ba","../fm/up/ba",[((115.8,110),(52.2,65.7))],[((348,141.5),(41,45.3))],[P([(38,186),(55,168),(240,180),(255,205),(245,235),(210,240),(50,212)],20,30),bar((383,232),(842,296),19,20,30)]+bench),
 bb=("../fm/ct/bb","../fm/up/bb",[((164.6,245.8),(54.8,64))],[((369.2,237),(40.2,45.8))],[P([(170,207),(185,188),(340,173),(372,185),(376,215),(345,232),(190,232),(172,222)],20,170),bar((512,192),(892,176),17,20,170)]+bench))
for k,(c,u,near,far,ex) in S.items():
    a=cv2.imread(c+".png",-1).astype(float); u=cv2.imread(u+".png").astype(float); q=a[...,3]/255
    if k[0]=="b": q[1440:1780,440:660]*=1   # the far foot stays
    lum=u.mean(2); body=q>.5; y,x=np.mgrid[0:1920,0:1920]
    for L_,isn in((near,1),(far,0)):
        for (cx,cy),(rx,ry) in L_:
            r=np.hypot((x-cx*4)/(rx*4),(y-cy*4)/(ry*4)); hole=(r<.90)&(r>.36)&(lum>62)
            if k[0]=="r": hole&=(r>.55)&(u[...,2]-u[...,0]>40)
            sl=np.zeros((1920,1920),np.uint8); cv2.fillPoly(sl,[ex[0]],1); hole&=(sl==0)
            sp=ex[1]; s2=np.zeros((1920,1920),np.uint8); cv2.fillPoly(s2,[sp],1); hole&=(s2==0)
            if not isn: hole&=~body
            h=cv2.GaussianBlur(cv2.dilate(hole.astype(np.uint8),np.ones((9,9))).astype(np.float32),(0,0),3)[...,None]; h=np.clip(h*1.3,0,1)
            if not isn: h*=(~body)[...,None]
            shade=(30+14*(1-(y-cy*4)/(ry*4)))[...,None]*np.array([1.12,1.0,.95]); u=u*(1-h)+shade*h
    m=np.zeros((1920,1920),np.uint8)
    for p in [ell(*e) for e in near+far]+ex: cv2.fillPoly(m,[p],255,cv2.LINE_AA)
    # the cut-out's own torn plate goes: only skin and clothes stay from it near the plate
    m=cv2.GaussianBlur(m,(0,0),1.4).astype(float)/255; o=q+m*(1-q); col=(a[...,:3]*(q*(1-m))[...,None]+u*(m+0)[...,None])/np.maximum(q*(1-m)+m,1e-3)[...,None]
    # cool the sunset light on the metal
    g=col.mean(2,keepdims=True); mm=(m*(~body|(m>.5)&(np.abs(u.max(2)-u.min(2))<60)))[...,None]; col=col*(1-.35*mm)+(g*np.array([1.05,1,.97]))*.35*mm
    im=np.dstack([col,o*255]).clip(0,255).astype(np.uint8); cv2.imwrite(f"mv/{k}.webp",cv2.resize(im,(1440,1440),interpolation=cv2.INTER_AREA),[cv2.IMWRITE_WEBP_QUALITY,92])
# the raise: one picture, the arm turned about the shoulder
exec(open("../al/morph.py").read().split("def run(")[0])
i=cv2.imread("ct/lb.png",-1); al=i[...,3].copy(); cv2.fillPoly(al,[np.array([(x*4,y*4) for x,y in[(446,82),(480,20),(480,104),(456,101),(452,88)]],np.int32)],0); i[...,3]=np.minimum(i[...,3],cv2.GaussianBlur(al,(0,0),1.5)); cv2.imwrite("mv/lb.webp",cv2.resize(i,(1440,1440),interpolation=cv2.INTER_AREA),[cv2.IMWRITE_WEBP_QUALITY,95])
f=rd("lb"); k=640/480
fix=[(205,10),(275,10),(215,45),(280,55),(245,115),(160,200),(180,290),(262,290),(265,200),(170,470),(280,470),(270,360),(160,360)]
sh=np.array([215,150]); arm=[(262,148),(300,142),(340,130),(380,118),(425,102),(455,95),(300,160),(380,132)]
def rot(p,d): c,s=np.cos(np.radians(d)),np.sin(np.radians(d)); v=np.array(p)-sh; return sh+[c*v[0]-s*v[1],s*v[0]+c*v[1]]
tr=[(200,115),(178,130),(230,122),(262,128)]
for n in range(11):
    for tag,up in(("s",0),("w",1)):
        d=25*(1-n/10); A=fix+arm+tr; B=fix+[rot(p,d)-np.array([0,5*up]) for p in arm]+[(x,y-9*up) for x,y in tr]
        m=mls(np.float64(A)*k,np.float64(B)*k); wr(cv2.remap(f,m[...,0],m[...,1],cv2.INTER_CUBIC),f"{tag}{n:02d}")
# rows and presses: too fast for the shutter, smeared along the path
for a,b in(("ra","rb"),("ba","bb")):
    x,y=rd(a),rd(b); d=cv2.GaussianBlur((np.abs(x-y).max(2)>26).astype(np.float32),(0,0),9); m=np.clip((d-.25)*2.2,0,1)[...,None]
    for n,f_,sg in((a+"x",x,-1),(b+"x",y,1)):
        L=170; q=np.zeros((2*L+1,1),np.float32)
        if sg<0: q[L:]=1
        else: q[:L+1]=1
        q/=q.sum(); s=cv2.filter2D(f_,-1,q,borderType=cv2.BORDER_CONSTANT); u=np.maximum(m,np.clip(cv2.GaussianBlur((s[...,3]-f_[...,3]>6).astype(np.float32),(0,0),5),0,1)[...,None]); Y,X=np.mgrid[0:480:1440j,0:480:1440j]; keep=((X>285)&(Y<135)|(Y>300)&(X>195)&(X<310)) if a=='ra' else (Y>318)|(X>335)&(Y>240)|(X<175)&(Y>300)|(X>330)&(Y>235); u=u*(1-cv2.GaussianBlur(keep.astype(np.float32),(0,0),12))[...,None]; wr(f_*(1-u)+(s*.78+f_*.22)*u,n)
for n in("bk","fr"):
    import shutil; shutil.copy(f"../fm/mv/{n}.webp",f"mv/{n}.webp")
shutil.copy("../al/mv/rnd00.webp","mv/rnd00.webp")
r=[]
for n in("ra","rax","rbx","rb","ba","bax","bbx","bb","s00","s05","s10","w00","w05","w10","lb","bk"):
    i=cv2.resize(cv2.imread(f"mv/{n}.webp",-1),(480,480),interpolation=cv2.INTER_AREA).astype(float); a=i[...,3:]/255; r.append((i[...,:3]*a+np.array([90,60,40])*(1-a)).astype(np.uint8))
cv2.imwrite("ct.jpg",np.vstack([np.hstack(r[j:j+4]) for j in range(0,16,4)]))
