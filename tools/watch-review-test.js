/* Watch-page review tests (jsdom, real captured DOM). Run: NODE_PATH=tests/dom-regression/node_modules node tools/watch-review-test.js */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const fx=n=>zlib.gunzipSync(fs.readFileSync(path.join(__dirname,'fixtures',n+'.html.gz'))).toString('utf8');
function mk(html,url,cfg,nav){const vc=new VirtualConsole();vc.on('jsdomError',e=>{if(/navigation/i.test(e.message))nav.n++});
 const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
 dom.window.eval(src.replace('__YTF_SELECTORS__',S).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({keywords:[],hideChannels:[],showKeywords:[],showChannels:[]},cfg))));return dom}
(async()=>{let fail=0;const chk=(n,c,d)=>{if(!c)fail++;console.log((c?'PASS ':'FAIL ')+n+(c?'':' '+JSON.stringify(d)))};
 /* R1: SPA tap onto a blocked video wipes the page; Back must not leave "Video unavailable" showing on the allowed video */
 {const nav={n:0};const dom=mk(fx('watch-live-mobile'),'https://m.youtube.com/watch?v=allowedA',{keywords:['lofi hip hop']},nav);await sleep(400);
  const w=dom.window;chk('R1 precondition: blocked page shown',/Video unavailable/.test(w.document.title),{});
  w.history.pushState({},'','/watch?v=otherB');w.history.back();await sleep(300);
  w.history.pushState({},'','/watch?v=allowedA');w.dispatchEvent(new w.PopStateEvent('popstate'));await sleep(400);
  chk('R1 popstate after a blocked-page wipe forces a reload (YouTube router is gone)',nav.n>=1,{reloads:nav.n})}
 /* R2: autoplay click lost when YouTube has not attached its handler yet must be retried */
 {const nav={n:0};const dom=mk(fx('watch-player-desktop'),'https://www.youtube.com/watch?v=aqz-KE-bpKQ',{disableAutoplay:true},nav);const w=dom.window,d=w.document;
  const t=d.querySelector('.ytp-autonav-toggle-button');let clicks=0;
  t.addEventListener('click',()=>{clicks++;if(clicks>=2)t.setAttribute('aria-checked','false')});
  await sleep(1600);const x=d.createElement('div');d.body.appendChild(x);await sleep(400);d.body.appendChild(d.createElement('div'));await sleep(1500);d.body.appendChild(d.createElement('div'));await sleep(1500);
  chk('R2 first click ignored by YouTube: toggle is retried until it is off',t.getAttribute('aria-checked')==='false',{clicks});
  chk('R2 retries are bounded',clicks<=6,{clicks})}
 console.log(fail?fail+' FAILED':'ALL PASS');process.exit(fail?1:0)})();
