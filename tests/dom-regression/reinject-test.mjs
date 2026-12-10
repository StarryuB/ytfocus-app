// lane/js-cache-bust: injecting injection.js twice into one document must not double observers, listeners or style tags.
// Run: node reinject-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const src = js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['prank'], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: true }));
function make() {
  const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-browse><ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=a"><h3 class="media-item-headline">prank one</h3></a></ytm-media-item></ytm-rich-item-renderer></ytm-browse></ytm-app></body></html>', { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, st = { mo: 0, nav: 0 };
  const RealMO = w.MutationObserver;
  w.MutationObserver = class extends RealMO { constructor(cb) { super(cb); st.mo++; } };
  const add = w.addEventListener.bind(w);
  w.addEventListener = (t, ...r) => { if (t === 'yt-navigate-finish') st.nav++; return add(t, ...r); };
  return { w, st };
}
{
  const { w, st } = make();
  w.eval(src); await sleep(300);
  check('R1 one inject: 1 observer, 1 yt-navigate-finish listener', st.mo === 1 && st.nav >= 1, JSON.stringify(st));
  const navOne = st.nav;
  w.eval(src); await sleep(300);
  check('R2 second inject: no new observer', st.mo === 1, st.mo);
  check('R3 second inject: no new navigate listener', st.nav === navOne, st.nav + ' vs ' + navOne);
  check('R4 style tags with ytf ids <= 1 each', ['ytf-blocked-style', 'ytf-css'].every(id => w.document.querySelectorAll('#' + id).length <= 1));
  w.dispatchEvent(new w.Event('yt-navigate-finish')); await sleep(300);
  check('R5 SPA navigation after re-inject still sweeps (card hidden)', w.document.querySelector('ytm-rich-item-renderer').classList.contains('ytf-keyword-hidden'));
  w.dispatchEvent(new w.Event('pageshow')); await sleep(100);
  check('R6 pageshow (bfcache restore) adds no observer', st.mo === 1, st.mo);
}
console.log(`${pass} pass, ${fail} fail`);
process.exit(fail ? 1 : 0);
