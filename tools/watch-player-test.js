/* Desktop watch player (real captured DOM, tools/fixtures/watch-player-desktop.html.gz):
   autoplay toggle gets switched off exactly once, and the end-cards toggle hides the cards button/teaser. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const J=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{let fail=0;const chk=(n,c,d)=>{if(!c)fail++;console.log((c?'PASS ':'FAIL ')+n+(c?'':' '+JSON.stringify(d)))};
 const h=zlib.gunzipSync(fs.readFileSync(path.join(__dirname,'fixtures','watch-player-desktop.html.gz'))).toString('utf8');
 const dom=new JSDOM(h,{url:'https://www.youtube.com/watch?v=aqz-KE-bpKQ',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 const w=dom.window,d=w.document;const t=d.querySelector('.ytp-autonav-toggle-button');
 let clicks=0;t.addEventListener('click',()=>{clicks++;t.setAttribute('aria-checked','false')});
 chk('fixture has the real autonav toggle, checked',!!t&&t.getAttribute('aria-checked')==='true',{});
 w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(J.selectors)).replace('__YTF_CONFIG__',JSON.stringify({keywords:[],hideChannels:[],showKeywords:[],showChannels:[],disableAutoplay:true,hideEndcards:true})));
 await sleep(600);
 chk('autoplay toggle clicked once and left off',clicks===1&&t.getAttribute('aria-checked')==='false',{clicks});
 chk('html has ytf-hide-endcards',d.documentElement.classList.contains('ytf-hide-endcards'),{});
 const rules=[];for(const m of J.css.replace(/\/\*[\s\S]*?\*\//g,'').matchAll(/([^{}]+)\{[^}]*display:\s*none\s*!important[^}]*\}/g))for(const s of m[1].split(','))rules.push(s.trim());
 const hs=new Set();for(const r of rules){const m=r.match(/^html\.ytf-hide-endcards\s+(.*)$/);if(m)d.querySelectorAll(m[1]).forEach(e=>hs.add(e))}
 for(const sel of ['.ytp-cards-button','.ytp-cards-teaser']){const e=d.querySelector(sel);chk('endcards hides '+sel,!!e&&hs.has(e),{present:!!e})}
 console.log(fail?fail+' FAILED':'ALL PASS');process.exit(fail?1:0)})();
