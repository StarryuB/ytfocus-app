/* lane js-trim. (1) chanKw trims before it strips the leading =/^ (JsonFilter.Blocker does it.trim().trimStart('=','^')): " =Fireship" must hide Fireship.
   (2) On a watch page of the user's own list (list=PL/LL/WL or opened from Library/History) the JSON layer exempts the whole response from Show-only
   (main, 2026-12-07), so the DOM must not hide the related cards by Show-only either (no flash). Hide still wins; a Mix (RD) and other pages stay Show-only. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok)=>{console.log((ok?'ok   ':'FAIL ')+n);if(!ok)fails++;};
const card=(i,t,c)=>`<ytm-video-with-context-renderer class="item adaptive-feed-item" id="c${i}"><ytm-media-item><div class="media-item-details"><div class="media-item-info"><div class="media-item-metadata"><a href="/watch?v=x${i}"><h3 class="media-item-headline"><span role="text">${t}</span></h3><div><ytm-badge-and-byline-renderer><span class="ytmBadgeAndBylineRendererItemByline"><span>${c}</span></span></ytm-badge-and-byline-renderer></div></a></div></div></div></ytm-media-item></ytm-video-with-context-renderer>`;
const html='<!doctype html><html><head><title>Kotlin flows - YouTube</title></head><body><ytm-section-list-renderer><ytm-item-section-renderer>'+card(0,'Cooking pasta','Chef Kian')+card(1,'Kotlin tips','Fireship')+'</ytm-item-section-renderer></ytm-section-list-renderer></body></html>';
async function hidden(url,cfg,steps){
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window; w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({showOnChannels:false,hideShorts:false},cfg))));
  await sleep(300); if(steps){await steps(w);await sleep(150);w.document.body.appendChild(w.document.createElement('div'));} await sleep(700);
  return [0,1].map(i=>w.document.getElementById('c'+i).classList.contains('ytf-keyword-hidden'));
}
(async()=>{
  const R='https://m.youtube.com/results?search_query=x';
  check('hideChannels " =Fireship" hides Fireship (trim before strip)', (await hidden(R,{hideChannels:[' =Fireship']}))[1]);
  check('hideChannels " ^Fireship" hides Fireship', (await hidden(R,{hideChannels:[' ^Fireship']}))[1]);
  check('hideChannels "=Fireship" still hides Fireship, not Chef Kian', JSON.stringify(await hidden(R,{hideChannels:['=Fireship']}))==='[false,true]');
  const SO={showKeywords:['kotlin']}, W='https://m.youtube.com/watch?v=abc';
  check('Show-only on a normal results page hides the non-topic card', JSON.stringify(await hidden(R,SO))==='[true,false]');
  check('Show-only on a plain /watch hides the non-topic related card', (await hidden(W,SO))[0]===true);
  check('own playlist watch (list=PL): related cards NOT hidden by Show-only', JSON.stringify(await hidden(W+'&list=PLabc',SO))==='[false,false]');
  check('list=WL and list=LL: not hidden', JSON.stringify(await hidden(W+'&list=WL',SO))==='[false,false]' && JSON.stringify(await hidden(W+'&list=LL',SO))==='[false,false]');
  check('Mix (list=RD): related cards still Show-only filtered', (await hidden(W+'&list=RDabc',SO))[0]===true);
  check('own playlist watch + Hide keyword: Hide wins on related cards', (await hidden(W+'&list=PLabc',{showKeywords:['kotlin'],keywords:['cooking']}))[0]===true);
  const nav=(from,to)=>hidden('https://m.youtube.com'+from,SO,async w=>{w.history.pushState({},'',to);w.document.title='X - YouTube';});
  check('opened from /feed/history: related cards not hidden by Show-only', JSON.stringify(await nav('/feed/history','/watch?v=abc'))==='[false,false]');
  check('opened from home (no own list): related cards Show-only filtered', (await nav('/','/watch?v=abc'))[0]===true);
  console.log(fails?'FAIL own-watch-related ('+fails+')':'PASS own-watch-related');process.exit(fails?1:0);
})();
