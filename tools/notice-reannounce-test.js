// TalkBack re-announce audit: the search "Results hidden" notice has role=status, so every remove+insert
// makes TalkBack speak it again. checkSearchPage runs on every mutation batch while the page streams in;
// it must keep the notice element that is already up (one announcement), and still remove it when a
// result is visible again. Run: NODE_PATH=... node tools/notice-reannounce-test.js [injection.js]
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(process.argv[2]||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const code=src.replace('__YTF_SELECTORS__',S).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
(async()=>{
 const dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-search><ytm-section-list-renderer id="r"></ytm-section-list-renderer></ytm-search></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 const w=dom.window;let inserts=0;
 const mo=new w.MutationObserver(muts=>{for(const m of muts)for(const n of m.addedNodes)if(n&&n.id==='ytf-blocked-notice')inserts++});
 mo.observe(w.document.body,{childList:true,subtree:true});
 w.eval(code);
 const add=t=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+'</h3>';w.document.getElementById('r').appendChild(e)};
 add('zzqx video 1');await sleep(500);
 const first=w.document.getElementById('ytf-blocked-notice');
 ok(!!first,'notice shown when every result is hidden');
 const afterFirst=inserts;
 // the page keeps streaming in: each batch re-runs checkSearchPage
 for(let i=2;i<=6;i++){add('zzqx video '+i);await sleep(250)}
 ok(inserts===afterFirst,'notice not re-inserted while it stays up (inserts='+inserts+', each re-insert would re-announce to TalkBack)');
 ok(w.document.getElementById('ytf-blocked-notice')===first,'same notice element kept while conditions are unchanged');
 ok(first&&first.previousSibling===w.document.getElementById('r'),'notice still sits right after the results list');
 // a visible result again: the notice must go away
 add('clean title');await sleep(500);
 ok(!w.document.getElementById('ytf-blocked-notice'),'notice removed once a result is visible');
 console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
})();
