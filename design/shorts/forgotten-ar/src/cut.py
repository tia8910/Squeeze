import onnxruntime as ort,numpy as np,cv2,sys,time
so=ort.SessionOptions();so.intra_op_num_threads=3;so.enable_cpu_mem_arena=False
s=ort.InferenceSession('/tmp/claude-0/s/643875464020/scratchpad/BiRefNet-portrait-epoch_150.onnx',so,providers=['CPUExecutionProvider']); n=s.get_inputs()[0].name;m=np.array([.485,.456,.406]);sd=np.array([.229,.224,.225])
g=lambda z:cv2.blur(z,(13,13))
for a in sys.argv[1:]:
    t=time.time();i=cv2.imread(f"up/{a}.png");x=cv2.resize(i,(1024,1024),interpolation=cv2.INTER_AREA)[:,:,::-1]/255.
    o=s.run(None,{n:((x-m)/sd).transpose(2,0,1)[None].astype('float32')})[-1][0,0];o=1/(1+np.exp(-o)) if o.min()<-.01 or o.max()>1.01 else o
    p=cv2.resize(o,(1920,1920),interpolation=cv2.INTER_CUBIC).astype(np.float32); y=i.astype(np.float32).mean(2)/255
    A=(g(y*p)-g(y)*g(p))/(g(y*y)-g(y)**2+2e-3); k=np.clip(g(A)*y+g(g(p)-A*g(y)),0,1); k=np.clip((k-.12)/.80,0,1)
    f=i.astype(np.float32); core=(k>.97).astype(np.float32); w=cv2.GaussianBlur(core,(0,0),5)+1e-4; fg=cv2.GaussianBlur(f*core[...,None],(0,0),5)/w[...,None]; e=((k<.97)&(w>.02))[...,None]; f=np.where(e,fg*.75+f*.25,f)   # no sunset fringe
    cv2.imwrite(f"ct/{a}.png",np.dstack([f,k*255]).clip(0,255).astype(np.uint8)); print(a,round(time.time()-t,1),flush=True)
