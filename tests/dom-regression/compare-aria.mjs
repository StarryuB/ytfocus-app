// So sanh an/hien truoc-sau aria-fix tren HTML capture that.
// Dung: node compare-aria.mjs <fixturesDir> <meta.json> <injBefore> <injAfter> <filters.json> <presets.kt>
import fs from 'fs'; import path from 'path'; import zlib from 'zlib';
import { JSDOM } from 'jsdom';
const [fixDir, metaPath, injBeforePath, injAfterPath, filtersPath, presetsPath] = process.argv.slice(2);
const meta = JSON.parse(fs.readFileSync(metaPath,'utf8'));
const sel = JSON.parse(fs.readFileSync(filtersPath,'utf8')).selectors;
const pk = fs.readFileSync(presetsPath,'utf8');
const show=[];
for (const m of pk.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g))
  if (m[2]==='true' && (m[1]==='code'||m[1]==='study')) for (const x of m[3].matchAll(/"([^"]*)"/g)) show.push(x[1]);
const injB = fs.readFileSync(injBeforePath,'utf8'), injA = fs.readFileSync(injAfterPath,'utf8');
const CONFIGS = {
  showOnlyCodeStudy: {hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:show,showOnChannels:true},
  blockDurationWords: {hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['minutes','hour','24','phut','giay'],showKeywords:[],showOnChannels:true},
  blockTopicVi: {hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['nhac tre','lofi'],showKeywords:[],showOnChannels:true},
};
const CARD_SEL = 'ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,ytd-video-renderer,ytm-reel-item-renderer,ytm-shorts-lockup-view-model,ytm-playlist-video-renderer';
async function run(src, html, url, cfg){
  const dom = new JSDOM(html, {url, runScripts:'outside-only', pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(sel)).replace('__YTF_CONFIG__', JSON.stringify(cfg)));
  await new Promise(r=>setTimeout(r,600));
  const d = dom.window.document;
  const cards = [...d.querySelectorAll(CARD_SEL)].map((el,i)=>{
    const t = el.querySelector('h3, h4, #video-title, .media-item-headline, [class*="headline"]');
    return {i, title:(t?t.textContent:'').trim().replace(/\s+/g,' ').slice(0,80), hidden: el.classList.contains('ytf-keyword-hidden')};
  });
  dom.window.close();
  return cards;
}
let anyDiff=0;
for (const [page, m] of Object.entries(meta)){
  const fp = path.join(fixDir, page+'.html.gz');
  if (!fs.existsSync(fp)) { console.log('SKIP', page, '(no fixture)'); continue; }
  const html = zlib.gunzipSync(fs.readFileSync(fp)).toString('utf8');
  for (const [cn, cfg] of Object.entries(CONFIGS)){
    const b = await run(injB, html, m.url, cfg), a = await run(injA, html, m.url, cfg);
    const mapA = new Map(a.map(c=>[c.i,c]));
    let diffs=[];
    for (const cb of b){ const ca = mapA.get(cb.i); if (ca && ca.hidden!==cb.hidden) diffs.push(`card#${cb.i} "${cb.title}" hidden ${cb.hidden}->${ca.hidden}`); }
    const hb = b.filter(c=>c.hidden).length, ha = a.filter(c=>c.hidden).length;
    console.log(`${page} [${cn}] cards=${b.length} hidden ${hb}->${ha} diffs=${diffs.length}`);
    diffs.forEach(d=>{console.log('  CHANGE', d); anyDiff++;});
  }
}
console.log(anyDiff?`TOTAL CHANGES ${anyDiff}`:'NO STATE CHANGES on any fixture/config');
