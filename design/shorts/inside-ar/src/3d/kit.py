import bpy, math, random, sys
from mathutils import Vector, noise, Quaternion
D=bpy.data
def reset(w=540,h=960,spp=40,fog=(0.02,0.0,0.01),exposure=0.0):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s=bpy.context.scene; s.render.engine='CYCLES'; c=s.cycles
    c.device='CPU'; c.samples=spp; c.use_adaptive_sampling=True; c.adaptive_threshold=0.03
    c.use_denoising=True; c.denoiser='OPENIMAGEDENOISE'; c.max_bounces=6; c.diffuse_bounces=2; c.glossy_bounces=3; c.transmission_bounces=6; c.caustics_reflective=False; c.caustics_refractive=False; c.sample_clamp_indirect=4
    s.render.resolution_x=w; s.render.resolution_y=h; s.render.use_persistent_data=True; s.render.fps=30
    s.view_settings.view_transform='AgX'; s.view_settings.look='AgX - Punchy'; s.view_settings.exposure=exposure
    s.render.image_settings.file_format='PNG'
    wld=D.worlds.new('w'); s.world=wld; wld.use_nodes=True; b=wld.node_tree.nodes['Background']; b.inputs[0].default_value=(*fog,1); b.inputs[1].default_value=1
    return s
def link(o,coll=None): (coll or bpy.context.scene.collection).objects.link(o); return o
def mat(name,col,col2=None,rough=.35,sss=0.0,radius=(1,.25,.15),scale=.1,coat=.4,bump=.3,nscale=6,emit=None,estr=0,trans=0,ior=1.4,fog=None,near=4,far=22,vein=0):
    m=D.materials.new(name); m.use_nodes=True; t=m.node_tree; N=t.nodes; L=t.links; p=N['Principled BSDF']; I=p.inputs
    tc=N.new('ShaderNodeTexCoord'); n=N.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value=nscale; n.inputs['Detail'].default_value=5; n.inputs['Roughness'].default_value=.6; L.new(tc.outputs['Object'],n.inputs['Vector'])
    r=N.new('ShaderNodeValToRGB'); r.color_ramp.elements[0].position=.32; r.color_ramp.elements[1].position=.68; r.color_ramp.elements[0].color=(*(col2 or [x*.55 for x in col]),1); r.color_ramp.elements[1].color=(*col,1); L.new(n.outputs['Fac'],r.inputs[0]); L.new(r.outputs[0],I['Base Color'])
    b=N.new('ShaderNodeBump'); b.inputs['Strength'].default_value=bump; b.inputs['Distance'].default_value=.06; L.new(n.outputs['Fac'],b.inputs['Height']); L.new(b.outputs[0],I['Normal'])
    I['Roughness'].default_value=rough; I['Subsurface Weight'].default_value=sss; I['Subsurface Radius'].default_value=radius; I['Subsurface Scale'].default_value=scale; I['Coat Weight'].default_value=coat; I['Coat Roughness'].default_value=.12; I['IOR'].default_value=ior; I['Transmission Weight'].default_value=trans
    if emit: I['Emission Color'].default_value=(*emit,1); I['Emission Strength'].default_value=estr
    m['p']=1
    if fog:
        out=N['Material Output']; cd=N.new('ShaderNodeCameraData'); mr=N.new('ShaderNodeMapRange'); mr.inputs[1].default_value=near; mr.inputs[2].default_value=far; mr.interpolation_type='SMOOTHSTEP'; L.new(cd.outputs['View Distance'],mr.inputs[0])
        e=N.new('ShaderNodeEmission'); e.inputs[0].default_value=(*fog,1); mx=N.new('ShaderNodeMixShader'); L.new(mr.outputs[0],mx.inputs[0]); L.new(p.outputs[0],mx.inputs[1]); L.new(e.outputs[0],mx.inputs[2]); L.new(mx.outputs[0],out.inputs[0])
    return m
def mesh(name,v,f,m,smooth=True):
    me=D.meshes.new(name); me.from_pydata(v,[],f); me.materials.append(m)
    if smooth: me.polygons.foreach_set('use_smooth',[True]*len(f))
    me.update(); return me
def tube(path,rad,m,seg=24,name='t'):
    """path: function u in 0..1 -> Vector; rad: function (u, angle) -> radius"""
    n=rad.n if hasattr(rad,'n') else 120; v=[];f=[]
    up=Vector((0,0,1))
    for i in range(n+1):
        u=i/n; p=path(u); d=(path(min(1,u+.002))-path(max(0,u-.002))).normalized(); a=d.cross(up).normalized() if abs(d.dot(up))<.98 else d.cross(Vector((1,0,0))).normalized(); b=d.cross(a)
        for j in range(seg):
            th=2*math.pi*j/seg; r=rad(u,th); v.append(p+a*math.cos(th)*r+b*math.sin(th)*r)
    for i in range(n):
        for j in range(seg): f.append((i*seg+j,i*seg+(j+1)%seg,(i+1)*seg+(j+1)%seg,(i+1)*seg+j))
    return mesh(name,v,f,m)
