// Seeded DOM fuzz of the hide-Shorts rules: Shorts in a rich-item wrapper, nested 0-6 levels, standalone shorts lockups, Shorts shelves in rich sections, and dynamic changes after the first scan (hydrate, content added to a hidden section, cards recycled to the other kind, skeletons filled).
// SYNTHETIC cards on the real channel-videos DOM. The oracle is recomputed from ground truth after every change: a video card is never hidden; a Shorts card is hidden; a section is hidden iff it holds a Shorts link and no /watch link.
// Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-shorts-nested.js [seeds=200] [firstSeed=1]
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const selObj=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;const sel=JSON.stringify(selObj);
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString('utf8');
const SEEDS=+(process.argv[2]||200),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const AL='abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-';
const rid=(R,n)=>{let s='';for(let i=0;i<n;i++)s+=AL[Math.floor(R()*64)];return s};
const WRAP=['div','ytm-item-section-renderer','ytm-media-item','span','ytm-rich-item-renderer','ytd-rich-item-renderer','ytm-lockup-view-model'];
function build(R,d){
  const mk=(t,a,h)=>{const x=d.createElement(t);for(const k in a)x.setAttribute(k,a[k]);if(h)x.innerHTML=h;return x};
  const kind=['short','video','shortThenVideo','videoThenShort','shortsTag','reelTag','overlayShort','skeleton'][Math.floor(R()*8)];
  const id=rid(R,11),top=mk(R()<0.5?'ytm-rich-item-renderer':'ytd-rich-item-renderer',{});let cur=top;const depth=Math.floor(R()*7);
  for(let i=0;i<depth;i++){const w=mk(WRAP[Math.floor(R()*WRAP.length)],{});cur.appendChild(w);cur=w}
  const item={top,kind,id};
  const short=()=>mk('a',{href:'/shorts/'+id},'S '+id), vid=()=>mk('a',{href:'/watch?v='+rid(R,11)},'V');
  if(kind==='short'){cur.appendChild(short());item.isShort=true}
  else if(kind==='video'){cur.appendChild(vid());item.isShort=false}
  else if(kind==='shortThenVideo'){cur.appendChild(short());cur.appendChild(vid());item.isShort=true}
  else if(kind==='videoThenShort'){cur.appendChild(vid());cur.appendChild(short());item.isShort=false}
  else if(kind==='shortsTag'){cur.appendChild(mk('ytm-shorts-lockup-view-model',{},'<a href="/shorts/'+id+'">S</a>'));item.isShort=true}
  else if(kind==='reelTag'){cur.appendChild(mk('ytd-reel-item-renderer',{},'<a href="/shorts/'+id+'">S</a>'));item.isShort=true}
  else if(kind==='overlayShort'){const a=mk('a',{href:'/watch?v='+id});a.appendChild(mk('div',{'data-style':'SHORTS'}));cur.appendChild(a);item.isShort=true}
  else{item.skeleton=cur;item.isShort=null}   /* empty shell, filled later */
  item.cur=cur;item.mk=mk;item.short=short;item.vid=vid;return item;
}
const known=[];
async function one(seed){
  const R=rng(seed*104729+1);const cfg={keywords:[],showKeywords:[],showOnChannels:true,hideShorts:true};
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM(html,{url:'https://m.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document;w.addEventListener('error',e=>errs.push(String(e.message)));
  const host=d.createElement('div');host.id='fuzzhost';d.body.appendChild(host);
  const items=[],secs=[];
  const mkSec=()=>{const s=d.createElement(R()<0.5?'ytm-rich-section-renderer':'ytd-rich-section-renderer');const nShort=1+Math.floor(R()*3),withVideo=R()<0.4;
    const sec={el:s,cards:[]};for(let i=0;i<nShort;i++){const c=d.createElement('ytm-shorts-lockup-view-model');c.innerHTML='<a href="/shorts/'+rid(R,11)+'">S</a>';s.appendChild(c);sec.cards.push(c)}
    if(withVideo){const cd=d.createElement('ytm-video-with-context-renderer'),a=d.createElement('a');a.setAttribute('href','/watch?v='+rid(R,11));a.textContent='Video '+rid(R,4);cd.appendChild(a);s.appendChild(cd)}
    if(R()<0.25){const o=d.createElement('ytm-rich-section-renderer');o.appendChild(s);sec.outer=o;host.appendChild(o)}else host.appendChild(s);secs.push(sec)};
  const n=3+Math.floor(R()*8);for(let i=0;i<n;i++){const it=build(R,d);items.push(it);host.appendChild(it.top)}
  const ns=Math.floor(R()*3);for(let i=0;i<ns;i++)mkSec();
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(60);
  const ops=[];const nops=Math.floor(R()*5);
  for(let k=0;k<nops;k++){
    const op=['appendItem','fillSkeleton','flipToVideo','flipToShort','videoIntoSection','shortIntoSection','hrefOnlyToVideo','hrefOnlyToShort'][Math.floor(R()*8)];ops.push(op);
    if(op==='appendItem'){const it=build(R,d);items.push(it);host.appendChild(it.top)}
    else if(op==='fillSkeleton'){const it=items.find(x=>x.skeleton&&x.isShort===null);if(it){const s=R()<0.5;it.skeleton.appendChild(s?it.short():it.vid());it.isShort=s}}
    else if(op==='flipToVideo'){const it=items.find(x=>x.kind==='short'&&x.isShort&&x.top.querySelector('a'));if(it){const a=it.top.querySelector('a');a.setAttribute('href','/watch?v='+rid(R,11));a.textContent='T '+rid(R,5);it.isShort=false;it.recycledToVideo=true}}
    else if(op==='flipToShort'){const it=items.find(x=>x.kind==='video'&&x.isShort===false&&x.top.querySelector('a'));if(it){const a=it.top.querySelector('a');a.setAttribute('href','/shorts/'+rid(R,11));a.textContent='T '+rid(R,5);it.isShort=true}}
    else if(op==='hrefOnlyToVideo'){const it=items.find(x=>x.kind==='short'&&x.isShort&&x.top.querySelector('a'));if(it){it.top.querySelector('a').setAttribute('href','/watch?v='+rid(R,11));it.isShort=false}}
    else if(op==='hrefOnlyToShort'){const it=items.find(x=>x.kind==='video'&&x.isShort===false&&x.top.querySelector('a'));if(it){it.top.querySelector('a').setAttribute('href','/shorts/'+rid(R,11));it.isShort=true}}
    else if(op==='videoIntoSection'){const s=secs[Math.floor(R()*secs.length)];if(s){const cd=d.createElement('ytm-video-with-context-renderer'),a=d.createElement('a');a.setAttribute('href','/watch?v='+rid(R,11));a.textContent='Video '+rid(R,4);cd.appendChild(a);s.el.appendChild(cd)}}
    else if(op==='shortIntoSection'){const s=secs[Math.floor(R()*secs.length)];if(s){const c=d.createElement('ytm-shorts-lockup-view-model');c.innerHTML='<a href="/shorts/'+rid(R,11)+'">S</a>';s.el.appendChild(c);s.cards.push(c)}}
    await wait(60);
  }
  await wait(120);
  const hid=el=>el.classList.contains('ytf-keyword-hidden');const fails=[];if(process.env.DBG)console.log('DOM',seed,host.outerHTML.replace(/ href="[^"]*"/g,m=>m.slice(0,16)+'"').slice(0,2500));
  for(const it of items){
    const h=hid(it.top)||[...it.top.querySelectorAll('*')].some(x=>hid(x)&&(x.tagName.includes('SHORTS')||x.tagName.includes('REEL')));
    const topHid=hid(it.top);
    if(it.isShort===false&&topHid)fails.push({k:'FALSE-POSITIVE video wrapper hidden'+(it.recycledToVideo?' (card recycled from a Short, was hidden)':''),kind:it.kind,seed,ops});
    if(it.isShort===true&&!h)fails.push({k:'MISS short not hidden',kind:it.kind,seed,ops,html:it.top.outerHTML.slice(0,500)});
    if(it.isShort===true&&it.kind!=='shortsTag'&&it.kind!=='reelTag'&&!topHid&&!hid(it.top.querySelector('a')||it.top))fails.push({k:'GAP short card hidden but wrapper left',kind:it.kind,seed,ops});
  }
  for(const s of secs){
    const hasShort=!!s.el.querySelector('a[href^="/shorts/"],ytm-shorts-lockup-view-model'),hasVid=!!s.el.querySelector('a[href*="/watch?v="]');
    const want=hasShort&&!hasVid;
    if(want&&!hid(s.el))fails.push({k:'MISS shorts-only section visible',seed,ops});
    if(!want&&hid(s.el))fails.push({k:'FALSE-POSITIVE section with a video hidden'+(ops.includes('videoIntoSection')?' (video added after the section was hidden)':''),seed,ops});
    for(const c of s.cards)if(!hid(c)&&!hid(s.el))fails.push({k:'MISS shorts card in section visible',seed,ops});
  }
  if(errs.length)fails.push({k:'THROW',seed,msg:errs[0],ops});
  w.close();return fails;
}
(async()=>{const F=[];const t0=Date.now();for(let s=FIRST;s<FIRST+SEEDS;s++)F.push(...await one(s));
 const c={};F.forEach(x=>{const k=x.k+(x.kind?' ['+x.kind+']':'');c[k]=(c[k]||0)+1});
 const kc={};known.forEach(x=>{kc[x.k]=(kc[x.k]||0)+1});console.log('known limitations (reported, not failing)',JSON.stringify(kc,null,1));console.log('seeds',SEEDS,(Date.now()-t0)+' ms');console.log('FAIL counts',JSON.stringify(c,null,1));F.slice(0,8).forEach(x=>console.log('  ',JSON.stringify(x)));
 console.log(F.length?'FAIL dom-fuzz-shorts-nested: '+F.length:'PASS dom-fuzz-shorts-nested');process.exit(F.length?1:0)})();
