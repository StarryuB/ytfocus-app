/* Real mobile watch ytInitialData (tools/fixtures/watch-initialdata-renderers.json) carries the comments engagement panel
   "engagement-panel-comments-section" (hidden until opened; comment threads load later through a continuation).
   With hideComments the ytm panel must be hidden too, whichever attribute name (target-id / target-identifier) YouTube uses.
   Indirect evidence: attribute name on the real ytm element is not captured. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const ev=JSON.parse(fs.readFileSync(path.join(root,'tools/fixtures/watch-initialdata-renderers.json'),'utf8'));
let ok=true;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)ok=false};
t('real data has the comments panel',ev.panels.includes('engagement-panel-comments-section'));
t('real data: comments are lazy (continuation present, no thread renderer)',ev.variants.watch.renderers.continuationItemRenderer>0&&!ev.variants.watch.renderers.commentThreadRenderer);
function hidden(attr,on){
  const d=new JSDOM('<html class="'+(on?'ytf-hide-comments':'')+'"><head><style>'+css+'</style></head><body><ytm-engagement-panel-section-list-renderer '+attr+'="engagement-panel-comments-section" id="p"></ytm-engagement-panel-section-list-renderer><ytm-engagement-panel-section-list-renderer '+attr+'="video-description-ep-identifier" id="o"></ytm-engagement-panel-section-list-renderer></body></html>');
  const g=i=>d.window.getComputedStyle(d.window.document.getElementById(i)).display==='none';return [g('p'),g('o')];
}
for(const a of ['target-id','target-identifier']){
  let r=hidden(a,true);t('hideComments hides ytm panel via '+a+' and keeps the description panel',r[0]&&!r[1]);
  r=hidden(a,false);t('hideComments off: panel visible via '+a,!r[0]);
}
process.exit(ok?0:1);
