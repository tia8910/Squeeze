import cv2,numpy as np,sys,time
import onnxruntime as ort
S="/tmp/claude-0/s/643875464020/scratchpad/"
se=ort.InferenceSession(S+"hero/m/isnet.onnx"); i=se.get_inputs()[0]; print(i.shape)
c=cv2.VideoCapture(S+"send/man_10_to_36.mp4"); N=12
for k in range(N+1):
    c.set(1,min(298,int(k*299/N))); ok,im=c.read(); h,w=im.shape[:2]
    x=cv2.resize(im,(1024,1024))[:,:,::-1].astype(np.float32)/255-.5
    o=se.run(None,{i.name:x.transpose(2,0,1)[None]})[0]; o=np.squeeze(o); o=o if o.ndim==2 else o[0]; o=(o-o.min())/(o.max()-o.min())
    a=np.clip((cv2.resize(o,(w,h),interpolation=cv2.INTER_CUBIC)-.12)/.76,0,1)
    # colour key sharpens the edge and takes the green spill out
    f=im.astype(np.float32); sp=np.maximum(0,f[:,:,1]-np.maximum(f[:,:,2],f[:,:,0]))
    f[:,:,1]-=sp; e=cv2.erode(a,np.ones((3,3)))
    cv2.imwrite(f"m/b{k:02d}.png",np.dstack([f,e*255]).clip(0,255).astype(np.uint8)); print(k,time.process_time())
