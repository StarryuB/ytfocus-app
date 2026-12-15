// Time to the first visible card for a hide-heavy feed. Model from the rig trace (ml4.log, 1.34, 20 programming/games queries):
// one continuation in flight at a time, ~480 ms answer time (median), first visible card arrives with continuation J
// (rig tv rq values 2,3,3,6,15 => J = rq-2 initial = 1,1,4,13). Every earlier continuation adds only hidden cards.
// Requests to the first visible card are decided by the data; the loop's own delay between answer and next request is not.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
async function run(J){
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  Object.defineProperty(w,'innerHeight',{value:500});
  let nn=0,cards=0,req=0,inflight=false,tvis=null,reqAtVis=null;
  const add=(t)=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+' '+(++cards)+'</h3>';w.document.getElementById('c').appendChild(e)};
  for(let i=0;i<3;i++)add('zzqx video');
  /* a real page holds a continuation sentinel while more results exist; without one the loop now stops on
     purpose ("no continuation at all": nothing left to pull) and never nudges. */
  const sen=w.document.createElement('ytm-continuation-item-renderer');sen.id='sen';w.document.getElementById('c').appendChild(sen);
  w.addEventListener('scroll',ev=>{if(!ev.isTrusted)nn++;if(ev.isTrusted||inflight||tvis!==null)return;inflight=true;req++;const my=req;w.setTimeout(()=>{inflight=false;if(my===J){add('real video');tvis=now;reqAtVis=my}else{add('zzqx video');add('zzqx video')}},480)});
  w.eval(code);
  const end=120000;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end||tvis!==null)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}
  return {J,tvis,req:reqAtVis,nudges:nn,reqs:req}}
// time to first visible card with the loop as of main c1b1c19 (nudge 350 ms after a 150 ms check), same model
const OLD={1:980,4:2860,13:8492};
(async()=>{const out=[];for(const J of [1,4,13])out.push(await run(J));
 console.log(JSON.stringify(out));
 let bad=0;out.forEach(o=>{const b=OLD[o.J];const r=o.tvis===null?9:o.tvis/b;console.log('J='+o.J+' first visible card at '+o.tvis+' ms vs old '+b+' ms ('+Math.round(r*100)+'%), requests '+o.req);
   if(o.req!==o.J)bad++;if(r>(o.J===1?0.8:0.95))bad++});
 if(bad){console.log('FAIL');process.exit(1)}console.log('PASS first visible card sooner, same number of requests');process.exit(0)})();
