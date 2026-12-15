/* SYNTHETIC fixture, not a real capture. For flags no committed capture covers, one element per css selector is generated from filters.json itself
   (tag/#id/.class/[attr] compounds, descendant chain as nested parents, :has(x) as a child), then the real injection.js runs on it.
   Checks per generated element: flag alone ON -> computed display:none; all flags OFF -> not hidden. Proves the gate class + css rule wiring only;
   says nothing about whether YouTube really renders those nodes (that needs a capture). See tools/page-gates-test.js for real captures. */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FLAGS={};{const m=src.match(/var FLAGS = \{([\s\S]*?)\};/)[1];for(const x of m.matchAll(/(\w+):\s*'([\w-]+)'/g))FLAGS[x[1]]=x[2]}
const css=fl.css.replace(/\/\*[\s\S]*?\*\//g,'');
const rules=[...css.matchAll(/([^{}]+)\{([^{}]*)\}/g)].filter(m=>/display\s*:\s*none/.test(m[2])).map(m=>m[1].split(',').map(s=>s.trim()));
const selsFor=cls=>rules.flat().filter(s=>new RegExp('^html(\\.[\\w-]+|\\[[^\\]]+\\])*\\.'+cls+'(?![\\w-])').test(s));
/* flags covered by real captures in page-gates-test.js are skipped */
const REAL=new Set(['hideHome','hideShorts','hideHeader','hideSubscriptions','hideRecommended','hideComments','hideVideoInfo','hideActionBar','hideChannelBar','hideCommentAvatars']);
let bad=0;const t=(n,ok,x)=>{if(!ok)bad++;if(!ok||process.env.V)console.log((ok?'PASS ':'FAIL ')+n+(x?' '+x:''))};
function mk(d,compound){
  const m=compound.match(/^([a-z][\w-]*)?/);const el=d.createElement(m[1]||'div');let rest=compound.slice(m[0].length);
  while(rest){
    let x;
    if(x=rest.match(/^#([\w-]+)/))el.id=x[1];
    else if(x=rest.match(/^\.([\w-]+)/))el.classList.add(x[1]);
    else if(x=rest.match(/^\[([\w-]+)(?:([*^$]?=)"([^"]*)")?\]/)){const v=x[3]===undefined?'':(x[2]==='^='?x[3]+'x':x[3]);el.setAttribute(x[1],v)}
    else if(x=rest.match(/^:has\((.+?)\)(?=$|:)/)){el.appendChild(mk(d,x[1]))}
    else throw new Error('cannot build '+compound+' at '+rest);
    rest=rest.slice(x[0].length);
  }
  return el;
}
function build(d,sel){ /* sel without the leading html... part; descendant chain */
  const parts=sel.split(/\s+(?![^(]*\))/).filter(Boolean);
  const els=parts.map(p=>mk(d,p));for(let i=0;i<els.length-1;i++)els[i].appendChild(els[i+1]);
  return {top:els[0],leaf:els[els.length-1]};
}
async function load(url,on,sels,pageClasses){
  const dom=new JSDOM('<!doctype html><html><head></head><body></body></html>',{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const d=dom.window.document;
  /* a rule may be gated on a second class on <html> that the page script sets (ytf-mix-page on a Mix page): the
     fixture has to be in that page state, exactly like the real page, or the rule is being tested out of context */
  for(const c of pageClasses||[])d.documentElement.classList.add(c);const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  const leaves=[];for(const s of sels){const {top,leaf}=build(d,s);d.body.appendChild(top);leaves.push([s,leaf])}
  const cfg={keywords:[],showKeywords:[],showOnChannels:true};for(const k of Object.keys(FLAGS))cfg[k]=on.includes(k);
  try{dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'))}catch(e){console.log('NOTE eval threw '+e.message.slice(0,80))}
  await new Promise(r=>setTimeout(r,150));
  return {w:dom.window,leaves};
}
(async()=>{
  let total=0;
  for(const k of Object.keys(FLAGS)){
    if(REAL.has(k))continue;const full=selsFor(FLAGS[k]);if(!full.length)continue;
    for(const s of full){
      const attr=(s.match(/data-ytf-page="(\w+)"/)||[])[1];
      const pageClasses0=[...((s.match(/^html((?:\.[\w-]+|\[[^\]]+\])*)\s/)||[,''])[1]).matchAll(/\.([\w-]+)/g)].map(m=>m[1]).filter(c=>c!==FLAGS[k]);
      const url=attr==='explore'?'https://m.youtube.com/feed/explore':attr==='subscriptions'?'https://m.youtube.com/feed/subscriptions':pageClasses0.indexOf('ytf-mix-page')>=0?'https://m.youtube.com/watch?v=abc&list=RDabc':'https://m.youtube.com/watch?v=abc';
      const inner=s.replace(/^html(\.[\w-]+|\[[^\]]+\])*\s*/,'');
      /* the flag class is the one under test; any other class in the html prefix is page state (e.g. ytf-mix-page) */
      const htmlPrefix=(s.match(/^html((?:\.[\w-]+|\[[^\]]+\])*)\s/)||[,''])[1];
      const pageClasses=[...htmlPrefix.matchAll(/\.([\w-]+)/g)].map(m=>m[1]).filter(c=>c!==FLAGS[k]);
      let on,off;try{on=await load(url,[k],[inner],pageClasses);off=await load(url,[],[inner],pageClasses)}catch(e){t(k+' '+s,false,e.message);continue}
      total++;
      const [,l1]=on.leaves[0],[,l0]=off.leaves[0];
      t(k+' ON hides  '+inner,on.w.getComputedStyle(l1).display==='none',attr?'(page '+on.w.document.documentElement.getAttribute('data-ytf-page')+')':'');
      t(k+' OFF shows '+inner,off.w.getComputedStyle(l0).display!=='none');
    }
  }
  console.log('synthetic selectors checked: '+total);
  console.log(bad?'FAILED':'ALL PASS');process.exit(bad?1:0);
})();
