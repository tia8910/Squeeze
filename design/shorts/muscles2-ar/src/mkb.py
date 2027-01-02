import sys; sys.path.insert(0,'design/coach'); sys.dont_write_bytecode=True
import numpy as np,cv2; from bodies import man; from concurrent.futures import ProcessPoolExecutor
O='/tmp/claude-0/s/643875464020/scratchpad/belly/b/'
def f(p):
    i=man(p); a=i[...,3:]; c=np.clip(i[...,:3]/np.maximum(a,1e-3),0,1); c=np.clip(c+.55*(c-cv2.GaussianBlur(c,(0,0),1.6)),0,1)
    cv2.imwrite(O+f'{p}.png',(np.dstack([c[...,::-1],a])*255+.5).astype(np.uint8))
if __name__=='__main__':
    with ProcessPoolExecutor(4) as x: list(x.map(f,range(10,37),chunksize=7))
