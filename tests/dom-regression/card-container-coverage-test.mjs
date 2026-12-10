// lane/js-shapes: every card link of every REAL DOM capture in tests/dom-regression/fixtures sits inside a container the filter knows
// (filters.json selectors.containers + the EXTRA_CONT list of injection.js), and every container yields a title (selector or the link fallback).
// Links outside a container are allowed only for non-card places (shelf header, description text, top bar). Run: node card-container-coverage-test.mjs (from this folder).
import fs from 'fs'; import zlib from 'zlib'; import path from 'path'; import {fileURLToPath} from 'url'; import {createRequire} from 'module'
const here=path.dirname(fileURLToPath(import.meta.url)); const require=createRequire(here+'/'); const {JSDOM}=require('jsdom')
const S=JSON.parse(fs.readFileSync(path.join(here,'../../filters/filters.json'),'utf8')).selectors
const js=fs.readFileSync(path.join(here,'../../app/src/main/assets/injection.js'),'utf8')
const m=js.match(/var EXTRA_CONT = \[([\s\S]*?)\];/); if(!m){console.log('FAIL cannot find EXTRA_CONT in injection.js'); process.exit(1)}
const EXTRA=[...m[1].matchAll(/'([^']+)'/g)].map(x=>x[1])
const CONT=S.containers.concat(EXTRA).join(',')
const T=S.title.concat(['h3.YtmChannelFeaturedVideoRendererTitle','h4.simple-card-title']).join(',')
const ALLOWED=/(shelf-header|ytm-crawler-description|mobile-topbar-header|ytm-button-renderer|yt-page-header-renderer|ytd-masthead|ytAttributedString)/
const fx=path.join(here,'fixtures'); let fails=0, cards=0
for(const f of fs.readdirSync(fx).filter(f=>/\.html(\.gz)?$/.test(f))){
  let b=fs.readFileSync(path.join(fx,f)); if(f.endsWith('.gz')) b=zlib.gunzipSync(b)
  const d=new JSDOM(b.toString('utf8')).window.document
  for(const a of d.querySelectorAll('a[href*="/watch?v="],a[href*="/shorts/"],a[href*="/playlist?list="]')){
    if(a.closest(CONT)) continue
    let ok=false; for(let e=a;e&&e.tagName;e=e.parentElement){ const s=e.tagName.toLowerCase()+' '+(typeof e.className==='string'?e.className:''); if(ALLOWED.test(s)){ok=true;break} }
    if(!ok){fails++; console.log('FAIL',f,'card link outside every container:',a.getAttribute('href').slice(0,60))}
  }
  for(const c of d.querySelectorAll(CONT)){
    cards++
    const t=c.querySelector(T); if(t&&(t.textContent||'').trim()) continue
    const l=[...c.querySelectorAll('a[href*="/watch?v="],a[href*="/shorts/"]')].find(a=>a.getAttribute('title')||(a.textContent||'').trim()||a.getAttribute('aria-label'))
    if(!l){fails++; console.log('FAIL',f,c.tagName.toLowerCase(),'has no title from any selector or link')}
  }
}
console.log(fails?('FAILED '+fails):('OK '+cards+' containers, all card links covered')); process.exit(fails?1:0)
