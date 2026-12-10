/* Real mobile /watch DOM of a normal video (captured on a signed-in device 2026-12-07, no filter active: 24 related
   ytm-video-with-context-renderer in ytm-item-section-renderer[section-identifier=related-items], owner icon, comments entry point),
   tools/fixtures/watch-rel-dom.html (scripts/styles/svg stripped). The real injection.js must hide exactly the related cards the
   settings say (oracle: accent-folded title/channel contains keyword) and block the page when the playing video itself is out. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const preset=id=>{const m=pk.match(new RegExp('Preset\\("'+id+'",\\s*(?:true|false),\\s*listOf\\(([\\s\\S]*?)\\)\\)'));return [...m[1].matchAll(/"([^"]*)"/g)].map(x=>x[1])};
const raw=fs.readFileSync(path.join(root,'tools/fixtures/watch-rel-dom.html'),'utf8').replace(/ ytf-keyword-hidden/g,'');
const fold=s=>String(s||'').normalize('NFKD').replace(/[\p{M}\p{Cf}]+/gu,'').replace(/[\u0111\u0110]/g,'d').toLowerCase().replace(/\u00DF/g,'ss').replace(/\u03C2/g,'\u03C3').replace(/[\u2018\u2019\u201B\u2032]/g,"'").replace(/[\u201C\u201D\u201F]/g,'"').replace(/\s+/g,' ').trim();
const URL='https://m.youtube.com/watch?v=nwa96UeU8mw';
async function run(cfg){
  const dom=new JSDOM(raw,{url:URL,runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true,hideShorts:false},cfg))));
  await new Promise(r=>setTimeout(r,700));
  const d=dom.window.document,cards=[...d.querySelectorAll('ytm-video-with-context-renderer')];
  return {blocked:d.documentElement.classList.contains('ytf-blocked'),cards:cards.map(e=>({title:(e.querySelector('.media-item-headline')||{}).textContent||'',chan:(e.querySelector('ytm-badge-and-byline-renderer')||{}).textContent||'',hid:e.classList.contains('ytf-keyword-hidden')}))};
}
let bad=0;const ck=(n,ok)=>{console.log((ok?'PASS ':'FAIL ')+n);if(!ok)bad++};
const hit=(c,w)=>fold(c.title).includes(fold(w))||fold(c.chan).includes(fold(w));
(async()=>{
  const base=await run({});
  console.log('baseline: related '+base.cards.length+', hidden '+base.cards.filter(c=>c.hid).length+', blocked '+base.blocked);
  ck('no filters: 24 related, none hidden, page not blocked',base.cards.length===24&&!base.cards.some(c=>c.hid)&&!base.blocked);
  for(const w of ['Gordon','boomer','House','ukraine']){
    const r=await run({keywords:[w]});const want=r.cards.map(c=>hit(c,w));
    const leak=r.cards.filter((c,i)=>want[i]&&!c.hid).length,over=r.cards.filter((c,i)=>!want[i]&&c.hid).length;
    if(fold(w)==='gordon'){console.log('hide "Gordon": playing title has it, blocked '+r.blocked);ck('keyword in playing title ("Gordon") blocks the page',r.blocked);continue}
    console.log('hide "'+w+'": hidden '+r.cards.filter(c=>c.hid).length+'/'+r.cards.length+' expected '+want.filter(Boolean).length+' leaks '+leak+' over '+over+' blocked '+r.blocked);
    ck('hide "'+w+'": exact related set, page stays',leak===0&&over===0&&!r.blocked);
  }
  const ch=base.cards[1].chan.trim();
  const rc=await run({hideChannels:[ch]});
  const wantC=rc.cards.map(c=>fold(c.chan).includes(fold(ch)));
  console.log('hide channel "'+ch+'": hidden '+rc.cards.filter(c=>c.hid).length+' expected '+wantC.filter(Boolean).length);
  ck('hide channel: its related cards hidden, others stay',rc.cards.every((c,i)=>c.hid===wantC[i])&&!rc.blocked);
  const rs=await run({showKeywords:preset('code'),keywords:preset('games')});
  console.log('Show Programming + hide Games: blocked '+rs.blocked+', related hidden '+rs.cards.filter(c=>c.hid).length+'/'+rs.cards.length);
  ck('Show-only Programming: kitchen episode blocked (channel from owner icon) or all related hidden',rs.blocked||rs.cards.every(c=>c.hid));
  const rk=await run({showKeywords:['kitchen']});
  const wantK=rk.cards.map(c=>!hit(c,'kitchen'));
  console.log('Show-only kitchen: blocked '+rk.blocked+', hidden '+rk.cards.filter(c=>c.hid).length+'/'+rk.cards.length+' expected '+wantK.filter(Boolean).length);
  ck('Show-only "kitchen": playing stays, non-kitchen related hidden',!rk.blocked&&rk.cards.every((c,i)=>c.hid===wantK[i]));
  process.exit(bad?1:0);
})();
