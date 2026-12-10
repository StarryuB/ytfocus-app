/* RED test: does the page script match keywords against the WHOLE aria-label of a real Short card (tail ", 14 thousand views - play Short") or only the title?
   A real Short card (channel-shorts fixture) has an EMPTY title text node; the title lives only in h3[aria-label] = "<title>, N thousand views - play Short". scanCard falls back to that aria-label.
   JSON side (not run here, read from JsonFilter.textOf): reelItemRenderer keywords are judged on headline/title keys only, so the tail never matches there.
   Usage: NODE_PATH=<jsdom> node tools/aria-suffix-bleed-test.js   (INJ=<injection.js>) */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const d0=new JSDOM(zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-shorts.html.gz'))).toString()).window.document;
const card=[...d0.querySelectorAll('ytm-rich-item-renderer')].find(e=>e.querySelector('ytm-shorts-lockup-view-model')&&e.querySelector('h3[aria-label]')&&!(e.querySelector('h3[aria-label]').textContent||'').trim());
const aria=card.querySelector('h3[aria-label]').getAttribute('aria-label');
const title=aria.replace(/,\s*[\d.,]+\s*\w*\s*views?.*$/i,'');
const w8=ms=>new Promise(r=>setTimeout(r,ms));let bad=0;
async function run(kw){const dom=new JSDOM('<!doctype html><body><div id="a">'+card.outerHTML+'</div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
 const w=dom.window,c=w.document.querySelector('ytm-rich-item-renderer');
 w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kw?[kw]:[],showKeywords:[],showOnChannels:true,hideShorts:false})));await w8(400);
 const h=c.classList.contains('ytf-keyword-hidden');w.close();return h}
(async()=>{console.log('real Short aria-label: '+JSON.stringify(aria)+'\n  title part: '+JSON.stringify(title));
 const inTitle=w=>title.toLowerCase().includes(w);
 const words=[title.split(/\s+/).find(x=>x.length>4)||'blender','views','play','short','thousand','14','- play'];
 for(const kw of words){const want=inTitle(kw.toLowerCase());const h=await run(kw);const ok=h===want;if(!ok)bad++;console.log((ok?'ok  ':'RED ')+'keyword "'+kw+'": in title='+want+' hidden='+h)}
 console.log(bad?'RED aria-suffix-bleed: '+bad:'GREEN aria-suffix-bleed');process.exit(bad?1:0)})();
