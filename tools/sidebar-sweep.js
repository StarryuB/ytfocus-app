// sidebar-sweep: does hideSidebar / hideRecommended really remove the recommended column on the committed watch captures?
// Independent detector: a "recommended card" is an a[href*="/watch?v="] inside an ancestor that looks like the secondary
// column (id/class/section-identifier matching secondary|related|watch-next), or a ytm-single-column-watch-next-results-renderer,
// but NOT an item of a playlist/Mix panel (ytd/ytm-playlist-panel-renderer) - those belong to hidePlaylist / hideMixes.
// Reported per page: cards in that region, cards still visible after the toggle, and what the toggle's own selectors matched.
// Run: node tools/sidebar-sweep.js [--json]
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require('jsdom');
const raw=f=>{let b=fs.readFileSync(f);if(f.endsWith('.gz'))b=zlib.gunzipSync(b);return b.toString();};
const files=[];
for(const d of ['tests/dom-regression/fixtures','tests/dom-regression/fixtures/wire','tools/fixtures']){
  const p=path.join(root,d);if(!fs.existsSync(p))continue;
  for(const f of fs.readdirSync(p).sort())if(/\.html(\.gz)?$/.test(f)&&/watch/.test(f))files.push({dir:d,file:f,path:path.join(p,f)});
}
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
const selsOf=cls=>{const s=new Set();for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(',')){const q=p.trim();if(q.startsWith('html.'+cls+' '))s.add(q.slice(('html.'+cls+' ').length).trim());}return [...s];};
const SIDEBAR_SEL='#secondary, #related, ytd-watch-next-secondary-results-renderer, ytm-single-column-watch-next-results-renderer, [section-identifier="related-items"]';
const wait=ms=>new Promise(r=>setTimeout(r,ms));

function cards(d){
  const out=[];
  for(const a of d.querySelectorAll('a[href*="/watch?v="]')){
    const region=a.closest(SIDEBAR_SEL);
    if(!region)continue;
    /* A playlist/Mix panel sits inside the secondary column but its items are not recommendations: on
       tools/fixtures/desktop-watch-mix.html.gz 100 of the 174 watch links are panel items, and counting them
       as recommended cards reported a leak that hideRecommended does not have (measured 2026-12-14). The panel
       belongs to hidePlaylist / hideMixes (ytf-mix-page), so it is out of this detector's scope. */
    if(a.closest('ytd-playlist-panel-renderer, ytm-playlist-panel-renderer'))continue;
    const card=a.closest('ytd-compact-video-renderer, ytm-compact-video-renderer, ytd-video-renderer, ytm-video-with-context-renderer, yt-lockup-view-model, ytm-lockup-view-model, ytd-rich-item-renderer, ytm-rich-item-renderer')||a;
    out.push({card,region});
  }
  // one entry per card element
  const seen=new Set(),uniq=[];
  for(const c of out){if(seen.has(c.card))continue;seen.add(c.card);uniq.push(c);}
  return uniq;
}
function visible(win,el,matched){
  for(let n=el;n&&n.nodeType===1;n=n.parentElement)if(matched.has(n))return false;
  try{if(win.getComputedStyle(el).display==='none')return false;}catch(e){}
  return true;
}
async function run(){
  const res=[];
  for(const f of files){
    const url=/desk/.test(f.file)?'https://www.youtube.com/':'https://m.youtube.com/';
    for(const toggle of ['hideSidebar','hideRecommended']){
      const cls='ytf-'+toggle.replace(/[A-Z]/g,c=>'-'+c.toLowerCase());
      const sels=selsOf(cls);
      const dom=new JSDOM(raw(f.path),{url,runScripts:'outside-only',pretendToBeVisual:true});
      const {window}=dom,d=window.document;
      const before=cards(d);
      const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
      const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
      const cfg={hideSidebar:toggle==='hideSidebar',hideRecommended:toggle==='hideRecommended',hideInapt:false,keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};
      const st=d.createElement('style');st.textContent=css;d.head.appendChild(st);
      try{window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));}catch(e){}
      await wait(250);
      const matched=new Set();
      for(const s of sels){try{for(const el of d.querySelectorAll(s))matched.add(el);}catch(e){}}
      const after=cards(d);
      const vis=after.filter(c=>visible(window,c.card,matched)).length;
      res.push({page:f.file,toggle,sels:sels.length,matched:matched.size,cardsBefore:before.length,cardsAfter:after.length,stillVisible:vis});
      dom.window.close();
      // control: same page, same detector, toggle off -> every card has to be visible (the rule, not the detector, hides)
      const off=new JSDOM(raw(f.path),{url,runScripts:'outside-only',pretendToBeVisual:true});
      const w2=off.window,d2=w2.document;
      const st2=d2.createElement('style');st2.textContent=css;d2.head.appendChild(st2);
      try{w2.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({},cfg,{hideSidebar:false,hideRecommended:false}))));}catch(e){}
      await wait(250);
      const offCards=cards(d2),offVis=offCards.filter(c=>visible(w2,c.card,new Set())).length;
      res[res.length-1].offVisible=offVis;
      off.window.close();
      continue;
    }
  }
  return res;
}
module.exports={run};
if(require.main===module){
  run().then(r=>{
    if(process.argv.includes('--json')){process.stdout.write(JSON.stringify(r,null,1));return;}
    console.log('page'.padEnd(34)+'toggle'.padEnd(18)+'sels  matched  cards  after  visible  off');
    for(const x of r)console.log(x.page.padEnd(34)+x.toggle.padEnd(18)+String(x.sels).padEnd(6)+String(x.matched).padEnd(9)+String(x.cardsBefore).padEnd(7)+String(x.cardsAfter).padEnd(7)+String(x.stillVisible).padEnd(9)+x.offVisible);
  });
}
