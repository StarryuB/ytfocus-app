/* Fixture oracle test: real captured mobile pages (artifacts branch fixtures, gz in tests/fixtures-real). For random whole words taken from the real titles,
   a keyword filter must hide exactly the cards whose normalized title or channel contains it (default keyword mode = contains), never throw, and leave other cards alone. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const dir=process.env.FIX_DIR||path.join(root,'tests','dom-regression','fixtures')+'/';   /* repo fixtures by default; FIX_DIR only adds a bigger set */
if(!fs.existsSync(dir+'fixture-meta.json')){console.log('FAIL fixture-oracle: no fixture-meta.json in '+dir);process.exit(1)}
const names=['watch','search','m-search','channel','channel-shorts'].concat(process.env.FIX_DIR?['vi-search']:[]);
const fold=s=>String(s||'').normalize('NFKD').replace(/[\p{M}\p{Cf}]+/gu,'').replace(/[\u0111\u0110\u00f0\u00d0]/g,'d').toLowerCase().replace(/\u00DF/g,'ss').replace(/\u03C2/g,'\u03C3').replace(/[\u2018\u2019\u201B\u2032]/g,"'").replace(/[\u201C\u201D\u201F]/g,'"').replace(/\s+/g,' ').trim();
const toks=s=>fold(s).split(/[^a-z0-9]+/).filter(Boolean);
let seed=23331;const rnd=()=>(seed=(seed*1103515245+12345)&0x7fffffff)/0x7fffffff;
(async()=>{let bad=0,runs=0,cards=0;
 for(const n of names){
  const f=dir+n+'.html.gz';if(!fs.existsSync(f)){console.log('FAIL fixture missing',f);bad++;continue}
  let html=zlib.gunzipSync(fs.readFileSync(f)).toString().replace(/<script[\s\S]*?<\/script>/gi,'');
  const mk=()=>new JSDOM(html,{url:(JSON.parse(fs.readFileSync(dir+'fixture-meta.json','utf8'))[n]||{url:'https://m.youtube.com/results?search_query=lofi'}).url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const d0=mk().window.document;
  /* A channel page's cards carry no byline of their own, so the page's channel is part of every card's match (injection.js pageChannel):
     the expected set must use it too, or the oracle reports the channel keyword as an over-block (real /@BlenderOfficial pages). */
  const meta=JSON.parse(fs.readFileSync(dir+'fixture-meta.json','utf8'))[n]||{url:'https://m.youtube.com/results?search_query=lofi'};
  const isChannelPage=/^\/(@[^\/]+|channel\/|c\/|user\/)/.test(new URL(meta.url).pathname);
  const pageChan=isChannelPage?fold(((d0.querySelector('h1')||{}).textContent)||((d0.querySelector('meta[property="og:title"]')||{}).content)||''):'';
  const info=[];
  const cs=S.containers.join(',');
  d0.querySelectorAll(cs).forEach((el,i)=>{
    if(el.parentElement&&el.parentElement.closest(cs))return; /* outermost only */
    const t=el.querySelector(S.title.join(',')),c=el.querySelector(S.channel.join(','));
    info.push({i,title:t?t.textContent:'',chan:c?c.textContent:''});});
  const words=new Set();info.forEach(x=>toks(x.title).forEach(w=>{if(w.length>=5&&/^[a-z]+$/.test(w))words.add(w)}));
  const pick=[...words].sort(()=>rnd()-0.5).slice(0,12);
  cards+=info.length;
  for(const w of pick){
    const dom=mk();let thrown=null;
    try{dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(S)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[w],showKeywords:[],showOnChannels:true})));}catch(e){thrown=e.message}
    await new Promise(r=>setTimeout(r,150));
    runs++;
    if(thrown){bad++;console.log('THROW',n,w,thrown);continue}
    /* a /watch page whose own title carries the keyword is replaced by the unavailable page: its related cards are not hidden one by one */
    if(dom.window.document.documentElement.classList.contains('ytf-blocked')){
      if(!fold(d0.title).includes(w)){bad++;console.log('BLOCKED-WITHOUT-HIT',n,'kw='+w,'| page title:',d0.title.slice(0,120))}
      continue}
    const els=[];dom.window.document.querySelectorAll(cs).forEach(el=>{if(!(el.parentElement&&el.parentElement.closest(cs)))els.push(el)});
    info.forEach((x,k)=>{const el=els[k];if(!el)return;const exp=fold(x.title).includes(w)||fold(x.chan).includes(w)||(!!pageChan&&pageChan.includes(w));
      const got=el.classList.contains('ytf-keyword-hidden');
      if(got!==exp){bad++;console.log('MISMATCH',n,'kw='+w,'hidden',got,'expected',exp,'|',x.title.slice(0,200),'|',x.chan.slice(0,30))}});
  }
 }
 console.log(`ran ${runs} cases`);if(runs===0){console.log('FAIL fixture-oracle no cases');process.exit(1)}console.log(bad?`FAIL fixture-oracle ${bad} (runs ${runs}, cards ${cards})`:`PASS fixture-oracle runs ${runs} cards ${cards}`);process.exit(bad?1:0);})();
