/* Real ytInitialData (fixture) vs filters.json: every container-type renderer found in real data must map to a container selector,
   except the listed known gaps (reported, not hidden because the real DOM of those elements is not captured). */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const ev=JSON.parse(fs.readFileSync(path.join(root,'tools/fixtures/watch-initialdata-renderers.json'),'utf8'));
const kebab=n=>n.replace(/([A-Z])/g,'-$1').toLowerCase();
const cnt=n=>Math.max(...Object.values(ev.variants).map(v=>v.renderers[n]||0));
const conts=fl.selectors.containers.map(s=>s.toLowerCase());
let ok=true;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)ok=false};
const MUST={videoWithContextRenderer:'ytm-video-with-context-renderer',compactPlaylistRenderer:'ytm-compact-playlist-renderer',shortsLockupViewModel:'ytm-shorts-lockup-view-model',compactChannelRenderer:'ytm-compact-channel-renderer'};
for(const [r,tag] of Object.entries(MUST)){t(r+' in real data ('+cnt(r)+') and '+tag+' is a container',cnt(r)>0&&conts.includes(tag));}
/* compactChannelRenderer: was a known gap; ytm-compact-channel-renderer is in containers now, so it must stay mapped. */
const HANDLED=['compactChannelRenderer'];
for(const g of HANDLED)t(g+' in real data ('+cnt(g)+') and ytm-'+kebab(g).replace(/^-/,'')+' is a container',cnt(g)>0&&conts.includes('ytm-'+kebab(g)));
const KNOWN_GAPS=[];
for(const g of KNOWN_GAPS)t('known gap '+g+' still present in data and still unhandled (update this test when handled)',cnt(g)>0&&!conts.includes(kebab(g).replace(/^/,'ytm-')));
t('home richGrid/richSection/feedNudge exist in real data',cnt('richGridRenderer')>0&&cnt('richSectionRenderer')>0&&cnt('feedNudgeRenderer')>0);
const css=fl.css;
t('home rules cover rich-grid, rich-section, feed-nudge',['ytm-rich-grid-renderer','ytm-rich-section-renderer','ytm-feed-nudge-renderer'].every(x=>css.includes(x)));
t('search shorts shelf (gridShelfViewModel in data) has a hide rule',cnt('gridShelfViewModel')>0&&css.includes('grid-shelf-view-model'));
process.exit(ok?0:1);
