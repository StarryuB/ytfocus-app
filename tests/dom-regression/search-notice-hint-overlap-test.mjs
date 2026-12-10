// overlap-UX: when every search result is hidden, the "Results hidden" notice shows - the "Filtering..." hint must not
// stay visible together with it (measured ~6 s overlap on the z22 rig, Cromite, both themes). RED-first for lane/overlap-ux.
// Run: node search-notice-hint-overlap-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const card = t => '<ytm-video-with-context-renderer><h3>' + t + '</h3></ytm-video-with-context-renderer>';
const dom = new JSDOM('<!doctype html><html lang="en"><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>'
  + card('zzqx one') + card('zzqx two')
  + '</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>',
  { url: 'https://m.youtube.com/results?search_query=piano', runScripts: 'outside-only', pretendToBeVisual: true });
const w = dom.window, d = w.document;
/* virtual clock, same pattern as tools/fill-hint-test.js */
let now = 0, seq = 0; const q = [];
w.setTimeout = (f, ms) => { const id = ++seq; q.push({ id, t: now + (ms || 0), f }); return id; };
w.requestAnimationFrame = fn => w.setTimeout(() => fn(now), 16);
w.clearTimeout = id => { const i = q.findIndex(x => x.id === id); if (i >= 0) q.splice(i, 1); };
Object.defineProperty(w, 'innerHeight', { value: 500 });
w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['zzqx'], hideChannels: [], showKeywords: [], showChannels: [] })));
const flush = async ms => { const end = now + ms; for (;;) { q.sort((a, b) => a.t - b.t); const n = q[0]; if (!n || n.t > end) break; now = n.t; q.shift(); try { n.f(); } catch (e) { /* ignore */ } await new Promise(r => setImmediate(r)); } now = end; await new Promise(r => setTimeout(r, 5)); };
const hint = () => d.getElementById('ytf-filtering');
const notice = () => d.getElementById('ytf-blocked-notice');
await flush(1000);
check('setup: every card hidden', [...d.querySelectorAll('ytm-video-with-context-renderer')].every(e => e.classList.contains('ytf-keyword-hidden')));
check('setup: the Results-hidden notice is shown', !!notice());
check('notice visible => Filtering hint not visible', !hint());
await flush(8000);
check('later: notice stays, hint never comes back while the notice is up', !!notice() && !hint());
/* ---- one-line empty-state notice (home feed emptied by the filter): same suppression (real time; the notice needs >= 3 s of real emptiness) ---- */
const home = new JSDOM('<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-browse><ytm-rich-grid-renderer>'
  + '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=a"><h3 class="media-item-headline">zzqx one</h3></a></ytm-media-item></ytm-rich-item-renderer>'
  + '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=b"><h3 class="media-item-headline">zzqx two</h3></a></ytm-media-item></ytm-rich-item-renderer>'
  + '</ytm-rich-grid-renderer></ytm-browse></ytm-app></body></html>', { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
const w2 = home.window, d2 = w2.document;
w2.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['zzqx'], hideChannels: [], showKeywords: [], showChannels: [] })));
const rsleep = ms => new Promise(r => setTimeout(r, ms));
await rsleep(1000);
check('home setup: Filtering hint shown while every card is hidden', !!d2.getElementById('ytf-filtering'));
await rsleep(2800);
const en = () => d2.getElementById('ytf-empty-notice');
check('home setup: one-line empty notice shown after >=3 s of emptiness', !!en());
/* a late continuation (one more hidden card) restarts the fill budget (fillTries resets when the card count changes), so the hint cycle runs again while the notice is up */
d2.querySelector('ytm-rich-grid-renderer').insertAdjacentHTML('beforeend', '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=c"><h3 class="media-item-headline">zzqx three</h3></a></ytm-media-item></ytm-rich-item-renderer>');
await rsleep(700);
check('empty notice visible => Filtering hint not visible', !d2.getElementById('ytf-filtering'));
await rsleep(2500);
check('later: empty notice stays, hint never comes back while it is up', !!en() && !d2.getElementById('ytf-filtering'));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
