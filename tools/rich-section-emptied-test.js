// RED/GREEN: a rich section must go in the SAME flush that hides its last card, not at the next sweep.
// flushDirty() runs scanNode(t) and only then judges the card t sits in (scanCard at :552). scanNode() ends with
// scanEmptied(), which for a title mutation looks at the section while the retitled card is still visible, so it leaves the
// header alone; the card is hidden right after that, and nothing in that round looks at the section again. The user saw the
// section header plus an empty gap until the next sweep. Two rounds, as YouTube does it: the card is removed, then the
// remaining card's title is rewritten in place (a separate task, so a separate flush).
// Fixture card: real channel-videos-real rich item, wrapped in a ytm-rich-section-renderer.
// Usage: NODE_PATH=<jsdom> node tools/rich-section-emptied-test.js   (INJ=<injection.js>)
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const h=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString();
const cardHtml=new JSDOM(h).window.document.querySelector('ytm-rich-item-renderer').outerHTML;
const w8=ms=>new Promise(r=>setTimeout(r,ms));
let bad=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)bad++;};

function titled(t){
  const d=new JSDOM('<!doctype html><body>'+cardHtml+'</body>').window.document;
  const c=d.querySelector('ytm-rich-item-renderer');const sp=c.querySelector('h4 span');
  sp.firstChild.data=t;sp.setAttribute('aria-label',t);
  return c.outerHTML;
}
function retitle(card,t){
  const sp=card.querySelector('h4 span');sp.firstChild.data=t;sp.setAttribute('aria-label',t);
}
/* the section holds two cards; the first is removed, then (a separate round) the second is retitled */
async function run(kw,newTitle){
  const dom=new JSDOM('<!doctype html><html><body><div id="feed"><ytm-rich-section-renderer id="sec"><h3>calm piano</h3>'
    +titled('calm piano')+titled('night jazz')+'</ytm-rich-section-renderer></div></body></html>',
    {url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  const cfg={keywords:[kw],hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true,hideShorts:false,hidePlaylist:false};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await w8(300);
  const sec=d.getElementById('sec');
  const before=sec.classList.contains('ytf-keyword-hidden');
  const cards=d.querySelectorAll('ytm-rich-item-renderer');
  cards[0].parentNode.removeChild(cards[0]);
  await w8(150);                                  /* that round settles: one card left, section still fine */
  retitle(cards[1],newTitle);
  await w8(400);                                  /* the round that hides the last card, and nothing later than it */
  const out={before:before,
    after:sec.classList.contains('ytf-keyword-hidden'),
    mine:sec.getAttribute('data-ytf-sec')==='1',
    cardHidden:cards[1].classList.contains('ytf-keyword-hidden')};
  w.close();
  return out;
}
(async()=>{
  /* the reported case: the last visible card of the section is hidden by the retitle in this round */
  const emptied=await run('skibidi','skibidi 1');
  check('a section emptied by this round\'s own judging is hidden in the same flush',
    !emptied.before&&emptied.cardHidden&&emptied.after&&emptied.mine,
    'cardHidden='+emptied.cardHidden+' sectionHidden='+emptied.after);

  /* control: the same removal and retitle that leave a card visible must leave the section alone */
  const kept=await run('skibidi','calm sonata');
  check('a section that still has a visible card is not hidden',!kept.before&&!kept.after&&!kept.mine,
    'sectionHidden='+kept.after);
  console.log(bad?'FAIL rich-section-emptied: '+bad:'PASS rich-section-emptied');process.exit(bad?1:0);
})();
