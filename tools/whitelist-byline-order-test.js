/* The channel whitelist must not depend on the ORDER of a card's byline items.
   A mobile card's byline holds two items: the channel name and the metadata ("8.2K watching",
   "59M views"). whiteChannelOf() used to read the FIRST matching item, so it only worked while
   YouTube happened to render the name first. This test reverses the two items on a real card
   (tools/fixtures/search-results-mobile.html.gz) and requires the whitelist to keep that card
   when its channel is on the list, and to hide it when it is not.
   Red on the code before the fix (the reversed card is hidden although its channel is whitelisted).
   Run: node tools/whitelist-byline-order-test.js */
const fs=require('fs'), path=require('path'), zlib=require('zlib'), {JSDOM}=require('jsdom')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors)
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tools/fixtures/search-results-mobile.html.gz'))).toString('utf8')
const ITEM='.ytmBadgeAndBylineRendererItemByline'
const CARD='ytm-video-with-context-renderer'
const STATS=/(?:views?|watching|ago|l\u01b0\u1ee3t xem|tr\u01b0\u1edbc)$/i
const URL_='https://m.youtube.com/results?search_query=x'
const sleep=ms=>new Promise(r=>setTimeout(r,ms))

async function run(cfg, reverse){
  const dom=new JSDOM(html,{url:URL_,runScripts:'outside-only',pretendToBeVisual:true})
  const d=dom.window.document
  let target=''
  if(reverse){
    const card=[...d.querySelectorAll(CARD)].find(el=>el.querySelectorAll(ITEM).length>1)
    if(!card) throw new Error('no card with two byline items in the fixture')
    const its=[...card.querySelectorAll(ITEM)]
    const nameEl=its.find(e=>!STATS.test(e.textContent.trim()))
    const statEl=its.find(e=>STATS.test(e.textContent.trim()))
    if(!nameEl||!statEl) throw new Error('could not tell the name item from the metadata item')
    target=nameEl.textContent.trim()
    /* metadata first: the order the old code assumed would not happen. The two items may sit under
       different parents, so swap them in place instead of moving one under the other. */
    const pN=nameEl.parentNode, pS=statEl.parentNode
    const phN=d.createElement('ytf-swap'), phS=d.createElement('ytf-swap')
    pN.replaceChild(phN,nameEl); pS.replaceChild(phS,statEl)
    pN.replaceChild(statEl,phN); pS.replaceChild(nameEl,phS)
    card.setAttribute('data-test-reversed','1')
  }
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true},cfg))))
  await sleep(1500)
  const cards=[...dom.window.document.querySelectorAll(CARD)].map(el=>({
    ch:((el.querySelector(ITEM)||{}).textContent||'').trim(),
    hidden:el.classList.contains('ytf-keyword-hidden'),
    mark:el.getAttribute('data-ytf-kw')||'',
    reversed:el.getAttribute('data-test-reversed')==='1'
  }))
  dom.window.close()
  return {cards, target}
}

let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
;(async()=>{
  const rev=await run({whitelistOn:true, whitelist:[]}, true)
  const t=rev.target
  chk('found the reversed card, channel "'+t+'"', !!t)
  const keep=await run({whitelistOn:true, whitelist:[t]}, true)
  const rc=keep.cards.find(c=>c.reversed)
  chk('reversed byline, whitelist has that channel: card stays visible', !!rc && !rc.hidden)
  const drop=await run({whitelistOn:true, whitelist:['ZZZ not a channel']}, true)
  const dc=drop.cards.find(c=>c.reversed)
  chk('reversed byline, whitelist does not have it: card hidden as whitelist', !!dc && dc.hidden && dc.mark==='whitelist')
  const normal=await run({whitelistOn:true, whitelist:[t]}, false)
  const want=normal.cards.filter(c=>c.ch===t).length
  const vis=normal.cards.filter(c=>!c.hidden).length
  chk('real order unchanged: visible '+vis+' = cards of "'+t+'" '+want, want>0 && vis===want)
  const off=await run({}, false)
  chk('whitelist off hides nothing: '+off.cards.filter(c=>c.hidden).length+'/'+off.cards.length, off.cards.every(c=>!c.hidden))
  console.log('whitelist-byline-order-test '+(fail?fail+' FAILED':'ok')+' (target "'+t+'", N='+normal.cards.length+')')
  process.exit(fail?1:0)
})()
