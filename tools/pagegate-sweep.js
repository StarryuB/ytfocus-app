/* pagegate-sweep: does hideHome really empty the home feed, and hideSubscriptions really empty the Subscriptions page?
   Method: the app's real injection.js + filters.json CSS on the real captures, page by page, each with two controls
   (toggle off, and the same markup at a path that is not that page). The gate attribute data-ytf-page comes from
   injection.js itself, which is the part that decides "is this the home page". Exports run() for the pin in
   tools/pagegate-sweep-test.js. Classes under test: ytf-hide-home, ytf-hide-subscriptions. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const CLASS={hideHome:'ytf-hide-home',hideSubscriptions:'ytf-hide-subscriptions'};
const CASES=[
  {fixture:'home.html.gz',toggle:'hideHome',url:'https://m.youtube.com/',page:'home',other:'https://m.youtube.com/results?search_query=x',
   tags:['ytm-rich-grid-renderer','ytm-rich-section-renderer','ytm-feed-nudge-renderer','ytm-feed-filter-chip-bar-renderer']},
  /* desktop: the shipped rule keys on ytd-browse[page-subtype="home"], not on the URL, so the same markup opened at
     /results is still hidden (otherExpect below). The meaningful control for this page is the toggle-off one. */
  {fixture:'home-desktop.html.gz',toggle:'hideHome',url:'https://www.youtube.com/',page:'home',other:'https://www.youtube.com/results?search_query=x',otherExpect:3,tags:['ytd-rich-grid-renderer','ytd-rich-section-renderer']},
  {fixture:'subscriptions.html.gz',toggle:'hideSubscriptions',url:'https://m.youtube.com/feed/subscriptions',page:'subscriptions',other:'https://m.youtube.com/',
   tags:['ytm-browse']},
];
function load(html,url,on,toggle){
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  const cfg={hideHome:false,hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true};cfg[toggle]=on;
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  return dom.window;
}
const count=(w,sel)=>{const els=[...w.document.querySelectorAll(sel)];return {n:els.length,hidden:els.filter(e=>w.getComputedStyle(e).display==='none').length}};
async function run(){
  const rows=[];
  for(const c of CASES){
    const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures',c.fixture))).toString();
    const w=load(html,c.url,true,c.toggle);await new Promise(r=>setTimeout(r,400));
    const R=w.document.documentElement;
    const row={page:c.fixture,toggle:c.toggle,otherExpect:c.otherExpect!==undefined?c.otherExpect:0,pageAttr:R.getAttribute('data-ytf-page'),wantPage:c.page,classOn:R.classList.contains(CLASS[c.toggle]),found:0,hidden:0,offHidden:0,otherHidden:0,perTag:{}};
    for(const tag of c.tags){const s=count(w,tag);if(s.n){row.found+=s.n;row.hidden+=s.hidden;row.perTag[tag]=[s.hidden,s.n]}}
    const off=load(html,c.url,false,c.toggle);await new Promise(r=>setTimeout(r,400));
    for(const tag of c.tags)row.offHidden+=count(off,tag).hidden;
    const other=load(html,c.other,true,c.toggle);await new Promise(r=>setTimeout(r,400));
    for(const tag of c.tags)row.otherHidden+=count(other,tag).hidden;
    rows.push(row);
  }
  return rows;
}
module.exports={run,CLASS};
if(require.main===module)(async()=>{for(const r of await run())console.log(r.page,r.toggle,r.hidden+'/'+r.found,'offHidden='+r.offHidden,'otherHidden='+r.otherHidden,JSON.stringify(r.perTag))})();
