// usage: [CDP_PORT=9341] node rig-cdp.js explore q1 q2 ...
const http=require('http');
const PORT=process.env.CDP_PORT||9341; // same default as tools/rig/cdp-common.sh
function put(u){return new Promise((res,rej)=>{const r=http.request(u,{method:'PUT'},x=>{let d='';x.on('data',c=>d+=c);x.on('end',()=>res(d))});r.on('error',rej);r.end()})}
function get(u){return new Promise((res,rej)=>http.get(u,r=>{let d='';r.on('data',c=>d+=c);r.on('end',()=>res(d))}).on('error',rej))}
async function conn(){
  const ver=JSON.parse(await get('http://localhost:'+PORT+'/json/version'));
  const bws=new WebSocket(ver.webSocketDebuggerUrl); await new Promise(r=>bws.onopen=r);
  const tid=await new Promise(r=>{bws.onmessage=m=>r(JSON.parse(m.data).result.targetId);bws.send(JSON.stringify({id:1,method:'Target.createTarget',params:{url:'about:blank'}}))});
  await new Promise(r=>setTimeout(r,500));
  const list=JSON.parse(await get('http://localhost:'+PORT+'/json'));
  const pg=list.find(x=>x.id===tid); if(!pg) throw new Error('own tab not found');
  const ws=new WebSocket(pg.webSocketDebuggerUrl);
  await new Promise(r=>ws.onopen=r); let id=0; const pend={};
  ws.onmessage=m=>{const d=JSON.parse(m.data); if(d.id&&pend[d.id]){pend[d.id](d);delete pend[d.id]}};
  const send=(method,params={})=>new Promise(r=>{const i=++id;pend[i]=r;ws.send(JSON.stringify({id:i,method,params}))});
  return {send,close:()=>{ws.close();bws.send(JSON.stringify({id:2,method:'Target.closeTarget',params:{targetId:tid}}));setTimeout(()=>bws.close(),300)}};
}
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function nav(c,url){await c.send('Page.enable');await c.send('Page.navigate',{url});await sleep(9000);}
async function ev(c,expr){const r=await c.send('Runtime.evaluate',{expression:expr,returnByValue:true,awaitPromise:true});if(r.result.exceptionDetails)return {err:JSON.stringify(r.result.exceptionDetails).slice(0,300)};return r.result.result.value}
module.exports={conn,nav,ev,sleep};
if(require.main===module){(async()=>{
  const c=await conn(); const cmd=process.argv[2];
  for(const q of process.argv.slice(3)){
    await nav(c,'https://m.youtube.com/results?search_query='+encodeURIComponent(q));
    const v=await ev(c,`JSON.stringify([...document.querySelectorAll('ytm-video-with-context-renderer')].map(e=>(e.querySelector('h3,.media-item-headline')||e).textContent.trim().slice(0,110)))`);
    console.log('Q',q,'\n',JSON.parse(v).join('\n '));
  }
  c.close();process.exit(0)})()}
