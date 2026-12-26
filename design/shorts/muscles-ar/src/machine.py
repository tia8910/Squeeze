import cv2,numpy as np,math
from PIL import Image,ImageDraw,ImageFont
u=cv2.imread("up/leg_press_calf_raise_a.png"); c=cv2.imread("ct/leg_press_calf_raise_a.png",-1)
P=[[(0,372),(10,372),(105,540),(122,520),(155,470),(200,368),(300,382),(330,430),(330,800),(400,960),(395,1010),(535,1195),(558,1302),(468,1298),(330,1030),(120,762),(0,600)],
[(172,250),(208,258),(205,300),(255,365),(200,372),(140,420),(104,415)],[(0,420),(170,425),(165,466),(0,460)],[(158,380),(180,388),(128,520),(108,510)],[(120,755),(180,850),(180,1155),(125,1158)],
[(0,1180),(465,1295),(555,1298),(930,1375),(920,1400),(640,1400),(0,1245)],[(0,1178),(265,1103),(925,1208),(925,1250),(285,1158),(55,1196)],[(700,1185),(735,1210),(570,1302),(538,1288)],[(565,965),(640,945),(778,1195),(705,1190)],[(598,948),(650,940),(750,1105),(715,1115)],
[(345,1000),(380,900),(480,890),(720,865),(720,895),(660,915),(560,985),(540,1032),(490,1038),(470,1000)],
[(878,1305),(1060,1025),(1180,895),(1368,816),(1390,868),(1268,1030),(1010,1250),(925,1375),(850,1375)],[(1230,930),(1285,930),(1262,1290),(1360,1285),(1300,1400),(1160,1400),(1205,1350),(1212,1290),(1105,1262),(1105,1240),(1215,1255)]]
i=cv2.resize(u,(1400,1400),interpolation=3); m=np.zeros((1400,1400),np.uint8)
for p in P: cv2.fillPoly(m,[np.int32(p)],255)
k=lambda n:cv2.getStructuringElement(2,(n,n)); per=cv2.resize(c[...,3],(1400,1400))
g=np.full_like(m,0); g[cv2.dilate(m,k(17))>0]=2; g[m>0]=3; g[cv2.erode(m,k(13))>0]=1; g[(per>200)&(g>0)]=1
cv2.grabCut(i,g,None,np.zeros((1,65)),np.zeros((1,65)),3,cv2.GC_INIT_WITH_MASK); q=np.isin(g,(1,3)).astype(np.uint8); q=cv2.morphologyEx(q,cv2.MORPH_OPEN,k(5)); q=cv2.morphologyEx(q,cv2.MORPH_CLOSE,k(7))
q=cv2.GaussianBlur(cv2.resize(q*255,(1920,1920),interpolation=cv2.INTER_CUBIC),(0,0),1.8).astype(np.float32); q=np.clip((q-70)*1.6,0,255)
a=np.maximum(c[...,3].astype(np.float32),q); w=np.clip((c[...,3:].astype(np.float32)/255),0,1); f=c[...,:3]*w+u*(1-w)
f0=ImageFont.truetype("outfit.ttf",120); f0.set_variation_by_axes([600]); f=f.astype(np.uint8)
for x,y,wd,ang in((548,262,130,3),(1405,192,140,-3)):
    y0,y1,x0,x1=y-45,y+45,x-120,x+120; p=f[y0:y1,x0:x1].copy(); mn=p.min(2).astype(np.float32); b=cv2.medianBlur(p,61).min(2).astype(np.float32); h=cv2.cvtColor(p,cv2.COLOR_BGR2HSV)
    z=((mn-b>14)&(h[...,1]<150)&(cv2.blur((b<62).astype(np.float32),(15,15))>.8)).astype(np.uint8); f[y0:y1,x0:x1]=cv2.inpaint(p,cv2.dilate(z,np.ones((9,9),np.uint8)),7,cv2.INPAINT_TELEA)
    im=Image.new("L",(900,240),0); ImageDraw.Draw(im).text((450,120),"Squeeze Fit",font=f0,fill=255,anchor="mm"); s=wd/f0.getlength("Squeeze Fit"); C,S=math.cos(math.radians(ang))*s,math.sin(math.radians(ang))*s
    G=cv2.warpAffine(cv2.GaussianBlur(np.array(im),(0,0),1.2),np.float32([[C,-S,x-C*450+S*120],[S,C,y-S*450-C*120]]),(1920,1920),flags=3).astype(np.float32)[...,None]/255*.9; f=(f*(1-G)+np.array([190,186,182])*G).astype(np.uint8)
z=np.zeros((1400,1400),np.uint8); cv2.fillPoly(z,[np.int32([(184,296),(200,285),(228,352),(190,352)])],255); cv2.fillPoly(z,[np.int32([(655,955),(720,990),(720,1060)])],255); a*=1-cv2.GaussianBlur(cv2.resize(z,(1920,1920)),(0,0),2).astype(np.float32)/255; ramp=np.clip((1920-np.arange(1920))/70,0,1)[:,None]; a*=ramp
o=np.dstack([f,a]).clip(0,255).astype(np.uint8); cv2.imwrite("mv/lp.webp",cv2.resize(o,(1440,1440),interpolation=3),[cv2.IMWRITE_WEBP_QUALITY,93])
A=a[...,None]/255; t=(f*A+np.array([110,90,70])*(1-A)).astype(np.uint8); cv2.imwrite("U2.jpg",cv2.resize(t,(1200,1200),interpolation=3))
