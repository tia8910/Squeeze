import cv2,numpy as np
# the gym behind them: the edge of the pull up clip, mirrored, so nobody is standing in it
c=cv2.VideoCapture("/home/user/Squeeze/web/static/train-pullup.mp4"); c.set(1,5); im=c.read()[1]; h,w=im.shape[:2]
k=int(w*.19); l=im[:,:k]; b=np.hstack([l,l[:,::-1]]); b=cv2.resize(b,(1080,1920),interpolation=cv2.INTER_CUBIC); b=cv2.GaussianBlur(b,(0,0),9); cv2.imwrite("a/gym.jpg",b,[1,92])
c=cv2.VideoCapture("/home/user/Squeeze/app/src/main/res/raw/coach_scan_setup.mp4")
cv2.imwrite("q.jpg",cv2.resize(b,(270,480)))
