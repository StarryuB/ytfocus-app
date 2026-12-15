/* Keyword FORMS on REAL pages (2026-12-14 captures, signed out, m.youtube.com):
     kw6-vi-toan      /results?search_query=toán      14 rich + 8 Shorts   Vietnamese titles with and without diacritics
     kw6-ja-neko      /results?search_query=猫        17 rich + 12 Shorts  Japanese, no spaces between words
     kw6-zh-yinyue    /results?search_query=音乐      18 rich + 8 Shorts   Chinese
     kw6-ko-goyangi   /results?search_query=고양이 영상 14 rich + 12 Shorts Korean (Hangul syllables decompose under NFKD)
     kw6-watch-vi-toan /watch?v=uM-N7fOvTPk           11 recommended    the playing video's channel is "Đồn Như Lời", its title holds "Toán"
   Measures, for each page and each keyword form: how many cards the script hides, whether the whole watch page is blocked,
   and every card whose own text matches the keyword while staying visible (a leak) or is hidden while nothing in it matches (an over-hide).
   Usage: node tools/kw6-keyword-forms.js [--script HEAD|path] [--json]
   Independent reference matcher: the rules are re-implemented here from the documented syntax, not imported from injection.js,
   so a disagreement is a real disagreement. */
const fs=require('fs'),path=require('path'),zlib=require('zlib'),cp=require('child_process');
const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const args=process.argv.slice(2);
const arg=(n,d)=>{const i=args.indexOf('--'+n);return i>=0?args[i+1]:d};
const ASJSON=args.indexOf('--json')>=0;
const sp=arg('script',null);
const src=sp==='HEAD'
  ?cp.execSync('git show HEAD:app/src/main/assets/injection.js',{cwd:root,encoding:'utf8'})
  :fs.readFileSync(sp?path.resolve(sp):path.join(root,'app/src/main/assets/injection.js'),'utf8');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const SEL=JSON.stringify(FL.selectors);
const F=path.join(root,'tests/dom-regression/fixtures');
const page=f=>zlib.gunzipSync(fs.readFileSync(path.join(F,f))).toString('utf8');

/* ---- reference implementation of the documented keyword syntax ---- */
const WSC=/[\s\u001C-\u001F]/;
const jtrim=s=>{let i=0,j=s.length;while(i<j&&WSC.test(s.charAt(i)))i++;while(j>i&&WSC.test(s.charAt(j-1)))j--;return s.slice(i,j)};
const KEEP=/(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}/u;
function fold(s){if(!KEEP.test(s))return s.replace(/\p{M}+/gu,'');return s.replace(/(\P{M})(\p{M}+)|^\p{M}+/gu,(m,b,ms)=>b===undefined?'':(KEEP.test(b)?m:b))}
function norm(s){return jtrim(fold(fold(String(s||'').replace(/\p{Cf}+/gu,'')).normalize('NFKD')).normalize('NFC').replace(/[đĐðÐ]/g,'d').toLowerCase().replace(/\s+/g,' '))}
const LN=/[\p{L}\p{N}\p{M}]/u;
function wordHit(t,h){if(!t)return false;let f=0,at;while((at=h.indexOf(t,f))!==-1){const e=at+t.length;let ok=true;
  if(at>0&&LN.test(String.fromCodePoint(h.codePointAt(at-1))))ok=false;
  if(ok&&e<h.length&&LN.test(String.fromCodePoint(h.codePointAt(e))))ok=false;
  if(ok)return true;f=at+1}return false}
function parseKw(line){const raw=jtrim(String(line||''));if(!raw)return null;let mode='contains',t=raw;
  if(t.charAt(0)==='='){mode='word';t=t.slice(1)}else if(t.charAt(0)==='^'){mode='starts';t=t.slice(1)}
  t=norm(t).trim();if(!t)return null;return{mode,text:t}}
function refHit(kw,hay){if(!hay)return false;if(kw.mode==='contains')return hay.indexOf(kw.text)!==-1;
  if(kw.mode==='starts')return hay.startsWith(kw.text);
  return wordHit(kw.text,hay)}

/* ---- DOM helpers ---- */
function textIn(doc,item,sels){for(const s of sels){let e=null;try{e=item.querySelector(s)}catch(_){continue}if(e){const t=jtrim(e.textContent||'');if(t)return t}}
  return ''}
