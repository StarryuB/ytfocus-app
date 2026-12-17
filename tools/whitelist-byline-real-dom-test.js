/* The channel whitelist on the REAL /results DOM (tools/fixtures/search-results-mobile.html.gz).
   That page's merged byline reads "Name•12K views•3 months ago"; a comma-joined channel selector returns that
   merged element before the clean item, so an exact channel name never matched and every card was hidden.
   Red on the code before the fix (every card hidden), green after it.
   Run: node tools/whitelist-byline-real-dom-test.js */
const fs=require('fs'), path=require('path'), zlib=require('zlib'), {JSDOM}=require('jsdom')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors)
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tools/fixtures/search-results-mobile.html.gz'))).toString('utf8')
const CLEAN='.ytmBadgeAndBylineRendererItemByline'
const URL_='https://m.youtube.com/results?search_query=n%E1%BA%A5u+%C4%83n'
async function run(cfg){
  const dom=new JSDOM(html,{url:URL_,runScripts:'outside-only',pretendToBeVisual:true})
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true,hideShorts:false},cfg))))
  await new Promise(r=>setTimeout(r,1500))
  const d=dom.window.document
  return [...d.querySelectorAll('ytm-video-with-context-renderer')].map(el=>{
    const c=el.querySelector(CLEAN)
    return {ch:((c&&c.textContent)||'').trim(), hidden:el.classList.contains('ytf-keyword-hidden'), mark:el.getAttribute('data-ytf-kw')||''}
  })
}
let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
;(async()=>{
  const base=await run({})
  const N=base.length
  chk('baseline hides nothing: '+base.filter(r=>r.hidden).length+'/'+N, N>0 && base.filter(r=>r.hidden).length===0)
  const tally={}
  for(const r of base) if(r.ch) tally[r.ch]=(tally[r.ch]||0)+1
  const target=Object.keys(tally).sort((a,b)=>tally[b]-tally[a])[0]
  const want=tally[target]
  chk('the page has a channel with more than one card: "'+target+'" x'+want, want>1)
  const wl=await run({whitelistOn:true, whitelist:[target]})
  const hidden=wl.filter(r=>r.hidden)
  const visible=wl.filter(r=>!r.hidden)
  chk('whitelist "'+target+'": visible '+visible.length+' = cards of that channel '+want, visible.length===want)
  chk('every visible card belongs to that channel', visible.every(r=>r.ch===target))
  chk('hidden '+hidden.length+' = the other '+(N-want)+' cards', hidden.length===N-want)
  chk('every hidden card is marked "whitelist"', hidden.every(r=>r.mark==='whitelist'))
  const off=await run({whitelistOn:false, whitelist:[target]})
  chk('whitelist off restores every card: '+off.filter(r=>!r.hidden).length+'/'+N, off.filter(r=>!r.hidden).length===N)
  const kw=await run({keywords:['TikTok']})
  chk('keywords still hide exactly 2 cards: '+kw.filter(r=>r.hidden).length, kw.filter(r=>r.hidden).length===2)
  console.log('whitelist-byline-real-dom-test '+(fail?fail+' FAILED':'ok')+' (N='+N+', target='+target+' x'+want+')')
  process.exit(fail?1:0)
})()
