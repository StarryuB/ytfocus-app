// the owner 2026-12-12: a results page with no visible card keeps pulling continuations. It stops on
// (a) at least one visible card, (b) YouTube's own end-of-results message, (c) a page that carries no continuation
// sentinel at all (YouTube answered with an empty continuation), or (d) 60 s with none of those.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
const BASE=1700000000000;
async function page(nCards,nHide,opts){
  opts=opts||{};
  const dom=new JSDOM('<!doctype html><html><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;
  let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  w.Date.now=()=>BASE+now;
  Object.defineProperty(w,'innerHeight',{value:500});
  let nudges=0,warns=[];
  w.addEventListener('scroll',ev=>{if(ev.isTrusted)return;nudges++});
  w.console.warn=(m)=>warns.push(String(m));
  const c=w.document.getElementById('c');
  for(let i=0;i<nCards;i++){const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+(i<nHide?'zzqx video '+i:'Kotlin '+i)+'</h3>';c.appendChild(e)}
  if(opts.sentinel!==false){const s=w.document.createElement('ytm-continuation-item-renderer');c.appendChild(s)}
  if(opts.message){const m=w.document.createElement('ytm-message-renderer');m.textContent='No more results';c.appendChild(m)}
  w.eval(code);
  const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
  await flush(opts.ms===undefined?5000:opts.ms);
  const res={nudges,warns:warns.filter(x=>x.indexOf('[ytf] fill stop')>=0).length,fill:!!w.document.getElementById('ytf-fill'),hidden:w.document.querySelectorAll('.ytf-keyword-hidden').length};
  dom.window.close();
  return res;
}
(async()=>{
  let ok=true;const t=(n,c)=>{console.log((c?'PASS ':'FAIL ')+n);if(!c)ok=false;};
  const a=await page(0,0);
  console.log('no-card page '+JSON.stringify(a));
  t('a page with no card at all keeps pulling (nudges='+a.nudges+')',a.nudges>=1);
  const b=await page(0,0,{message:true});
  console.log('end-of-results page '+JSON.stringify(b));
  t('YouTube end-of-results message stops the pull (nudges='+b.nudges+', fill='+b.fill+')',b.nudges===0&&!b.fill);
  const c2=await page(5,4);
  console.log('one-visible page '+JSON.stringify(c2));
  t('a visible card stops the pull (nudges='+c2.nudges+')',c2.nudges===0);
  const e=await page(0,0,{sentinel:false});
  console.log('no-sentinel page '+JSON.stringify(e));
  t('an empty continuation (no sentinel in the page) stops the pull (nudges='+e.nudges+', fill='+e.fill+')',e.nudges===0&&!e.fill);
  const d=await page(0,0,{ms:70000});
  console.log('60 s page '+JSON.stringify(d));
  t('the pull stops after 60 s with neither stop condition (warns='+d.warns+', fill='+d.fill+')',d.warns>=1&&!d.fill);
  console.log(ok?'PASS fill-end':'FAIL fill-end');process.exit(ok?0:1);
})();

