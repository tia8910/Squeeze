import cv2,numpy as np
w=lambda n,o,s=1560:cv2.imwrite(f"mv/{o}.webp",cv2.resize(cv2.imread(n,-1),(s,s),interpolation=cv2.INTER_AREA),[cv2.IMWRITE_WEBP_QUALITY,93])
w("mv_a.png","ra");w("mv_b.png","rb");w("ct/overhead_press_a.png","pa");w("ct/overhead_press_b.png","pb");w("ct/stomach_vacuum_a.png","vac");w("ct/front.png","front",1700);w("ct/statue.png","statue",1700)
z=cv2.imread("/home/user/Squeeze/app/src/main/res/drawable-nodpi/coach_zones.webp").astype(np.float32)[:, :360]
for ch,c,o in((1,(118,213,43),"zg"),(2,(46,181,255),"za")):
    a=cv2.resize(z[...,ch],(1080,1920),interpolation=cv2.INTER_CUBIC).clip(0,255); cv2.imwrite(f"mv/{o}.webp",np.dstack([np.full_like(a,v) for v in c]+[a*.62]).astype(np.uint8))
r=[]
for n in("front","statue"):
    m=cv2.resize(cv2.imread(f"ct/{n}.png",-1)[...,3],(480,480),interpolation=cv2.INTER_AREA)>128; ys=np.where(m.any(1))[0]; print(n,"top",ys[0],"bot",ys[-1])
    print({y:(int(np.where(m[y])[0][0]),int(np.where(m[y])[0][-1])) for y in range(ys[0]+5,ys[-1],25)})
    a=cv2.resize(cv2.imread(f"ct/{n}.png",-1),(960,960)).astype(float); q=a[...,3:]/255; o=(a[...,:3]*q+90*(1-q)).astype(np.uint8)
    for i in range(0,960,80): cv2.line(o,(i,0),(i,960),(255,255,0),1);cv2.line(o,(0,i),(960,i),(255,255,0),1);cv2.putText(o,str(i//2),(0,i+12),0,.5,(255,255,255),1)
    r.append(o)
cv2.imwrite("S5.jpg",np.hstack(r))
