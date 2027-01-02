# the music, played from nothing: a sneaky tuba for the boss, a funk beat when things move
import json,numpy as np
SR=48000; rg=np.random.default_rng(4); T=lambda d:np.arange(int(d*SR))/SR
L={x['id']:x for x in json.load(open('tl.json'))}; s=lambda k:L[k]['start']; e=lambda k:L[k]['end']
N=int((e('f2')+2.6)*SR); mu=np.zeros(N,np.float32); hz=lambda m:440*2**((m-69)/12)
def lay(p,t,db):
    a=max(0,int(t*SR)); p=p/max(1e-3,np.abs(p).max()); z=min(N,a+len(p))
    if z>a: mu[a:z]+=p[:z-a]*10**(db/20)
def bass(f,d): t=T(d); x=sum(np.sin(2*np.pi*f*k*t)/k for k in(1,2,3,4)); return np.tanh(x*1.3)*np.minimum(1,t/.01)*np.minimum(1,(d-t)/.05)
def pluck(m,d=.32): t=T(d); return (np.sin(2*np.pi*hz(m)*t)+.5*np.sin(4*np.pi*hz(m)*t)+.25*np.sin(6*np.pi*hz(m)*t))*np.exp(-t*11)
t=T(.42); K=np.sin(2*np.pi*np.cumsum(46+110*np.exp(-t*34))/SR)*np.exp(-t*8.5); t=T(.06); H=np.diff(rg.standard_normal(len(t)),prepend=0)*np.exp(-t*70); t=T(.2); C=rg.standard_normal(len(t))*np.exp(-t*26)
def funk(a,b,lv,roots=(33,33,36,31)):
    k=0; st=.136
    while a+k*st<b-.02:
        t=a+k*st; i=k%16; r=roots[(k//16)%4]
        if i in(0,6,8,14): lay(K,t,-6)
        if i%8==4: lay(C,t,-15)
        if i%2==0 or lv>1: lay(H,t,-24)
        if i in(0,3,6,8,11,14): lay(bass(hz(r+(0,0,12,0,7,10)[(0,3,6,8,11,14).index(i)]),.13),t,-12)
        if lv and i in(2,5,7,10,13): lay(pluck(r+36+(0,3,7,10,12)[(2,5,7,10,13).index(i)]),t,-19)
        k+=1
def tuba(a,b):
    for k in range(int((b-a)/.34)):
        q=T(.26); lay(bass(hz((33,40,36,40)[k%4]),.26)*np.exp(-q*5),a+k*.34,-8)
        if k%2: lay(pluck((69,72,70,67)[k//2%4],.16),a+k*.34,-19)
        else: lay(H,a+k*.34+.17,-27)
c=lambda k:s(k)-.1
tuba(.3,c('b1')); funk(c('b1'),c('c2'),1); tuba(c('c2'),c('d2')); funk(c('d2'),c('d3'),1); tuba(c('d3'),c('g2')); funk(c('g2'),s('g3')-.3,2)
tuba(s('g3'),L['g5']['w'][0][0]+.6); funk(s('g6'),s('g9')-.25,1); tuba(c('d4k'),e('d5')+.2); funk(c('d6'),c('d7'),1,(33,36,40,38)); funk(c('d7'),e('d7')+.05,2,(33,36,40,38))
funk(c('e1'),s('f1')-.3,2,(36,41,43,41))
mu.tofile('mus.f32'); print(len(mu)/SR,np.abs(mu).max(),np.sqrt((mu**2).mean()))
