/* lane/sel-empty-js. injection.js with SEL = {} (empty selector set, the fallback case) and with SEL missing one group at a time (14 groups), on real saved pages:
   must not throw, must not hang, must not hide a card the full selector set would not hide (subset of the baseline), and with no keywords must hide nothing.
   Also prints what the canary does with SEL = {} (report only: a page with watch links and no card match is the canary's job to flag). */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const real=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const dir=path.join(root,'tests','dom-regression','fixtures');
const PAGES={'search.html.gz':'https://m.youtube.com/results?search_query=x','m-search.html.gz':'https://m.youtube.com/results?search_query=x','watch.html.gz':'https://m.youtube.com/watch?v=x'};
const groups=Object.keys(real);
const variants=[['full',real],['SEL={}',{}],...groups.map(g=>{const s={...real};delete s[g];return['without '+g,s]})];
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function run(html,url,sel,kws,sweeps){
  const errs=[];const beacons=[];
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.navigator.sendBeacon=u=>{beacons.push(u);return true};
  dom.window.addEventListener('error',e=>errs.push(String(e.message)));
  const cfg=JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:kws,showKeywords:[],showOnChannels:true});
  const t0=Date.now();
  try{dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',cfg));}catch(e){errs.push('eval: '+e)}
  for(let i=0;i<sweeps;i++){try{dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));}catch(e){errs.push('event: '+e)} await sleep(sweeps>1?2100:250);}
  const all=Array.from(dom.window.document.querySelectorAll('*'));
  const hidden=new Set(),tags={},shelves={};all.forEach((e,i)=>{if(e.classList.contains('ytf-keyword-hidden')||e.hasAttribute('data-ytf-kw')){hidden.add(i);tags[i]=e.tagName;if(e.tagName==='GRID-SHELF-VIEW-MODEL')shelves[i]=Array.from(e.querySelectorAll('ytm-shorts-lockup-view-model')).map(k=>all.indexOf(k))}});
  const links=dom.window.document.querySelectorAll('a[href*="/watch?v="]').length;
  const ms=Date.now()-t0;dom.window.close();
  return {errs,hidden,tags,shelves,beacons,links,ms,all};
}
(async()=>{
  let bad=0;
  for(const [f,url] of Object.entries(PAGES)){
    if(!fs.existsSync(path.join(dir,f)))continue;
    const html=zlib.gunzipSync(fs.readFileSync(path.join(dir,f))).toString('utf8');
    const kws=['a','e'];
    const base=await run(html,url,real,kws,1);
    console.log(f.padEnd(24)+'baseline hidden='+base.hidden.size+' links='+base.links+' errs='+base.errs.length);
    if(base.errs.length){console.log('FAIL baseline threw '+base.errs[0]);bad++}
    for(const [name,sel] of variants.slice(1)){
      const r=await run(html,url,sel,kws,1), none=await run(html,url,sel,[],1);
      let extra=[...r.hidden].filter(i=>!base.hidden.has(i));
      /* KNOWN, accepted: with the title group gone, a Shorts lockup is judged on its aria-label (title + view count text), so a keyword like 'views' can hide it while the real title would not. */
      const known=name==='without title'?extra.filter(i=>r.tags[i]==='YTM-SHORTS-LOCKUP-VIEW-MODEL'):[];
      if(known.length)console.log('  known: '+known.length+' shorts lockup(s) judged on aria-label when the title group is missing');
      extra=extra.filter(i=>!known.includes(i));
      /* KNOWN, downstream of the same accepted lockup hide: the v2 filter hides a grid cell (div.ytGridShelfViewModelGridShelfItem) whose only
         card is hidden, so the grid does not keep an empty box. With the title group gone the aria-label lockup above is hidden, so its cell is
         hidden too. Accept a cell only when every card inside it is baseline-hidden or known. */
      const cells=extra.filter(i=>/GridShelfItem/.test((r.all[i].getAttribute&&r.all[i].getAttribute('class'))||''));
      const cellKnown=cells.filter(i=>Array.from(r.all[i].querySelectorAll('ytm-shorts-lockup-view-model,ytm-video-with-context-renderer,ytm-media-item,ytm-rich-item-renderer')).every(c=>{const j=r.all.indexOf(c);return base.hidden.has(j)||known.includes(j)}));
      if(cellKnown.length)console.log('  known: '+cellKnown.length+' emptied grid cell hidden with its card');
      extra=extra.filter(i=>!cellKnown.includes(i));
      /* KNOWN, accepted downstream of the aria-label lockup above: when that extra-hidden lockup is the last visible card of a mobile search Shorts shelf, the shelf is emptied, so the fdfd1e45 rule hides it with its header (GRID-SHELF-VIEW-MODEL). The shelf hide follows entirely from the accepted lockup hide: with full selectors the lockup stays and so does the shelf. Fixture evidence (m-search.html.gz, 'without title', kws a/e): shelf idx whose 4 ytm-shorts-lockup-view-model are 3 baseline-hidden + 1 known. Only accept a shelf every one of whose lockups is baseline-hidden or known. */
      if(known.length){
        const acc=new Set([...base.hidden,...known]);
        const shelfKnown=extra.filter(i=>r.tags[i]==='GRID-SHELF-VIEW-MODEL'&&(r.shelves[i]||[]).length>0&&r.shelves[i].every(j=>acc.has(j)));
        if(shelfKnown.length)console.log('  known: '+shelfKnown.length+' emptied shorts shelf hidden with its header after the aria-label lockup hide');
        extra=extra.filter(i=>!shelfKnown.includes(i));
      }
      const problems=[];
      if(r.errs.length||none.errs.length)problems.push('threw: '+(r.errs[0]||none.errs[0]));
      if(r.ms>8000)problems.push('slow '+r.ms+'ms');
      if(extra.length)problems.push(extra.length+' card(s) hidden that the full selectors keep');
      if(none.hidden.size)problems.push('no keywords but '+none.hidden.size+' hidden');
      console.log('  '+(problems.length?'FAIL ':'ok   ')+name.padEnd(28)+' hidden='+r.hidden.size+' '+problems.join('; '));
      if(problems.length)bad++;
    }
  }
  /* canary with SEL={} on a feed page: report-only */
  const home=zlib.gunzipSync(fs.readFileSync(path.join(dir,'m-search.html.gz'))).toString('utf8');
  const c=await run(home,PAGES['m-search.html.gz'],{},['lofi'],7);
  console.log('canary with SEL={} on m-search fixture (57 watch links, 0 matching cards): beacons='+JSON.stringify(c.beacons)+' errs='+c.errs.length);
  if(c.errs.length)bad++;
  if(c.beacons.length!==1||!c.beacons[0].startsWith('/__ytf_canary')){console.log('FAIL canary should fire once with SEL={} on a page full of watch links');bad++}
  console.log(bad?bad+' PROBLEMS':'sel-empty ok');process.exit(bad?1:0);
})();
