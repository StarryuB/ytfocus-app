// overlap-UX, now pinning the current design: a fully filtered page carries no text from the app at all, so there is
// nothing left to overlap. the owner decided on 2026-12-13 that a fully blocked page stays blank ("chặn hết thì để trắng,
// không chèn chữ nào do app tạo"); injection.js inserts no notice and no "Filtering..." hint. This file used to demand
// the "Results hidden" notice and the hint and then their non-overlap; it now demands neither exists, on Search and on
// the Home feed, early and after the old 3 s / 8 s marks, while the cards stay hidden. The virtual clock is the same
// pattern as tools/fill-hint-test.js, so the timing points are unchanged.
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
/* Text the app would have inserted: the old notice and hint ids, or one of the texts they carried. */
const appText = doc => !!doc.querySelector('#ytf-blocked-notice, #ytf-empty-notice, #ytf-filtering, [id^="ytf-"][id$="notice"]')
  || /Results hidden|Kết quả đã bị ẩn|Hidden by YTFocus filter|Đã ẩn bởi bộ lọc YTFocus|Filtering\.\.\./.test(doc.body.textContent);
await flush(1000);
check('setup: every card hidden', [...d.querySelectorAll('ytm-video-with-context-renderer')].every(e => e.classList.contains('ytf-keyword-hidden')));
check('search: no app text (no notice, no hint) while everything is hidden', !appText(d), d.body.textContent.slice(0, 80));
await flush(8000);
check('search: still no app text after 8 s', !appText(d), d.body.textContent.slice(0, 80));
check('search: YouTube\'s own list container is left in place', !!d.querySelector('ytm-section-list-renderer'));
/* ---- Home feed emptied by the filter: same rule, real time (the old notice waited >= 3 s of emptiness) ---- */
const home = new JSDOM('<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-browse><ytm-rich-grid-renderer>'
  + '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=a"><h3 class="media-item-headline">zzqx one</h3></a></ytm-media-item></ytm-rich-item-renderer>'
  + '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=b"><h3 class="media-item-headline">zzqx two</h3></a></ytm-media-item></ytm-rich-item-renderer>'
  + '</ytm-rich-grid-renderer></ytm-browse></ytm-app></body></html>', { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
const w2 = home.window, d2 = w2.document;
w2.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['zzqx'], hideChannels: [], showKeywords: [], showChannels: [] })));
const rsleep = ms => new Promise(r => setTimeout(r, ms));
await rsleep(1000);
check('home: no app text early, every card hidden', !appText(d2) && [...d2.querySelectorAll('ytm-rich-item-renderer')].every(e => e.classList.contains('ytf-keyword-hidden')), d2.body.textContent.slice(0, 80));
await rsleep(2800);
check('home: still no app text after the old 3 s mark', !appText(d2), d2.body.textContent.slice(0, 80));
/* a late continuation (one more hidden card) must not bring any app text either */
d2.querySelector('ytm-rich-grid-renderer').insertAdjacentHTML('beforeend', '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=c"><h3 class="media-item-headline">zzqx three</h3></a></ytm-media-item></ytm-rich-item-renderer>');
await rsleep(700);
check('home: a late hidden card adds no app text', !appText(d2), d2.body.textContent.slice(0, 80));
await rsleep(2500);
check('home: still no app text 3 s after the late card', !appText(d2), d2.body.textContent.slice(0, 80));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
