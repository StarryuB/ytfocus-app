// VT=1 CAND=1 matrix extra (2026-12-08): ranges 5000 and 9000 (4 chunks x 75 each): 7040 and 7193 probes, 3032 and 3120 wanting hidden, all hidden at 60 virtual ms, 0 flicker candidates, FAIL {} everywhere. No mutant check was run on this harness.
// VT=1 validated on the real app (lane tip 1f4ba59c): dom-fuzz-lazy-skeleton 300 seeds x 32 configs on seeds 1-300 and 2000-2299: 7235 and 7202 probes, 3145 and 3171 wanting hidden, all hidden at 60 virtual ms, 0 candidates, FAIL counts {}. Wall time 4 chunks in parallel ~520 s per 75 seeds (real clock: about 2 h for 300 seeds).
// Seeded DYNAMIC fuzz on REAL YouTube mobile/desktop STRUCTURES cut from the repo fixtures (tests/dom-regression/fixtures): whole units (ytm-shelf-renderer, ytm-item-section-renderer, ytm-rich-section-renderer with their nested cards: media-item > video-with-context, rich-item > compact-video, shorts/reel lockups) are cloned into a blank youtube.com page, then changed the way YouTube does: a card RECYCLED in place for another video, a TITLE rewritten after the card was already hidden/shown, a LAZY skeleton filled later, a card MOVED to another unit, DETACHED and re-attached, navigation / <-> /feed/library.
// Oracle (independent of the page script): truth per card taken ONCE from the pristine real card (first title-selector text, first channel-selector text, kind from markup); hidden iff blocked keyword (substring, accents folded) in title/channel, hidden channel (whole word), show-only topic missing (not on /feed/library), Shorts+hideShorts, playlist+hidePlaylist (not on library); a skeleton (no content yet) is never hidden. Also every nested container inside a top-level card must agree with the card (no half-hidden nesting).
// Fixed seeds. Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-lazy-skeleton.js [seeds=10] [firstSeed=1]   (INJ=<other injection.js>)
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const SELO=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;const sel=JSON.stringify(SELO);
const FX=path.join(root,'tests/dom-regression/fixtures');
const SEEDS=+(process.argv[2]||20),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const rwait=ms=>new Promise(r=>setTimeout(r,ms));const VT=!!process.env.VT;   /* KEEP and AUTOFLIP are ON by default (they make a5 visible); KEEP=0 / AUTOFLIP=0 turns them off for debugging; AUTOFLIP needs KEEP */
const KEEPON=process.env.KEEP!=='0',AUTOFLIPON=process.env.AUTOFLIP!=='0'&&KEEPON;   /* VT=1: virtual clock inside the page (setTimeout, rAF, Date.now) and in wait(): no dependence on machine speed */
const fold=s=>String(s||'').normalize('NFKD').replace(/\p{M}+/gu,'').normalize('NFC').replace(process.env.VNFOLD?/[đĐðÐ]/g:/(?!)/g,'d').toLowerCase().replace(/\s+/g,' ').trim();/* VNFOLD: the app folds d-stroke to d on purpose (injection.js norm, doc comment: incl. Vietnamese đ); the oracle had no rule for it, which the Vietnamese titles exposed (FALSE-POSITIVE with a keyword containing đ) */
const foldRef=s=>String(s||'').normalize('NFKD').replace(/\p{M}+/gu,'').normalize('NFC').replace(/[đĐðÐ]/g,'d').toLowerCase().replace(/\s+/g,' ').trim();/* VNFOLD: reference fold (always folds d-stroke and eth to d, like the app). The keyword and the title candidates are picked with it, NOT with the oracle fold above: with the oracle fold a title that holds capital eth was filtered out whenever the oracle fold missed that letter, so an oracle mutant without capital eth could never produce a mismatch (survived, r191) */
const LN=/[\p{L}\p{N}\p{M}]/u;
const wordIn=(t,h)=>{let f=0,a;while((a=h.indexOf(t,f))!==-1){const b=a>0?h[a-1]:'',e=h[a+t.length]||'';if(!(b&&LN.test(b))&&!(e&&LN.test(e)))return true;f=a+1}return false};
const CONT=SELO.containers.concat(['yt-lockup-view-model']).join(',');
const TSEL=SELO.title.join(','),CSEL=SELO.channel.join(',');
/* ---- pool of real units and real cards ---- */
const UNIT='ytm-shelf-renderer,ytm-item-section-renderer,ytm-rich-section-renderer,ytd-rich-section-renderer,ytd-item-section-renderer,ytd-shelf-renderer';
function cardTruth(el,f){
  const t=el.querySelector(TSEL),c=el.querySelector(CSEL);const title=t?fold(t.textContent):'',chan=c?fold(c.textContent):'';
  if(!title)return null;
  const a=el.querySelector('a[href]'),href=a?a.getAttribute('href')||'':'';
  const host=el.querySelector('[class*="content-id-"]'),cls=host?host.getAttribute('class')||'':'';
  if(/(^|\s)content-id-RD/.test(cls)||/^(https?:\/\/[^\/]*)?\/playlist\?list=RD/.test(href)||/RADIO/.test(el.tagName))return null;
  const kind=/^(\/shorts\/)/.test(href)||/SHORTS|REEL/.test(el.tagName)?'short':(/(^|\s)content-id-PL[\w-]{10,}(\s|$)/.test(cls)||/^(https?:\/\/[^\/]*)?\/playlist\?list=(?!RD)/.test(href)||/PLAYLIST/.test(el.tagName))?'playlist':'other';
  return {fx:f,tag:el.tagName,html:el.outerHTML,title,chan,kind};
}
const topCards=(root)=>[...root.querySelectorAll(CONT)].filter(el=>{let p=el.parentElement;while(p&&p!==root){if(p.matches(CONT))return false;p=p.parentElement}return !(root.matches&&root.matches(CONT)&&false)});
function loadPool(){
  const units=[],cards=[];
  for(const f of fs.readdirSync(FX).sort()){
    if(!/\.html(\.gz)?$/.test(f))continue;
    let h=fs.readFileSync(path.join(FX,f));if(f.endsWith('.gz'))h=zlib.gunzipSync(h);
    const d=new JSDOM(h.toString('utf8')).window.document;let nu=0,nc=0;
    for(const u of d.querySelectorAll(UNIT)){
      if(u.parentElement&&u.parentElement.closest(UNIT))continue;
      const tc=topCards(u).map(e=>({e,t:cardTruth(e,f)}));
      if(!tc.length||tc.length>30||tc.some(x=>!x.t))continue;   /* only units whose every card the oracle can judge */
      units.push({fx:f,html:u.outerHTML,truths:tc.map(x=>x.t),tag:u.tagName});nu++;if(nu>=12)break;
    }
    const seenP=new Set();
    for(const ri of d.querySelectorAll('ytm-rich-item-renderer,ytd-rich-item-renderer')){const P=ri.parentElement;if(!P||seenP.has(P))continue;seenP.add(P);
      const kids=[...P.children].filter(k=>/^YT[MD]-RICH-ITEM-RENDERER$/.test(k.tagName));if(kids.length<3)continue;
      for(let o=0;o+3<=kids.length&&o<24;o+=8){const grp=kids.slice(o,o+8);const tc=grp.map(e=>({e,t:cardTruth(e,f)}));if(tc.some(x=>!x.t))continue;
        /* real rich-item cards in a constructed <div> grid parent (the fixtures hold no standalone rich-grid unit) */
        units.push({fx:f,html:'<div data-grid="1">'+grp.map(e=>e.outerHTML).join('')+'</div>',truths:tc.map(x=>x.t),tag:'GRID(rich-item)'});}}
    for(const el of d.querySelectorAll(CONT)){
      if(el.parentElement&&el.parentElement.closest(CONT))continue;
      const t=cardTruth(el,f);if(t){cards.push(t);if(++nc>=40)break}
    }
  }
  return {units,cards};
}
let POOL;
const words=s=>(s.match(/[a-z]{4,}/g)||[]);
function mkEl(d,html){const t=d.createElement('div');t.innerHTML=html;return t.firstElementChild}
function setContent(c,p,d){const n=mkEl(d,p.html);
  /* KEEP=1: a recycled slot keeps the marks the app put on it (the hidden class and data-ytf-*): YT swaps the content, it does not wipe attributes it does not know. Default: wiped, as before */
  const keep=KEEPON?{hid:c.classList.contains('ytf-keyword-hidden'),at:[...c.attributes].filter(a=>/^data-ytf-/.test(a.name)).map(a=>[a.name,a.value])}:null;
  c.innerHTML=n.innerHTML;for(const at of [...c.attributes])c.removeAttribute(at.name);for(const at of [...n.attributes])c.setAttribute(at.name,at.value);
  if(keep){if(keep.hid)c.classList.add('ytf-keyword-hidden');for(const [k,v] of keep.at)c.setAttribute(k,v)}}
