/* RED/GREEN test, VI part of bug #7: does the page script match keywords against the WHOLE aria-label of a Short card when the page language is vi?
   Fixture: tests/dom-regression/fixtures/shorts-vi-aria.html.gz = 3 REAL <ytm-shorts-lockup-view-model> cards captured by the rig from m.youtube.com/@YouTube/shorts?hl=vi&gl=VN
   (rig-a /data/shared/ytf-critic/fixtures/shorts_vi_aria.html). Real aria-label on the h3 child (EMPTY text node): "<title>, 10 nghin luot xem – phat video ngan" (with diacritics, EN DASH U+2013, no word "Short").
   NOT real: the <ytm-rich-item-renderer> wrapper around each card (the capture holds the bare lockup; the wrapper is copied from the real channel-shorts fixture structure) and the keyword list. Magnitude words other than "nghin" (trieu, ty) and a count with no magnitude are NOT in the capture:
   they are checked in the SYNTHETIC cases at the end (labelled), generated from the real tail by changing only the number/magnitude word.
   Usage: NODE_PATH=<jsdom> node tools/aria-suffix-bleed-vi-test.js   (INJ=<injection.js>) */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const d0=new JSDOM(zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/shorts-vi-aria.html.gz'))).toString()).window.document;
const real=[...d0.querySelectorAll('ytm-shorts-lockup-view-model')].map(e=>e.outerHTML);
const TAIL_RE=/,\s*[\d.,]+\s*\S*\s*l\u01b0\u1ee3t xem\s*[\u2013-]\s*ph\u00e1t video ng\u1eafn\s*$/i;
const w8=ms=>new Promise(r=>setTimeout(r,ms));let bad=0;
async function run(html,kw){const dom=new JSDOM('<!doctype html><body><div id="a"><ytm-rich-item-renderer>'+html+'</ytm-rich-item-renderer></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
 const w=dom.window,c=w.document.querySelector('ytm-rich-item-renderer');
 w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kw?[kw]:[],showKeywords:[],showOnChannels:true,hideShorts:false})));await w8(400);
 const h=c.classList.contains('ytf-keyword-hidden');w.close();return h}
const ariaOf=html=>{const d=new JSDOM('<body>'+html).window.document;return d.querySelector('h3[aria-label]').getAttribute('aria-label')};
async function check(label,html,title,words){const aria=ariaOf(html);console.log(label+' aria-label: '+JSON.stringify(aria)+'\n  title part: '+JSON.stringify(title));
 for(const kw of words){const want=title.toLowerCase().includes(kw.toLowerCase());const h=await run(html,kw);const ok=h===want;if(!ok)bad++;console.log((ok?'ok  ':'RED ')+'keyword "'+kw+'": in title='+want+' hidden='+h)}}
(async()=>{
 if(real.length!==3){console.log('fixture should hold 3 real cards, got '+real.length);process.exit(2)}
 for(let i=0;i<real.length;i++){const aria=ariaOf(real[i]);const title=aria.replace(TAIL_RE,'');
  if(title===aria){console.log('test bug: tail regex of the TEST did not cut the real aria-label '+i);process.exit(2)}
  const tw=title.split(/\s+/).filter(x=>x.length>4)[0];
  await check('REAL card '+(i+1),real[i],title,[tw,'l\u01b0\u1ee3t','xem','ph\u00e1t','video','ng\u1eafn','ngh\u00ecn','10','xem \u2013','\u2013 ph\u00e1t','l\u01b0\u1ee3t xem'])}
 /* SYNTHETIC: same real card, only the number/magnitude of the tail changed */
 const base=real[0],a0=ariaOf(base);
 for(const tail of [', 1,2 tri\u1ec7u l\u01b0\u1ee3t xem \u2013 ph\u00e1t video ng\u1eafn',', 3 t\u1ef7 l\u01b0\u1ee3t xem \u2013 ph\u00e1t video ng\u1eafn',', 512 l\u01b0\u1ee3t xem \u2013 ph\u00e1t video ng\u1eafn']){
  const t0=a0.replace(TAIL_RE,''),html=base.split(a0).join(t0+tail);
  await check('SYNTHETIC tail',html,t0,['l\u01b0\u1ee3t','xem','ph\u00e1t','video','ng\u1eafn','tri\u1ec7u','t\u1ef7','512'].concat([t0.split(/\s+/).filter(x=>x.length>4)[0]]))}
 console.log(bad?'RED aria-suffix-bleed-vi: '+bad:'GREEN aria-suffix-bleed-vi');process.exit(bad?1:0)})();
