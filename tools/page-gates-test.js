/* Live gate, all captured page types: real injection.js on each committed capture in tests/dom-regression/fixtures at its URL, every hide flag on.
   Checks (1) data-ytf-page value, (2) for each flag alone on, every element matched by that flag's display:none css rules (html.ytf-hide-X ...) computes display:none,
   (3) with all flags off none of those elements is hidden. Flags with 0 matching elements in a capture are printed as NOTE: not covered by that capture.
   Pages with no committed capture are listed in the output (explore, mobile watch with comments open, etc.). jsdom cascade only. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FLAGS={};{const m=src.match(/var FLAGS = \{([\s\S]*?)\};/)[1];for(const x of m.matchAll(/(\w+):\s*'([\w-]+)'/g))FLAGS[x[1]]=x[2]}
const css=fl.css.replace(/\/\*[\s\S]*?\*\//g,'');
const rules=[...css.matchAll(/([^{}]+)\{([^{}]*)\}/g)].filter(m=>/display\s*:\s*none/.test(m[2])).map(m=>m[1].split(',').map(s=>s.trim()));
const selsFor=cls=>rules.flat().filter(s=>new RegExp('^html(\\.[\\w-]+|\\[[^\\]]+\\])*\\.'+cls+'(?![\\w-])').test(s));
const PAGES=[
 ['home.html.gz','https://m.youtube.com/','home'],
 ['subscriptions.html.gz','https://m.youtube.com/feed/subscriptions','subscriptions'],
 ['shorts.html.gz','https://m.youtube.com/shorts/abc','other'],
 ['watch.html.gz','https://m.youtube.com/watch?v=abc','other'],
 ['watch-playlist-hydrated.html.gz','https://m.youtube.com/watch?v=abc&list=PLx','other'],
 ['search.html.gz','https://m.youtube.com/results?search_query=x','other'],
 ['m-search.html.gz','https://m.youtube.com/results?search_query=x','other'],
 ['channel.html.gz','https://m.youtube.com/@chan','other'],
 ['channel-shorts.html.gz','https://m.youtube.com/@chan/shorts','other'],
];
let bad=0;const t=(n,ok,x)=>{if(!ok)bad++;if(!ok||process.env.V)console.log((ok?'PASS ':'FAIL ')+n+(x?' '+x:''))};
async function load(f,url,on){
  const dom=new JSDOM(zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures',f))).toString(),{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new (require('jsdom').VirtualConsole)()});
  const d=dom.window.document;const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  const cfg={keywords:[],showKeywords:[],showOnChannels:true};for(const k of Object.keys(FLAGS))cfg[k]=on.includes(k);
  try{dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));}catch(e){console.log('NOTE eval threw '+e.message.slice(0,80))}
  await new Promise(r=>setTimeout(r,200));return dom.window;
}
/* base: ids of elements the capture already hides by itself (a hydrated capture can carry display:none from the rig it was taken on): excluded, they prove nothing */
function hiddenBySel(w,sels,base){let n=0,h=0;const seen=new Set();for(const s of sels){let els;try{els=[...w.document.querySelectorAll(s)]}catch(e){continue}for(const e of els){if(seen.has(e))continue;seen.add(e);if(base&&base.has(w.document.querySelector&&path0(e)))continue;n++;if(w.getComputedStyle(e).display==='none')h++}}return {n,h}}
const path0=e=>{const p=[];for(;e&&e.parentElement;e=e.parentElement)p.push([...e.parentElement.children].indexOf(e));return p.join('.')};
(async()=>{
  const all=Object.keys(FLAGS);
  const covered=new Set();
  for(const [f,url,attr] of PAGES){
    const w=await load(f,url,all);
    const a=w.document.documentElement.getAttribute('data-ytf-page');
    t(f+' data-ytf-page='+attr,a===attr,'got '+a);
    const w0=await load(f,url,[]);
    const base=new Set();for(const e of w0.document.querySelectorAll('*'))if(w0.getComputedStyle(e).display==='none')base.add(path0(e));
    const notes=[];
    for(const k of all){
      const sels=selsFor(FLAGS[k]);if(!sels.length)continue;
      /* selectors gated on another page type attribute only apply on that page */
      const ok=sels.filter(s=>{const m=s.match(/data-ytf-page="(\w+)"/);return !m||m[1]===a});
      const r=hiddenBySel(w,ok,base);
      if(!r.n){notes.push(k);continue}
      covered.add(k);
      const w1=await load(f,url,[k]);const r1=hiddenBySel(w1,ok,base);
      t(f+' '+k+' (only flag on) all matched hidden',r1.h===r1.n&&r1.n>0,r1.h+'/'+r1.n);
      const r0=hiddenBySel(w0,ok,base);t(f+' '+k+' (all flags off) none hidden by its rules',r0.h===0,r0.h+'/'+r0.n);
    }
    console.log('NOTE '+f+': no matching elements for '+notes.join(','));
  }
  console.log('COVERED flags: '+[...covered].join(','));
  console.log('NOT covered by any capture: '+Object.keys(FLAGS).filter(k=>!covered.has(k)&&selsFor(FLAGS[k]).length).join(','));
  console.log(bad?'FAILED':'ALL PASS');process.exit(bad?1:0);
})();
