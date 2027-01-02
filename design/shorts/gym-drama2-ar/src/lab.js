const {chromium}=require('playwright'),fs=require('fs');(async()=>{const b=await chromium.launch(),p=await b.newPage({viewport:{width:1080,height:1920}});
const f=w=>`data:font/woff2;base64,${fs.readFileSync(`../drama/alexandria-arabic-${w}-normal.woff2`).toString('base64')}`;
await p.setContent(`<style>@font-face{font-family:A;src:url(${f(700)})}body{margin:0;background:transparent}div{position:absolute;top:1370px;left:50%;transform:translateX(-50%);font:700 50px A;color:#fff;background:#081C45e6;border:2px solid #1768FF;border-radius:22px;padding:14px 38px;white-space:nowrap}</style><div dir=rtl>في الحلقة اللي فاتت</div>`);
await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(200);await p.screenshot({path:'lab.png',omitBackground:true});await b.close()})()
