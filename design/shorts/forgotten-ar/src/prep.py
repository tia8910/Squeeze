import cv2
R="/home/user/Squeeze/app/src/main/res/drawable-nodpi/"
def c(n,o,x,y,s): i=cv2.imread(R+n+".webp"); cv2.imwrite(f"in/{o}.png",cv2.resize(i[y:y+s,x:x+s],(480,480),interpolation=cv2.INTER_AREA))
import os; os.makedirs("in",exist_ok=True)
c("pose_m_back","bk",0,50,540); c("pose_m_back","lg",0,428,540); c("pose_m_front_double_biceps","fr",0,40,540)
for a,b in(("barbell_bench_press_a","ba"),("barbell_bench_press_b","bb"),("calf_raise_a","ka"),("calf_raise_b","kb"),("face_pull_a","fa"),("face_pull_b","fb")): cv2.imwrite(f"in/{b}.png",cv2.imread(R+"demo_"+a+".webp"))
