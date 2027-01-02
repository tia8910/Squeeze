const J=f=>fetch(f).then(r=>r.json()),I=async f=>{const i=new Image;i.src=f;await i.decode();return i};
const lip=await J('lip.json'),tl=await J('tl.json'),[gym,logo]=await Promise.all(['gym.jpg','logo-dark.png'].map(I));
const TL={};tl.forEach(x=>TL[x.id]=x);const S0=k=>TL[k].start,E0=k=>TL[k].end,W0=(k,i)=>TL[k].w[i][0];
await Promise.all([document.fonts.load('700 50px R','سبت'),document.fonts.load('700 50px O')]);
const DUR=E0('f2')+2.6,c=document.getElementById('c'),g=c.getContext('2d');
const cl=(x,a=0,b=1)=>Math.min(b,Math.max(a,x)),mix=(a,b,k)=>a+(b-a)*k,sm=k=>{k=cl(k);return k*k*(3-2*k)},back=k=>{k=cl(k);const s=1.9;return 1+(s+1)*(k-1)**3+s*(k-1)**2},ramp=(t,a,d)=>cl((t-a)/d);
const sp=(t,a,f=9,d=6)=>t<a?0:Math.sin((t-a)*f*2)*Math.exp(-(t-a)*d);
// the coach's body at any body fat, bent by soft pushes, on the GPU
const W=document.createElement('canvas');W.width=1080;W.height=1920;const G=W.getContext('webgl',{premultipliedAlpha:true,preserveDrawingBuffer:true,alpha:true});
const sh=(t,s)=>{const x=G.createShader(t);G.shaderSource(x,s);G.compileShader(x);if(!G.getShaderParameter(x,G.COMPILE_STATUS))throw Error(G.getShaderInfoLog(x));return x};
const P=G.createProgram();G.attachShader(P,sh(G.VERTEX_SHADER,'attribute vec2 a;varying vec2 v;void main(){v=vec2(a.x*.5+.5,.5-a.y*.5);gl_Position=vec4(a,0.,1.);}'));
G.attachShader(P,sh(G.FRAGMENT_SHADER,`precision highp float;varying vec2 v;uniform sampler2D s,s2;uniform float mk,cr;uniform vec3 cam;uniform vec4 A[6];uniform vec2 B[6];
void main(){vec2 p=(v*vec2(1080.,1920.)-vec2(540.,960.))/cam.z+cam.xy;
if(cr>0.){float u=max(0.,1230.-p.y);p.y=1230.-(1230.-p.y)*(u>0.?1.+cr:1.);float u2=max(0.,1230.-p.y)/1230.;p.x=545.+(p.x-545.)/(1.+cr*.75*u2);}
vec2 q=p;float sh=0.;for(int i=0;i<6;i++){vec2 d=(p-A[i].xy)/max(A[i].z,1.);float w=max(0.,1.-dot(d,d));w*=w;q-=w*B[i];q-=(p-A[i].xy)*A[i].w*w;sh+=A[i].w*w*dot(d,vec2(-.5,-.8));}
if(q.x<0.||q.y<0.||q.x>1080.||q.y>1920.){gl_FragColor=vec4(0.);return;}vec2 uv=q/vec2(1080.,1920.);vec4 k=mix(texture2D(s,uv),texture2D(s2,uv),mk);gl_FragColor=vec4(k.rgb*(1.+sh*.9),k.a);}`));
G.bindAttribLocation(P,0,'a');G.linkProgram(P);G.useProgram(P);G.bindBuffer(G.ARRAY_BUFFER,G.createBuffer());G.bufferData(G.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),G.STATIC_DRAW);G.enableVertexAttribArray(0);G.vertexAttribPointer(0,2,G.FLOAT,false,0,0);
const U=n=>G.getUniformLocation(P,n);G.uniform1i(U('s'),0);G.uniform1i(U('s2'),1);G.pixelStorei(G.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);
const TX=[];for(let p=10;p<=36;p++){const i=await I(`b/${p}.png`),t=G.createTexture();G.bindTexture(G.TEXTURE_2D,t);G.texImage2D(G.TEXTURE_2D,0,G.RGBA,G.RGBA,G.UNSIGNED_BYTE,i);for(const[a,b]of[[G.TEXTURE_MIN_FILTER,G.LINEAR],[G.TEXTURE_MAG_FILTER,G.LINEAR],[G.TEXTURE_WRAP_S,G.CLAMP_TO_EDGE],[G.TEXTURE_WRAP_T,G.CLAMP_TO_EDGE]])G.texParameteri(G.TEXTURE_2D,a,b);TX.push(t)}
function bodyDraw(fat,cam,bs=[],cr=0){const f=cl(fat-10,0,25.999),n=f|0,a=new Float32Array(24),b=new Float32Array(12);bs.forEach((q,i)=>{a.set([q.x,q.y,q.r,q.k||0],i*4);b.set([q.dx||0,q.dy||0],i*2)});G.clearColor(0,0,0,0);G.clear(G.COLOR_BUFFER_BIT);G.activeTexture(G.TEXTURE0);G.bindTexture(G.TEXTURE_2D,TX[n]);G.activeTexture(G.TEXTURE1);G.bindTexture(G.TEXTURE_2D,TX[n+1]);G.uniform1f(U('mk'),f-n);G.uniform1f(U('cr'),cr);G.uniform3f(U('cam'),...cam);G.uniform4fv(U('A'),a);G.uniform2fv(U('B'),b);G.drawArrays(G.TRIANGLE_STRIP,0,4)}