async function measure(fixture,url,keywords){
  const dom=new JSDOM(page(fixture).replace('</head>','<style>'+css+'</style></head>'),{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,doc=w.document;
  const itemSel=FL.selectors.containers.join(',');
  const items=[...doc.querySelectorAll(itemSel)].filter(e=>!e.parentElement.closest(itemSel));
  const before=items.map(it=>({title:textIn(doc,it,FL.selectors.title),channel:textIn(doc,it,FL.selectors.channel)}));
  w.eval(src.replace('__YTF_SELECTORS__',()=>SEL).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords,showKeywords:[],showOnChannels:false})));
  await new Promise(r=>setTimeout(r,1600));
  const blocked=doc.documentElement.classList.contains('ytf-blocked')||!!doc.getElementById('ytf-unavailable');
  const notice=!!doc.getElementById('ytf-blocked-notice');   /* search page: the query itself held a blocked word */
  const qb=!!doc.querySelector('[data-ytf-qb]');
  const rows=items.map((it,i)=>{
    let hid=it.classList.contains('ytf-keyword-hidden');
    if(!hid)for(let p=it.parentElement;p;p=p.parentElement)if(p.classList&&p.classList.contains('ytf-keyword-hidden')){hid=true;break}
    const kws=keywords.map(parseKw).filter(Boolean);
    const t=norm(before[i].title),c=norm(before[i].channel);
    const ref=kws.some(k=>refHit(k,t)||refHit(k,c));
    return {title:before[i].title.slice(0,70),channel:String(before[i].channel||'').split('\u2022')[0].slice(0,32),hidden:hid,refMatch:ref};
  });
  w.close();
  const hid=rows.filter(r=>r.hidden).length;
  const leaks=rows.filter(r=>r.refMatch&&!r.hidden);           /* text matches the keyword, card still visible */
  const over=rows.filter(r=>!r.refMatch&&r.hidden);            /* nothing in the card matches, card hidden */
  return {fixture,url,keywords,total:rows.length,hidden:hid,blocked,notice,qb,leaks,over,rows};
}
const VI='kw6-vi-hoc.html.gz', VIU='https://m.youtube.com/results?search_query=h%E1%BB%8Dc';
const JA='kw6-ja-pet.html.gz', JAU='https://m.youtube.com/results?search_query=%E3%83%9A%E3%83%83%E3%83%88';
const ZH='kw6-zh-gequ.html.gz', ZHU='https://m.youtube.com/results?search_query=%E6%AD%8C%E6%9B%B2';
const KO='kw6-ko-dongmul.html.gz', KOU='https://m.youtube.com/results?search_query=%EB%8F%99%EB%AC%BC';
const W='kw6-watch-vi-toan.html.gz', WU='https://m.youtube.com/watch?v=uM-N7fOvTPk';
const CASES=[
  /* Vietnamese: accents, no accents, case, multi-word phrase */
  [VI,VIU,['toán']],
  [VI,VIU,['toan']],
  [VI,VIU,['TOÁN']],
  [VI,VIU,['tiếng anh']],
  [VI,VIU,['=học']],
  [VI,VIU,['^học']],
  [VI,VIU,['học tập']],
  [VI,VIU,['=toán']],
  [VI,VIU,['^làm']],
  /* the query itself holds the keyword: search page blocks the whole result list */
  ['kw6-vi-toan.html.gz','https://m.youtube.com/results?search_query=to%C3%A1n',['toán']],
  ['kw6-vi-toan.html.gz','https://m.youtube.com/results?search_query=to%C3%A1n',['toan']],
  /* Japanese, Chinese, Korean: one CJK word, no spaces */
  [JA,JAU,['猫']],
  [JA,JAU,['=猫']],
  [JA,JAU,['^猫']],
  [JA,JAU,['ねこ']],
  [ZH,ZHU,['音乐']],
  [ZH,ZHU,['=音乐']],
  [ZH,ZHU,['^音乐']],
  [KO,KOU,['고양이']],
  [KO,KOU,['=고양이']],
  [KO,KOU,['^고양이']],
  /* watch page: keyword in the playing title, keyword = the playing video's channel, keyword = a recommended card's channel only */
  [W,WU,['toán']],
  [W,WU,['năng khiếu']],
  [W,WU,['đồn như lời']],
  [W,WU,['mango vid']],
  [W,WU,['văn vở']],
];
(async()=>{
  const out=[];
  for(const [fx,url,kws] of CASES){
    const r=await measure(fx,url,kws);
    out.push(r);
    if(ASJSON)continue;
    console.log(`${fx.replace('kw6-','').replace('.html.gz','').padEnd(15)} kw=${JSON.stringify(kws).padEnd(20)} total ${String(r.total).padStart(2)} hidden ${String(r.hidden).padStart(2)} pageBlocked=${r.blocked?'YES':'no'} queryBlocked=${r.notice||r.qb?'YES':'no'} leak=${r.leaks.length} over=${r.over.length}`);
    for(const l of r.leaks)console.log(`    LEAK  visible: "${l.title}" [${l.channel}]`);
    for(const o of r.over)console.log(`    OVER  hidden : "${o.title}" [${o.channel}]`);
  }
  if(ASJSON)console.log(JSON.stringify(out,null,1));
})();
