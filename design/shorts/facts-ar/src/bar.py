import cv2,numpy as np
S=dict(a=dict(e=[((134,139),(31,38)),((367,111),(33,51))],l=[((100,144),(140,140),5),((91,145),(104,143),9),((140,140),(372,112),5.5),((376,111),(446,103),14)]),b=dict(e=[((133,56),(30,35)),((382,0),(31,50))],l=[((91,66),(104,64),9),((100,64),(352,6),6)]))
for k,q in S.items():
    a=cv2.imread(f"ct/overhead_press_{k}.png",-1); u=cv2.imread(f"up/overhead_press_{k}.png"); m=np.zeros((1920,1920),np.uint8)
    for c,r in q["e"]: cv2.ellipse(m,(c[0]*4,c[1]*4),(r[0]*4,r[1]*4),0,0,360,255,-1,cv2.LINE_AA)
    for p,z,w in q["l"]: cv2.line(m,(p[0]*4,p[1]*4),(z[0]*4,z[1]*4),255,int(w*4),cv2.LINE_AA)
    m=cv2.GaussianBlur(m,(0,0),1.5).astype(float)/255; A=a[...,3]/255.; o=A+m*(1-A); c=(a[...,:3]*A[...,None]+u*(m*(1-A))[...,None])/np.maximum(o,1e-3)[...,None]
    cv2.imwrite(f"mv/p{k}.webp",cv2.resize(np.dstack([c,o*255]).clip(0,255).astype(np.uint8),(1560,1560),interpolation=cv2.INTER_AREA),[cv2.IMWRITE_WEBP_QUALITY,93])