def rbc(m,seg=40,rings=14):
    v=[(0,0,.0805*1.0)];f=[];prof=[]
    for i in range(1,rings+1):
        r=math.sin(i/rings*math.pi/2); prof.append((r,.5*math.sqrt(max(0,1-r*r))*(.207+2.003*r*r-1.123*r**4)))
    v=[(0,0,prof[0][1]*.97)]
    for r,z in prof: v+= [(r*math.cos(2*math.pi*j/seg),r*math.sin(2*math.pi*j/seg),z) for j in range(seg)]
    for r,z in reversed(prof[:-1]): v+= [(r*math.cos(2*math.pi*j/seg),r*math.sin(2*math.pi*j/seg),-z) for j in range(seg)]
    v.append((0,0,-prof[0][1]*.97)); R=2*rings-1
    f+=[(0,1+j,1+(j+1)%seg) for j in range(seg)]
    for i in range(R-1):
        a=1+i*seg; f+=[(a+j,a+seg+j,a+seg+(j+1)%seg,a+(j+1)%seg) for j in range(seg)]
    a=1+(R-1)*seg; f+=[(a+j,len(v)-1,a+(j+1)%seg) for j in range(seg)]
    return mesh('rbc',v,f,m)
def ball(m,sub=4,wob=.12,seed=0,fr=1.3):
    import bmesh; bm=bmesh.new(); bmesh.ops.create_icosphere(bm,subdivisions=sub,radius=1)
    o=Vector((seed*7.3,seed*3.1,seed*1.7))
    for x in bm.verts: x.co*=1+wob*noise.noise(x.co*fr+o)
    me=D.meshes.new('ball'); bm.to_mesh(me); bm.free(); me.materials.append(m); me.polygons.foreach_set('use_smooth',[True]*len(me.polygons)); return me
def obj(me,loc=(0,0,0),rot=(0,0,0),sc=1):
    o=D.objects.new(me.name,me); o.location=loc; o.rotation_euler=rot; o.scale=(sc,)*3 if not hasattr(sc,'__len__') else sc; return link(o)
def light(loc,col,power,size=2,target=(0,0,0)):
    l=D.lights.new('l','AREA'); l.energy=power; l.color=col; l.size=size; o=D.objects.new('l',l); o.location=loc; o.rotation_euler=(Vector(target)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); o.visible_camera=False; return link(o)
def point(loc,col,power,size=.2):
    l=D.lights.new('p','POINT'); l.energy=power; l.color=col; l.shadow_soft_size=size; o=D.objects.new('p',l); o.location=loc; return link(o)
def cam(loc,target,lens=28,f=1.2,focus=None):
    c=D.cameras.new('c'); c.lens=lens; c.sensor_fit='VERTICAL'; c.sensor_height=36; c.dof.use_dof=True; c.dof.aperture_fstop=f; o=D.objects.new('c',c); o.location=loc; o.rotation_euler=(Vector(target)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); c.dof.focus_distance=focus or (Vector(target)-Vector(loc)).length; link(o); bpy.context.scene.camera=o; return o
def shot(path): s=bpy.context.scene; s.render.filepath=path; bpy.ops.render.render(write_still=True)
def run(frame,n,out):
    import os,time
    only=[int(x) for x in sys.argv[sys.argv.index('--')+1:]] or range(n)
    for i in only:
        p=f'{os.path.dirname(os.path.abspath(__file__))}/{out}/{i:04d}.png'
        if os.path.exists(p): continue
        a=time.time(); frame(i); shot(p); print('F',i,round(time.time()-a,1),flush=True)
import os,time
def runx(frame,frames,out):
    """frames: numbers at 30 a second; two processes can share a folder (a .lock marks a frame taken)"""
    d=os.path.dirname(os.path.abspath(__file__)); a=sys.argv[sys.argv.index('--')+1:]
    only=[int(x) for x in a if x.isdigit()] or list(frames)
    for i in only:
        p=f'{d}/{out}/{i:04d}.png'
        if os.path.exists(p): continue
        z=time.time(); frame(i); shot(p); print('F',out,i,round(time.time()-z,1),flush=True)
def nodes(m): return m.node_tree.nodes,m.node_tree.links
def M(t,op,a,b=None,c=None):
    n=t.nodes.new('ShaderNodeMath'); n.operation=op
    for k,v in enumerate((a,b,c)):
        if v is None: continue
        if isinstance(v,(int,float)): n.inputs[k].default_value=v
        else: t.links.new(v,n.inputs[k])
    return n.outputs[0]
ss=lambda x:max(0,min(1,x))**2*(3-2*max(0,min(1,x)))
def look(C,loc,target,roll=0,focus=None):
    C.location=loc; q=(Vector(target)-Vector(loc)).to_track_quat('-Z','Y'); C.rotation_mode='QUATERNION'; C.rotation_quaternion=q@Quaternion((0,0,1),roll)
    C.data.dof.focus_distance=focus or (Vector(target)-Vector(loc)).length
def tubes(items,m,seg=10,name='net'):
    """many tapered branches in one mesh. items: (points, radii, d0 list, group) ; writes attributes d and g"""
    v=[];f=[];dd=[];gg=[]
    for pts,rs,ds,g in items:
        b=len(v); n=len(pts); up=Vector((.31,.17,.93))
        for i,p in enumerate(pts):
            t=(pts[min(n-1,i+1)]-pts[max(0,i-1)]).normalized(); a=t.cross(up).normalized(); c=t.cross(a)
            for j in range(seg):
                th=6.28318*j/seg; v.append(p+(a*math.cos(th)+c*math.sin(th))*rs[i]); dd.append(ds[i]); gg.append(g)
        for i in range(n-1):
            for j in range(seg): f.append((b+i*seg+j,b+i*seg+(j+1)%seg,b+(i+1)*seg+(j+1)%seg,b+(i+1)*seg+j))
    me=mesh(name,v,f,m)
    for k,x in(('d',dd),('g',gg)): me.attributes.new(k,'FLOAT','POINT').data.foreach_set('value',x)
    return me
