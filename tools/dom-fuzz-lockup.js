// Seeded DOM fuzz of injection.js playlist/mix/Shorts rules with a ground-truth oracle. SYNTHETIC cards (the desktop yt-lockup-view-model and mobile ytm-lockup-view-model markup is not in a real capture), each with a known kind, mixed with the real channel-videos cards as background.
// Invariants: no exception; a video card is never hidden (false positive); a card of a kind the rules claim to hide is hidden (miss); an inner card hidden inside a wrapper leaves the wrapper empty (gap, reported separately). Prints the seed and the card on failure.
// Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-lockup.js [seeds=200] [firstSeed=1]
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const selObj=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;const sel=JSON.stringify(selObj);
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString('utf8');
const SEEDS=+(process.argv[2]||200),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const ALPHA='abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-';
const vid=R=>{let s='';for(let i=0;i<11;i++)s+=ALPHA[Math.floor(R()*64)];return s};
const rid=(R,n)=>{let s='';for(let i=0;i<n;i++)s+=ALPHA[Math.floor(R()*64)];return s};
/* kinds: expect.hide is {pl:bool,mix:bool} meaning "hidden when hidePlaylist / hideMixes". design:true marks a documented non-detection. */
function makeCard(R,d){
  const kind=['video','videoInList','videoInMix','pl11','pl32','pl10','pl9','rdDesk','plMob','rdMob','plMobAbs','videoMobList','noLink','upperPath','plTag','radioTag','shortsTag'][Math.floor(R()*17)];
  const desk=!['plMob','rdMob','plMobAbs','videoMobList','noLink','upperPath','plTag','radioTag','shortsTag'].includes(kind)||false;
  const e=(t,a,h)=>{const x=d.createElement(t);for(const k in a)x.setAttribute(k,a[k]);if(h)x.innerHTML=h;return x};
  let el,exp={pl:false,mix:false,note:''};const v=vid(R),t='Title '+rid(R,6);
  const dl=(id,href)=>{const x=e('yt-lockup-view-model',{});const h=e('div',{class:'yt-lockup-view-model-wiz content-id-'+id});h.appendChild(e('a',{href:href},t));x.appendChild(h);return x};
  switch(kind){
   case 'video':el=dl(v,'/watch?v='+v);break;
   case 'videoInList':el=dl(v,'/watch?v='+v+'&list=PL'+rid(R,11));break;
   case 'videoInMix':el=dl(v,'/watch?v='+v+'&list=RD'+rid(R,11));break;
   case 'pl11':{const id='PL'+rid(R,11);el=dl(id,'/watch?v='+v+'&list='+id);exp.pl=true;break}
   case 'pl32':{const id='PL'+rid(R,32);el=dl(id,'/watch?v='+v+'&list='+id);exp.pl=true;break}
   case 'pl10':{const id='PL'+rid(R,10);el=dl(id,'/watch?v='+v+'&list='+id);exp.pl=true;break}
   case 'pl9':{const id='PL'+rid(R,9);el=dl(id,'/watch?v='+v);break}   /* 11 chars: a video id that starts with PL */
   case 'rdDesk':{const id='RD'+rid(R,11);el=dl(id,'/watch?v='+v+'&list='+id);exp.mix=true;exp.note='desktop RD lockup (design: not matched)';break}
   case 'plMob':el=e('ytm-lockup-view-model',{});el.appendChild(e('a',{href:'/playlist?list=PL'+rid(R,11)},t));exp.pl=true;break;
   case 'rdMob':el=e('ytm-lockup-view-model',{});el.appendChild(e('a',{href:'/playlist?list=RD'+rid(R,11)},t));exp.mix=true;break;
   case 'plMobAbs':el=e('ytm-lockup-view-model',{});el.appendChild(e('a',{href:'https://m.youtube.com/playlist?list=PL'+rid(R,11)},t));exp.pl=true;break;
   case 'videoMobList':el=e('ytm-lockup-view-model',{});el.appendChild(e('a',{href:'/watch?v='+v+'&list=PL'+rid(R,11)},t));break;
   case 'noLink':el=e('ytm-lockup-view-model',{},'<span>'+t+'</span>');break;
   case 'upperPath':el=e('ytm-lockup-view-model',{});el.appendChild(e('a',{href:'/Playlist?list=PL'+rid(R,11)},t));break;
   case 'plTag':el=e('ytm-compact-playlist-renderer',{},'<a href="/playlist?list=PL'+rid(R,11)+'">'+t+'</a>');exp.pl=true;break;
   case 'radioTag':el=e('ytm-compact-radio-renderer',{},'<a href="/watch?v='+v+'&list=RD'+rid(R,11)+'">'+t+'</a>');exp.mix=true;break;
   case 'shortsTag':el=e('ytm-shorts-lockup-view-model',{},'<a href="/shorts/'+v+'">'+t+'</a>');exp.shorts=true;break;
  }
  return {el,kind,exp,desk};
}
async function one(seed,mode){
  const R=rng(seed*7919+mode);const cfg={keywords:[],showKeywords:[],showOnChannels:true,hideShorts:!!(mode&1),hidePlaylist:!!(mode&2),hideMixes:!!(mode&4)};
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM(html,{url:'https://www.youtube.com/feed/subscriptions',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document;w.addEventListener('error',e=>errs.push(String(e.message)));
  const host=d.createElement('div');host.id='fuzzhost';d.body.appendChild(host);
  const cards=[];const n=3+Math.floor(R()*10);
  for(let i=0;i<n;i++){
    const c=makeCard(R,d);const wrap=R()<0.5;
    let top=c.el;
    if(wrap){const rw=d.createElement(c.desk?'ytd-rich-item-renderer':'ytm-rich-item-renderer');const inner=d.createElement('div');inner.appendChild(c.el);rw.appendChild(inner);top=rw;c.wrapper=rw;}
    /* nested: sometimes put a video card INSIDE an outer shelf/row element, or a list card inside a video wrapper after the video */
    if(R()<0.15){const o=d.createElement('ytd-rich-item-renderer');const v2=makeCard(R,d);o.appendChild(top);o.appendChild(v2.el);top=o;c.outerWithSibling=o;c.sibling=v2;}
    if(R()<0.1)c.el.setAttribute('class',(c.el.getAttribute('class')||'')+' weird-class content-id-'+rid(R,3)+' ytf-keyword-hidden-x');
    host.appendChild(top);cards.push(c);
  }
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(60);
  const hid=el=>el.classList.contains('ytf-keyword-hidden');
  const fails=[],gaps=[],design=[];
  for(const c of cards){
    const h=hid(c.el);const want=(c.exp.pl&&cfg.hidePlaylist)||(c.exp.mix&&cfg.hideMixes)||(c.exp.shorts&&cfg.hideShorts);
    const isVideo=!c.exp.pl&&!c.exp.mix&&!c.exp.shorts;
    if(isVideo&&h)fails.push({k:'FALSE-POSITIVE',kind:c.kind,seed,mode,html:c.el.outerHTML.slice(0,300)});
    else if(want&&!h){(c.exp.note?design:fails).push({k:c.exp.note?'DESIGN-MISS':'MISS',kind:c.kind,seed,mode,html:c.el.outerHTML.slice(0,300)})}
    else if(!want&&!isVideo&&h)fails.push({k:'HIDDEN-WITHOUT-CONFIG',kind:c.kind,seed,mode});
    if(want&&h&&c.wrapper&&!hid(c.wrapper)&&!c.outerWithSibling)gaps.push({kind:c.kind,seed,mode});
  }
  if(errs.length)fails.push({k:'THROW',seed,mode,msg:errs[0]});
  /* idempotence: a second sweep changes nothing */
  const snap=[...d.querySelectorAll('#fuzzhost *')].map(x=>x.className).join('|');
  d.body.appendChild(d.createElement('div'));await wait(60);
  if([...d.querySelectorAll('#fuzzhost *')].map(x=>x.className).join('|')!==snap)fails.push({k:'NOT-STABLE',seed,mode});
  w.close();return {fails,gaps,design,n};
}
(async()=>{let F=[],G=[],D=[],cards=0;const t0=Date.now();
 for(let s=FIRST;s<FIRST+SEEDS;s++)for(const m of [0,1,2,3,4,5,6,7]){const r=await one(s,m);F.push(...r.fails);G.push(...r.gaps);D.push(...r.design);cards+=r.n}
 const cnt=a=>a.reduce((o,x)=>(o[(x.k||'gap')+':'+x.kind]=(o[(x.k||'gap')+':'+x.kind]||0)+1,o),{});
 console.log('seeds',SEEDS,'x 8 configs, cards',cards,(Date.now()-t0)+' ms');
 console.log('FAIL counts',JSON.stringify(cnt(F)));console.log('wrapper-left-empty gaps',JSON.stringify(cnt(G)));console.log('design misses',JSON.stringify(cnt(D)));
 F.slice(0,6).forEach(x=>console.log('  ',JSON.stringify(x)));G.slice(0,2).forEach(x=>console.log('  gap',JSON.stringify(x)));
 console.log(F.length||G.length?"FAIL dom-fuzz-lockup: "+F.length+" invariant failures, "+G.length+" wrapper gaps":"PASS dom-fuzz-lockup");process.exit(F.length||G.length?1:0)})();
