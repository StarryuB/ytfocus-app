/* Diagnostics: the injected script sends /__ytf_diag samples — counts, the page type, sweep timings and the keyword that
   matched. It must never carry a title, a URL, a channel name or an id, it must send at most one sample per 2 s, and a new page
   must start its own counts. The app side of the same contract is DiagReportTest (Kotlin). */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const real=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const cfg=JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['lofi'],showKeywords:[],showOnChannels:true});
const CARD=(t)=>`<ytm-compact-video-renderer><h3>${t}</h3></ytm-compact-video-renderer>`;
function boot(html,url){
  const dom=new JSDOM('<body>'+html+'</body>',{url:url||'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const beacons=[];dom.window.navigator.sendBeacon=u=>{beacons.push({u:String(u),t:Date.now()});return true};
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(real)).replace('__YTF_CONFIG__',cfg));
  return {dom,beacons};
}
const diag=b=>b.filter(x=>x.u.indexOf('/__ytf_diag')===0);
const q=x=>new URLSearchParams((x.u||x).slice((x.u||x).indexOf('?')+1));
const wait=ms=>new Promise(r=>setTimeout(r,ms));
async function sweep(dom,times){ for(let i=0;i<times;i++){ dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await wait(120); } }

(async()=>{
  const jobs=[];
  const ok=[];
  const check=(name,cond,extra)=>{ ok.push(cond); console.log((cond?'PASS ':'FAIL ')+name+(extra!==undefined?'  '+JSON.stringify(extra):'')); };

  jobs.push((async()=>{ /* a blocked card is counted and named */
    const {dom,beacons}=boot(CARD('lofi beats to study to')+CARD('cooking pasta'));
    await sweep(dom,3); await wait(2100); await sweep(dom,2); await wait(50);
    const last=q(diag(beacons).pop()||'');
    check('blocked card is counted', last.get('hd')==='1'&&last.get('kw')==='1', Object.fromEntries(last));
    check('the keyword that matched is sent', last.get('bk')==='lofi', last.get('bk'));
    check('the page type is a token, not a path', last.get('pg')==='search', last.get('pg'));
    check('sweeps are counted with their time', +last.get('sw')>=2 && +last.get('sl')>=0 && +last.get('sx')>=+last.get('sl'), [last.get('sw'),last.get('sl'),last.get('sx')]);
  })());

  jobs.push((async()=>{ /* nothing but counts leaves the page */
    const {dom,beacons}=boot(CARD('lofi beats to study to')+CARD('cooking pasta'));
    await sweep(dom,3); await wait(2100); await sweep(dom,2); await wait(50);
    const all=diag(beacons).map(x=>x.u).join('\n');
    const bad=['beats','pasta','watch?v','http','www','@','youtube.com'].filter(s=>all.indexOf(s)!==-1);
    check('no title, URL or host in any sample', bad.length===0, bad);
    check('every key is one the app knows', diag(beacons).every(x=>[...q(x).keys()].every(k=>['v','pl','pg','hd','kw','tg','sw','st','sl','sx','bk','bpg','bat'].indexOf(k)!==-1)));
  })());

  jobs.push((async()=>{ /* the throttle: sweeps every 120 ms must not become a beacon storm */
    const {dom,beacons}=boot(CARD('lofi beats')+CARD('cooking'));
    await sweep(dom,25); await wait(50);
    const ts=diag(beacons).map(x=>x.t);
    const gaps=ts.slice(1).map((t,i)=>t-ts[i]);
    check('at most one sample per 2 s', gaps.every(g=>g>=1900), gaps);
  })());

  jobs.push((async()=>{ /* a SPA navigation starts its own page counts */
    const {dom,beacons}=boot(CARD('lofi beats')+CARD('cooking'));
    await sweep(dom,2); await wait(2100); await sweep(dom,1);
    const first=q(diag(beacons).pop()||'');
    dom.window.history.pushState({},'', '/feed/subscriptions');
    dom.window.document.body.innerHTML='<ytm-compact-video-renderer><h3>cooking</h3></ytm-compact-video-renderer>';
    await wait(2100); await sweep(dom,1); await wait(50);
    const after=q(diag(beacons).pop()||'');
    check('a new page is a new pageLoad', +after.get('pl')>+first.get('pl'), [first.get('pl'),after.get('pl')]);
    check('a new page starts at zero hidden', after.get('hd')==='0'&&after.get('pg')==='feed', Object.fromEntries(after));
  })());

  await Promise.all(jobs);
  const pass=ok.every(Boolean);
  console.log((pass?'PASS ':'FAIL ')+'diag-beacon');
  process.exit(pass?0:1);
})();
