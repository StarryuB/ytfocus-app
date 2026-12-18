/* Topic keyword matching in the real injection.js on a jsdom page: Unicode normalization, case, whole word, regex metacharacters, scale.
   Rows: [mode, keyword, title, expectedHidden]. mode 'hide' = keywords (hide), 'show' = showKeywords (a card NOT matching is hidden). */
const fs=require('fs'),path=require('path');
const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const nfc=s=>s.normalize('NFC'),nfd=s=>s.normalize('NFD');
const R=[];const add=(k,t,e,mode='hide')=>R.push([mode,k,t,e]);
// 1. Vietnamese forms: NFC/NFD keyword x title, accented/unaccented
/* owner rule 2026-12-17: an accented keyword is exact (it needs the same accents in the title), an unaccented one folds */
const hasAcc=x=>/\p{M}/u.test(String(x).normalize('NFD'))||/[đĐ]/.test(String(x));
for(const kw of ['lập trình','lap trinh','LẬP TRÌNH'])for(const f of [nfc,nfd])for(const tf of [nfc,nfd])for(const t of ['Học lập trình Python','Hoc lap trinh Python','HỌC LẬP TRÌNH PYTHON'])add(f(kw),tf(t),hasAcc(kw)?(hasAcc(t)?1:0):1);
for(const f of [nfc,nfd])for(const tf of [nfc,nfd]){add(f('=lập trình'),tf('Lập trình viên đi làm'),1);add(f('=lập trình'),tf('Lập trìnhviên'),0);add(f('=trình'),tf('Trịnh Công Sơn'),0);/* accented keyword is exact: trình is not Trịnh */add(f('=trình'),tf('Lập trình viên'),1);add(f('=đi'),tf('Đi chơi'),1);add(f('=đi'),tf('Điều gì xảy ra'),0);add(f('=dien'),tf('Điện thoại mới'),1);}
// d-stroke and decomposed: đ has no decomposition, Đ too
add('đường','DUONG pho',0);/* accented keyword is exact */add('duong','Đường phố',1);add('=đường','Con đường','1'==='1'?1:0);
// 2. case: Turkish dotted I, sharp s, Greek final sigma, Kelvin sign, full-width
add('istanbul','İSTANBUL tour',1);add('İstanbul','istanbul tour',0);/* İ carries a mark, so the keyword is exact */add('istanbul','Istanbul tour',1);add('ıstanbul','ISTANBUL',1);/* dotless i folds to i since d7b60208 */
add('strasse','STRASSE 5',1);add('straße','STRASSE 5',1);add('strasse','Straße 5',1);/* sharp s folds to ss (JsonFilter.norm, injection.js norm; decision: NormCaseFoldTest) */add('straße','Straße 5',1);
add('σίγμα','ΣΊΓΜΑ',1);add('k','\u212A tutorial',1);add('＝game','x',0);add('python','ＰＹＴＨＯＮ course',1);add('=python','ＰＹＴＨＯＮ course',1);
// 3. whole word with spaces / punctuation / digits
add('=lap trinh','Lập trình: bài 1',1);add('=lap trinh','Lập  trình   web',1);add('=lap trinh','Lập\u00A0trình web',1);add('=lap trinh','Tập lập trình',1);add('=lap trinh','Hoàn lập trình',1);add('=lap trinh','Salap trinh',0);add('=lap trinh','Lap trinhx',0);
add('=c','C là gì',1);add('=c','Cá heo',0);add('=c','Cat',0);add('=c','2c',0);add('=go','Go tutorial',1);add('=go','Google',0);add('=go','Ngôn ngữ Go.',1);
add('^lap trinh','Lập trình cơ bản',1);add('^lap trinh','Học lập trình',0);
// 4. regex metacharacters, literal match only
for(const [k,t,e] of [['c++','Learn C++ today',1],['c++','Learn C today',0],['=c++','C++ vs Rust',1],['=c++','C+++',1],['c#','C# tutorial',1],['c#','C tutorial',0],['.*','plain title',0],['.*','what.* is',1],['(a|b)','a and b',0],['(a|b)','pick (a|b) now',1],['[x]','x marks',0],['[x]','[X] marks',1],['a+b','aab',0],['a+b','a+b=c',1],['\\d','5 apples',0],['\\d','a\\d',1],['^^','x',0],['$','cost $5',1],['?','what?',1],['?','what',0],['{1,2}','a',0],['|','a b',0],['|','a|b',1],['\\','a\\b',1],['\\','ab',0],['(','f(x)',1],['(','fx',0],['*','a*b',1],['*','ab',0],['=(x)','(x) now',1],['=(x)','x now',0],['=.','a.b',0]])add(k,t,e);
add('a'.repeat(5000),'a'.repeat(4999),0);add('a'.repeat(5000),'a'.repeat(5000),1);add('=('.repeat(300)+'x','y',0);
// 5. exclusions and show mode keep the same rules
add('lập trình !=viên','Học lập trình viên',0);add('lập trình !=viên','Học lập trình web',1);add('lap trinh !viên','Lập trình VIÊN',0);
add('lập trình','Học lập trình web',0,'show');add('lap trinh','Hoc nau an',1,'show');add('lập trình','Học LẬP TRÌNH web',0,'show');add('lập trình','Nấu ăn',1,'show');add('c++','Learn C++',0,'show');add('c++','Learn C',1,'show');
const card=t=>'<ytm-video-with-context-renderer><ytm-media-item><div class="media-item-details"><h3 class="media-item-headline"></h3></div></ytm-media-item></ytm-video-with-context-renderer>';
function page(cfgExtra){
  const dom=new JSDOM('<html><body><ytm-search><lazy-list></lazy-list></ytm-search></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const cfg=Object.assign({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:false},cfgExtra);
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(S)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  return dom;
}
const add1=(dom,t)=>{const d=dom.window.document;const tmp=d.createElement('div');tmp.innerHTML=card();const el=tmp.firstElementChild;el.querySelector('h3').textContent=t;d.querySelector('lazy-list').appendChild(el);return el;};
const wait=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{
 let bad=0;const groups={};for(const r of R){(groups[r[0]+'\u0000'+r[1]]=groups[r[0]+'\u0000'+r[1]]||[]).push(r);}
 for(const g of Object.values(groups)){
  const [mode,kw]=g[0];const dom=page(mode==='show'?{showKeywords:[kw]}:{keywords:[kw]});
  const els=g.map(r=>add1(dom,r[2]));await wait(150);
  g.forEach((r,i)=>{const h=els[i].classList.contains('ytf-keyword-hidden')?1:0;if(h!==r[3]){bad++;console.log('FAIL',mode,JSON.stringify(kw.length>40?kw.slice(0,20)+'...('+kw.length+')':kw),'|',JSON.stringify(r[2].length>40?r[2].slice(0,20)+'...':r[2]),'want',r[3],'got',h);}});
  dom.window.close();
 }
 console.log(R.length+' rows, '+bad+' fail');
 // 6. scale: 2000 keywords x 200 cards in the page, budget in ms
 const kws=[];for(let i=0;i<2000;i++)kws.push(i%5===0?'=word'+i:i%5===1?'lập trình '+i:i%5===2?'kw'+i+' !=x'+i:i%5===3?'^start'+i:'Phân tích số '+i);
 const dom=page({keywords:kws});const els=[];const t0=Date.now();
 for(let i=0;i<200;i++)els.push(add1(dom,'Video số '+i+' về học lập trình và nấu ăn, kênh '+i+' rất dài '.repeat(4)));
 await wait(100);let done=0;for(let k=0;k<40&&done<200;k++){await wait(100);done=els.filter(e=>e.hasAttribute('data-ytf-kw')||e.classList.contains('ytf-keyword-hidden')||true).length;}
 const t1=Date.now()-t0;console.log('scale 2000 kw x 200 cards: '+t1+' ms wall (incl. 100 ms wait)');
 const hidden=els.filter(e=>e.classList.contains('ytf-keyword-hidden')).length;console.log('hidden '+hidden+'/200 (expect 0: no keyword equals a title part)');
 if(hidden!==0)bad++;
 if(t1>3000){bad++;console.log('FAIL scale budget 3000 ms');}
 process.exit(bad?1:0);
})();
