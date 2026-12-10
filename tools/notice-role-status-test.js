// role=status on the two one-per-page notices (search "Results hidden", watch "Video unavailable"); NOT on the per-feed "Hidden by YTFocus filter" line.
// Run: NODE_PATH=... node tools/notice-role-status-test.js [injection.js]
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(process.argv[2]||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const code=k=>src.replace('__YTF_SELECTORS__',S).replace('__YTF_CONFIG__',JSON.stringify({keywords:k}));
(async()=>{
 let dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-search><ytm-section-list-renderer id="r"></ytm-section-list-renderer></ytm-search></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 let w=dom.window;w.eval(code(['zzqx']));
 for(let i=0;i<3;i++){const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>zzqx video '+i+'</h3>';w.document.getElementById('r').appendChild(e)}
 await sleep(500);
 const n=w.document.getElementById('ytf-blocked-notice');
 ok(!!n,'Results hidden notice is shown');
 ok(n&&n.getAttribute('role')==='status','Results hidden notice has role=status, got '+(n&&n.getAttribute('role')));
 ok(n&&!n.hasAttribute('aria-live'),'no extra aria-live (role=status is polite by itself)');
 const h=zlib.gunzipSync(fs.readFileSync(path.join(__dirname,'fixtures','watch-live-mobile.html.gz'))).toString('utf8');
 dom=new JSDOM(h,{url:'https://m.youtube.com/watch?v=jfKfPfyJRdk',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 w=dom.window;w.eval(code(['lofi hip hop']));await sleep(500);
 const u=w.document.getElementById('ytf-unavailable');
 ok(!!u,'Video unavailable page is shown');
 ok(u&&u.getAttribute('role')==='status','Video unavailable page has role=status, got '+(u&&u.getAttribute('role')));
 ok(u&&!u.hasAttribute('aria-live'),'no extra aria-live on Video unavailable');
 const i=src.indexOf("n.id = EMPTY_ID;");ok(i>0,'anchor: empty notice builder');
 ok(!/role/.test(src.slice(i,i+400)),'Hidden by YTFocus filter line has no role (many cards, would be noisy)');
 console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
})();
