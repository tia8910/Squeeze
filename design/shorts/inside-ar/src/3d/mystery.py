from kit import *
W=int(os.environ.get('W',648)); random.seed(5); fog=(.012,.003,.016); s=reset(W,W*16//9,spp=int(os.environ.get('SPP',8)),fog=fog); s.cycles.max_bounces=4
fib=mat('fib',(.62,.09,.10),(.34,.03,.05),rough=.3,sss=0,coat=.7,bump=.12,nscale=2.5,fog=fog,near=5,far=17)
t=fib.node_tree; P=t.nodes['Principled BSDF']; L=t.links; tc=t.nodes.new('ShaderNodeTexCoord'); w=t.nodes.new('ShaderNodeTexWave'); w.bands_direction='Y'; w.inputs['Scale'].default_value=1.5; w.inputs['Distortion'].default_value=.8; L.new(tc.outputs['Object'],w.inputs[0])
old=P.inputs['Base Color'].links[0].from_socket; mx=t.nodes.new('ShaderNodeMixRGB'); mx.blend_type='MULTIPLY'; mx.inputs[0].default_value=.8; L.new(old,mx.inputs[1]); r=t.nodes.new('ShaderNodeValToRGB'); r.color_ramp.elements[0].position=.25; r.color_ramp.elements[1].position=.6; r.color_ramp.elements[0].color=(.25,.09,.12,1); L.new(w.outputs['Fac'],r.inputs[0]); L.new(r.outputs[0],mx.inputs[2]); L.new(mx.outputs[0],P.inputs['Base Color'])
# a tunnel of strands with gaps that light can leak through
for lay,(R,n) in enumerate(((2.5,15),(3.5,20),(4.6,26))):
    for i in range(n):
        a=6.28318*(i+.5*lay)/n+random.uniform(-.05,.05); ph=random.random()*9; rr=random.uniform(.30,.44)*(1+.12*lay)
        path=lambda u,a=a,R=R,ph=ph:Vector((math.cos(a+.5*u)*(R+.22*math.sin(u*9+ph)),-4+22*u,math.sin(a+.5*u)*(R+.22*math.cos(u*8+ph))*1.15))
        def rad(u,q,rr=rr,ph=ph): return rr*(1+.10*math.sin(u*21+ph)+.05*noise.noise(Vector((math.cos(q)*2+ph,math.sin(q)*2,u*22))))
        rad.n=200; obj(tube(path,rad,fib,18))
thr=mat('thr',(.75,.62,.85),(.5,.4,.7),rough=.3,coat=.4,bump=.1,emit=(.05,.15,1),estr=.12,fog=fog,near=5,far=17); ropes=[]
for g in range(7):
    a=random.random()*6.28; b=a+random.uniform(1.6,3.6); y=random.uniform(1,14); y2=y+random.uniform(-3,3); p0=Vector((2.5*math.cos(a),y,2.8*math.sin(a))); p1=Vector((2.5*math.cos(b),y2,2.8*math.sin(b))); m1=(p0+p1)/2*.55+Vector((0,(y+y2)/4,0)); 
    path=lambda u,p0=p0,p1=p1,m1=m1:(1-u)**2*p0+2*u*(1-u)*m1+u*u*p1
    r=lambda u,q:.028+.10*(abs(u-.5)*2)**8; r.n=50; obj(tube(path,r,thr,10))
# the visitor: a soft shell with something bright and grainy turning inside it
sh=mat('shell',(.35,.45,1),(.2,.2,.8),rough=.12,coat=1,bump=.06,nscale=2,trans=.92,ior=1.10); sh.node_tree.nodes['Principled BSDF'].inputs['Coat Weight'].default_value=.6; 
core=mat('core',(.05,.2,1),(.0,.02,.3),rough=.4,bump=.5,nscale=3); q=core.node_tree; n=q.nodes.new('ShaderNodeTexVoronoi'); n.inputs['Scale'].default_value=3.2; tc=q.nodes.new('ShaderNodeTexCoord'); q.links.new(tc.outputs['Object'],n.inputs['Vector'])
EV=q.nodes.new('ShaderNodeValue'); q.links.new(M(q,'MULTIPLY',M(q,'POWER',M(q,'SUBTRACT',1.05,n.outputs['Distance']),5),EV.outputs[0]),q.nodes['Principled BSDF'].inputs['Emission Strength']); q.nodes['Principled BSDF'].inputs['Emission Color'].default_value=(.02,.20,1,1)
V=obj(ball(sh,5,.16,2,1.2)); K=obj(ball(core,5,.20,7,1.6))
# feet: ropes it pulls itself along
PLt=point((0,0,0),(.10,.30,1),0,.35); lead=point((0,0,0),(1,.55,.45),70,.6); w1=point((1.3,3.2,1.5),(1,.42,.34),300,.7); w2=point((-1.4,7.5,-1.4),(1,.30,.40),420,.7); w3=point((1.2,13,1.2),(.45,.30,1),700,.8)
C=cam((0,-3,0),(0,1,0),lens=24,f=1.1); C.data.clip_end=60
def vis(u):   # where the visitor is. 0 = 45.0 s in the film
    if u<2.3:                                         # slips by behind the strands
        k=(u-.55)/1.6; return Vector((-6.0+11.5*k,7.6-1.0*k,1.0-1.6*k)),1.0
    if u<5.2:                                         # a glow far down the tunnel
        k=ss((u-2.3)/2.9); return Vector((2.9-2.2*k,14.5-3.6*k,1.6-1.2*k)),1.0
    k=(u-5.2)/6.2; step=k*7+.12*math.sin(k*44)        # crawls to us in pulls
    return Vector((.7*math.cos(k*3.2),10.9-1.72*step,.4*math.cos(k*4.3)-.15)),1.0
def frame(i):
    u=i/30; p,a=vis(u); wob=math.sin(u*7.1); st=1+.16*math.sin(u*7.1)*ss((u-5)/1)
    V.location=p; V.scale=(.92/st**.5,1.16*st,.92/st**.5); V.rotation_euler=(.25*wob,.3*math.sin(u*2.3),.2*math.sin(u*3.1)); K.location=p; K.scale=(.62/st**.5,.80*st,.62/st**.5); K.rotation_euler=(u*.9,u*.7,u*.5)
    EV.outputs[0].default_value=7+2*math.sin(u*5); PLt.location=p+Vector((0,-1.25 if u>5 else -.2,.0)); PLt.data.energy=(2600 if u<2.3 else 1500)*(.75+.25*math.sin(u*9)*math.sin(u*3.7))
    y=-3.2+.9*ss(1-u/1.2)*1.4-.25*u*.4; hx=.10*math.sin(u*1.7); tgt=Vector((p.x*.35,6,p.z*.35)) if u<2.3 else Vector((p.x*.6,p.y,p.z*.6))
    look(C,(hx,y,.12*math.sin(u*2.1)),tgt,roll=.12*math.sin(u*.6),focus=max(1.6,(p-Vector((0,y,0))).length-.6 if u>2.4 else 5.5)); lead.location=(.5,y+.9,1.1); dim=1-.55*ss((u-2.3)/1.6); lead.data.energy=150*dim; w1.data.energy=300*dim; w2.data.energy=420*dim*(1-.4*ss((u-5)/2)); w3.data.energy=700
runx(frame,range(0,348,2),'X')
