// node cap.js PORT URL OUT [UA] ; captures rendered DOM + selector counts. own tab only.
const http=require('http'),fs=require('fs');
const [port,url,out,mode]=process.argv.slice(2);
const get=u=>new Promise((res,rej)=>http.get(u,r=>{let d='';r.on('data',c=>d+=c);r.on('end',()=>res(d))}).on('error',rej));
(async()=>{
 const ver=JSON.parse(await get(`http://localhost:${port}/json/version`));
 const b=new WebSocket(ver.webSocketDebuggerUrl);await new Promise(r=>b.onopen=r);
 let bid=0;const bp={};b.onmessage=m=>{const d=JSON.parse(m.data);if(bp[d.id])bp[d.id](d)};
 const bs=(method,params)=>new Promise(r=>{const i=++bid;bp[i]=r;b.send(JSON.stringify({id:i,method,params}))});
 const tid=(await bs('Target.createTarget',{url:'about:blank'})).result.targetId;
 await new Promise(r=>setTimeout(r,500));
 const pg=JSON.parse(await get(`http://localhost:${port}/json`)).find(x=>x.id===tid);
 const ws=new WebSocket(pg.webSocketDebuggerUrl);await new Promise(r=>ws.onopen=r);
 let id=0;const pend={};ws.onmessage=m=>{const d=JSON.parse(m.data);if(d.id&&pend[d.id]){pend[d.id](d)}};
 const send=(method,params={})=>new Promise(r=>{const i=++id;pend[i]=r;ws.send(JSON.stringify({id:i,method,params}))});
 await send('Page.enable');
 if(mode==='desktop'){await send('Network.setUserAgentOverride',{userAgent:'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36'});await send('Emulation.setDeviceMetricsOverride',{width:1280,height:800,deviceScaleFactor:1,mobile:false})}
 await send('Page.navigate',{url});
 await new Promise(r=>setTimeout(r,14000));
 if(process.env.EXPR){const e=await send('Runtime.evaluate',{expression:process.env.EXPR,returnByValue:true});console.log(JSON.stringify(e.result.result.value,null,0))}
 if(process.env.SHOT){const sh=await send('Page.captureScreenshot',{format:'png'});fs.writeFileSync(process.env.SHOT,Buffer.from(sh.result.data,'base64'))}

 const r=await send('Runtime.evaluate',{expression:'document.documentElement.outerHTML',returnByValue:true});
 fs.writeFileSync(out,r.result.result.value||'');
 const s=await send('Runtime.evaluate',{expression:'location.href+" | "+document.title+" | htmlclass="+document.documentElement.className',returnByValue:true});
 console.log(s.result.result.value, (r.result.result.value||'').length);
 await bs('Target.closeTarget',{targetId:tid});b.close();process.exit(0);
})();
