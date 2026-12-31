from kit import *
W=int(os.environ.get('W',648)); s=reset(W,W*16//9,spp=int(os.environ.get('SPP',12)),fog=(.02,.03,.06)); s.cycles.max_bounces=6
import mathutils
# iris: a dished ring of radial fibres. radius 1, pupil .36
n,R=1100,150; v=[];f=[];c=[];Z=mathutils.noise.noise
def h(r,a):
    q=(r-.36)/.64; x,y=math.cos(a),math.sin(a)
    fibre=0
    for k,(fr,am) in enumerate(((9,.5),(19,.5),(38,.45))): fibre+=am*abs(Z(Vector((x*fr,y*fr,q*(1.1+k)+k*9))))*2
    collar=math.exp(-((q-.27-.05*Z(Vector((x*3,y*3,1))))/.06)**2)
    crypt=max(0,Z(Vector((x*5,y*5,q*4+4)))-.18)*1.4
    return q,fibre,collar,crypt
for i in range(R+1):
    r=.36+.64*i/R
    for j in range(n):
        a=6.283185*j/n; q,fb,co,cr=h(r,a); z=-.10*(1-q)-.05+ (.050*fb+.035*co-.06*cr)*ss(q*9)*ss((1-q)*8)
        v.append((r*math.cos(a),z,r*math.sin(a))); c.append(min(1,max(0,.10+.62*fb+.30*co-.5*cr))*(1-.75*ss((q-.80)/.2))*ss(q*14+.25))
for i in range(R):
    for j in range(n): f.append((i*n+j,i*n+(j+1)%n,(i+1)*n+(j+1)%n,(i+1)*n+j))
m=D.materials.new('iris'); m.use_nodes=True; t=m.node_tree; P=t.nodes['Principled BSDF']; a=t.nodes.new('ShaderNodeAttribute'); a.attribute_name='c'; r=t.nodes.new('ShaderNodeValToRGB'); e=r.color_ramp.elements; e[0].color=(.012,.005,.003,1); e[1].color=(.95,.55,.20,1); x=e.new(.35); x.color=(.16,.055,.018,1); x=e.new(.65); x.color=(.48,.20,.06,1); t.links.new(a.outputs['Fac'],r.inputs[0]); t.links.new(r.outputs[0],P.inputs['Base Color']); P.inputs['Roughness'].default_value=.42
me=mesh('iris',v,[tuple(reversed(q)) for q in f],m); me.attributes.new('c','FLOAT','POINT').data.foreach_set('value',c); obj(me)
# white of the eye round it, with fine vessels, and lids closing in top and bottom
scl=mat('scl',(.86,.74,.70),(.80,.62,.58),rough=.18,sss=0,coat=1,bump=.05,nscale=2); 
V=[];F=[]; 
for i in range(60):
    q=.33+i/59*1.2; 
    for j in range(160): b=6.28318*j/160; V.append((3.02*math.sin(q)*math.cos(b),2.84-3.02*math.cos(q),3.02*math.sin(q)*math.sin(b)))
for i in range(59):
    for j in range(160): F.append((i*160+j,(i+1)*160+j,(i+1)*160+(j+1)%160,i*160+(j+1)%160))
obj(mesh('scl',V,F,scl))
skin=mat('skin',(.60,.33,.22),(.46,.22,.14),rough=.38,sss=0,coat=.25,bump=.45,nscale=7); lash=mat('lash',(.012,.008,.006),rough=.4,bump=0)
random.seed(3)
for sg in(1,-1):
    V=[];F=[]; A,Bn=90,40
    for i in range(A+1):
        x=-3.4+6.8*i/A; edge=sg*((1.02 if sg>0 else 1.10)*math.sqrt(max(.0,1-(x/3.3)**2))+.0)
        for j in range(Bn+1):
            q=j/Bn; z=edge+sg*(q*2.6); y=2.84-math.sqrt(max(.2,3.02**2-min(8.6,x*x+edge*edge)))-.16*math.sin(min(1,q*7)*1.57)-.25*q+.10*math.sin(q*9)*q; V.append((x,y,z))
    for i in range(A):
        for j in range(Bn):
            w=(i*(Bn+1)+j,(i+1)*(Bn+1)+j,(i+1)*(Bn+1)+j+1,i*(Bn+1)+j+1); F.append(w if sg>0 else tuple(reversed(w)))
    obj(mesh('lid',V,F,skin))
    for k in range(150 if sg>0 else 0):
        x=random.uniform(-2.7,2.7); e0=sg*(1.02 if sg>0 else 1.10)*math.sqrt(1-(x/3.3)**2); y0=2.84-math.sqrt(3.02**2-min(8.6,x*x+e0*e0))-.15; Ln=random.uniform(.8,1.25)*(1 if sg>0 else .5); p0=Vector((x,y0,e0+sg*.05)); p1=p0+Vector((x*.10,-Ln*.75,-sg*.10)); p2=p0+Vector((x*.24+random.uniform(-.1,.1),-Ln*.95,sg*Ln*1.05))
        path=lambda u,p0=p0,p1=p1,p2=p2:(1-u)**2*p0+2*u*(1-u)*p1+u*u*p2
        rr=lambda u,q:(.015*(1-u)**.6)+.002; rr.n=14; obj(tube(path,rr,lash,7))
# cornea: a clear dome that only adds highlights
co=D.materials.new('cornea'); co.use_nodes=True; t=co.node_tree; g=t.nodes.new('ShaderNodeBsdfGlossy'); g.inputs['Roughness'].default_value=.02; tr=t.nodes.new('ShaderNodeBsdfTransparent'); fr=t.nodes.new('ShaderNodeFresnel'); fr.inputs[0].default_value=1.38; mx=t.nodes.new('ShaderNodeMixShader'); t.links.new(fr.outputs[0],mx.inputs[0]); t.links.new(tr.outputs[0],mx.inputs[1]); t.links.new(g.outputs[0],mx.inputs[2]); t.links.new(mx.outputs[0],t.nodes['Material Output'].inputs[0])
V=[];F=[]
for i in range(41):
    q=i/40; 
    for j in range(120): b=6.28318*j/120; V.append((1.03*q*math.cos(b),-.50*math.sqrt(1-q*q*.98)+.03,1.03*q*math.sin(b)))
for i in range(40):
    for j in range(120): F.append((i*120+j,(i+1)*120+j,(i+1)*120+(j+1)%120,i*120+(j+1)%120))
dome=obj(mesh('co',V,F,co)); dome.visible_shadow=False
blk=D.materials.new('blk'); blk.use_nodes=True; blk.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value=(0,0,0,1); blk.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value=0
V=[(.42*math.cos(6.28318*j/90),y,.42*math.sin(6.28318*j/90)) for y in(-.02,9) for j in range(90)]; obj(mesh('well',V,[(j,(j+1)%90,90+(j+1)%90,90+j) for j in range(90)]+[tuple(range(0,90))],blk))
key=light((-2.6,-5.0,3.4),(.80,.90,1),420,1.3,(0,0,0)); light((3.6,-4.2,1.2),(1,.72,.5),240,1.0,(0,0,0)); light((0,-6,-4),(.2,.42,1),200,2,(0,0,0))

for o in bpy.context.scene.objects:
    if o.type=='LIGHT': o.data.shape='DISK'
C=cam((0,-9,0),(0,0,0),lens=40,f=2.2); C.data.clip_start=.01
def frame(i):   # 0..44 : from the whole eye to inside the pupil
    u=i/44; k=u**1.7; d=4.7*(1-k)+(-.25)*k
    look(C,(.5*(1-u)**2,-d,.16*(1-u)**2),(0,2.0*u+.0,0),roll=.35*ss(u)-.1,focus=max(.12,d+.02))
runx(frame,range(0,46,2),'E')
