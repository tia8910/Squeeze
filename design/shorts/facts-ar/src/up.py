import torch,cv2,numpy as np,time,sys
import torch.nn as nn
class SR(nn.Module):
    def __init__(s,nf=64,n=32,up=4):
        super().__init__(); b=[nn.Conv2d(3,nf,3,1,1),nn.PReLU(nf)]
        for _ in range(n): b+=[nn.Conv2d(nf,nf,3,1,1),nn.PReLU(nf)]
        b+=[nn.Conv2d(nf,3*up*up,3,1,1)]; s.body=nn.ModuleList(b); s.u=nn.PixelShuffle(up)
    def forward(s,x):
        o=x
        for l in s.body: o=l(o)
        return s.u(o)+nn.functional.interpolate(x,scale_factor=4,mode="nearest")
m=SR(); m.load_state_dict(torch.load("dl/g.pth",weights_only=True,map_location="cpu")["params"]); m.eval(); torch.set_num_threads(4)
R="/home/user/Squeeze/app/src/main/res/drawable-nodpi/demo_"
for n in sys.argv[1:]:
    t=time.time(); i=cv2.imread("src/"+n+".png"); x=torch.from_numpy(i[:,:,::-1].copy()).permute(2,0,1)[None].float()/255
    with torch.no_grad(): o=m(x)[0].permute(1,2,0).clamp(0,1).numpy()[:,:,::-1]*255
    o=cv2.resize(o,(1920,1920),interpolation=cv2.INTER_AREA); b=cv2.resize(i,(1920,1920),interpolation=cv2.INTER_CUBIC).astype(np.float32); o=o*.8+b*.2; cv2.imwrite(f"up/{n}.png",o.clip(0,255).astype(np.uint8)); print(n,round(time.time()-t,1),flush=True)
