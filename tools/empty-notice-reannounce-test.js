// Same re-announce audit as tools/notice-reannounce-test.js, for the per-feed empty-state line
// #ytf-empty-notice. checkEmptyNotice runs on every mutation batch (markDirty); once the line is up it
// must be kept, not re-created: a re-created node would re-announce if it ever gains role=status, and
// churns the DOM for nothing either way. Introduced as a PIN: no defect at introduction (the insert is
// guarded by !old). Run: NODE_PATH=... node tools/empty-notice-reannounce-test.js [injection.js]
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(process.argv[2]||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const code=src.replace('__YTF_SELECTORS__',S).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
(async()=>{
 const dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-browse><ytm-rich-grid-renderer id="g"></ytm-rich-grid-renderer></ytm-browse></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 const w=dom.window;let inserts=0;
 const mo=new w.MutationObserver(muts=>{for(const m of muts)for(const n of m.addedNodes)if(n&&n.id==='ytf-empty-notice')inserts++});
 mo.observe(w.document.body,{childList:true,subtree:true});
 w.eval(code);
 const add=t=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+'</h3>';w.document.getElementById('g').appendChild(e)};
 add('zzqx video 1');add('zzqx video 2');await sleep(4200);
 const first=w.document.getElementById('ytf-empty-notice');
 ok(!!first,'empty-state line shown after 3 s of an all-hidden feed');
 const afterFirst=inserts;
 // the feed keeps streaming in: each batch re-runs checkEmptyNotice
 for(let i=3;i<=7;i++){add('zzqx video '+i);await sleep(300)}
 ok(inserts===afterFirst,'empty-state line not re-inserted while it stays up (inserts='+inserts+')');
 ok(w.document.getElementById('ytf-empty-notice')===first,'same element kept while conditions are unchanged');
 add('clean title');await sleep(800);
 ok(!w.document.getElementById('ytf-empty-notice'),'line removed once a card is visible');
 console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
})();
