// "Results hidden / Blocked by the YTFocus keyword filter" notice language. Decision: in-page text follows the YouTube page
// language, so hl=vi (URL, cookie PREF, or html lang, set at any time) must give Vietnamese.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
async function mk(o){
  const dom=new JSDOM('<!doctype html><html'+(o.lang!==undefined?' lang="'+o.lang+'"':'')+'><body><ytm-search><ytm-section-list-renderer id="r"></ytm-section-list-renderer></ytm-search></body></html>',{url:o.url,runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;
  if(o.cookie) w.document.cookie=o.cookie;
  w.eval(code);
  return w;
}
function addCards(w,n){for(let i=0;i<n;i++){const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>zzqx video '+i+'</h3>';w.document.getElementById('r').appendChild(e)}}
const tick=()=>new Promise(r=>setTimeout(r,400));
const text=w=>{const n=w.document.getElementById('ytf-blocked-notice');return n?n.textContent:null};
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const VI='Kết quả đã bị ẩn',EN='Results hidden';
(async()=>{
 const U='https://m.youtube.com/results?search_query=x';
 let w=await mk({lang:'vi',url:U});addCards(w,3);await tick();
 ok((text(w)||'').indexOf(VI)===0,'html lang=vi: Vietnamese, got '+JSON.stringify(text(w)));
 w=await mk({lang:'en',url:U});addCards(w,3);await tick();
 ok((text(w)||'').indexOf(EN)===0,'html lang=en, no hl: English, got '+JSON.stringify(text(w)));
 w=await mk({lang:'en',url:U+'&hl=vi'});addCards(w,3);await tick();
 ok((text(w)||'').indexOf(VI)===0,'url hl=vi: Vietnamese, got '+JSON.stringify(text(w)));
 w=await mk({lang:'en',url:U+'&hl=vi-VN'});addCards(w,3);await tick();
 ok((text(w)||'').indexOf(VI)===0,'url hl=vi-VN: Vietnamese, got '+JSON.stringify(text(w)));
 // lang attribute set only after the script ran (document_start): decided when the notice is built, not at injection
 w=await mk({url:U});w.document.documentElement.setAttribute('lang','vi-VN');addCards(w,3);await tick();
 ok((text(w)||'').indexOf(VI)===0,'html lang set after injection: Vietnamese, got '+JSON.stringify(text(w)));
 // hl=vi on the first page, then an in-page navigation drops hl from the URL
 w=await mk({lang:'en',url:'https://m.youtube.com/?hl=vi'});w.history.pushState({},'','/results?search_query=x');addCards(w,3);await tick();
 ok((text(w)||'').indexOf(VI)===0,'hl=vi seen at load, SPA nav drops it: Vietnamese, got '+JSON.stringify(text(w)));
 // PREF cookie carries hl
 w=await mk({lang:'en',url:U,cookie:'PREF=f6=40000000&hl=vi&tz=Asia.Saigon'});addCards(w,3);await tick();
 ok((text(w)||'').indexOf(VI)===0,'cookie PREF hl=vi: Vietnamese, got '+JSON.stringify(text(w)));
 w=await mk({lang:'en',url:U,cookie:'PREF=f6=40000000&hl=en&tz=Asia.Saigon'});addCards(w,3);await tick();
 ok((text(w)||'').indexOf(EN)===0,'cookie PREF hl=en: English, got '+JSON.stringify(text(w)));
 // sub-text and the Filtering hint follow the same decision
 w=await mk({lang:'en',url:U+'&hl=vi'});addCards(w,3);await tick();
 const n=w.document.getElementById('ytf-blocked-notice');
 ok(n&&n.textContent.indexOf('Bị chặn bởi bộ lọc từ khóa YTFocus')>0,'sub-text Vietnamese too');
 console.log(fail?'FAILED '+fail:'PASS notice-lang');process.exit(fail?1:0)})();
