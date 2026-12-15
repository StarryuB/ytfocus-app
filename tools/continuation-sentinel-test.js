// The infinite-scroll sentinel must survive the filter. Measured 2026-12-12 on real YouTube: after the filter hid the block
// that held ytm-continuation-item-renderer (the sentinel went to height 0 inside a display:none block), no continuation
// arrived for 18 s. With the sentinel left alive, the same page pulled 60 -> 155 cards in six scroll rounds.
// Run: node tools/continuation-sentinel-test.js
const fs=require('fs'),path=require('path');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(path.join(root,'filters','filters.json')?fs.readFileSync(path.join(root,'filters','filters.json'),'utf8'):'{}').selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ck=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
const card=t=>'<ytm-video-with-context-renderer><a href="/watch?v=x1"></a><h3>'+t+'</h3></ytm-video-with-context-renderer>';
function page(html,cfg){
  const dom=new JSDOM('<!doctype html><html lang="en"><body>'+html+'</body></html>',{url:'https://m.youtube.com/results?search_query=rain+sounds',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  return {w,d:w.document,dom};
}
(async()=>{
  /* every card matches, so the old rule hid the whole section and the sentinel with it */
  const html='<ytm-section-list-renderer id="sec">'+card('asmr rain one')+card('asmr rain two')+'<ytm-continuation-item-renderer id="sen"></ytm-continuation-item-renderer></ytm-section-list-renderer>';
  const a=page(html,{keywords:['asmr'],hideChannels:[],showKeywords:[],showChannels:[]});
  await sleep(1200); a.d.body.appendChild(a.d.createElement('div')); await sleep(900);
  const sec=a.d.getElementById('sec'), sen=a.d.getElementById('sen');
  ck('the block that holds the sentinel is NOT hidden', !sec.classList.contains('ytf-keyword-hidden'));
  ck('the sentinel is not inside a hidden node', !sen.closest('.ytf-keyword-hidden'));
  ck('the matching cards are still hidden', a.d.querySelectorAll('ytm-video-with-context-renderer.ytf-keyword-hidden').length===2,
     'hidden='+a.d.querySelectorAll('ytm-video-with-context-renderer.ytf-keyword-hidden').length);
  a.dom.window.close();

  /* a card that no longer matches comes back, and with a visible card the spacer is dropped */
  const b=page(html,{keywords:['asmr'],hideChannels:[],showKeywords:[],showChannels:[]});
  await sleep(1200);
  const c0=b.d.querySelector('ytm-video-with-context-renderer');
  c0.querySelector('h3').textContent='rain sounds only';
  b.d.body.appendChild(b.d.createElement('div')); await sleep(1200);
  ck('a card that no longer matches is shown again', !c0.classList.contains('ytf-keyword-hidden'));
  ck('with a visible card there is no spacer', !b.d.getElementById('ytf-fill'));
  b.dom.window.close();

  console.log(fails?'FAIL '+fails:'OK');
  process.exit(fails?1:0);
})().catch(e=>{console.error('FAIL harness',e);process.exit(1)});
