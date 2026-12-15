// inapt-sweep: the hideInapt scope on the COMMITTED real captures only (no live YouTube, no Kotlin).
// Scope swept, the four things hideInapt is meant to take out:
//   1. ad containers      (ad-slot, in-feed-ad, promoted sparkles, display ad, brand video, search pyv, companion slot, Ads panel)
//   2. Ad / Sponsored labels (a leaf whose text or aria-label is exactly Ad, Ads, Sponsored, Promoted, Quảng cáo, Tài trợ)
//   3. ad click links     (a[href] or iframe[src] to googleadservices / doubleclick / /pagead/ / aclk / adurl)
//   4. junk in feed and sidebar (feed nudge, promo banner, meal bar)
// Per page it reports: scope elements found, how many the shipped rules hide, how many YouTube itself hides,
// what still leaks, and whether the rules touch anything outside the scope (collateral hiding).
// Control run: same page with hideInapt off -> the rule, not something else, has to be what hides.
// Run: node tools/inapt-sweep.js            (table)
//      node tools/inapt-sweep.js --json     (machine output; inapt-sweep-test.js pins these numbers)
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require('jsdom');

const raw=f=>{let b=fs.readFileSync(f);if(f.endsWith('.gz'))b=zlib.gunzipSync(b);return b.toString();};
const fixtures=()=>{
  const out=[];
  for(const d of ['tests/dom-regression/fixtures','tests/dom-regression/fixtures/wire','tools/fixtures']){
    const p=path.join(root,d);if(!fs.existsSync(p))continue;
    for(const f of fs.readdirSync(p).sort())if(/\.html(\.gz)?$/.test(f))out.push({dir:d,file:f,path:path.join(p,f),name:f.replace(/\.html(\.gz)?$/,'')});
  }
  return out;
};

/* ---- scope detectors, independent of the rules under test ---- */
const AD_TAG=/(^|[-_])(ad-slot|in-feed-ad|promoted|sparkles|display-ad|brand-video|search-pyv|companion-slot|ads-engagement)/i;
const JUNK_TAG=/(^|[-_])(feed-nudge|mealbar-promo|statement-banner)/i;
const BADGE_TEXT=/^(ad|ads|sponsored|promoted|quảng cáo|được tài trợ|tài trợ|được tài trợ bởi|bài viết được tài trợ)$/i;
const AD_HREF=/googleadservices|googlesyndication|doubleclick|adclick|\/pagead\/|aclk|[?&]adurl=/i;

function scopeElements(d){
  const hits=[];
  for(const el of d.querySelectorAll('*')){
    const tag=el.tagName.toLowerCase();
    let kind=null;
    if(AD_TAG.test(tag))kind='ad-container';
    else if(JUNK_TAG.test(tag))kind='junk';
    else if(tag==='iframe'&&AD_HREF.test(el.getAttribute('src')||''))kind='ad-iframe';
    else if(tag==='a'&&AD_HREF.test(el.getAttribute('href')||''))kind='ad-link';
    else if(el.children.length===0){
      const t=(el.textContent||'').trim();
      if(t&&t.length<=30&&BADGE_TEXT.test(t))kind='ad-label';
      else{const al=(el.getAttribute('aria-label')||'').trim();if(al&&al.length<=30&&BADGE_TEXT.test(al))kind='ad-label';}
    }
    if(kind)hits.push({el,kind,tag});
  }
  return hits;
}

function hideInaptSelectors(){
  const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
  const sels=new Set();
  for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(',')){
    const q=p.trim();
    if(q.startsWith('html.ytf-hide-inapt '))sels.add(q.slice('html.ytf-hide-inapt '.length).trim());
  }
  return [...sels];
}

/* an element is hidden by our rules when it, or an ancestor, is matched by a hideInapt selector, or carries a class the
   page script adds (ytf-inapt-hidden for the junk nudge, ytf-keyword-hidden for keywords) */
function matchedNodes(d,sels,preHidden){
  const set=new Set();
  for(const s of sels){try{for(const el of d.querySelectorAll(s))set.add(el);}catch(e){}}
  for(const el of d.querySelectorAll('.ytf-inapt-hidden, .ytf-keyword-hidden'))if(!preHidden.has(el))set.add(el);
  return set;
}
function pageHides(el,node,matched){
  for(let n=el;n&&n.nodeType===1;n=n.parentElement)if(matched.has(n))return true;
  return false;
}
function pageHidesBySelf(el,win){
  let css=false;
  try{css=win.getComputedStyle(el).display==='none';}catch(e){css=null;}
  let inline=false;
  for(let n=el;n&&n.nodeType===1;n=n.parentElement){if(n.style&&n.style.display==='none'){inline=true;break;}}
  return {css,inline};
}

