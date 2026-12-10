// hideMixes on the REAL search capture: the Mix hero (ytm-watch-card-hero-video-renderer, link /watch?v=..&list=RD..&start_radio=1) of the song/artist watch card.
// JsonFilter drops exactly this hero when hideMixes is on (universalWatchCardRenderer.callToAction, playlistId RD...); the card header stays. The DOM layer must do the same, decided by the RD list id
// in the hero's link, NOT by its label ("YouTube Mix" is localised). Run: node hero-mix-test.mjs
import { readFileSync } from 'node:fs'; import { gunzipSync } from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const HTML = gunzipSync(readFileSync(HERE + 'fixtures/search.html.gz')).toString('utf8');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
const isH = e => { for (let x = e; x; x = x.parentElement) if (x.classList && (x.classList.contains('ytf-keyword-hidden') || x.classList.contains('ytf-inapt-hidden'))) return true; return false; };
async function mk(cfg, mutate) {
  const dom = new JSDOM(HTML, { url: 'https://m.youtube.com/results?search_query=lofi', runScripts: 'outside-only', pretendToBeVisual: true }); const w = dom.window;
  if (mutate) mutate(w.document);
  w.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg)))); await sleep(700); return w;
}
const q = (w, s) => w.document.querySelector(s);
const hero = w => q(w, 'ytm-watch-card-hero-video-renderer'), card = w => q(w, 'ytm-universal-watch-card-renderer'), head = w => q(w, 'ytm-watch-card-rich-header-renderer');
let w = await mk({ hideMixes: true });
check('hideMixes: Mix hero hidden', isH(hero(w))); check('hideMixes: the watch card itself stays', !isH(card(w))); check('hideMixes: card header stays', !isH(head(w)));
check('hideMixes: video results stay', [...w.document.querySelectorAll('ytm-media-item')].every(e => !isH(e) || /list=RD/.test(e.innerHTML)), 'a video hidden');
w.close();
w = await mk({ hideMixes: false, hideShorts: true }); check('hideMixes off: hero stays', !isH(hero(w))); w.close();
w = await mk({ hideMixes: true }, d => { const a = d.querySelector('ytm-watch-card-hero-video-renderer a'); a.setAttribute('aria-label', 'Kết hợp YouTube'); a.querySelector('.YtmCallToActionButtonRendererLabel span').textContent = 'Kết hợp YouTube'; });
check('hideMixes, Vietnamese label: hero still hidden (decided by the RD id, not the text)', isH(hero(w))); w.close();
w = await mk({ hideMixes: true }, d => { d.querySelector('ytm-watch-card-hero-video-renderer a').setAttribute('href', '/watch?v=xVf4Zk8CBj0&list=PLabcdefghijklmnop'); });
check('hero whose list is a PL playlist (not RD): kept', !isH(hero(w))); w.close();
w = await mk({ hideMixes: true }, d => { d.querySelector('ytm-watch-card-hero-video-renderer a').setAttribute('href', '/watch?v=xVf4Zk8CBj0'); });
check('hero that is a plain video link: kept (a video is never hidden)', !isH(hero(w))); w.close();
w = await mk({ hideMixes: true });
{ const a = hero(w).querySelector('a'); a.setAttribute('href', '/watch?v=xVf4Zk8CBj0'); await sleep(800); check('recycled: hero href changed to a plain video -> shown again', !isH(hero(w)));
  a.setAttribute('href', '/watch?v=xVf4Zk8CBj0&list=RDEMB4pXSfqexQjAYE27XBWebA&start_radio=1'); await sleep(800); check('recycled back to the RD Mix -> hidden again', isH(hero(w))); }
w.close();
w = await mk({ hideMixes: true });
{ const c = card(w), h = hero(w); const copy = h.cloneNode(true); h.remove(); await sleep(300); c.appendChild(copy); await sleep(800); check('hero re-inserted later (framework re-render) -> hidden', isH(hero(w)));
  const c2 = c.cloneNode(true); c.parentElement.appendChild(c2); await sleep(800); check('a second watch card added later: its hero hidden too', [...w.document.querySelectorAll('ytm-watch-card-hero-video-renderer')].every(isH)); }
w.close();
w = await mk({ hideMixes: true }); { const h = hero(w); h.classList.remove('ytf-keyword-hidden'); await sleep(900); check('framework removes our class from the hero -> hidden again', isH(hero(w))); } w.close();
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
