from kit import *
W=int(os.environ.get('W',648)); random.seed(11); fog=(.004,.012,.05); s=reset(W,W*16//9,spp=int(os.environ.get('SPP',8)),fog=fog); s.cycles.max_bounces=4; s.cycles.volume_bounces=0
nm=mat('n',(.50,.36,.62),(.22,.16,.40),rough=.34,sss=0,coat=.6,bump=.35,nscale=7,fog=fog,near=6,far=24)
t=nm.node_tree; P=t.nodes['Principled BSDF']
d=t.nodes.new('ShaderNodeAttribute'); d.attribute_name='d'; g=t.nodes.new('ShaderNodeAttribute'); g.attribute_name='g'
T=t.nodes.new('ShaderNodeValue'); FO=t.nodes.new('ShaderNodeValue'); T=(T); tv,fv=T.outputs[0],FO.outputs[0]
D_,G_=d.outputs['Fac'],g.outputs['Fac']
# scattered: every cell has its own slow clock. focused: one wave after another down the chain (g<0)
ph=M(t,'FRACT',M(t,'SUBTRACT',M(t,'ADD',M(t,'MULTIPLY',tv,.42),G_),M(t,'MULTIPLY',D_,.22)))
w=M(t,'MULTIPLY',M(t,'MULTIPLY',M(t,'POWER',M(t,'SUBTRACT',1,ph),12),2.6),M(t,'MINIMUM',1,M(t,'MULTIPLY',ph,14)))
pf=M(t,'FRACT',M(t,'SUBTRACT',M(t,'MULTIPLY',tv,1.5),M(t,'MULTIPLY',D_,.16)))
fw=M(t,'ADD',M(t,'MULTIPLY',M(t,'MULTIPLY',M(t,'POWER',M(t,'SUBTRACT',1,pf),6),4.6),M(t,'MINIMUM',1,M(t,'MULTIPLY',pf,9))),.10)
onp=M(t,'LESS_THAN',G_,0); off=M(t,'SUBTRACT',1,onp)
e=M(t,'ADD',M(t,'MULTIPLY',M(t,'MULTIPLY',fw,onp),fv),M(t,'MULTIPLY',w,M(t,'SUBTRACT',1,M(t,'MULTIPLY',fv,.75))))
t.links.new(e,P.inputs['Emission Strength']); P.inputs['Emission Color'].default_value=(.0,.13,1,1)
items=[]
def walk(p,dirn,L,r0,r1,d0,g,n=26,wob=.5,tgt=None):
    pts=[p.copy()];ds=[d0];q=p.copy();v=dirn.normalized();o=Vector([random.random()*50 for _ in 'xyz']);st=L/n
    for i in range(n):
        k=noise.noise_vector(q*.55+o); v=(v+k*wob*.55).normalized()
        if tgt is not None: v=(v*(1-(i/n)**1.5)+(tgt-q).normalized()*(i/n)**1.5*1.4).normalized(); st=max(.02,(tgt-q).length/(n-i))
        q=q+v*st; pts.append(q.copy()); ds.append(ds[-1]+st)
    rs=[r0+(r1-r0)*(i/n)**.55+.10*r0*math.sin(i*1.9+o.x)*(i>1) for i in range(n+1)]
    items.append((pts,rs,ds,g)); return pts,rs,ds
def cell(c,R,g,d0=0,arms=8,L=3.4):
    for a in range(arms):
        z=1-2*(a+.5)/arms; th=a*2.4+random.random(); u=Vector((math.sqrt(1-z*z)*math.cos(th),math.sqrt(1-z*z)*math.sin(th),z))
        pts,rs,ds=walk(c+u*R*.55,u,L*random.uniform(.7,1.2),R*.42,.016,d0+.3,g)
        for k in(9,15,20):
            v=(pts[k+1]-pts[k]).normalized(); b=(v+Vector([random.gauss(0,.8) for _ in 'xyz'])).normalized()
            walk(pts[k],b,L*random.uniform(.25,.5),rs[k]*.75,.018,ds[k],g,n=12,wob=.8)
somas=[]
chain=[Vector((.9*math.sin(k*1.3),2+k*4.3,.8*math.cos(k*1.7)-.25)) for k in range(9)]
for k,c in enumerate(chain): cell(c,.46,-1,k*4.4,arms=7,L=2.6); somas.append((c,.50,-1,k*4.4))
for k in range(8):
    c,n=chain[k],chain[k+1]; walk(c,(n-c)+Vector((random.uniform(-1,1),0,random.uniform(-1,1))),4.4,.15,.10,k*4.4,-1,n=44,tgt=n)
tr=0
while len(somas)<44 and tr<4000:
    tr+=1; c=Vector((random.uniform(-6.5,6.5),random.uniform(0,34),random.uniform(-9,9)))
    if min((c-x[0]).length for x in somas)<2.5 or math.hypot(c.x,c.z)<1.9: continue
    G=random.random(); R=random.uniform(.32,.52); cell(c,R,G,0,arms=7); somas.append((c,R,G,0))
obj(tubes(items,nm))
for i,(c,R,G,d0) in enumerate(somas):
    b=ball(nm,4,.22,i,1.4); n=len(b.vertices); b.attributes.new('d','FLOAT','POINT').data.foreach_set('value',[d0]*n); b.attributes.new('g','FLOAT','POINT').data.foreach_set('value',[G]*n); obj(b,c,(i,i,i),R*1.12)
key=light((5,-2,7),(.72,.72,1),1500,4,(0,6,0)); rim=light((-6,16,5),(1,.35,.55),2300,5,(0,8,0)); r2=light((6,26,-6),(.25,.5,1),1800,5,(0,16,0)); 
fill=point((0,0,0),(.55,.65,1),45,.8); C=cam((0,-4,0),(0,1,0),lens=26,f=1.1); C.data.clip_end=60
def frame(i):   # 0 = 7.4 s in the film, focus begins at 162 (12.8 s)
    u=i/30; T.outputs[0].default_value=u; f=ss((i-156)/16); FO.outputs[0].default_value=f
    y=-3.6+u*1.25+max(0,u-5.3)**2*.55; loc=Vector((1.7*math.cos(u*.32),y,1.5*math.sin(u*.32+.4)))
    look(C,loc,(.3*math.sin(u*.5),y+6.5,-.1),roll=.25*math.sin(u*.3),focus=5.2); fill.location=loc+Vector((.6,.4,.9)); key.location=(5,y+2,7); fill.data.energy=45
runx(frame,range(0,256,2),'N')
