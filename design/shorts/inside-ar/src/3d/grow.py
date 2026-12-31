from kit import *
W=int(os.environ.get('W',648)); fog=(.006,.014,.05); s=reset(W,W*16//9,spp=int(os.environ.get('SPP',8)),fog=fog); s.cycles.max_bounces=4
def musc(name,hot):
    m=mat(name,(.80,.15,.12),(.50,.05,.05),rough=.28,sss=.12,scale=.12,coat=.8,bump=.15,nscale=3)
    t=m.node_tree; L=t.links; P=t.nodes['Principled BSDF']; a=t.nodes.new('ShaderNodeAttribute'); a.attribute_name='k'   # 0 tendon .. 1 belly
    st=t.nodes.new('ShaderNodeAttribute'); st.attribute_name='g'
    old=P.inputs['Base Color'].links[0].from_socket; mx=t.nodes.new('ShaderNodeMixRGB'); L.new(a.outputs['Fac'],mx.inputs[0]); mx.inputs[1].default_value=(.90,.80,.66,1); L.new(old,mx.inputs[2])
    m2=t.nodes.new('ShaderNodeMixRGB'); m2.blend_type='MULTIPLY'; m2.inputs[2].default_value=(.45,.22,.22,1); L.new(st.outputs['Fac'],m2.inputs[0]); L.new(mx.outputs[0],m2.inputs[1]); L.new(m2.outputs[0],P.inputs['Base Color'])
    E=t.nodes.new('ShaderNodeValue'); tc=t.nodes.new('ShaderNodeTexCoord'); sx=t.nodes.new('ShaderNodeSeparateXYZ'); L.new(tc.outputs['Object'],sx.inputs[0])
    ph=M(t,'FRACT',M(t,'ADD',M(t,'MULTIPLY',sx.outputs['Z'],.28),E.outputs[0])); e=M(t,'MULTIPLY',M(t,'MULTIPLY',M(t,'POWER',ph,7),M(t,'MINIMUM',1,M(t,'MULTIPLY',M(t,'SUBTRACT',1,ph),4))),hot); L.new(M(t,'MULTIPLY',e,a.outputs['Fac']),P.inputs['Emission Strength']); P.inputs['Emission Color'].default_value=(0,.13,1,1)
    return m,E
def body(m,seed):
    random.seed(seed); H=6.0; V=[];F=[];K=[];G=[]; seg=16; n=150; c=[]
    for i in range(-5,6):
        for j in range(-6,7):
            x=(i+(j%2)*.5)*.30; y=j*.26
            if math.hypot(x,y)<=.98: c.append((x+random.uniform(-.03,.03),y+random.uniform(-.03,.03)))
    for x,y in c:
        b0=len(V); ph=random.random()*9; head=1 if x>.02 else -1; rr=random.uniform(.175,.215); P=[]
        for i in range(n+1):
            u=i/n; s0=max(0,min(1,(u-.10)/.80)); b=(math.sin(math.pi*s0**.90))**1.55 if 0<s0<1 else 0
            R=.15+.93*b; tw=.75*(u-.5); ca,sa=math.cos(tw),math.sin(tw); X,Y=(x*ca-y*sa),(x*sa+y*ca)
            sp=head*.40*ss((u-.60)/.34)                                  # two heads part toward the top
            P.append((Vector((X*R*(1-.35*ss((u-.62)/.3))+sp+.10*math.sin(u*3.1),Y*R*.90+.05*math.sin(u*7+ph)*b,(u-.5)*H)),R*rr*(1+.10*math.sin(u*15+ph)*b)+.012,b))
        for i,(p,r,b) in enumerate(P):
            for j in range(seg):
                th=6.28318*j/seg; V.append(p+Vector((math.cos(th)*r,math.sin(th)*r,0))); K.append(ss((b-.04)/.34+.25*noise.noise(Vector((x*5,y*5,i*.08+seed))))); G.append(.30*(.5+.5*math.sin(th*4+i*.02+ph))*b)
        for i in range(n):
            for j in range(seg): F.append((b0+i*seg+j,b0+i*seg+(j+1)%seg,b0+(i+1)*seg+(j+1)%seg,b0+(i+1)*seg+j))
    me=mesh('m',V,F,m)
    for a,x in(('k',K),('g',G)): me.attributes.new(a,'FLOAT','POINT').data.foreach_set('value',x)
    return me
ma,Ea=musc('a',.0); mb,Eb=musc('b',3.4)
A=obj(body(ma,1),(-1.24,0,.45)); B=obj(body(mb,5),(1.12,0,.45))
steel=mat('steel',(.16,.19,.25),(.10,.12,.17),rough=.24,coat=.3,bump=.03); steel.node_tree.nodes['Principled BSDF'].inputs['Metallic'].default_value=1
glow=mat('glow',(.05,.2,1),rough=.3,emit=(0,.16,1),estr=5)
def disc(z0,z1,r,m,x,seg=96,bev=.05):
    v=[];f=[];pr=[(0,z0),(r,z0),(r,z1-bev),(r-bev,z1),(0,z1)]
    for a,z in pr: v+=[(a*math.cos(6.28318*j/seg),a*math.sin(6.28318*j/seg),z) for j in range(seg)]
    for i in range(4):
        for j in range(seg): f.append((i*seg+j,i*seg+(j+1)%seg,(i+1)*seg+(j+1)%seg,(i+1)*seg+j))
    return obj(mesh('d',v,f,m,False),(x,0,0))
for x in(-1.24,1.24):
    disc(-2.95,-2.40,.98,steel,x); disc(-2.72,-2.66,1.0,glow if x>0 else steel,x)
fl=mesh('floor',[(-30,-20,-2.95),(30,-20,-2.95),(30,30,-2.95),(-30,30,-2.95)],[(0,1,2,3)],mat('floor',(.012,.02,.05),rough=.42,coat=.15,bump=.05,nscale=1.2,fog=fog,near=11,far=24),False); obj(fl)
light((-4.5,-5,5),(1,.86,.76),560,2.5); light((5,-4,3),(.45,.62,1),420,2.5); light((-3,5,3),(.2,.42,1),900,3); light((4,5,4),(1,.4,.42),700,3)
C=cam((0,-12,0),(0,0,0),lens=34,f=2.8)
def frame(i):   # 0 = 19.2 s
    u=i/30; g=ss((u-1.2)/5.6); h=ss((u-3.6)/3.3); beat=.5+.5*math.sin(u*2.6)
    a=.86*(1+.075*g)+.006*beat; b=.86*(1+.26*h)+.02*beat*h
    A.scale=(a,a,1); B.scale=(b,b,1); A.rotation_euler=(0,0,-.5+u*.13); B.rotation_euler=(0,0,.4+u*.13); Eb.outputs[0].default_value=u*.62
    look(C,(1.5*math.sin(u*.22-.9),-11.8+u*.12,.9-u*.06),(0,0,-.05),focus=11.2)
runx(frame,range(0,300,2),'M')
