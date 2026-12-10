// node lt.js FIXTURE.html[.gz] CSSFILE [desktop|mobile]  (headless chromium CDP on 9555)
const http=require('http'),fs=require('fs'),zlib=require('zlib');
const [fx,cssf,mode]=process.argv.slice(2);
let html=fs.readFileSync(fx); if(fx.endsWith('.gz'))html=zlib.gunzipSync(html); html=html.toString('utf8');
html=html.replace(/<script[\s\S]*?<\/script>/gi,'').replace(/<link[^>]*>/gi,'').replace(/(<html[^>]*class=")[^"]*"/i,'$1"').replace(/<style[\s\S]*?<\/style>/gi,'');
const css=fs.readFileSync(cssf,'utf8');
const get=u=>new Promise((res,rej)=>http.get(u,r=>{let d='';r.on('data',c=>d+=c);r.on('end',()=>res(d))}).on('error',rej));
(async()=>{
 const ver=JSON.parse(await get('http://localhost:9555/json/version'));
 const b=new WebSocket(ver.webSocketDebuggerUrl);await new Promise(r=>b.onopen=r);
 let bid=0;const bp={};b.onmessage=m=>{const d=JSON.parse(m.data);if(bp[d.id])bp[d.id](d)};
 const bs=(method,params)=>new Promise(r=>{const i=++bid;bp[i]=r;b.send(JSON.stringify({id:i,method,params}))});
 const tid=(await bs('Target.createTarget',{url:'about:blank'})).result.targetId;
 await new Promise(r=>setTimeout(r,400));
 const pg=JSON.parse(await get('http://localhost:9555/json')).find(x=>x.id===tid);
 const ws=new WebSocket(pg.webSocketDebuggerUrl);await new Promise(r=>ws.onopen=r);
 let id=0;const pend={};ws.onmessage=m=>{const d=JSON.parse(m.data);if(d.id&&pend[d.id])pend[d.id](d)};
 const send=(method,params={})=>new Promise(r=>{const i=++id;pend[i]=r;ws.send(JSON.stringify({id:i,method,params}))});
 await send('Page.enable');
 const ft=(await send('Page.getFrameTree')).result.frameTree.frame.id;
 await send('Emulation.setDeviceMetricsOverride',mode==='mobile'?{width:412,height:915,deviceScaleFactor:2,mobile:true}:{width:1280,height:800,deviceScaleFactor:1,mobile:false});
 await send('Page.setDocumentContent',{frameId:ft,html});
 const expr=`(()=>{const st=document.createElement('style');st.textContent=${JSON.stringify(css)};document.head.appendChild(st);
 const H=document.documentElement;const cls=['ytf-hide-sidebar','ytf-hide-recommended','ytf-hide-chat','ytf-hide-playlist','ytf-hide-fundraiser','ytf-hide-endscreen','ytf-hide-endcards','ytf-hide-comments','ytf-hide-mixes','ytf-hide-merch','ytf-hide-videoinfo','ytf-hide-header','ytf-hide-notifications','ytf-hide-inapt','ytf-disable-annotations','ytf-hide-shorts'];
 const all=[...document.body.querySelectorAll('*')];
 const none=()=>new Set(all.filter(e=>getComputedStyle(e).display==='none'));
 const base=none();const res={};
 for(const c of cls){H.className=c;const n=none();const roots=[...n].filter(e=>!base.has(e)&&!(e.parentElement&&n.has(e.parentElement)&&!base.has(e.parentElement)));res[c]=roots.map(e=>e.localName+(e.id?'#'+e.id:'')).reduce((o,k)=>(o[k]=(o[k]||0)+1,o),{})}
 H.className=cls.join(' ');
 const nn=none();const vis=all.filter(e=>e.checkVisibility()&&/^(ytd|ytm|yt)-/.test(e.localName)&&!(e.parentElement&&e.parentElement.checkVisibility&&false));
 res.__stillVisible=[...new Set(vis.map(e=>e.localName))];return res})()`;
 const r=await send('Runtime.evaluate',{expression:expr,returnByValue:true});
 console.log(JSON.stringify(r.result.result.value||r.result,null,1));
 await bs('Target.closeTarget',{targetId:tid});b.close();process.exit(0);
})();
