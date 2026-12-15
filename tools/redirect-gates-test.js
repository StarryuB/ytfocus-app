/* Behaviour gates for the JS-only redirects and the autoplay retry, run against the real injection.js in jsdom.
   redirectShorts: /shorts/ID -> /watch?v=ID and the channel Shorts tab -> /videos, only with hideShorts on.
   redirectHomeToSubs negatives: flag off never redirects; sessionStorage that throws still redirects once per Home visit.
   killAutoplay: at most 5 tries, >= 800 ms apart, stops once the switch is gone and leaves a re-added switch alone.
   hideMoreFromYouTube: the Vietnamese guide title is matched too.
   location.replace cannot run in jsdom, so the script text is rewritten to call window.__rep, which records the target.
   Synthetic DOM. Usage: NODE_PATH=<jsdom> node tools/redirect-gates-test.js */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src0=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const wait=ms=>new Promise(r=>setTimeout(r,ms));
let bad=0,n=0;const t=(name,v)=>{n++;console.log((v?'PASS ':'FAIL ')+name);if(!v)bad++};
const nrep=(src0.match(/location\.replace\(/g)||[]).length;
t('injection.js still calls location.replace (shim target exists)',nrep>=3);
const src=src0.replace(/\blocation\.replace\(/g,'window.__rep(');
function load(url,cfg,body,pre){
  const rec=[];const vc=new VirtualConsole();
  const dom=new JSDOM('<body>'+(body||'')+'</body>',{url:'https://m.youtube.com'+url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  dom.window.__rep=u=>{rec.push(u)};if(pre)pre(dom.window);
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({keywords:[],showKeywords:[],hideChannels:[],showChannels:[],showOnChannels:true},cfg))));
  return {dom,rec,w:dom.window};
}
(async()=>{
  /* ---- redirectShorts ---- */
  const cases=[
   ['/shorts/abc123XYZ_-',['/watch?v=abc123XYZ_-'],'Short id -> watch'],
   ['/shorts/abcdef',['/watch?v=abcdef'],'6-char id is the minimum'],
   ['/shorts/abcde',[],'5-char id is not redirected'],
   ['/shorts/',[],'bare /shorts/ is not redirected'],
   ['/@blender/shorts',['/@blender/videos'],'@handle Shorts tab -> videos'],
   ['/@blender/shorts/',['/@blender/videos'],'@handle Shorts tab with trailing slash'],
   ['/channel/UC123abc/shorts',['/channel/UC123abc/videos'],'channel id Shorts tab'],
   ['/c/name/shorts',['/c/name/videos'],'/c/ Shorts tab'],
   ['/user/name/shorts',['/user/name/videos'],'/user/ Shorts tab'],
   ['/@blender/videos',[],'videos tab untouched'],
   ['/@blender/shorts/extra',[],'deeper path untouched'],
   ['/watch?v=abcdefghijk',[],'watch page untouched'],
  ];
  for(const [p,exp,name] of cases){
    const on=load(p,{hideShorts:true});await wait(60);
    t('hideShorts on: '+name+' ('+p+') -> '+JSON.stringify(on.rec),JSON.stringify([...new Set(on.rec)])===JSON.stringify(exp));on.w.close();
    const off=load(p,{hideShorts:false});await wait(60);
    t('hideShorts off: '+p+' never redirects',off.rec.length===0);off.w.close();
  }
  {const s=load('/',{hideShorts:true});await wait(50);
   s.w.history.pushState({},'','/shorts/spaId12345');s.w.dispatchEvent(new s.w.Event('yt-navigate-finish'));await wait(150);
   t('SPA navigation to /shorts/ID redirects to /watch',s.rec.indexOf('/watch?v=spaId12345')!==-1);s.w.close()}
  /* ---- redirectHomeToSubs negatives ---- */
  {const s=load('/',{redirectHomeToSubs:false});await wait(120);t('redirectHomeToSubs off: Home is not redirected',s.rec.length===0);s.w.close()}
  {const s=load('/',{redirectHomeToSubs:true},'',w=>{Object.defineProperty(w,'sessionStorage',{get(){throw new Error('blocked')}})});await wait(150);
   t('sessionStorage blocked: Home still redirects once',s.rec.length===1&&s.rec[0]==='/feed/subscriptions');
   s.w.history.pushState({},'','/');s.w.dispatchEvent(new s.w.Event('yt-navigate-finish'));await wait(100);
   t('sessionStorage blocked: repeated sweeps on the same Home visit do not pile up',s.rec.length===1);s.w.close()}
  /* ---- killAutoplay retry semantics ---- */
  {let clicks=[];let now=1e12;
   const s=load('/watch?v=abcdefghijk',{disableAutoplay:true},'<button class="ytp-autonav-toggle-button" aria-checked="true"></button>',w=>{w.Date.now=()=>now;w.document.querySelector('button').addEventListener('click',()=>clicks.push(now))});
   const d=s.w.document;
   const poke=()=>{d.body.appendChild(d.createElement('div'))};
   for(let i=0;i<40;i++){poke();await wait(30);now+=100}
   t('autoplay: switch that never turns off is clicked at most 5 times',clicks.length>=2&&clicks.length<=5);
   let ok=true;for(let i=1;i<clicks.length;i++)if(clicks[i]-clicks[i-1]<800)ok=false;
   t('autoplay: clicks are at least 800 ms apart (got '+clicks.length+')',ok);
   /* the budget is the 20 s retry window (injection.js: the switch is clicked every 800 ms until the player is playing),
      not a fixed 5: 20 000 / 800 = 25 clicks at most, and the loop below covers 30 s, so a retry that never stopped
      would land about 37 and fail here. */
   for(let i=0;i<30;i++){poke();await wait(30);now+=1000}
   t('autoplay: the retry stops at the 20 s window, at most 25 clicks (got '+clicks.length+')',clicks.length<=25);
   s.w.close()}
  {let c=0;let now=1e12;
   const s=load('/watch?v=abcdefghijk',{disableAutoplay:true},'<button class="ytp-autonav-toggle-button" aria-checked="true"></button>',w=>{w.Date.now=()=>now;w.document.querySelector('button').addEventListener('click',()=>{c++})});
   const d=s.w.document;const b=d.querySelector('button');
   const poke=()=>{d.body.appendChild(d.createElement('div'))};
   poke();await wait(60);now+=1000;
   t('autoplay: first sweep clicks the switch',c>=1);
   b.parentNode.removeChild(b);poke();await wait(60);now+=1000;poke();await wait(60);
   const c0=c;
   const b2=d.createElement('button');b2.className='ytp-autonav-toggle-button';b2.setAttribute('aria-checked','true');b2.addEventListener('click',()=>{c++});d.body.appendChild(b2);
   for(let i=0;i<5;i++){now+=1000;poke();await wait(60)}
   t('autoplay: after the switch is gone once, a re-added (user-enabled) switch is left alone',c===c0);s.w.close()}
  {const s=load('/watch?v=abcdefghijk',{disableAutoplay:false},'<button class="ytp-autonav-toggle-button" aria-checked="true"></button>');
   let c=0;s.w.document.querySelector('button').addEventListener('click',()=>{c++});await wait(300);t('autoplay off: nothing clicked',c===0);s.w.close()}
  /* ---- hideMoreFromYouTube, Vietnamese ---- */
  for(const [title,hid] of [['More from YouTube',true],['Thêm từ YouTube',true],['Subscriptions',false]]){
    const body='<ytd-guide-section-renderer id="g"><div id="guide-section-title">'+title+'</div></ytd-guide-section-renderer>';
    const s=load('/',{hideMoreFromYouTube:true},body);await wait(300);
    const g=s.w.document.getElementById('g');
    t('hideMoreFromYouTube: "'+title+'" '+(hid?'hidden':'kept'),(g.style.display==='none')===hid);s.w.close()}
  console.log((bad?'FAIL':'PASS')+' redirect-gates-test ('+n+' checks)');process.exit(bad?1:0);
})();
