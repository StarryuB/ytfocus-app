/* Watch page selector test: real captured watch DOM (mobile + desktop, live + mix, tools/fixtures/watch-*.html.gz).
   For each Unhook toggle, the toggle's css rules (filters/filters.json "css") must hide the named element (or an ancestor of it).
   Run: node tools/watch-selectors-test.js  (needs jsdom, e.g. NODE_PATH=tests/dom-regression/node_modules) */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).css;
const rules=[];for(const m of css.replace(/\/\*[\s\S]*?\*\//g,'').matchAll(/([^{}]+)\{[^}]*display:\s*none\s*!important[^}]*\}/g))for(const s of m[1].split(','))rules.push(s.trim());
function load(n){const h=zlib.gunzipSync(fs.readFileSync(path.join(__dirname,'fixtures',n+'.html.gz'))).toString('utf8');return new JSDOM(h,{virtualConsole:new VirtualConsole()}).window.document}
function hiddenSet(doc,toggle){const out=new Set();for(const r of rules){const m=r.match(/^html\.(ytf-[a-z-]+)(\[[^\]]*\])?\s+(.*)$/);if(!m||m[1]!==toggle)continue;try{doc.querySelectorAll(m[3]).forEach(e=>out.add(e))}catch(e){}}return out}
function covered(doc,toggle,sel){const hs=hiddenSet(doc,toggle);const els=[...doc.querySelectorAll(sel)];if(!els.length)return {n:0,ok:false};
 const bad=els.filter(e=>{for(let x=e;x;x=x.parentElement)if(hs.has(x))return false;return true});return {n:els.length,ok:bad.length===0,bad:bad.length}}
const CASES=[
 // [fixture, toggle, selector that must be hidden, note]
 ['watch-live-mobile','ytf-hide-comments','yt-carousel-title-view-model','mobile: "Comments" carousel header must go with the teaser'],
 ['watch-live-mobile','ytf-hide-comments','comments-entry-point-teaser-view-model','mobile comments teaser'],
 ['watch-live-mobile','ytf-hide-recommended','ytm-video-with-context-renderer','mobile related cards'],
 ['watch-live-mobile','ytf-hide-videoinfo','yt-video-metadata-view-model','mobile title/metadata'],
 ['watch-live-mobile','ytf-hide-header','ytm-home-logo','mobile top bar: the logo goes; the search box and button stay (tools/header-search-test.js)'],
 ['watch-mix-mobile','ytf-hide-comments','yt-carousel-title-view-model','mobile (mix) comments header'],
 ['watch-live-desktop','ytf-hide-sidebar','#secondary','desktop sidebar'],
 ['watch-live-desktop','ytf-hide-chat','#chat-container','desktop live chat'],
 ['watch-live-desktop','ytf-hide-comments','ytd-comments','desktop comments'],
 ['watch-live-desktop','ytf-hide-comments','ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-comments-section"]','desktop comments panel (opens from the narrow layout)'],
 ['watch-live-desktop','ytf-hide-merch','ytd-merch-shelf-renderer','desktop merch shelf'],
 ['watch-live-desktop','ytf-hide-merch','ytd-engagement-panel-section-list-renderer[target-id^="shopping_panel"]','desktop shopping/products panel'],
 ['watch-live-desktop','ytf-hide-videoinfo','ytd-watch-metadata','desktop title/description'],
 ['watch-live-desktop','ytf-hide-videoinfo','ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-structured-description"]','desktop description panel'],
 ['watch-live-desktop','ytf-hide-fundraiser','#donation-shelf','desktop fundraiser'],
 ['watch-mix-desktop','ytf-hide-playlist','ytd-playlist-panel-renderer','desktop mix/playlist panel'],
 ['watch-mix-desktop','ytf-hide-header','ytd-masthead','desktop header'],
];
let fail=0;const cache={};
for(const [fx,tg,sel,note] of CASES){const d=cache[fx]||(cache[fx]=load(fx));const r=covered(d,tg,sel);
 const ok=r.ok;if(!ok)fail++;console.log((ok?'PASS':'FAIL')+' '+fx+' '+tg+' '+sel+' ('+(r.n===0?'element absent in fixture':r.n+' el')+') - '+note)}
console.log(fail?fail+' FAILED':'ALL PASS');process.exit(fail?1:0);
