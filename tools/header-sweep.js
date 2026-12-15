/* header-sweep: hideHeader on every committed capture, through the shipped filters.json CSS (jsdom; Kotlin not run).
   Class under test: ytf-hide-header.
   Mobile: the bar stays and only the logo (ytm-home-logo), the page title (.mobile-topbar-title) and the Open App
   button (.mobile-topbar-header-sign-in-button) go, because the search box and the search button live inside the same
   bar. Desktop: the whole ytd-masthead goes.
   Two things must hold at once, so both are measured: the three mobile pieces are hidden AND every search input on the
   page stays visible. Exports run() for tools/header-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const dir=path.join(root,'tests/dom-regression/fixtures');
const GONE=['ytm-home-logo','.mobile-topbar-title','.mobile-topbar-header-sign-in-button','ytd-masthead'];
const SEARCH=['ytm-search-box input','input#search','input[name="search_query"]','yt-searchbox input','input'];
function measure(html,on){
  const dom=new JSDOM(html,{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  if(on)d.documentElement.classList.add('ytf-hide-header');
  const hide=s=>{const els=[...d.querySelectorAll(s)];return {n:els.length,hidden:els.filter(e=>dom.window.getComputedStyle(e).display==='none').length}};
  const gone={};let goneFound=0,goneHidden=0;
  for(const s of GONE){const r=hide(s);if(r.n){gone[s]=r;goneFound+=r.n;goneHidden+=r.hidden}}
  let searchFound=0,searchHidden=0;
  for(const s of SEARCH){const els=[...d.querySelectorAll(s)];if(els.length){searchFound=els.length;searchHidden=els.filter(e=>dom.window.getComputedStyle(e).display==='none').length;break}}
  return {gone,goneFound,goneHidden,searchFound,searchHidden};
}
function run(){
  const files=fs.readdirSync(dir).filter(f=>f.endsWith('.html.gz')||f.endsWith('.html'));
  const rows=[];
  for(const f of files){
    const raw=f.endsWith('.gz')?zlib.gunzipSync(fs.readFileSync(path.join(dir,f))):fs.readFileSync(path.join(dir,f));
    const html=raw.toString();
    const on=measure(html,true),off=measure(html,false);
    if(!on.goneFound)continue;
    rows.push({page:f,goneFound:on.goneFound,goneHidden:on.goneHidden,offHidden:off.goneHidden,searchFound:on.searchFound,searchHidden:on.searchHidden,per:on.gone});
  }
  return rows;
}
module.exports={run};
if(require.main===module)for(const r of run())console.log(r.page,r.goneHidden+'/'+r.goneFound,'off='+r.offHidden,'search '+r.searchFound+' hidden='+r.searchHidden,JSON.stringify(Object.fromEntries(Object.entries(r.per).map(([k,v])=>[k,v.hidden+'/'+v.n]))));
