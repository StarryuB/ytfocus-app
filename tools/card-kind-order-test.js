/* A card's kind (Short / playlist / mix) must follow the link that IS that kind, not whichever link the
   DOM happens to put first. Two single-match reads did depend on order:
     - firstItemIsShort():  el.querySelector(shortsLink + ', a[href*="/watch?v="]')
     - firstItemKind()/listKind(): el.querySelector(KIND_SEL + ', a[href*="/watch?v="]') and
       listKind()'s el.querySelector('a[href]') for a playlist lockup
   This test builds the same card with both link orders and requires the same verdict from each, on a
   real card cloned out of tests/dom-regression/fixtures/m-search.html.gz.
   Red on the code before the fix (one of the two orders is judged wrong), green after it.
   Run: node tools/card-kind-order-test.js */
const fs=require('fs'), path=require('path'), zlib=require('zlib'), {JSDOM}=require('jsdom')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors)
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/m-search.html.gz'))).toString('utf8')
const CARD='ytm-video-with-context-renderer'
const URL_='https://m.youtube.com/results?search_query=x'
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
const SHORTS_A='<a href="/shorts/abcd1234">SHORT</a>'
const PLAYLIST_CARD='<ytm-compact-playlist-renderer></ytm-compact-playlist-renderer>'
const LOCKUP='<ytd-lockup-view-model><a href="%W">v</a><a href="%P">p</a></ytd-lockup-view-model>'

/* Put `node` before or after the card's first /watch link, then run the page script and report whether
   the marked card ended up hidden. */
async function run(cfg, build){
  const dom=new JSDOM(html,{url:URL_,runScripts:'outside-only',pretendToBeVisual:true})
  const d=dom.window.document
  const card=d.querySelector(CARD)
  if(!card) throw new Error('fixture has no '+CARD)
  card.setAttribute('data-test-target','1')
  build(d,card)
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true},cfg))))
  await sleep(1200)
  const t=dom.window.document.querySelector('[data-test-target="1"]')
  const out={hidden:!!t&&t.classList.contains('ytf-keyword-hidden'), mark:t?t.getAttribute('data-ytf-kw')||'':'', auto:t?t.getAttribute('data-ytf-auto')||'':''}
  dom.window.close()
  return out
}
function insert(d,card,htmlStr,before){
  const holder=d.createElement('div'); holder.innerHTML=htmlStr
  const node=holder.firstElementChild
  const anchor=card.querySelector('a[href*="/watch?v="]')
  if(!anchor||!anchor.parentNode) throw new Error('card has no watch link to anchor on')
  if(before) anchor.parentNode.insertBefore(node,anchor)
  else anchor.parentNode.insertBefore(node,anchor.nextSibling)
}
let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
;(async()=>{
  /* 1. Shorts link: a card carrying a Shorts link is a Short in either order. */
  const s1=await run({hideShorts:true},(d,c)=>insert(d,c,SHORTS_A,true))
  const s2=await run({hideShorts:true},(d,c)=>insert(d,c,SHORTS_A,false))
  chk('shorts link first -> card hidden as a Short', s1.hidden)
  chk('shorts link last  -> card hidden as a Short', s2.hidden)
  const s3=await run({hideShorts:false},(d,c)=>insert(d,c,SHORTS_A,false))
  chk('hideShorts off -> nothing hidden', !s3.hidden)

  /* 2. Playlist lockup inside a card: a playlist in either order. */
  const p1=await run({hidePlaylist:true},(d,c)=>insert(d,c,PLAYLIST_CARD,true))
  const p2=await run({hidePlaylist:true},(d,c)=>insert(d,c,PLAYLIST_CARD,false))
  chk('playlist lockup first -> card hidden as a playlist', p1.hidden)
  chk('playlist lockup last  -> card hidden as a playlist', p2.hidden)
  const p3=await run({hidePlaylist:false},(d,c)=>insert(d,c,PLAYLIST_CARD,false))
  chk('hidePlaylist off -> nothing hidden', !p3.hidden)

  /* 3. A ytd playlist lockup whose two anchors are in either order (listKind reads one anchor). */
  const l1=await run({hidePlaylist:true},(d,c)=>insert(d,c,LOCKUP.replace('%W','/playlist?list=PL1234567890').replace('%P','/watch?v=aaaa'),true))
  const l2=await run({hidePlaylist:true},(d,c)=>insert(d,c,LOCKUP.replace('%W','/watch?v=aaaa').replace('%P','/playlist?list=PL1234567890'),true))
  chk('lockup, playlist anchor first -> card hidden as a playlist', l1.hidden)
  chk('lockup, watch anchor first    -> card hidden as a playlist', l2.hidden)

  /* 4. Mix hero whose anchors are in either order (scanMixHero reads one anchor). */
  const hero=(first,second)=>'<ytm-watch-card-hero-video-renderer><a href="'+first+'">a</a><a href="'+second+'">b</a></ytm-watch-card-hero-video-renderer>'
  async function heroRun(htmlStr){
    const dom=new JSDOM(html,{url:URL_,runScripts:'outside-only',pretendToBeVisual:true})
    const d=dom.window.document
    const holder=d.createElement('div'); holder.innerHTML=htmlStr
    const el=holder.firstElementChild
    d.body.appendChild(el)
    dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({showOnChannels:true,hideMixes:true})))
    await sleep(1200)
    const hidden=el.classList.contains('ytf-keyword-hidden')
    dom.window.close()
    return hidden
  }
  const m1=await heroRun(hero('/watch?v=aaaa','/watch?v=bbbb&list=RDabcdefghij'))
  const m2=await heroRun(hero('/watch?v=bbbb&list=RDabcdefghij','/watch?v=aaaa'))
  chk('mix hero, RD link last  -> hidden as a mix', m1)
  chk('mix hero, RD link first -> hidden as a mix', m2)

  console.log('card-kind-order-test '+(fail?fail+' FAILED':'ok'))
  process.exit(fail?1:0)
})()
