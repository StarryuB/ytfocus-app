/* The two exclusion matchers must give the same answer for the same list.
   A keyword list is read two ways: parseKw()/exclOk() when the lines arrive as the user wrote them, and
   canonicalRule()/rsExcl() when the app sends canonical lines with the "kwp" flag (FilterConfig.kt:76 - that is
   the path the app actually uses). They disagreed: canonicalRule() split on " !" and kept the segment as-is, so
   "lofi != lofi girl" produced the exclusion " lofi girl" WITH its leading space, wordHit() never matched it, and
   the exclusion was silently dead - the packed run hid 27 of 32 cards where the unpacked run hid 25, exactly as
   if the exclusion were not there. parseKw() trims and normalises, so the unpacked path was right.
   This is the invariant that keeps the two in step: same list, both paths, same cards hidden.
   Red before the fix on the two lines that put a space after "!=", green on all six after it.
   Run: node tools/exclusion-parity-test.js */
const fs=require('fs'), path=require('path'), zlib=require('zlib'), {JSDOM}=require('jsdom')
const root=path.join(__dirname,'..')
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8')
const FILT=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'))
const sel=JSON.stringify(FILT.selectors)
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/m-search.html.gz'))).toString('utf8')
const URL_='https://m.youtube.com/results?search_query=x'
const sleep=ms=>new Promise(r=>setTimeout(r,ms))

async function hiddenFor(keywords, packed){
  const dom=new JSDOM(html,{url:URL_,runScripts:'outside-only',pretendToBeVisual:true})
  const c={keywords:keywords,hideChannels:[],showKeywords:[],showChannels:[]}
  if(packed) c.kwp=1
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(c)))
  await sleep(150)
  const cards=[...dom.window.document.querySelectorAll(FILT.selectors.containers.join(','))]
  const n=cards.filter(x=>x.classList.contains('ytf-keyword-hidden')).length
  dom.window.close()
  return {n, total:cards.length}
}

let fail=0
const chk=(m,ok)=>{ console.log((ok?'ok   ':'FAIL ')+m); if(!ok) fail++ }
const LINES=[
  ['lofi != lofi girl', 25],
  ['lofi !=LOFI GIRL', 25],
  ['lofi !=lofi girl', 25],
  ['lofi !girl', 24],
  ['lofi', 27],
  ['lofi != zzz not here', 27],
]
;(async()=>{
  for(const [line, want] of LINES){
    const u=await hiddenFor([line], false)
    const p=await hiddenFor([line], true)
    chk('"'+line+'": unpacked '+u.n+'/'+u.total+' == packed '+p.n+'/'+p.total, u.n===p.n)
    chk('"'+line+'": both hide '+want, u.n===want && p.n===want)
  }
  console.log('exclusion-parity-test '+(fail?fail+' FAILED':'ok'))
  process.exit(fail?1:0)
})()
