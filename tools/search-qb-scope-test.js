/* data-ytf-qb scope: only a container the blocked-query notice hid is shown again when the query turns clean.
   A container hidden for another reason (a keyword filter, no data-ytf-qb mark) must stay hidden.
   Synthetic DOM, real injection.js, jsdom. Usage: NODE_PATH=<jsdom> node tools/search-qb-scope-test.js */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const card=t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)fails++};
(async()=>{
  const dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>'+card('meo 1')+'</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>',{url:'https://m.youtube.com/results?search_query=piano',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,d=w.document;Object.defineProperty(w,'innerHeight',{value:500});
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx'],hideChannels:[],showKeywords:[],showChannels:[]})));
  const C=d.querySelector('ytm-section-list-renderer');
  await sleep(400);
  C.classList.add('ytf-keyword-hidden');   /* hidden by something else: no data-ytf-qb */
  ok(!C.hasAttribute('data-ytf-qb'),'precondition: the container carries no qb mark');
  w.history.pushState({},'','/results?search_query=guitar');w.dispatchEvent(new w.Event('yt-navigate-finish'));
  await sleep(600);
  ok(C.classList.contains('ytf-keyword-hidden'),'clean query: a container hidden for another reason stays hidden');
  w.history.pushState({},'','/results?search_query='+encodeURIComponent('zzqx a'));w.dispatchEvent(new w.Event('yt-navigate-finish'));await sleep(500);
  ok(C.getAttribute('data-ytf-qb')==='1','blocked query: container marked data-ytf-qb');
  w.history.pushState({},'','/results?search_query=guitar');w.dispatchEvent(new w.Event('yt-navigate-finish'));await sleep(500);
  ok(!C.hasAttribute('data-ytf-qb')&&!C.classList.contains('ytf-keyword-hidden'),'blocked -> clean: marked container shown and mark removed');
  w.close();console.log(fails?'FAIL search-qb-scope':'PASS search-qb-scope');process.exit(fails?1:0);
})();
