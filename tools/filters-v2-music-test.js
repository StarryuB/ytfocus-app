/* YouTube Music (music.youtube.com) is a MITM target like every *.youtube.com host, so the script runs there, but its DOM is Polymer
   ytmusic-* renderers with no h3 titles and no ytm-* containers: before v2 the filter matched nothing on Music and did nothing.
   REAL fixtures (captured 2026-12-15, headless Chrome 159, signed out, fresh profile):
     music-search.html.gz  music.youtube.com/search?q=lofi beats, 31 ytmusic-responsive-list-item-renderer
     music-home.html.gz    music.youtube.com/, 20 list items + 10 ytmusic-two-row-item-renderer carousel cards
   Checks: a keyword in the song title hides the item; a keyword that is only in the ARTIST field (the secondary column "Artist • plays")
   hides it too; a two-row card matches on its subtitle artists; and Show-only topics never apply on Music (they name video topics and would
   blank the page). */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const fx=n=>zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/'+n))).toString('utf8');
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
t('injection.js is the real script',src.length>40000&&src.indexOf('ytf-keyword-hidden')>=0);
const ITEM='ytmusic-responsive-list-item-renderer', CARD='ytmusic-two-row-item-renderer';
const run=async(file,url,cfg,selector)=>{
  const d=new JSDOM(fx(file).replace('</head>','<style>'+css+'</style></head>'),{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=d.window,doc=w.document;
  const items=[...doc.querySelectorAll(selector)];
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await new Promise(r=>setTimeout(r,600));
  const hidden=el=>{for(let e=el;e;e=e.parentElement){const s=w.getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return true}return false};
  return {total:items.length,hidden:items.filter(hidden),shown:items.filter(e=>!hidden(e)),doc};
};
(async()=>{
  const a=await run('music-search.html.gz','https://music.youtube.com/search?q=lofi%20beats',{keywords:['lofi'],showKeywords:[],showOnChannels:false},ITEM);
  t('REAL Music search fixture has 31 list items',a.total===31);
  t('keyword "lofi" hides the matching songs ('+a.hidden.length+' of '+a.total+')',a.hidden.length>5&&a.hidden.length<a.total);
  t('the songs that do not match stay',a.shown.length>0);
  const b=await run('music-home.html.gz','https://music.youtube.com/',{keywords:['mariah carey'],showKeywords:[],showOnChannels:false},ITEM);
  const bTitle=b.hidden.map(e=>(e.querySelector('yt-formatted-string.title')||{}).textContent||'').join(' | ');
  t('a keyword that is only in the ARTIST field hides the item ('+b.hidden.length+' hidden: '+bTitle.slice(0,60)+')',b.hidden.length>0);
  const c=await run('music-home.html.gz','https://music.youtube.com/',{keywords:['nirvana'],showKeywords:[],showOnChannels:false},CARD);
  t('REAL Music home fixture has 10 carousel cards',c.total===10);
  t('a card whose subtitle lists the artist is hidden by that artist name',c.hidden.length>0);
  const d=await run('music-search.html.gz','https://music.youtube.com/search?q=lofi%20beats',{keywords:[],showKeywords:['programming'],showOnChannels:false},ITEM);
  t('Show-only topics never hide Music items (0 of '+d.total+', was 0)',d.hidden.length===0);
  console.log(bad?'FAIL filters-v2-music '+bad:'PASS filters-v2-music');
  process.exit(bad?1:0);
})();
