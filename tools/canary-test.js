/* Canary: feed with watch links but no container match, 5 sweeps in a row (>=2 s apart) -> one beacon to /__ytf_canary. A page whose cards match, or with too few links, sends none. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const real=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const cfg=JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['lofi'],showKeywords:[],showOnChannels:true});
const links=n=>Array.from({length:n},(_,i)=>`<a href="/watch?v=abc${i}">v${i}</a>`).join('');
async function run(name,body,expectBeacons,path0){
  const dom=new JSDOM('<body>'+body+'</body>',{url:path0||'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const beacons=[];dom.window.navigator.sendBeacon=u=>{beacons.push(u);return true};
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(real)).replace('__YTF_CONFIG__',cfg));
  for(let i=0;i<7;i++){ dom.window.document.body.appendChild(dom.window.document.createElement('i')); dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await new Promise(r=>setTimeout(r,2100)); }
  /* the page also sends /__ytf_diag samples (Diagnostics); this test counts the canary beacons only */
  const cb=beacons.filter(u=>u.indexOf('/__ytf_canary')===0);
  const ok=cb.length===expectBeacons&&(expectBeacons===0||cb[0].startsWith('/__ytf_canary'));
  console.log((ok?'PASS ':'FAIL ')+name,'beacons='+cb.length);return ok;
}
(async()=>{
  /* cases are independent (own window, own clock): run them side by side, the slowest one (about 20 s) sets the total instead of the sum */
  const jobs=[];const r={push:p=>jobs.push(p)};
  r.push(run('links but no cards -> one beacon',links(7),1));
  r.push(run('too few links -> none',links(5),0));
  r.push(run('cards present -> none','<ytm-compact-video-renderer><h3>x</h3></ytm-compact-video-renderer>'+links(7),0));
  r.push(run('watch page -> none',links(7),0,'https://m.youtube.com/watch?v=x'));
  r.push((async()=>{ /* clear: cards match again after a beacon -> an ok=1 beacon follows */
    const dom=new JSDOM('<body>'+links(7)+'</body>',{url:'https://m.youtube.com/feed/subscriptions',runScripts:'outside-only',pretendToBeVisual:true});
    const b=[];dom.window.navigator.sendBeacon=u=>{b.push(u);return true};
    dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(real)).replace('__YTF_CONFIG__',cfg));
    for(let i=0;i<7;i++){ dom.window.document.body.appendChild(dom.window.document.createElement('i')); dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await new Promise(r=>setTimeout(r,2100)); }
    dom.window.document.body.insertAdjacentHTML('beforeend','<ytm-compact-video-renderer><h3>x</h3></ytm-compact-video-renderer>');
    for(let i=0;i<2;i++){ dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await new Promise(r=>setTimeout(r,2100)); }
    const cb=b.filter(u=>u.indexOf('/__ytf_canary')===0);   /* /__ytf_diag samples share the beacon channel */
    const ok=cb.length===2&&cb[0].startsWith('/__ytf_canary?z=')&&cb[1]==='/__ytf_canary?ok=1';
    console.log((ok?'PASS ':'FAIL ')+'beacon then matching cards -> ok=1',JSON.stringify(b));return ok;
  })());
  const tiles=Array.from({length:5},(_,i)=>`<div class="not-a-feed"><a href="/watch?v=r${i}">r${i}</a></div>`).join('')+links(2);
  r.push(run('5 watch links in non-feed containers on /watch -> none',tiles,0,'https://m.youtube.com/watch?v=x'));
  r.push(run('same on channel Videos -> none',tiles+links(3),0,'https://m.youtube.com/@x/videos'));
  r.push(run('same on /playlist -> none',tiles+links(3),0,'https://m.youtube.com/playlist?list=PL1'));
  r.push(run('same on /feed/history -> one beacon',tiles+links(3),1,'https://m.youtube.com/feed/history'));
  r.push(run('home / with no cards -> one beacon',links(7),1,'https://m.youtube.com/'));
  const res=await Promise.all(jobs);process.exit(res.every(Boolean)?0:1);
})();