const wait=ms=>new Promise(r=>setTimeout(r,ms));

async function sweepPage(fx,cfg,sels){
  const name=fx.file;
  const url=/desk/.test(name)?'https://www.youtube.com/':'https://m.youtube.com/';
  const dom=new JSDOM(raw(fx.path),{url,runScripts:'outside-only',pretendToBeVisual:true});
  const {window}=dom,d=window.document;
  const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
  const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
  const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
  /* two captures (watch-mix-dom, watch-mix-mobile) were taken with the filter running: their cards already carry
     ytf-keyword-hidden. Those are not ours, so they do not count as a match of this run. */
  const preHidden=new Set(d.querySelectorAll('.ytf-inapt-hidden, .ytf-keyword-hidden'));
  const st=d.createElement('style');st.textContent=css;d.head.appendChild(st);
  try{window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));}
  catch(e){/* the page script refuses some capture shapes; the CSS rules still apply */}
  await wait(250);
  const scope=scopeElements(d);
  const matched=cfg.hideInapt?matchedNodes(d,sels,preHidden):new Set();
  const rows=scope.map(({el,kind,tag})=>{
    const byRule=pageHides(el,el,matched);
    const self=pageHidesBySelf(el,window);
    return {kind,tag,text:(el.textContent||'').replace(/\s+/g,' ').trim().slice(0,40),
      byRule,byPage:!byRule&&(self.css===true||self.inline),hidden:byRule||self.css===true||self.inline};
  });
  // collateral: a node the rules match that is neither a scope element nor an ancestor of one
  const inScope=new Set(scope.map(s=>s.el));
  let collateral=0;
  for(const n of matched){let isScope=inScope.has(n)||[...inScope].some(s=>n.contains(s));if(!isScope)collateral++;}
  const out={page:name,dir:fx.dir,total:rows.length,
    hidden:rows.filter(r=>r.hidden).length,byRule:rows.filter(r=>r.byRule).length,
    byPage:rows.filter(r=>r.byPage).length,matchedNodes:matched.size,collateral,
    leaked:rows.filter(r=>!r.hidden).map(r=>({kind:r.kind,tag:r.tag,text:r.text})),
    hiddenList:rows.filter(r=>r.hidden).map(r=>r.tag),
    kinds:rows.reduce((a,r)=>(a[r.kind]=(a[r.kind]||0)+1,a),{})};
  dom.window.close();
  return out;
}

async function run(){
  const sels=hideInaptSelectors();
  const on={hideInapt:true,hideHome:false,hideSidebar:false,hideShorts:false,hideMixes:false,hidePlaylist:false,
    hideInaptShelves:false,hideComments:false,hideMerch:false,hideExplore:false,hideSubscriptions:false,
    keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};
  const off=Object.assign({},on,{hideInapt:false});
  const pages=[];
  for(const fx of fixtures()){
    const p=await sweepPage(fx,on,sels);
    if(p.total){const c=await sweepPage(fx,off,sels);p.off={byRule:c.byRule,matchedNodes:c.matchedNodes,hidden:c.hidden};}
    pages.push(p);
  }
  return {selectors:sels,pages};
}

module.exports={run,scopeElements,fixtures,hideInaptSelectors};
if(require.main===module){
  run().then(r=>{
    if(process.argv.includes('--json')){process.stdout.write(JSON.stringify(r,null,1));return;}
    console.log('hideInapt selectors under test: '+r.selectors.length);
    console.log('page'.padEnd(40)+'scope  rule  page  leak  match  collat  off');
    let t=0,h=0,byRule=0;
    for(const p of r.pages){
      t+=p.total;h+=p.hidden;byRule+=p.byRule;
      if(!p.total)continue;
      console.log(p.page.padEnd(40)+String(p.total).padEnd(7)+String(p.byRule).padEnd(6)+String(p.byPage).padEnd(6)
        +String(p.leaked.length).padEnd(6)+String(p.matchedNodes).padEnd(7)+String(p.collateral).padEnd(8)+(p.off?p.off.byRule:'-'));
      for(const l of p.leaked)console.log('    LEAK '+l.kind+' <'+l.tag+'> '+JSON.stringify(l.text));
    }
    console.log('---');
    console.log('pages swept: '+r.pages.length+' ('+r.pages.filter(p=>!p.total).length+' with no hideInapt-scope element)');
    console.log('scope elements: '+t+', hidden by the rule: '+byRule+', hidden by YouTube itself: '+(h-byRule)+', leaked: '+(t-h));
    console.log('collateral (matched outside the scope): '+r.pages.reduce((a,p)=>a+p.collateral,0));
  });
}
