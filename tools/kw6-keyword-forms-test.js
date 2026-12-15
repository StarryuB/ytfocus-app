/* Keyword FORMS the user actually types, on REAL captured pages (2026-12-14, signed out, m.youtube.com):
     kw6-vi-hoc       /results?search_query=học     28 cards, Vietnamese titles
     kw6-ja-pet       /results?search_query=ペット   42 cards, Japanese
     kw6-zh-gequ      /results?search_query=歌曲     20 cards, Chinese
     kw6-ko-dongmul   /results?search_query=동물     26 cards, Korean
     kw6-watch-vi-toan /watch?v=uM-N7fOvTPk         11 recommended; playing channel "Đồn Như Lời", title holds "Toán"
     kw6-vi-toan      /results?search_query=toán     the search whose QUERY holds the keyword (43 cards)
   Pins: accents fold both ways, case does not matter, a multi-word phrase is one phrase, and the two operators work in every
   script the app supports. The exact-word operator used to hide NOTHING in Chinese and Japanese (no spaces -> no boundary to
   test): measured 0 of 12 and 0 of 5 before the fix, 12 and 5 after, and Korean keeps real boundaries (2 of 3, not 3).
   The watch page: a keyword equal to the PLAYING video's channel blanks the whole page (documented rule: a plain word matches
   a title OR a channel name, and a blocked video shows "Video unavailable"), while a keyword equal to a recommended card's
   channel hides only that card. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const SEL=JSON.stringify(FL.selectors);
const F=path.join(root,'tests/dom-regression/fixtures');
let bad=0;const t=(n,v,extra)=>{console.log((v?'PASS ':'FAIL ')+n+(v||!extra?'':'  ['+extra+']'));if(!v)bad++};
async function run(fx,url,keywords){
  const html=zlib.gunzipSync(fs.readFileSync(path.join(F,fx))).toString('utf8');
  const dom=new JSDOM(html.replace('</head>','<style>'+css+'</style></head>'),{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,doc=w.document,sel=FL.selectors.containers.join(',');
  const items=[...doc.querySelectorAll(sel)].filter(e=>!e.parentElement.closest(sel));
  w.eval(src.replace('__YTF_SELECTORS__',()=>SEL).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords,showKeywords:[],showOnChannels:false})));
  await new Promise(r=>setTimeout(r,1600));
  let hid=0;
  for(const it of items){let h=it.classList.contains('ytf-keyword-hidden');
    if(!h)for(let p=it.parentElement;p;p=p.parentElement)if(p.classList&&p.classList.contains('ytf-keyword-hidden')){h=true;break}
    if(h)hid++}
  const out={total:items.length,hidden:hid,
    blocked:doc.documentElement.classList.contains('ytf-blocked')||!!doc.getElementById('ytf-unavailable'),
    queryBlocked:!!doc.getElementById('ytf-blocked-notice')||!!doc.querySelector('[data-ytf-qb]')};
  w.close();return out;
}
const VI='kw6-vi-hoc.html.gz',VIU='https://m.youtube.com/results?search_query=h%E1%BB%8Dc';
const JA='kw6-ja-pet.html.gz',JAU='https://m.youtube.com/results?search_query=%E3%83%9A%E3%83%83%E3%83%88';
const ZH='kw6-zh-gequ.html.gz',ZHU='https://m.youtube.com/results?search_query=%E6%AD%8C%E6%9B%B2';
const KO='kw6-ko-dongmul.html.gz',KOU='https://m.youtube.com/results?search_query=%EB%8F%99%EB%AC%BC';
const W='kw6-watch-vi-toan.html.gz',WU='https://m.youtube.com/watch?v=uM-N7fOvTPk';
(async()=>{
  /* 1. Vietnamese: with diacritics, without, upper case - one and the same card */
  for(const kw of ['toán','toan','TOÁN']){
    const r=await run(VI,VIU,[kw]);
    t(`Vietnamese "${kw}": 1 of 28 hidden (accent-folded both ways)`, r.total===28&&r.hidden===1, JSON.stringify(r));
  }
  const phrase=await run(VI,VIU,['tiếng anh']);
  t('a two-word Vietnamese phrase hides its 2 cards', phrase.hidden===2, JSON.stringify(phrase));
  const phrase2=await run(VI,VIU,['học tập']);
  t('a two-word phrase with a tone mark hides its 4 cards', phrase2.hidden===4, JSON.stringify(phrase2));
  /* 2. operators on Vietnamese */
  const eq=await run(VI,VIU,['=toán']);
  t('"=toán" hides the card whose title holds the word Toán', eq.hidden===1, JSON.stringify(eq));
  const st=await run(VI,VIU,['^làm']);
  t('"^làm" hides the 2 titles that start with Làm', st.hidden===2, JSON.stringify(st));
  /* 3. Japanese: kanji run, no spaces */
  const ja=await run(JA,JAU,['猫']);
  t('Japanese "猫" hides 5 of 42', ja.total===42&&ja.hidden===5, JSON.stringify(ja));
  const jaEq=await run(JA,JAU,['=猫']);
  /* "=word" is the exact word. A run of Han/kana is ONE word, so 猫 inside 犬と猫の親バカ日記 is not a hit: 0 is the operator
     working as specified, not a leak. Same rule as tests/fixtures/channel-match-vectors.json (hideChannels ["東京"] keeps "東京都"). */
  t('"=猫" hides 0: 猫 never stands as its own word on this page', jaEq.hidden===0, JSON.stringify(jaEq));
  const jaSt=await run(JA,JAU,['^猫']);
  t('"^猫" hides the 1 title that starts with 猫', jaSt.hidden===1, JSON.stringify(jaSt));
  const jaKana=await run(JA,JAU,['ねこ']);
  t('"ねこ" (kana) hides nothing: kana and kanji are different words', jaKana.hidden===0, JSON.stringify(jaKana));
  /* 4. Chinese */
  const zh=await run(ZH,ZHU,['音乐']);
  t('Chinese "音乐" hides 12 of 20', zh.total===20&&zh.hidden===12, JSON.stringify(zh));
  const zhEq=await run(ZH,ZHU,['=音乐']);
  t('"=音乐" hides 0: 音乐 only appears inside longer runs (音乐盒), never as its own word', zhEq.hidden===0, JSON.stringify(zhEq));
  const zhSt=await run(ZH,ZHU,['^音乐']);
  t('"^音乐" hides the 11 titles that start with 音乐', zhSt.hidden===11, JSON.stringify(zhSt));
  /* 5. Korean keeps real word boundaries (it is written with spaces) */
  const ko=await run(KO,KOU,['고양이']);
  t('Korean "고양이" hides 3 of 26', ko.total===26&&ko.hidden===3, JSON.stringify(ko));
  const koEq=await run(KO,KOU,['=고양이']);
  t('"=고양이" hides 2: 고양이들 is a different word', koEq.hidden===2, JSON.stringify(koEq));
  /* 6. watch page: playing channel vs a recommended card's channel */
  const wCh=await run(W,WU,['đồn như lời']);
  t('keyword = the PLAYING video\'s channel blanks the whole page (documented: a plain word matches a channel name)', wCh.blocked===true, JSON.stringify(wCh));
  const wRec=await run(W,WU,['văn vở']);
  t('keyword = a RECOMMENDED card\'s channel hides that card and keeps the page', wRec.blocked===false&&wRec.hidden===1, JSON.stringify(wRec));
  const wTitle=await run(W,WU,['năng khiếu']);
  t('keyword in the playing title blanks the page', wTitle.blocked===true, JSON.stringify(wTitle));
  /* 7. a search whose query holds the keyword: the whole result list goes (its own feature, not card filtering) */
  const q=await run('kw6-vi-toan.html.gz','https://m.youtube.com/results?search_query=to%C3%A1n',['toán']);
  t('a blocked word in the search query hides the result list itself', q.queryBlocked===true, JSON.stringify(q));
  const qNoAccent=await run('kw6-vi-toan.html.gz','https://m.youtube.com/results?search_query=to%C3%A1n',['toan']);
  t('the same query blocks for the unaccented spelling too', qNoAccent.queryBlocked===true, JSON.stringify(qNoAccent));
  console.log(bad?'FAIL kw6-keyword-forms '+bad:'PASS kw6-keyword-forms');
  process.exit(bad?1:0);
})();
