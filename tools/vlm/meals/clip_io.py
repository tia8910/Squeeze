"""Text and image embeddings, with the very image model the phone runs. See README.md for the files it needs."""
import gzip,json,html,numpy as np,onnxruntime as ort,regex as re,ftfy,os
from PIL import Image
SO=ort.SessionOptions(); SO.intra_op_num_threads=4
C=os.path.expanduser('~/.cache/squeeze/')
ROOT=os.path.abspath(os.path.dirname(os.path.abspath(__file__))+'/../../..')
class Tok:
    def __init__(s):
        bs=list(range(33,127))+list(range(161,173))+list(range(174,256)); cs=bs[:]; n=0
        for b in range(256):
            if b not in bs: bs.append(b); cs.append(256+n); n+=1
        s.be=dict(zip(bs,map(chr,cs)))
        m=gzip.open(C+'bpe_simple_vocab_16e6.txt.gz').read().decode().split('\n')[1:49152-256-2+1]
        m=[tuple(x.split()) for x in m]; v=list(map(chr,cs)); v+= [x+'</w>' for x in v]; v+=[''.join(x) for x in m]+['<s>','</s>']
        s.enc={x:i for i,x in enumerate(v)}; s.rank={x:i for i,x in enumerate(m)}
        s.pat=re.compile(r"'s|'t|'re|'ve|'m|'ll|'d|[\p{L}]+|[\p{N}]|[^\s\p{L}\p{N}]+",re.I)
    def bpe(s,t):
        w=tuple(t[:-1])+(t[-1]+'</w>',)
        while len(w)>1:
            p=min(zip(w,w[1:]),key=lambda q:s.rank.get(q,1e9))
            if p not in s.rank: break
            o=[];i=0
            while i<len(w):
                if i<len(w)-1 and (w[i],w[i+1])==p: o.append(w[i]+w[i+1]); i+=2
                else: o.append(w[i]); i+=1
            w=tuple(o)
        return w
    def __call__(s,ts):
        out=np.zeros((len(ts),77),np.int32)
        for r,t in enumerate(ts):
            t=re.sub(r'\s+',' ',html.unescape(ftfy.fix_text(t))).strip().lower()
            ids=[s.enc[x] for k in re.findall(s.pat,t) for x in s.bpe(''.join(s.be[b] for b in k.encode()))]
            ids=[len(s.enc)-2]+ids[:75]+[len(s.enc)-1]; out[r,:len(ids)]=ids
        return out
_t=None
def text(ts):
    global _t
    if _t is None: _t=ort.InferenceSession(C+'clip_vitb32_laion_textual.onnx',sess_options=SO)
    tk=Tok(); o=[]
    for i in range(0,len(ts),64):
        ids=tk(ts[i:i+64]); o.append(_t.run(None,{'input_ids':ids,'attention_mask':(ids!=0).astype(np.int32)})[0])
    o=np.concatenate(o); return o/np.linalg.norm(o,axis=1,keepdims=True)
M=np.array([.48145466,.4578275,.40821073],np.float32);D=np.array([.26862954,.26130258,.27577711],np.float32)
def prep(im):
    im=im.convert('RGB'); k=224/max(im.size); w,h=max(1,int(im.width*k)),max(1,int(im.height*k))
    q=Image.new('RGB',(224,224)); q.paste(im.resize((w,h),Image.BOX if k<.5 else Image.BILINEAR),((224-w)//2,(224-h)//2))
    return ((np.asarray(q,np.float32)/255-M)/D).transpose(2,0,1)
_v=None
def image(ims):
    global _v
    if _v is None: _v=ort.InferenceSession(ROOT+'/app/src/main/assets/clip_vitb32_laion_q4.onnx',sess_options=SO)
    n=_v.get_inputs()[0].name; o=[]
    for i in range(0,len(ims),32): o.append(_v.run(None,{n:np.stack([prep(x) for x in ims[i:i+32]])})[0])
    o=np.concatenate(o); return o/np.linalg.norm(o,axis=1,keepdims=True)
