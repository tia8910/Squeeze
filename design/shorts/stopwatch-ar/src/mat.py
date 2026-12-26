import cv2,numpy as np,onnxruntime as ort,glob,time
S="/tmp/claude-0/s/643875464020/scratchpad/"
so=ort.SessionOptions(); so.intra_op_num_threads=3
se=ort.InferenceSession(S+"hero/m/isnet.onnx",so); n=se.get_inputs()[0].name; t=time.time()
for f in sorted(glob.glob("pl/*.jpg")):
    im=cv2.imread(f); h,w=im.shape[:2]; x=cv2.resize(im,(1024,1024))[:,:,::-1].astype(np.float32)/255-.5
    o=np.squeeze(se.run(None,{n:x.transpose(2,0,1)[None]})[0]); o=o if o.ndim==2 else o[0]; o=(o-o.min())/(o.max()-o.min()+1e-6)
    cv2.imwrite(f.replace("pl/","mt/").replace("jpg","png"),(cv2.resize(o,(w,h),interpolation=cv2.INTER_CUBIC).clip(0,1)*255).astype(np.uint8))
print("done",time.time()-t)
