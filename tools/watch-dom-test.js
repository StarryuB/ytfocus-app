/* lane json-watch3: DOM side of the watch page. checkWatchPage() replaces the page with "Video unavailable" when the watched video's
   title or channel matches a Hide keyword, or misses every Show-only topic (design: a direct link is blocked like a feed card).
   Pins that behavior plus the two edges: no blanking when nothing matches, and Show-only on /watch?list= (own playlist/Library) which is NOT exempt today. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
async function run(url,title,cfg,body,steps){
  const dom=new JSDOM('<!doctype html><html><head><title>'+title+'</title></head><body>'+(body||'<div id="x">watch page</div><a class="slim-video-owner-icon" aria-label="Lee, 418K subscribers. Go to channel."></a>')+'</body></html>',{url,runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window; w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await sleep(300); if(steps){ await steps(w); await sleep(150); const p=w.document.createElement('div'); w.document.body.appendChild(p); } await sleep(700); const blocked=!!w.document.getElementById('ytf-unavailable'); w.close(); return blocked;
}
(async()=>{
  const W='https://m.youtube.com/watch?v=abc';
  check('Hide keyword in the watched title: Video unavailable',await run(W,'Game night live - YouTube',{keywords:['game']}));
  check('non-matching Hide keyword: page intact',!await run(W,'Kotlin flows - YouTube',{keywords:['game']}));
  check('no topics: page intact',!await run(W,'Game night live - YouTube',{keywords:[]}));
  check('Show-only miss: Video unavailable',await run(W,'Cooking pasta - YouTube',{showKeywords:['kotlin']}));
  check('Show-only hit: page intact',!await run(W,'Kotlin flows - YouTube',{showKeywords:['kotlin']}));
  check('title still "YouTube" only (not loaded): not blocked',!await run(W,'YouTube',{showKeywords:['kotlin']}));
  /* user's own content (decision 2026-12-07): Show-only does NOT block /watch opened from the user's playlist, Library or History (JSON side exempts the same); Hide always wins */
  const SO={showKeywords:['kotlin']}, HIDE={keywords:['cooking']};
  check('Show-only miss on /watch?list=PL.. (own playlist): NOT blocked',!await run(W+'&list=PLabc123','Cooking pasta - YouTube',SO));
  check('Show-only miss on /watch?list=WL / LL: NOT blocked',!await run(W+'&list=WL','Cooking pasta - YouTube',SO)&&!await run(W+'&list=LL','Cooking pasta - YouTube',SO));
  check('Show-only miss on a Mix (list=RD..): still blocked',await run(W+'&list=RDabc','Cooking pasta - YouTube',SO));
  check('Hide keyword on own playlist watch: blocked (Hide wins)',await run(W+'&list=PLabc123','Cooking pasta - YouTube',HIDE));
  const nav=async(from,to,t,cfg,more)=>run('https://m.youtube.com'+from,'Start',cfg,null,async w=>{w.history.pushState({}, '', to);w.document.title=t;if(more)await more(w);});
  check('opened from History: Show-only miss NOT blocked',!await nav('/feed/history','/watch?v=a','Cooking pasta - YouTube',SO));
  check('opened from Library: NOT blocked',!await nav('/feed/library','/watch?v=a','Cooking pasta - YouTube',SO));
  check('opened from /playlist page: NOT blocked',!await nav('/playlist?list=PLx','/watch?v=a','Cooking pasta - YouTube',SO));
  check('opened from History but Hide keyword matches: blocked',await nav('/feed/history','/watch?v=a','Cooking pasta - YouTube',HIDE));
  check('opened from home feed: Show-only miss blocked',await nav('/','/watch?v=a','Cooking pasta - YouTube',SO));
  check('History -> watch -> next watch (same context): still NOT blocked',!await nav('/feed/history','/watch?v=a','Cooking pasta - YouTube',SO,async w=>{await sleep(300);w.history.pushState({}, '', '/watch?v=b');w.document.title='Baking bread - YouTube';}));
  check('History -> watch -> home -> watch: blocked again',await nav('/feed/history','/watch?v=a','Kotlin flows - YouTube',SO,async w=>{await sleep(300);w.history.pushState({}, '', '/');await sleep(200);w.history.pushState({}, '', '/watch?v=c');w.document.title='Baking bread - YouTube';}));
  check('hard load with a Library referrer is not simulated here (document.referrer unavailable in jsdom url option): skipped',true);
  console.log(fails?'FAIL watch-dom':'PASS watch-dom');process.exit(fails?1:0);
})();
