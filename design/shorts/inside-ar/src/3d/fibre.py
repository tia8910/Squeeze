import os
from kit import *
random.seed(2); fog=(.006,.010,.045); W=int(os.environ.get('W',648)); s=reset(W,W*16//9,spp=int(os.environ.get('SPP',8)),fog=fog); s.cycles.max_bounces=4
def bands(m,freq,dark):
    t=m.node_tree; p=t.nodes['Principled BSDF']; tc=t.nodes.new('ShaderNodeTexCoord'); w=t.nodes.new('ShaderNodeTexWave'); w.bands_direction='X'; w.inputs['Scale'].default_value=freq; w.inputs['Distortion'].default_value=.9; w.inputs['Detail Scale'].default_value=1.5; t.links.new(tc.outputs['Object'],w.inputs[0])
    old=p.inputs['Base Color'].links[0].from_socket; mx=t.nodes.new('ShaderNodeMixRGB'); mx.blend_type='MULTIPLY'; mx.inputs[0].default_value=dark; t.links.new(old,mx.inputs[1]); r=t.nodes.new('ShaderNodeValToRGB'); r.color_ramp.elements[0].position=.25; r.color_ramp.elements[1].position=.6; r.color_ramp.elements[0].color=(.28,.1,.1,1); t.links.new(w.outputs['Fac'],r.inputs[0]); t.links.new(r.outputs[0],mx.inputs[2]); t.links.new(mx.outputs[0],p.inputs['Base Color'])
fib=mat('fib',(.86,.20,.16),(.62,.08,.08),rough=.3,sss=.0,scale=.25,coat=.65,bump=.12,nscale=2.5,fog=fog,near=7,far=20); bands(fib,1.7,.75)
hot=mat('hot',(.80,.16,.18),(.55,.07,.10),rough=.22,sss=.0,scale=.25,coat=.8,bump=.1,nscale=2.5,fog=fog,near=7,far=20); bands(hot,1.7,.75)
t=hot.node_tree; P=t.nodes['Principled BSDF']; tc=t.nodes.new('ShaderNodeTexCoord'); sx=t.nodes.new('ShaderNodeSeparateXYZ'); t.links.new(tc.outputs['Object'],sx.inputs[0]); a=t.nodes.new('ShaderNodeMath'); a.operation='ABSOLUTE'; t.links.new(sx.outputs['X'],a.inputs[0]); c=t.nodes.new('ShaderNodeMapRange'); c.interpolation_type='SMOOTHERSTEP'; c.inputs[1].default_value=0; c.inputs[2].default_value=1.5; c.inputs[3].default_value=0; c.inputs[4].default_value=0; fr=t.nodes.new('ShaderNodeMath'); fr.operation='SUBTRACT'; t.links.new(a.outputs[0],fr.inputs[0]); ab=t.nodes.new('ShaderNodeMath'); ab.operation='ABSOLUTE'; t.links.new(fr.outputs[0],ab.inputs[0]); t.links.new(ab.outputs[0],c.inputs[0]); P.inputs['Emission Color'].default_value=(0,.10,1,1); t.links.new(c.outputs[0],P.inputs['Emission Strength'])
# fibres lie side by side round the belly of the muscle, two layers deep
for lay,R,n0 in((0,6.0,0),(1,5.15,.5)):
    for i in range(-9,10):
        th=(i+n0)*.172; ph=i*1.7+lay; y=R-R*math.cos(th)+lay*.0+(6.0-R); z=R*math.sin(th)
        path=lambda u,y=y,z=z,ph=ph:Vector((-14+28*u,y+.10*math.sin(u*13+ph),z+.12*math.cos(u*10+ph)))
        def rad(u,q,ph=ph): return .53+.03*math.sin(u*17+ph)+.02*noise.noise(Vector((math.cos(q)*2+ph,math.sin(q)*2,u*20)))
        rad.n=420; o=obj(tube(path,rad,hot if (lay,i)==(0,0) else fib,32)); H=o if (lay,i)==(0,0) else H if 'H' in globals() else None
nerve=mat('nerve',(1,.90,.66),(.9,.66,.36),rough=.25,sss=.0,coat=.7,bump=.15,emit=(0,.14,1),estr=.35,fog=fog,near=7,far=20)
NT=nerve.node_tree; ge=NT.nodes.new('ShaderNodeNewGeometry'); vd=NT.nodes.new('ShaderNodeVectorMath'); vd.operation='DISTANCE'; NT.links.new(ge.outputs['Position'],vd.inputs[0]); nm=NT.nodes.new('ShaderNodeMapRange'); nm.interpolation_type='SMOOTHERSTEP'; nm.inputs[1].default_value=0; nm.inputs[2].default_value=1.5; nm.inputs[3].default_value=5; nm.inputs[4].default_value=.0; NT.links.new(vd.outputs['Value'],nm.inputs[0]); NT.links.new(nm.outputs[0],NT.nodes['Principled BSDF'].inputs['Emission Strength'])
hub=Vector((-.9,-1.9,1.7))
def limb(a,m,b,r0,r1,n=90):
    path=lambda u:(1-u)**2*a+2*u*(1-u)*m+u*u*b; r=lambda u,q:r0+(r1-r0)*u+.012*math.sin(u*40); r.n=n; obj(tube(path,r,nerve,18))
limb(Vector((-4.6,-3.6,7.5)),Vector((-2.6,-3.2,3.6)),hub,.24,.17,160)
glow=mat('glow',(.5,.75,1),(.3,.6,1),rough=.2,emit=(.02,.22,1),estr=9)
bl=ball(glow,3,.1,3)
for k in range(9):
    e=Vector((-1.5+k*.40,-.52-.0*k,.26*math.sin(k*2.2))); limb(hub+Vector((0,0,.03)),Vector(((hub.x+e.x)/2+.2*math.sin(k*3),-1.55,.9)),e,.10,.045,70); obj(bl,e,(k,k,k),.105)
light((3,-7,7),(1,.80,.66),900,3); light((-7,-4,-5),(.22,.42,1),1000,4); light((6,-3,-6),(1,.35,.3),420,3); PL=point((.1,-1.35,.25),(.12,.42,1),0,.25)
C=cam((1.9,-8.4,1.9),(0,0,.15),lens=36,f=.8,focus=8.2); N=72
S0,S1,S2=Vector((-4.6,-3.6,7.5)),Vector((-2.6,-3.2,3.6)),hub
ss=lambda x:max(0,min(1,x))**2*(3-2*max(0,min(1,x)))
def frame(i):
    f=i; u=ss(f/20)*1.0; pos=(1-u)**2*S0+2*u*(1-u)*S1+u*u*S2
    if f>20: pos=S2.lerp(Vector((0,-.6,0)),min(1,(f-20)/7))
    vd.inputs[1].default_value=pos; nm.inputs[3].default_value=2.4 if f<24 else 2.4*max(0,1-(f-24)/14)
    hit=max(0,min(1,(f-25)/3)); go=max(0,f-28); fr.inputs[1].default_value=go*.17; c.inputs[3].default_value=1.25*hit*math.exp(-go/34); c.inputs[2].default_value=1.1+.02*go
    glow.node_tree.nodes['Principled BSDF'].inputs['Emission Strength'].default_value=.2+7*hit*math.exp(-go/10)
    PL.data.energy=150*hit*math.exp(-go/13)
    k=ss((f-33)/16); H.scale=(1-.07*k,1+.13*k,1+.13*k)
    t=ss(f/N); C.location=(2.6-1.5*t,-9.0+1.9*t,2.6-1.1*t); q=(Vector((-.1,0,.45-.4*t))-C.location).to_track_quat('-Z','Y'); C.rotation_mode='QUATERNION'; C.rotation_quaternion=q@Quaternion((0,0,1),math.radians(17+10*t)); C.data.dof.focus_distance=(C.location-Vector((0,-.5,0))).length

def frame2(i):
    f=i; k=ss((f-14)/16)*(1-.0*f); nm.inputs[3].default_value=0; glow.node_tree.nodes['Principled BSDF'].inputs['Emission Strength'].default_value=.4+3*k
    fr.inputs[1].default_value=0; c.inputs[3].default_value=1.1*k; c.inputs[2].default_value=.6+9*k; PL.data.energy=120*k
    for o,(sx,ph) in ALL: q=ss((f-14-ph)/14); o.scale=(1-.10*q,1+.16*q,1+.16*q)
    t=ss(f/110); C.location=(-2.6+1.1*t,-7.6+1.5*t,-1.7+.7*t); q=(Vector((.2,0,-.1))-C.location).to_track_quat('-Z','Y'); C.rotation_mode='QUATERNION'; C.rotation_quaternion=q@Quaternion((0,0,1),math.radians(-62+8*t)); C.data.dof.focus_distance=(C.location-Vector((0,-.5,0))).length
ALL=[(o,(1,abs(o.data.vertices[0].co.z)*1.6)) for o in bpy.context.scene.objects if o.type=='MESH' and o.data.name.startswith('t') and len(o.data.vertices)>10000]
if os.environ.get('SQ'):
    for o in list(bpy.context.scene.objects):
        if o.type=='MESH' and o.data.materials[0] in (nerve,glow): o.hide_render=True
    runx(frame2,range(0,106,2),'S')
else: runx(frame,range(0,112,2),'P')
