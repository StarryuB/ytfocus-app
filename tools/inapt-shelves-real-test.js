// inapt-shelves-real: hideInaptShelves on the REAL mobile search captures, by running the shipped injection.js in jsdom (Kotlin not run).
// Pins what is real: m-search.html.gz has 3 shelf elements (grid-shelf-view-model); exactly one is a shelf the rule targets: the header "Latest from Lofi Girl".
// search.html.gz has 3 shelves (ytm-horizontal-card-list-renderer "Albums", 2 grid-shelf-view-model of videos): none is hidden ("Albums" is kept on purpose).
// wire/mob-search and wire/desk-search hold no shelf element at all (SSR JSON only). With the toggle off nothing is hidden.
// Every other title family of INAPT_SHELF (People also search for, Searches related to, Related to your search, Previously watched, VI titles) and any desktop shelf has NO real element: SYNTH.
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const SH=src.match(/var shelves = document\.querySelectorAll\('([^']+)'\)/)[1];
const wait=ms=>new Promise(r=>setTimeout(r,ms));
let bad=0;const ck=(n,ok)=>{if(!ok){bad++;console.log('FAIL',n);}};
async function run(f,on){
  const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures',f))).toString();
  const dom=new JSDOM(html,{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,hideInaptShelves:on,keywords:[],hideChannels:[],showKeywords:[],showChannels:[]})));
  await wait(400);const d=dom.window.document;
  const all=[...d.querySelectorAll(SH)],hid=[...d.querySelectorAll('.ytf-inapt-hidden')];
  return {n:all.length,hidden:hid.length,tags:hid.map(e=>e.tagName.toLowerCase()),head:hid.map(e=>((e.querySelector('h2,h3,#title')||{}).textContent||'').trim())};
}
(async()=>{
 const m=await run('m-search.html.gz',true),m0=await run('m-search.html.gz',false);
 ck('m-search: 3 shelf elements ('+m.n+')',m.n===3);
 ck('m-search: exactly 1 hidden ('+m.hidden+')',m.hidden===1);
 ck('m-search: the hidden one is a grid-shelf-view-model headed "Latest from Lofi Girl" ('+m.tags+' / '+m.head+')',m.tags[0]==='grid-shelf-view-model'&&m.head[0]==='Latest from Lofi Girl');
 ck('m-search: toggle off hides nothing ('+m0.hidden+')',m0.hidden===0&&m0.n===3);
 const s=await run('search.html.gz',true),s0=await run('search.html.gz',false);
 ck('search: 3 shelf elements, none hidden ('+s.n+'/'+s.hidden+')',s.n===3&&s.hidden===0&&s0.hidden===0);
 for(const f of ['wire/mob-search.html.gz','wire/desk-search.html.gz']){const w=await run(f,true);ck(f+': no shelf element ('+w.n+')',w.n===0);}
 console.log(bad?bad+' FAILED':'ALL GREEN (real shelves: 1 targeted of 6 in m-search+search; other title families SYNTH)');process.exit(bad?1:0);
})();
