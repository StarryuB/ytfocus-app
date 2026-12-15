/* showchannels-sweep: showOnChannels at the JS level, with the real injection.js (jsdom).
   Config flags: showKeywords (Show-only topics) + showOnChannels. In cardBlocked(), when a Show-only list exists the
   filter keeps only matching cards, EXCEPT where showOnChannels is false and the page is a channel page (or a library
   page), where the Show-only filter is skipped on purpose: a channel page is the channel's own content.
   So the measurement is the same channel page with the same non-matching show keyword, twice: flag off (nothing hidden)
   and flag on (non-matching cards hidden). Control on a search page: the flag makes no difference there, because the
   exception is channel-only. Exports run() for tools/showchannels-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const SRC=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const dir=path.join(root,'tests/dom-regression/fixtures');
const CARDS='ytd-rich-item-renderer, ytd-grid-video-renderer, ytm-rich-item-renderer, ytd-video-renderer, ytm-video-with-context-renderer';
async function load(fixture,url,showOnChannels){
  const html=zlib.gunzipSync(fs.readFileSync(path.join(dir,fixture))).toString();
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const cfg={showOnChannels,showKeywords:['zzzzznotathing'],keywords:[],filterComments:false,hideShorts:false,hideMixes:false,hidePlaylist:false};
  dom.window.eval(SRC.replace('__YTF_SELECTORS__',JSON.stringify(FL.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  dom.window.document.body.appendChild(dom.window.document.createElement('div'));
  await new Promise(r=>setTimeout(r,1500));
  const d=dom.window.document;
  const cards=[...d.querySelectorAll(CARDS)];
  return {cards:cards.length,hidden:cards.filter(c=>c.classList.contains('ytf-keyword-hidden')).length};
}
async function run(){
  const chUrl='https://www.youtube.com/@BlenderOfficial/videos';
  return {
    channelOff:await load('channel-videos.html.gz',chUrl,false),
    channelOn:await load('channel-videos.html.gz',chUrl,true),
    searchOff:await load('m-search.html.gz','https://www.youtube.com/results?search_query=lofi+beats',false),
    searchOn:await load('m-search.html.gz','https://www.youtube.com/results?search_query=lofi+beats',true)
  };
}
module.exports={run};
if(require.main===module)run().then(r=>console.log(JSON.stringify(r)));
