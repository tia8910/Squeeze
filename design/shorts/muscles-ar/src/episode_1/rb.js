const{chromium}=require('playwright'),fs=require('fs');const[,,k]=process.argv;(async()=>{const br=await chromium.launch({args:['--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader','--ignore-gpu-blocklist']});const p=await br.newPage({viewport:{width:1080,height:1920}});p.on('pageerror',e=>console.log('ERR',e.message));
await p.goto('http://127.0.0.1:8779/fm/pageE.html');await p.waitForFunction('window.ready',{timeout:90000});
const L=[];for(let i=292;i<396;i++)L.push(i);for(let i=1431;i<1567;i++)L.push(i);
for(let j=+k;j<L.length;j+=3){const i=L[j];const d=await p.evaluate(async t=>{await render(t);return snap(.95)},i/30);fs.writeFileSync(`src/${String(i+1).padStart(5,'0')}.jpg`,Buffer.from(d.split(',')[1],'base64'))}await br.close()})()
