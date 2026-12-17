/* pageChannel() must read the page's OWN header, not the first channel link in the document.
   On a channel page the video cards carry no byline, so their channel is pageChannel() (injection.js:794);
   if that returns another channel, the whitelist hides every card on the page.
   Two shapes are exercised on the real channel capture tools/fixtures/channel-videos-mobile.html.gz:
     - another channel's ytm-channel-name link above the header (a video card for a foreign channel);
     - a "featured channels" shelf above the header (what a SPA shows before it renders the header).
   And the guard: on a search page and on a watch page pageChannel() returns '' (onChannelPage() is false), so a
   card with no channel of its own is never hidden by a whitelist.
   Red on the code before the fix (the page takes the foreign channel and the whitelist hides every card).
   Run: node tools/page-channel-order-test.js */
const fs=require('fs'), path=require('path'), zlib=require('zlib'), {JSDOM}=require('jsdom')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const FILT=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'))
const sel=JSON.stringify(FILT.selectors)
const DIRS=[path.join(root,'tests/dom-regression/fixtures'), path.join(root,'tools/fixtures')]
const CARD='ytm-compact-video-renderer'
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
function html(file){ for(const d of DIRS){ const p=path.join(d,file); if(fs.existsSync(p)) return zlib.gunzipSync(fs.readFileSync(p)).toString('utf8'); } throw new Error('fixture missing: '+file) }

async function run(file, url, cfg, mutate){
  const dom=new JSDOM(html(file),{url,runScripts:'outside-only',pretendToBeVisual:true})
  const d=dom.window.document
  const header=d.querySelector('[class*="PageHeaderViewModel"] h1, yt-page-header-view-model h1, ytm-channel-header-renderer h1')
  const own=header?header.textContent.trim():''
  if(mutate) mutate(d)
  /* these cards read their channel from the title's aria-label when they can; strip it so the page channel
     (the header) is the only source left, which is what this test is about */
  for(const e of d.querySelectorAll(CARD+' [aria-label]')) e.removeAttribute('aria-label')
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true},cfg))))
  await sleep(1200)
  const cards=[...dom.window.document.querySelectorAll(FILT.selectors.containers.join(','))]
  const hidden=cards.filter(c=>c.classList.contains('ytf-keyword-hidden')).length
  const bare=dom.window.document.querySelector('[data-test-bare="1"]')
  const bareVisible=!!bare && !bare.classList.contains('ytf-keyword-hidden')
  dom.window.close()
  return {own, cards:cards.length, hidden, visible:cards.length-hidden, bareVisible}
}
function decoyLink(d, name){
  const el=d.createElement('div')
  el.innerHTML='<ytm-channel-name><a href="/@otherchan">'+name+'</a></ytm-channel-name>'
  d.body.insertBefore(el,d.body.firstChild)
}
function shelf(d, name){
  const el=d.createElement('ytm-rich-shelf-renderer')
  el.innerHTML='<div class="shelf"><ytm-channel-name><a href="/@otherchan">'+name+'</a></ytm-channel-name></div>'
  d.body.insertBefore(el,d.body.firstChild)
}

let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
;(async()=>{
  const URL_C='https://m.youtube.com/@nasa/videos'
  const base=await run('channel-videos-mobile.html.gz', URL_C, {}, null)
  const own=base.own
  chk('the capture has a channel header: "'+own+'"', !!own)
  chk('no whitelist: nothing hidden ('+base.visible+'/'+base.cards+')', base.visible===base.cards && base.cards>0)
  const keep=await run('channel-videos-mobile.html.gz', URL_C, {whitelistOn:true, whitelist:[own]}, null)
  chk('whitelist "'+own+'": every card stays visible ('+keep.visible+'/'+keep.cards+')', keep.visible===keep.cards)

  const foreign='Some Other Channel'
  const keepLink=await run('channel-videos-mobile.html.gz', URL_C, {whitelistOn:true, whitelist:[own]}, d=>decoyLink(d, foreign))
  chk('foreign channel link above the header: page still reads "'+own+'" and keeps every card ('+keepLink.visible+'/'+keepLink.cards+')',
      keepLink.visible===keepLink.cards)
  const dropLink=await run('channel-videos-mobile.html.gz', URL_C, {whitelistOn:true, whitelist:[foreign]}, d=>decoyLink(d, foreign))
  chk('whitelist holds only the foreign channel: the real cards are hidden ('+dropLink.hidden+'/'+dropLink.cards+')',
      dropLink.hidden===dropLink.cards)

  const keepShelf=await run('channel-videos-mobile.html.gz', URL_C, {whitelistOn:true, whitelist:[own]}, d=>shelf(d, foreign))
  chk('featured-channels shelf above the header (SPA before the header renders): page still reads "'+own+'" and keeps every card ('+keepShelf.visible+'/'+keepShelf.cards+')',
      keepShelf.visible===keepShelf.cards)

  /* the guard: outside a channel page pageChannel() is '', so a card with no channel of its own is not whitelisted away */
  const bareCard=d=>{
    const c=d.createElement(CARD)
    c.setAttribute('data-test-bare','1')
    c.innerHTML='<div><h3 class="media-item-headline">A video with no channel shown</h3></div>'
    d.body.appendChild(c)
  }
  const search=await run('m-search.html.gz', 'https://m.youtube.com/results?search_query=x', {whitelistOn:true, whitelist:['ZZZ not a channel']}, bareCard)
  const bareSearch=await run('m-search.html.gz', 'https://m.youtube.com/results?search_query=x', {whitelistOn:true, whitelist:['ZZZ not a channel']}, bareCard)
  chk('search page: a card with no channel is not hidden by a whitelist that holds nothing', search.bareVisible===true)
  const watch=await run('watch.html.gz', 'https://m.youtube.com/watch?v=abc', {whitelistOn:true, whitelist:['ZZZ not a channel']}, bareCard)
  chk('watch page: a card with no channel is not hidden by a whitelist that holds nothing', watch.bareVisible===true)

  console.log('page-channel-order-test '+(fail?fail+' FAILED':'ok')+' (own "'+own+'", cards '+base.cards+')')
  process.exit(fail?1:0)
})()
