// Seeded DYNAMIC fuzz of lockup cards (playlist / mix / Shorts / channel / video) on the real channel-videos DOM: a card changes kind IN THE SAME ELEMENT (YT recycles), only aria-label changes, only href changes, the card moves between containers and pages (home -> search), is removed and re-attached (also changed while detached).
// SYNTHETIC cards (desktop yt-lockup-view-model and mobile ytm-lockup-view-model markup is not in a real capture). Oracle recomputed from ground truth after every op: card hidden iff (short && hideShorts) || (playlist && hidePlaylist) || (mix && hideMixes) || (video && keyword in its title or aria-label; any card whose first link is /watch or /shorts: video, short, desktop list lockup); its rich-item wrapper hidden iff the card is hidden. Desktop RD (mix) is a design non-detection and never generated.
// Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-lockup-recycle.js [seeds=40] [firstSeed=1]    (DBG=1 prints the last DOM on a failure)
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString('utf8');
const SEEDS=+(process.argv[2]||40),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const AL='abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-';
const rid=(R,n)=>{let s='';for(let i=0;i<n;i++)s+=AL[Math.floor(R()*64)];return s};
const KW='zzkw';
const MOB=['video','short','pl','mix','channel'],DESK=['video','short','dpl','channel'];
/* write kind k into card c IN PLACE (same elements, attributes and text rewritten) */
function setKind(R,c,k,part){   /* part: 'all' | 'hrefOnly' (only href/class) */
  const a=c.a,id=rid(R,11);c.kind=k;
  let href;
  if(c.desk){
    const pl='PL'+rid(R,11);
    c.host.setAttribute('class','yt-lockup-view-model-wiz content-id-'+(k==='dpl'?pl:id));
    href=k==='short'?'/shorts/'+id:k==='channel'?'/@'+rid(R,6):k==='dpl'?'/watch?v='+id+'&list='+pl:'/watch?v='+id;
  }else{
    href=k==='short'?'/shorts/'+id:k==='channel'?'/@'+rid(R,6):k==='pl'?'/playlist?list=PL'+rid(R,11):k==='mix'?'/playlist?list=RD'+rid(R,11):'/watch?v='+id;
  }
  a.setAttribute('href',href);
  if(part!=='hrefOnly')setText(R,c);
}
function setText(R,c){   /* title text / aria-label; keyword only on kinds whose title the rules read (a /watch link) */
  const kwOk=['video','dpl','short'].includes(c.kind); c.blocked=kwOk&&R()<0.4;
  const t='T '+(c.blocked?KW+' ':'')+rid(R,5);
  if(c.style==='aria'){c.a.textContent='';c.a.setAttribute('aria-label',t)}else{c.a.removeAttribute('aria-label');c.a.textContent=t}
}
function build(R,d){
  const desk=R()<0.5,e=(t,x)=>{const n=d.createElement(t);for(const k in x)n.setAttribute(k,x[k]);return n};
  const el=e(desk?'yt-lockup-view-model':'ytm-lockup-view-model',{});let host=el;
  if(desk){host=e('div',{});el.appendChild(host)}
  const a=e('a',{href:'/watch?v=x'});host.appendChild(a);
  const c={el,desk,host,a,style:R()<0.4?'aria':'text',kind:'video'};
  const ks=desk?DESK:MOB;setKind(R,c,ks[Math.floor(R()*ks.length)]);
  c.top=el;if(R()<0.5){const w=e(desk?'ytd-rich-item-renderer':'ytm-rich-item-renderer',{});const i=e('div',{});i.appendChild(el);w.appendChild(i);c.wrapper=w;c.top=w}
  return c;
}
async function one(seed,mode){
  const R=rng(seed*7907+mode*31+5);
  const cfg={keywords:[KW],showKeywords:[],showOnChannels:true,hideShorts:!!(mode&1),hidePlaylist:!!(mode&2),hideMixes:!!(mode&4)};
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM(html,{url:'https://www.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document;w.addEventListener('error',e=>errs.push(String(e.message)));
  const hostA=d.createElement('div'),hostB=d.createElement('div');hostA.id='hostA';hostB.id='hostB';d.body.appendChild(hostA);d.body.appendChild(hostB);
  const cards=[],n=3+Math.floor(R()*7);
  for(let i=0;i<n;i++){const c=build(R,d);c.home=hostA;cards.push(c);hostA.appendChild(c.top)}
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(60);
  const ops=[],nops=1+Math.floor(R()*6);
  for(let o=0;o<nops;o++){
    const op=['recycle','recycle','hrefOnly','ariaOnly','move','detach','search'][Math.floor(R()*7)];
    const c=cards[Math.floor(R()*cards.length)];ops.push(op);
    const ks=c.desk?DESK:MOB;
    if(op==='recycle'){setKind(R,c,ks[Math.floor(R()*ks.length)],'all')}
    else if(op==='hrefOnly'){setKind(R,c,ks[Math.floor(R()*ks.length)],'hrefOnly');}
    else if(op==='ariaOnly'){c.blocked=['video','dpl','short'].includes(c.kind)&&R()<0.5;const t='T '+(c.blocked?KW+' ':'')+rid(R,5);if(c.style==='aria')c.a.setAttribute('aria-label',t);else c.a.textContent=t}
    else if(op==='move'){const to=c.top.parentNode===hostA?hostB:hostA;to.appendChild(c.top)}
    else if(op==='detach'){const p=c.top.parentNode;c.top.remove();await wait(40);if(R()<0.6)setKind(R,c,ks[Math.floor(R()*ks.length)],'all');(R()<0.5?hostA:hostB).appendChild(c.top)}
    else if(op==='search'){try{w.history.pushState({},'','/results?search_query=q'+o)}catch(e){errs.push('push '+e.message)}hostB.appendChild(c.top)}
    await wait(60);
  }
  await wait(150);
  const hid=el=>el.classList.contains('ytf-keyword-hidden'),fails=[];
  for(const c of cards){
    if(!c.top.isConnected)continue;
    const want=(c.kind==='short'&&cfg.hideShorts)||(c.kind==='pl'&&cfg.hidePlaylist)||(c.kind==='dpl'&&cfg.hidePlaylist)||(c.kind==='mix'&&cfg.hideMixes)||(['video','dpl','short'].includes(c.kind)&&((c.a.textContent||'')+(c.a.getAttribute('aria-label')||'')).includes(KW));
    const h=hid(c.el),wh=c.wrapper?hid(c.wrapper):h;
    const base={seed,mode,ops:ops.join(','),kind:c.kind,desk:c.desk,style:c.style,blocked:((c.a.textContent||'')+(c.a.getAttribute('aria-label')||'')).includes(KW)};
    if(want&&!h)fails.push({k:'MISS card not hidden',...base});
    else if(!want&&h)fails.push({k:'FALSE-POSITIVE card hidden',...base});
    else if(c.wrapper&&want!==wh)fails.push({k:want?'GAP wrapper left':'FALSE-POSITIVE wrapper hidden',...base});
  }
  if(errs.length)fails.push({k:'THROW',seed,mode,msg:errs[0]});
  if(fails.length&&process.env.DBG)console.log('DOM',seed,mode,d.body.innerHTML.slice(d.body.innerHTML.indexOf('id="hostA"')).replace(/ href="[^"]*"/g,m=>m.slice(0,18)+'"').slice(0,1800));
  w.close();return fails;
}
(async()=>{const F=[];const t0=Date.now();
 for(let s=FIRST;s<FIRST+SEEDS;s++)for(let m=0;m<8;m++)F.push(...await one(s,m));
 const cnt={};F.forEach(x=>{const k=x.k+' ['+x.kind+(x.desk?' desk':' mob')+']';cnt[k]=(cnt[k]||0)+1});
 console.log('seeds',SEEDS,'x 8 configs',(Date.now()-t0)+' ms');console.log('FAIL counts',JSON.stringify(cnt,null,1));F.slice(0,6).forEach(x=>console.log('  ',JSON.stringify(x)));
 console.log(F.length?'FAIL dom-fuzz-lockup-recycle: '+F.length:'PASS dom-fuzz-lockup-recycle');process.exit(F.length?1:0)})();