/* VNFOLD=1 (SYNTHETIC, default off): Vietnamese titles with many diacritics (a fixed list written for this gate, not captured from YouTube) */
const VNT0=['Đường về nhà của người Việt','Hướng dẫn nấu phở bò Hà Nội','Tiếng Việt có dấu thanh','Bài hát nhạc trẻ hay nhất','Cô gái Sài Gòn xinh đẹp','Ẩm thực miền Tây Nam Bộ','Chuyện cổ tích Việt Nam','Hoa hồng đỏ thắm mùa xuân','Thế giới động vật hoang dã','Một ngày ở Đà Lạt mờ sương','Học tiếng Anh cho người mới','Lịch sử Việt Nam thời Trần','Nhạc không lời thư giãn','Cách làm bánh cuốn nóng','Ở nơi đâu ấy tuổi thơ','Tuyệt chiêu nấu ăn ngon','Quê hương ðẹp như mơ','Ðồng quê mùa gặt'];
/* VNFOLD=2 (SYNTHETIC): 48 more titles, 64 in total, written for this gate (full marks, vi+en mix, digits, emoji, punctuation, d-stroke and eth, upper case); VNFOLD=1 keeps the 16 above and is unchanged */
const VNT2=VNT0.concat(['Đừng bỏ lỡ tập 12 phim Việt 2024','Review iPhone 15 Pro Max tiếng Việt','Top 10 bài hát Vpop 🔥 hay nhất 2023','Nấu ăn cùng mẹ: canh chua cá lóc','Vlog du lịch Đà Nẵng - Hội An 3 ngày 2 đêm','Học lập trình Python cho người mới bắt đầu','Phim hài Tết 2024 | Full HD','Hà Nội mùa thu 🍂 lá vàng rơi','ĐỒNG HỒ THÔNG MINH GIÁ RẺ','Cách học tiếng Nhật N5 trong 30 ngày','Nhạc lofi chill để học bài và làm việc','Bí quyết giảm cân an toàn tại nhà','Chuyến xe đêm Sài Gòn - Đà Lạt','Hướng dẫn cài Windows 11 từ USB','Món ngon mỗi ngày: bún riêu cua đồng','Đỗ Tất Thắng | Chuyện đời & chuyện nghề','Tiếng chim hót buổi sáng 4K ASMR','Ðiều ước giáng sinh (Official MV)','Ngôi nhà mơ ước của chúng mình','Cuộc sống ở miền quê Việt Nam','Unboxing Samsung Galaxy S24 Ultra','Làm sao để ngủ ngon hơn? 7 mẹo hay','Sơn Tùng M-TP - Chúng ta của hiện tại','Gà rán KFC tự làm tại nhà | Crispy','Lớp học online: Toán lớp 9 bài 15','Thử thách 24 giờ không dùng điện thoại','Đi chợ Bến Thành mua gì?','Học vẽ cơ bản: bóng đổ & ánh sáng','Chuyện tình Nàng Tô Thị','Bản tin thời sự 19h - 12/09/2026','Mùa hè năm ấy 🌞🏖️','Cà phê sữa đá Sài Gòn chuẩn vị','Day in my life ở Việt Nam','How to nấu phở bò ngon như quán','Lập trình Android với Kotlin - phần 3','Giọng hát Việt nhí 2023 tập 8','Quán ăn vặt Đà Lạt ngon bổ rẻ','Tản mạn về Huế mộng mơ','Tự học guitar đệm hát cơ bản','ĐƯỜNG LÊN ĐỈNH OLYMPIA','Tiếng Anh giao tiếp: 100 câu thông dụng','Bộ phim Ðông Dương (1992)','Nghệ thuật cắm hoa ngày Tết','Mẹo vặt cuộc sống hay nhất 2025','Phượt xe máy Hà Giang tháng 10','Cô bé quàng khăn đỏ - Truyện thiếu nhi','Chế biến cá kho tộ chuẩn miền Nam','Lễ hội đua ghe ngo Sóc Trăng']);/* VNFOLD=3: REAL YouTube titles read from tests/dom-regression/corpus/corpus.json (captured from m.youtube.com, nothing copied here). Kept: titles with at least 2 Vietnamese letters with marks and length >= 12; dropped, not trimmed: Shorts aria strings that carry a view-count / "play Short" tail. Topics are narrow (nhac tre, hai kich, game). */
const VNT3=(()=>{if(process.env.VNFOLD!=='3')return[];const j=JSON.parse(fs.readFileSync(path.join(root,'tests/dom-regression/corpus/corpus.json'),'utf8'));const vi=/[ăâđêôơưĂÂĐÊÔƠƯàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ]/g;const o=new Set();for(const s of Object.values(j.sources))for(const c of (s.cards||[])){const t=c.title;if(typeof t==='string'&&t.length>=12&&(t.match(vi)||[]).length>=2&&!/ (views|thousand views|million views|lượt xem)|play Short/.test(t))o.add(t)}return[...o].sort()})();
if(process.env.VNFOLD==='3')console.log('VNFOLD=3: real titles from corpus.json',VNT3.length);
const VNT=process.env.VNFOLD==='3'?VNT3:process.env.VNFOLD==='2'?VNT2:VNT0;
async function one(seed,mode){
  const R=rng(seed*7211+mode*29+11);
  const nU=1+Math.floor(R()*3),units=[];for(let i=0;i<nU;i++)units.push(POOL.units[Math.floor(R()*POOL.units.length)]);
  const allw=[].concat(...units.map(u=>u.truths.map(t=>words(t.title).concat(words(t.chan))).flat()));
  const pickw=()=>allw.length?allw[Math.floor(R()*allw.length)]:'zzqq';
  const cfg={keywords:[],hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true,hideShorts:!!(mode&1),hidePlaylist:!!(mode&2)};
  if(mode&4)cfg.keywords=[pickw()];if(mode&8){const cw=units.map(u=>u.truths.map(t=>words(t.chan)).flat()).flat();cfg.hideChannels=[cw.length?cw[Math.floor(R()*cw.length)]:'zzqq']}
  if(mode&16)cfg.showKeywords=[pickw()];
  /* VNFOLD=1: one keyword taken from a Vietnamese title of the list, written plain (no marks) or with marks; own RNG, so the random-op stream is untouched */
  let vnTok=null,vnBad=null;const RV=process.env.VNFOLD?rng(seed*977+mode*13+3):null;
  if(RV){const t0=VNT[Math.floor(RV()*VNT.length)];const ws=t0.toLowerCase().split(/\s+/).filter(x=>fold(x).length>=3);const w=ws[Math.floor(RV()*ws.length)];vnTok=foldRef(w);const acc=RV()<0.5;if(!(mode&8))cfg.keywords.push(acc?w:vnTok);else vnTok=null}/* no VN keyword when the config has hideChannels (mode&8): an extra keyword hides cards by itself and masked m2 (v1: m2 424/594 instead of 686/890) */
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM('<!doctype html><body><div id="hostA"></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document;
  let vnow=0,vseq=0;const vq=[];const tickI=()=>new Promise(r=>setImmediate(r));
  if(VT){w.setTimeout=(f,ms)=>{const id=++vseq;vq.push({id,t:vnow+(ms||0),f});return id};w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(vnow),16);w.clearTimeout=id=>{const i=vq.findIndex(x=>x.id===id);if(i>=0)vq.splice(i,1)};w.Date.now=()=>1e12+vnow}
  const wait=VT?(async ms=>{await tickI();const end=vnow+ms;for(;;){vq.sort((x,y)=>x.t-y.t||x.id-y.id);const n=vq[0];if(!n||n.t>end)break;vnow=n.t;vq.shift();try{n.f()}catch(e){}await tickI()}vnow=end;await tickI()}):rwait;
  w.addEventListener('error',e=>errs.push(String(e.message)));
  const A=d.getElementById('hostA');const cards=[],unitEls=[];
  for(const u of units){const el=mkEl(d,u.html);A.appendChild(el);unitEls.push(el);const tc=topCards(el);tc.forEach((e,i)=>cards.push({el:e,truth:u.truths[i]}))}
  /* lazy hydrate: some cards start as an empty skeleton (same tag, no content) and are filled later */
  for(const c of cards)if(R()<0.35){c.skel=c.truth;c.truth=null;
    if(R()<0.5){/* empty same-tag skeleton */for(const at of [...c.el.attributes])c.el.removeAttribute(at.name);c.el.innerHTML=''}
    else{/* placeholder: real markup kept, every text/aria/title/href removed (synthetic: no real placeholder capture) */
      const wr=d.createTreeWalker(c.el,4);let n;while((n=wr.nextNode()))n.data='';
      for(const x of [c.el,...c.el.querySelectorAll('*')])for(const at of ['aria-label','title','href','alt'])x.removeAttribute(at)}}
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(80);
  const libNow=()=>/^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/.test(w.location.pathname);
  const KK=cfg.keywords.map(fold),HH=cfg.hideChannels.map(fold),SS=cfg.showKeywords.map(fold);
  const wantOf=(p,el)=>{let want=false;if(p){want=KK.some(k=>p.title.includes(k)||p.chan.includes(k))||HH.some(h=>wordIn(h,p.chan));const lb=libNow();
      if(!want&&SS.length&&!lb)want=!SS.some(x=>p.title.includes(x)||p.chan.includes(x));if(!want&&p.kind==='short'&&cfg.hideShorts)want=true;if(!want&&p.kind==='playlist'&&cfg.hidePlaylist&&!lb)want=true}
    else if(cfg.hideShorts&&/SHORTS/.test(el.tagName))want=true;return want};
  const flick={fills:0,hiddenAt60:0,wantHidden:0};const CAND=process.env.CAND;
  const RT=['YTM-VIDEO-WITH-CONTEXT-RENDERER','YTM-COMPACT-VIDEO-RENDERER'];
  const probe=async(c)=>{if(!c.el.isConnected)return;const wn=wantOf(c.truth,c.el);flick.fills++;if(wn){flick.wantHidden++;await wait(60);if(c.el.classList.contains('ytf-keyword-hidden'))flick.hiddenAt60++;else if(CAND){const t0=Date.now();await wait(1000);console.log('CAND seed',seed,'mode',mode,'op',ops.join(','),'tag',c.el.tagName,'hiddenAt+1000ms',c.el.classList.contains('ytf-keyword-hidden'),'load',require('os').loadavg()[0].toFixed(1))}}};
  /* VNFOLD=1: retitle about a third of the cards (at least one) with a list title that contains the keyword, written with marks, without marks, or with decomposed marks (NFD). Text node and aria-label are both rewritten. The oracle folds the new title as before. */
  if(RV&&vnTok){let done=0;for(const c of cards){if(!c.truth||!c.el.isConnected)continue;if(RV()>=0.34&&done)continue;const tn=c.el.querySelector(TSEL);if(!tn)continue;
      const cand=VNT.filter(t=>foldRef(t).includes(vnTok));if(!cand.length){vnBad='VNFOLD: no title holds the keyword '+JSON.stringify(vnTok);console.log(vnBad,'seed',seed,'mode',mode);break}const t=cand[Math.floor(RV()*cand.length)];const fm=RV();let txt=fm<0.4?t:(fm<0.7?t.normalize('NFD').replace(/\p{M}+/gu,'').replace(/[đð]/g,'d').replace(/[ĐÐ]/g,'D'):t.normalize('NFD'));
      let node=tn.firstChild;while(node&&node.nodeType!==3)node=node.firstChild;if(node)node.data=txt;else tn.textContent=txt;
      for(const x of [tn,...tn.querySelectorAll('[aria-label]')])if(x.hasAttribute('aria-label'))x.setAttribute('aria-label',txt);
      c.truth=Object.assign({},c.truth,{title:fold(txt)});done++}
    await wait(100)}
  const ops=[],nops=Math.floor(R()*7);
  for(let o=0;o<nops;o++){
    const op=['recycle','retitle','fill','fill','fill','retag','fillDetached','move','detach','library'][Math.floor(R()*10)];const c=cards[Math.floor(R()*cards.length)];ops.push(op);
    const same=()=>{const l=POOL.cards.filter(p=>p.tag===c.el.tagName);return l[Math.floor(R()*l.length)]};
    if(op==='recycle'){const p=same();if(p){setContent(c.el,p,d);c.truth=p}}
    else if(op==='retitle'){if(c.truth){const tn=c.el.querySelector(TSEL);if(tn){const nw=R()<0.5?pickw():'plain'+Math.floor(R()*100);const txt='Retitled '+nw+' video';
        /* rewrite the text node in place (YT rewrites the title text of a recycled slot) */
        let node=tn.firstChild;while(node&&node.nodeType!==3)node=node.firstChild;if(node)node.data=txt;else tn.textContent=txt;
        /* real markup also carries the title in aria-label (rich-item span): YouTube rewrites it together with the text */
        if(!(process.env.TXTONLY&&node&&R()<0.5))for(const x of [tn,...tn.querySelectorAll('[aria-label]')])if(x.hasAttribute('aria-label'))x.setAttribute('aria-label',txt);
        c.truth=Object.assign({},c.truth,{title:fold(txt)})}}}
    else if(op==='fill'){if(!c.truth){const p=same();if(p){setContent(c.el,p,d);c.truth=p;await probe(c)}}}
    else if(op==='fillDetached'){const par=c.el.parentNode;if(par){const nx=c.el.nextSibling;c.el.remove();const p=same();if(p){setContent(c.el,p,d);c.truth=p}await wait(30);par.insertBefore(c.el,nx&&nx.parentNode===par?nx:null);await probe(c)}}
    else if(op==='retag'){if(RT.includes(c.el.tagName)&&c.el.parentNode){const nt=RT.find(x=>x!==c.el.tagName);const ne=d.createElement(nt.toLowerCase());for(const at of [...c.el.attributes])ne.setAttribute(at.name,at.value);ne.innerHTML=c.el.innerHTML;c.el.parentNode.replaceChild(ne,c.el);c.el=ne;await probe(c)}}
    else if(op==='move'){const other=unitEls[Math.floor(R()*unitEls.length)];const slot=c.el.parentNode;if(other&&c.truth&&other!==c.el&&!other.contains(c.el)){other.appendChild(c.el)}}
    else if(op==='detach'){const p=c.el.parentNode;if(p){const nx=c.el.nextSibling;c.el.remove();await wait(40);if(R()<0.5){const q=same();if(q){setContent(c.el,q,d);c.truth=q}}p.insertBefore(c.el,nx&&nx.parentNode===p?nx:null)}}
    else if(op==='library'){try{w.history.pushState({},'',R()<0.5?'/feed/library':'/');w.dispatchEvent(new w.Event('yt-navigate-finish'))}catch(e){errs.push(e.message)}}
    await wait(70);
  }
  /* AUTOFLIP=1 (needs KEEP=1): SYNTHETIC cross-kind recycle of one rich-item per run when hideShorts is on. The rich-item first gets real Shorts markup (a pool YTM-SHORTS-LOCKUP-VIEW-MODEL nested inside it), the app auto-hides it (data-ytf-auto), then the slot is recycled into a normal rich-item pool card. Why: no top-level card tag of the pool units holds both an auto-hidden kind and another kind (SHORTS-LOCKUP is Short only, playlists exist only as nested lockups), so the same-tag recycle can never move an auto-hidden card to a visible kind. Own RNG: the random-op seed stream is untouched. Oracle unchanged (kind comes from the markup). Counts in 'autoflip'. */
  let snap=null,flipped=null;if(AUTOFLIPON&&cfg.hideShorts){await wait(150);snap=new Map(cards.map(c=>[c,c.el.classList.contains('ytf-keyword-hidden')]));/* verdicts of every card as in a run without AUTOFLIP (same time point); only the flipped card is judged live, so the extra virtual time of the flip cannot let the app's sweep repair a stale card and mask a mutant */const R2=rng(seed*131+mode*17+5);const rc=cards.filter(c=>c.el.isConnected&&c.el.tagName==='YTM-RICH-ITEM-RENDERER'&&c.truth&&c.el.classList.contains('ytf-keyword-hidden')===wantOf(c.truth,c.el));/* skip a card that already disagrees with the oracle: recycling it would mask a stale verdict (m3 lost 2 of 63 that way) */const sh=POOL.cards.filter(p=>p.kind==='short'),nm=POOL.cards.filter(p=>p.tag==='YTM-RICH-ITEM-RENDERER'&&p.kind==='other');
    if(rc.length&&sh.length&&nm.length){const c=rc[Math.floor(R2()*rc.length)],s1=sh[Math.floor(R2()*sh.length)],q=nm[Math.floor(R2()*nm.length)];
      c.el.innerHTML=mkEl(d,s1.html).outerHTML;c.truth=s1;await wait(150);
      if(c.el.getAttribute('data-ytf-auto')==='1'){global.AFN=(global.AFN||0)+1;setContent(c.el,q,d);c.truth=q;flipped=c;await wait(150)}else global.AFM=(global.AFM||0)+1}}
  await wait(150);
  const lib=/^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/.test(w.location.pathname);
  const hid=el=>el.classList.contains('ytf-keyword-hidden');const fails=[];
  const K=cfg.keywords.map(fold),H=cfg.hideChannels.map(fold),S=cfg.showKeywords.map(fold);
  for(const c of cards){
    if(!c.el.isConnected)continue;const p=c.truth;let want=false;
    if(p){
      want=K.some(k=>p.title.includes(k)||p.chan.includes(k))||H.some(h=>wordIn(h,p.chan)||(/CHANNEL-RENDERER/.test(c.el.tagName)&&wordIn(h,p.title)));   /* a channel card's name IS its title (injection.js ~l.483, JsonFilter compactChannelRenderer): hideChannels judges it, and a retitle changes the name */
      if(!want&&S.length&&!lib)want=!S.some(s=>p.title.includes(s)||p.chan.includes(s));
      if(!want&&p.kind==='short'&&cfg.hideShorts)want=true;
      if(!want&&p.kind==='playlist'&&cfg.hidePlaylist&&!lib)want=true;
    }
    if(!p&&cfg.hideShorts&&/SHORTS/.test(c.el.tagName))want=true;/* oracle: empty shorts tag is still a Short */
    const h=(snap&&c!==flipped&&snap.has(c))?snap.get(c):hid(c.el);const base={seed,mode,ops:ops.join(','),fx:p?p.fx:'skeleton',tag:c.el.tagName,kind:p?p.kind:'skeleton',lib,cfg:JSON.stringify([K,H,S]),title:p?p.title.slice(0,50):'',chan:p?p.chan.slice(0,30):''};
    if(want!==h)fails.push({k:want?'MISS not hidden':'FALSE-POSITIVE hidden',...base});
    else{const inner=[...c.el.querySelectorAll(CONT)];const bad=inner.filter(x=>hid(x)!==want);if(bad.length&&p)fails.push({k:'NESTED inconsistent',...base,inner:bad.map(x=>x.tagName+':'+hid(x)).join(',')})}
  }
  if(vnBad)fails.push({k:'VNFOLD no title holds the keyword',seed,mode,msg:vnBad});if(errs.length)fails.push({k:'THROW',seed,mode,msg:errs[0]});
  w.close();return {fails,hidden:cards.filter(c=>hid(c.el)).length,n:cards.length,flick};
}
(async()=>{POOL=loadPool();const FL={fills:0,wh:0,h60:0};const F=[];const t0=Date.now();let hid=0,tot=0;
 for(let s=FIRST;s<FIRST+SEEDS;s++)for(let m=0;m<32;m++){const r=await one(s,m);F.push(...r.fails);hid+=r.hidden;tot+=r.n;FL.fills+=r.flick.fills;FL.wh+=r.flick.wantHidden;FL.h60+=r.flick.hiddenAt60}
 const cnt={};F.forEach(x=>{const k=x.k+' ['+(x.fx||'')+' '+(x.kind||'')+(x.lib?' lib':'')+']';cnt[k]=(cnt[k]||0)+1});
 console.log('pool',POOL.units.length,'real units (',[...new Set(POOL.units.map(u=>u.tag))].join(','),') from',new Set(POOL.units.map(p=>p.fx)).size,'fixtures,',POOL.cards.length,'real cards; seeds',SEEDS,'x 32 configs; checked',tot,'cards,',hid,'hidden by the app',(Date.now()-t0)+' ms');
 console.log('fill/retag/fillDetached probes',FL.fills,'; of those wanting hidden',FL.wh,', already hidden 60 ms after the op',FL.h60,'(flicker candidates: ',FL.wh-FL.h60,')');console.log('FAIL counts',JSON.stringify(cnt,null,1));F.slice(0,6).forEach(x=>console.log('  ',JSON.stringify(x)));
 if(AUTOFLIPON)console.log('autoflip: Short slot auto-hidden then recycled to a normal card',global.AFN||0,'times; Short markup not auto-hidden',global.AFM||0);
 console.log(F.length?'FAIL dom-fuzz-lazy-skeleton: '+F.length:'PASS dom-fuzz-lazy-skeleton');process.exit(F.length?1:0)})();
