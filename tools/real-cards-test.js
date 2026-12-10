/* Real /results cards (titles+channels from ytInitialData, tools/fixtures/results-cards.json) rendered as the real mobile card DOM,
   run through injection.js with the baseline topics: Programming (Show-only) + Games (Hide). expected: intent label (hand labelled).
   KNOWN lists the cards the engine gets wrong today; the test fails on any NEW mismatch and on a known one that got fixed (so the list stays honest). */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const preset=id=>{const m=pk.match(new RegExp('Preset\\("'+id+'",\\s*(?:true|false),\\s*listOf\\(([\\s\\S]*?)\\)\\)'));return [...m[1].matchAll(/"([^"]*)"/g)].map(x=>x[1])};
const {cards}=JSON.parse(fs.readFileSync(path.join(root,'tools/fixtures/results-cards.json'),'utf8'));
const esc=s=>s.replace(/&/g,'&amp;').replace(/</g,'&lt;');
const html='<body><ytm-section-list-renderer><ytm-item-section-renderer>'+cards.map((c,i)=>`<ytm-video-with-context-renderer class="item adaptive-feed-item" id="c${i}"><ytm-media-item><div class="media-item-details"><div class="media-item-info"><div class="media-item-metadata"><a href="/watch?v=x${i}"><h3 class="media-item-headline"><span role="text">${esc(c.title)}</span></h3><div><ytm-badge-and-byline-renderer><span class="ytmBadgeAndBylineRendererItemByline"><span>${esc(c.channel)}</span></span></ytm-badge-and-byline-renderer></div></a></div></div></div></ytm-media-item></ytm-video-with-context-renderer>`).join('')+'</ytm-item-section-renderer></ytm-section-list-renderer></body>';
async function run(cfg){
  const dom=new JSDOM(html,{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true,hideShorts:false},cfg))));
  await new Promise(r=>setTimeout(r,600));
  return cards.map((c,i)=>dom.window.document.getElementById('c'+i).classList.contains('ytf-keyword-hidden'));
}
const KNOWN=JSON.parse(fs.existsSync(path.join(__dirname,'real-cards-known.json'))?fs.readFileSync(path.join(__dirname,'real-cards-known.json'),'utf8'):'{}');
(async()=>{
  const sc={
    'A show Programming + hide Games':[{showKeywords:preset('code'),keywords:preset('games')},c=>c.intent==='prog'],
    'C hide Games only':[{keywords:preset('games')},c=>c.intent!=='game']
  };
  let bad=0;
  for(const [name,[cfg,vis]] of Object.entries(sc)){
    const hid=await run(cfg);const known=KNOWN[name]||[];const seen=[];
    cards.forEach((c,i)=>{const want=vis(c);if(hid[i]===want){/* hidden but should be visible, or visible but should be hidden */
      seen.push(c.title);const k=known.includes(c.title);console.log((k?'KNOWN  ':'MISS   ')+name+' | '+(hid[i]?'hidden':'shown ')+' but want '+(want?'shown':'hidden')+' | '+c.q+' | '+c.title.slice(0,70)+' | '+c.channel);if(!k)bad++;}});
    for(const k of known)if(!seen.includes(k)){console.log('FIXED-BUT-LISTED '+name+' | '+k);bad++;}
    console.log((bad?'':'')+'scenario "'+name+'": '+cards.length+' cards, '+seen.length+' wrong');
  }
  console.log(bad?'FAIL real-cards ('+bad+' unexpected)':'PASS real-cards (only known misses)');process.exit(bad?1:0);
})();
