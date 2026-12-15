// Every surface that shows a video card must hide a blocked one: the results grid, a channel page, a playlist
// panel, the related list on a watch page and the search-filter view. One fixture per surface, real container tags
// from filters/filters.json, keyword "zzqx".
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
const wait=ms=>new Promise(r=>setTimeout(r,ms));
async function run(url,body){
  const dom=new JSDOM('<!doctype html><html><body>'+body+'</body></html>',{url,runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(code);
  await wait(400);
  const d=dom.window.document;
  const blocked=d.querySelectorAll('.ytf-keyword-hidden');
  const out={hidden:blocked.length,total:d.querySelectorAll('[data-card]').length};
  dom.window.close();
  return out;
}
(async()=>{
  let ok=true,bad=0;
  const t=(n,c)=>{if(!c){ok=false;bad++;console.log('FAIL '+n);}else console.log('PASS '+n);};
  const cases=[
    ['results grid','https://m.youtube.com/results?search_query=x',
     '<ytm-video-with-context-renderer data-card><h3>zzqx one</h3></ytm-video-with-context-renderer><ytm-video-with-context-renderer data-card><h3>kotlin two</h3></ytm-video-with-context-renderer>'],
    ['channel page','https://m.youtube.com/@someone/videos',
     '<ytm-video-with-context-renderer data-card><h3>zzqx upload</h3></ytm-video-with-context-renderer><ytm-video-with-context-renderer data-card><h3>kept upload</h3></ytm-video-with-context-renderer>'],
    ['playlist panel','https://m.youtube.com/watch?v=abc&list=PL1',
     '<ytm-playlist-panel-video-renderer data-card><h3>zzqx in list</h3></ytm-playlist-panel-video-renderer><ytm-playlist-panel-video-renderer data-card><h3>kept in list</h3></ytm-playlist-panel-video-renderer>'],
    ['watch related','https://m.youtube.com/watch?v=abc',
     '<ytm-compact-video-renderer data-card><h3>zzqx related</h3></ytm-compact-video-renderer><ytm-compact-video-renderer data-card><h3>kept related</h3></ytm-compact-video-renderer>'],
    ['search filter view','https://m.youtube.com/results?search_query=x&sp=EgIQAQ%253D%253D',
     '<ytm-compact-video-renderer data-card><h3>zzqx filtered</h3></ytm-compact-video-renderer><ytm-compact-video-renderer data-card><h3>kept filtered</h3></ytm-compact-video-renderer>']
  ];
  for(const [name,url,body] of cases){
    const r=await run(url,body);
    t(name+': blocked card hidden ('+r.hidden+'/2 hidden of '+r.total+')',r.hidden===1&&r.total===2);
  }
  /* every container selector filters.json ships must hide a matching card and leave a clean one alone. A selector
     that never hides is a container the app claims to cover and does not; one that hides the clean card is worse.
     Counted, so adding a container to filters.json without a working path here goes red. */
  const all=JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors.containers;
  let cov=0,covBad=[];
  for(const tag of all){
    const r=await run('https://m.youtube.com/results?search_query=x',
      '<'+tag+' data-card><h3>zzqx hit</h3></'+tag+'><'+tag+' data-card><h3>clean kept</h3></'+tag+'>');
    if(r.hidden===1&&r.total===2)cov++;else covBad.push(tag+' hidden='+r.hidden+'/'+r.total);
  }
  console.log((covBad.length?'FAIL':'PASS')+' container coverage: '+cov+'/'+all.length+' selectors hide exactly the matching card'+(covBad.length?' | '+covBad.join('; '):''));
  if(covBad.length){ok=false;bad++;}
  console.log((ok?'PASS':'FAIL')+' hide-surfaces ('+(cases.length-bad)+'/'+cases.length+')');
  process.exit(ok?0:1);
})();

