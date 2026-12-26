import cv2,numpy as np,os,math
from PIL import Image,ImageDraw,ImageFont
# clean the small print the enlarging broke, then set the name again: x,y,width,angle in the 1920 picture
T={"squat_a":[(1006,49,150,-4,"c"),(1134,1110,190,6,"s")],"squat_b":[(922,307,150,-4,"c"),(1275,1170,190,24,"s")],
"push_up_a":[(462,302,190,-3,"c"),(1400,1165,190,-37,"s")],"push_up_b":[(330,818,180,-2,"c"),(1362,1325,170,-38,"s")],
"barbell_row_a":[(1398,240,140,4,"c"),(1020,996,0,0,"s")],"barbell_curl_a":[(938,68,150,-2,"c"),(960,1452,0,0,"s")],"barbell_curl_b":[(945,68,150,-2,"c"),(933,1454,170,-2,"s")]}
f0=ImageFont.truetype("outfit.ttf",120); f0.set_variation_by_axes([600])
r=[]
for k,v in T.items():
    a=cv2.imread(f"ct/{k}.png",-1)
    if k=="barbell_row_a":   # the plate the cut lost comes back from the earlier cut
        b=cv2.imread("../real/st/barbell_row_a.png",-1)[...,3]; b=cv2.GaussianBlur(cv2.resize(b,(1920,1920),interpolation=cv2.INTER_CUBIC),(0,0),2.5).astype(np.float32); b=np.clip((b-90)*1.8,0,255); z=np.zeros_like(b); z[1100:1700,300:1000]=1
        u=cv2.imread(f"up/{k}.png"); m=(a[...,3]<200)&(z>0); a[...,:3]=np.where(m[...,None],u,a[...,:3]); a[...,3]=np.where(z>0,np.maximum(a[...,3],b),a[...,3]).astype(np.uint8)
    for x,y,w,ang,t in v:
        d=(130,44) if t=="c" else (150,110); x0,x1,y0,y1=max(0,x-d[0]),x+d[0],max(0,y-d[1]),y+d[1]; p=a[y0:y1,x0:x1,:3].copy(); h=cv2.cvtColor(p,cv2.COLOR_BGR2HSV); mn=p.min(2).astype(np.float32); base=cv2.medianBlur(p,61).min(2).astype(np.float32)
        near=cv2.blur((base<62).astype(np.float32),(15,15))>.8; m=((mn-base>14)&(h[...,1]<150)&near).astype(np.uint8); 
        if t=="c" and k[:4]=="push":   # letters that ran round the front of the cap
            q=np.zeros_like(m); xa=300 if k[-1]=="a" else 150; q[max(0,y-34-y0):y+34-y0,max(0,xa-x0):max(0,xa-x0)+130]=1; m=np.maximum(m,((mn>58)&(h[...,1]<135)&(q>0)).astype(np.uint8))
        m=cv2.dilate(m,np.ones((9,9),np.uint8)); a[y0:y1,x0:x1,:3]=cv2.inpaint(p,m,7,cv2.INPAINT_TELEA)
        if not w: continue
        im=Image.new("L",(900,240),0); ImageDraw.Draw(im).text((450,120),"Squeeze Fit",font=f0,fill=255,anchor="mm"); tw=f0.getlength("Squeeze Fit"); s=w/tw; c,q=math.cos(math.radians(ang))*s,math.sin(math.radians(ang))*s
        M=np.float32([[c,-q,x-c*450+q*120],[q,c,y-q*450-c*120]]); g=cv2.warpAffine(cv2.GaussianBlur(np.array(im),(0,0),1.2),M,(1920,1920),flags=cv2.INTER_AREA).astype(np.float32)/255*.90
        lum=np.clip(cv2.GaussianBlur(a[...,:3],(0,0),12).max(2).astype(np.float32)/75,.55,1.05)[...,None]
        a[...,:3]=(a[...,:3]*(1-g[...,None])+np.array([238,232,228])*lum*g[...,None]).clip(0,255).astype(np.uint8)
    cv2.imwrite(f"ct/{k}_t.png",a); X=a.astype(np.float32); K=X[...,3:]/255; o=(X[...,:3]*K+np.array([150,120,60])*(1-K)).astype(np.uint8)
    x,y=v[0][:2]; q=np.hstack([cv2.resize(o,(480,480),interpolation=3),cv2.resize(o[max(0,y-130):max(0,y-130)+260,max(0,x-240):max(0,x-240)+480],(480,260))[:,:480].copy() if 0 else cv2.copyMakeBorder(o[max(0,y-130):max(0,y-130)+260,max(0,x-240):max(0,x-240)+480],0,220,0,0,0)]); r.append(q)
r.append(np.zeros_like(r[0])); cv2.imwrite("U.jpg",np.vstack([np.hstack(r[i:i+2]) for i in(0,2,4,6)]))
