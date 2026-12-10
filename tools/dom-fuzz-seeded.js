/* Seeded random fuzz of injection.js on the real channel-videos DOM (60 cards). Between sweeps a seeded PRNG removes, clones, moves nodes, rewrites attributes
   and text (also with the hidden keyword). Invariants after the last flush: no exception; no card whose text lacks the keyword is hidden; sweep < 50 ms per 500 cards.
   Prints the seed on failure. Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-seeded.js [seeds=200] [firstSeed=1] */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const selObj=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const sel=JSON.stringify(selObj),CONT=selObj.containers.join(',');
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString('utf8');
const SEEDS=+(process.argv[2]||200),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
/* keyword: a word of >=5 letters present in at least 3 real card texts */
const probe=new JSDOM(html).window.document;const freq={};
for(const c of probe.querySelectorAll(CONT)){const ws=new Set((c.textContent.toLowerCase().match(/[a-z]{5,}/g)||[]));ws.forEach(x=>freq[x]=(freq[x]||0)+1)}
const KW=Object.entries(freq).filter(([k,v])=>v>=3&&v<=20).sort((a,b)=>b[1]-a[1])[0][0];
const cfg=JSON.stringify({keywords:[KW],showKeywords:[],showOnChannels:true,hideShorts:false});
const TXT=['calm piano','','😀 '+KW+' 😀','مرحبا '+KW,'plain title',KW,'x'.repeat(2000)];
const ATTR=[['href','/watch?v=zzz'],['aria-label','a title '+KW],['aria-label',''],['class','foo ytf-keyword-hidden'],['data-ytf-kw','1'],['title','t'],['hidden','']];
/* the script also reads title/channel from aria-label and the link title attribute when the node has no text: those count as the card's own words */
function evidence(c){let t=c.textContent;c.querySelectorAll('[aria-label],[title]').forEach(e=>{t+=' '+(e.getAttribute('aria-label')||'')+' '+(e.getAttribute('title')||'')});return t.toLowerCase()}
async function one(seed){
  const R=rng(seed),pick=a=>a[Math.floor(R()*a.length)];
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM(html,{url:'https://m.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document;w.addEventListener('error',e=>errs.push(String(e.message)));
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',cfg))}catch(e){errs.push('eval '+e.message)}
  await wait(30);
  const all=()=>[...d.body.querySelectorAll('*')];
  let worst=0;
  for(let round=0;round<4;round++){
    for(let k=0,n=5+Math.floor(R()*15);k<n;k++){
      const els=all();if(els.length<5)break;const e=pick(els),op=Math.floor(R()*7);if(process.env.FZ_LOG)console.log('  r'+round+' op'+op+' '+e.tagName+(e.id?'#'+e.id:'')+' '+(e.className&&e.className.toString?e.className.toString().slice(0,30):''));
      try{
        if(op===0&&e!==d.body)e.remove();
        else if(op===1){const cs=[...d.querySelectorAll(CONT)];if(cs.length){const c=pick(cs);c.parentNode.insertBefore(c.cloneNode(true),pick(all()).parentNode===c.parentNode?c:null)}}
        else if(op===2){const [a,v]=pick(ATTR);e.setAttribute(a,v)}
        else if(op===3){const t=pick(els);if(!e.contains(t)&&t.nodeType===1)t.appendChild(e)}
        else if(op===4){e.textContent=pick(TXT)}
        else if(op===5){const h=pick([...d.querySelectorAll('h3,h4,span,a')]);if(h)h.textContent=pick(TXT)}
        else {e.insertAdjacentHTML('beforeend','<ytm-video-with-context-renderer><a href="/watch?v=n"><h3>'+pick(TXT)+'</h3></a></ytm-video-with-context-renderer>')}
      }catch(x){}
    }
    const nCards=d.querySelectorAll(CONT).length;
    const t=process.hrtime.bigint();w.dispatchEvent(new w.Event(R()<.5?'yt-page-data-updated':'yt-navigate-finish'));
    const ms=Number(process.hrtime.bigint()-t)/1e6;worst=Math.max(worst,ms/Math.max(1,nCards/500));
    await wait(25+Math.floor(R()*40));
  }
  await wait(450);
  const bad=[];
  for(const c of d.querySelectorAll(CONT))if(c.classList.contains('ytf-keyword-hidden')&&c.getAttribute('data-ytf-kw')==='1'&&!evidence(c).includes(KW)){bad.push((c.textContent||'').slice(0,40));if(process.env.FZ_LOG)console.log('  BAD '+c.tagName+' '+c.outerHTML.replace(/\s+/g,' ').slice(0,700))};
  /* reverse invariant: a card whose own title or channel node holds the keyword as a whole word MUST be hidden (checked the way the script finds them: first node of the title / channel selector) */
  const TS=selObj.title.join(','),CS=selObj.channel.join(','),WORD=new RegExp('(^|[^a-z0-9])'+KW+'([^a-z0-9]|$)');
  const missed=[];let must=0;
  for(const c of d.querySelectorAll(CONT)){
    const tn=c.querySelector(TS),cn=c.querySelector(CS);
    const tt=tn?tn.textContent.toLowerCase().replace(/\s+/g,' '):'',ct=cn?cn.textContent.toLowerCase().replace(/\s+/g,' '):'';
    if(WORD.test(tt)||WORD.test(ct))must++;
    if((WORD.test(tt)||WORD.test(ct))&&!c.classList.contains('ytf-keyword-hidden'))missed.push((tt||ct).slice(0,40));
  }
  w.close();
  const f=[];if(missed.length)f.push('keyword card NOT hidden '+missed.length+' e.g. "'+missed[0]+'"');if(errs.length)f.push('exception: '+errs[0]);if(bad.length)f.push('wrongly hidden '+bad.length+' e.g. "'+bad[0]+'"');if(worst>=50)f.push('slow '+worst.toFixed(1)+'ms/500 cards');
  return {f,worst,must};
}
(async()=>{
  console.log('keyword='+KW+' seeds '+FIRST+'..'+(FIRST+SEEDS-1));
  let fails=0,max=0,must=0;
  for(let s=FIRST;s<FIRST+SEEDS;s++){const r=await one(s);max=Math.max(max,r.worst);must+=r.must;if(r.f.length){fails++;console.log('FAIL seed='+s+' '+r.f.join('; '))}}
  console.log((fails?'FAIL ':'PASS ')+(SEEDS-fails)+'/'+SEEDS+' seeds, worst sweep '+max.toFixed(1)+'ms per 500 cards, '+must+' keyword cards checked as must-hide');
  process.exit(fails?1:0);
})();
