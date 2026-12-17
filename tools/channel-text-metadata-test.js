/* A keyword is matched against a card's TITLE and its CHANNEL NAME, not against the byline's stats line.
   Before this change the channel text of a mobile card was the merged byline ("Name - 12K views - 3 months ago"),
   so a keyword that happens to look like stats hid card after card: "views" hid 14 of 32 cards on m-search,
   16 of 27 on search and 37 of 57 on search-results-mobile, and "watching" hid 4 and 2. STATS_CH already says a
   stats line is not a channel name (it is applied to the channel value), so the merged byline was the place that
   rule could not reach. The channel group is now read in priority order and yields the name alone.
   Measured before -> after, on the committed captures:
     m-search  "views"    14/32 -> 0/32      "watching" 4/32 -> 0/32
     search    "views"    16/27 -> 1/27      "watching" 2/27 -> 0/27      "1.8m" 1/27 -> 0/27
     s-results "views"    37/57 -> 0/57      "1.8m"     1/57 -> 0/57
   The single survivor on search is a card whose TITLE carries the word. Hiding by channel name is untouched:
   "lofi girl" stays 11/32 on m-search and 5/27 on search, "nau an ngon tv" stays 11/57 on search-results.
   Red on the code before this change (the stats-keyword counts), green after it.
   Run: node tools/channel-text-metadata-test.js */
const fs=require('fs'), path=require('path'), zlib=require('zlib'), {JSDOM}=require('jsdom')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const FILT=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'))
const sel=JSON.stringify(FILT.selectors)
const DIRS=[path.join(root,'tests/dom-regression/fixtures'), path.join(root,'tools/fixtures')]
const sleep=ms=>new Promise(r=>setTimeout(r,ms))
function html(file){ for(const d of DIRS){ const p=path.join(d,file); if(fs.existsSync(p)) return zlib.gunzipSync(fs.readFileSync(p)).toString('utf8'); } throw new Error('fixture missing: '+file) }
const CARD=FILT.selectors.containers.join(',')
async function count(file, url, keywords){
  const dom=new JSDOM(html(file),{url,runScripts:'outside-only',pretendToBeVisual:true})
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords,hideChannels:[],showKeywords:[],showChannels:[]})))
  await sleep(900)
  const cards=[...dom.window.document.querySelectorAll(CARD)]
  const hidden=cards.filter(c=>c.classList.contains('ytf-keyword-hidden')).length
  dom.window.close()
  return {n:cards.length, hidden}
}
let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
const M='https://m.youtube.com/results?search_query=x'
;(async()=>{
  const v1=await count('m-search.html.gz', M, ['views'])
  chk('m-search keyword "views" hides 0 of '+v1.n+' (was 14)', v1.hidden===0)
  const w1=await count('m-search.html.gz', M, ['watching'])
  chk('m-search keyword "watching" hides 0 (was 4)', w1.hidden===0)
  const v2=await count('search.html.gz', M, ['views'])
  chk('search keyword "views" hides 1 (was 16): only the card whose title says it', v2.hidden===1)
  const w2=await count('search.html.gz', M, ['watching'])
  chk('search keyword "watching" hides 0 (was 2)', w2.hidden===0)
  const m2=await count('search.html.gz', M, ['1.8m'])
  chk('search keyword "1.8m" hides 0 (was 1)', m2.hidden===0)
  const v3=await count('search-results-mobile.html.gz', M, ['views'])
  chk('search-results keyword "views" hides 0 of '+v3.n+' (was 37)', v3.hidden===0)
  /* controls: a keyword that IS a channel name still hides that channel's cards */
  const c1=await count('m-search.html.gz', M, ['lofi girl'])
  chk('control m-search keyword "lofi girl" still hides 11', c1.hidden===11)
  const c2=await count('search.html.gz', M, ['lofi girl'])
  chk('control search keyword "lofi girl" still hides 5', c2.hidden===5)
  const c3=await count('search-results-mobile.html.gz', M, ['n\u1ea5u \u0103n ngon tv'])
  chk('control search-results keyword "nau an ngon tv" (a channel name) still hides 11', c3.hidden===11)
  const c4=await count('m-search.html.gz', M, ['lofi'])
  chk('control m-search keyword "lofi" still hides 27', c4.hidden===27)
  console.log('channel-text-metadata-test '+(fail?fail+' FAILED':'ok'))
  process.exit(fail?1:0)
})()
