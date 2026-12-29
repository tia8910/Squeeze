// NODE_PATH=$(npm root -g) node ads.js   writes the pictures beside this folder
const{chromium}=require('playwright'),path=require('path');(async()=>{const b=await chromium.launch(),p=await b.newPage({viewport:{width:1200,height:1500}});await p.goto('file://'+path.join(__dirname,'ad.html'));await p.evaluate('document.fonts.ready');await p.waitForLoadState('networkidle');
for(const id of await p.$$eval('.ad',a=>a.map(x=>x.id))){const[n,k]=id.split('-');if(id=='progress-l')continue; // Google takes twenty pictures
await p.locator('#'+id).screenshot({path:path.join(__dirname,'..',`us-${n}-${{l:'landscape',s:'square',p:'portrait'}[k]}.jpg`),type:'jpeg',quality:92})}await b.close()})()
