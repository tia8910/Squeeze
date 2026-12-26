import cv2,numpy as np,sys,os
os.makedirs("mv",exist_ok=True); H=960; yy,xx=np.mgrid[0:H,0:H].astype(np.float32)   # maps at half size, 480 units = 1920 px
U=480/H; X,Y=xx*U,yy*U
def pre(k):
    f=cv2.imread(f"ct/{k}_t.png",-1).astype(np.float32); f[...,:3]*=f[...,3:]/255; return f
def save(f,mx,my,name):
    mx,my=mx.astype(np.float32),my.astype(np.float32)
    mx=cv2.resize(mx,(1920,1920),interpolation=1)*4; my=cv2.resize(my,(1920,1920),interpolation=1)*4; o=cv2.remap(f,mx,my,cv2.INTER_CUBIC,borderValue=0)
    a=o[...,3:].clip(0,255); c=np.where(a>1,o[...,:3]*255/np.maximum(a,1),0).clip(0,255); cv2.imwrite(f"mv/{name}.webp",cv2.resize(np.dstack([c,a]).astype(np.uint8),(1440,1440),interpolation=cv2.INTER_AREA),[cv2.IMWRITE_WEBP_QUALITY,93])
def push(pts,q): 
    mx,my=X.copy(),Y.copy()
    for x,y,dx,dy,rx,ry in pts: g=np.exp(-(((X-x)/rx)**2+((Y-y)/ry)**2)); mx-=dx*g*q; my-=dy*g*q
    return mx,my
ss=lambda a,b,v:(lambda t:t*t*(3-2*t))(np.clip((v-a)/(b-a),0,1))
def turn(mx,my,cx,cy,deg,w):
    a=np.radians(deg)*w; dx,dy=mx-cx,my-cy; return cx+dx*np.cos(a)+dy*np.sin(a),cy-dx*np.sin(a)+dy*np.cos(a)
J=[]
if sys.argv[1]=='0':
    f=pre("push_up_a")
    for i in range(13): save(f,*push([(325,275,-4,78,88,135)],i/12),f"sag{i:02d}")
    save(f,X.copy(),Y.copy(),"pa"); save(pre("push_up_b"),X.copy(),Y.copy(),"pb")
    f=pre("barbell_row_a")
    for i in range(13):
        q=i/12; w=ss(285,325,X)*(1-ss(110,155,Y)); mx,my=turn(X,Y,308,105,24*q,w); g=np.exp(-(((mx-212)/75)**2+((my-140)/75)**2)); save(f,mx+26*q*g,my+26*q*g,f"rnd{i:02d}")
else:
    f=pre("squat_a")
    for i in range(9):   # knees give a little: everything above them sinks, the shins stay
        d=15*i/8; w=1-ss(330,450,Y); b=np.exp(-((Y-365)/45)**2); save(f,X+b*d*.55,Y-d*w,f"sh{i:02d}")
    save(pre("squat_b"),X.copy(),Y.copy(),"sb")
    for k,n in(("barbell_curl_a","ca"),("barbell_curl_b","cb")):
        f=pre(k)
        for i in range(9):   # the whole trunk swings from the hips
            deg=-10+i*2.5; w=1-ss(265,345,Y); mx,my=turn(X,Y,250,300,deg,w); hip=np.exp(-((Y-300)/60)**2); save(f,mx+hip*deg*.55,my,f"{n}{i:02d}")
