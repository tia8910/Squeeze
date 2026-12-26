import cv2,numpy as np
D="/home/user/Squeeze/app/src/main/res/drawable-nodpi/"
for n in("one_arm_dumbbell_row_a","one_arm_dumbbell_row_b","overhead_press_a","overhead_press_b","stomach_vacuum_a"):
    i=cv2.imread(D+f"demo_{n}.webp"); h,w=i.shape[:2]
    if h!=w: i=cv2.copyMakeBorder(i,0,480-h,0,480-w,cv2.BORDER_REPLICATE)
    cv2.imwrite(f"src/{n}.png",i)
i=cv2.imread(D+"coach2_front.jpg"); cv2.imwrite("src/front.png",cv2.copyMakeBorder(i,0,0,140,140,cv2.BORDER_REPLICATE))
i=cv2.imread(D+"coach_front.jpg"); cv2.imwrite("up/statue.png",cv2.resize(cv2.copyMakeBorder(i,0,0,147,147,cv2.BORDER_REPLICATE),(1920,1920),interpolation=cv2.INTER_LANCZOS4))
z=cv2.imread(D+"coach_zones.webp",-1); print("zones",z.shape)
def t(p,n=500):
    a=cv2.imread(p); return cv2.resize(a,(n,n))
s=np.hstack([t("src/one_arm_dumbbell_row_b.png"),t("src/overhead_press_a.png"),t(D+"coach_zones.webp"),t("up/statue.png")]); cv2.imwrite("S2.jpg",s)
