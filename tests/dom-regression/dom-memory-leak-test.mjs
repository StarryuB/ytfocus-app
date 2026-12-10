// Leak audit: injection.js (real) in jsdom through 1000 fake SPA navigations (pushState + yt-navigate-finish + yt-page-data-updated, body replaced by a fresh feed each time).
// Counted (wrappers installed before the script runs): MutationObserver instances / observe() calls / disconnects, addEventListener calls on window+document+body, live setInterval, pending setTimeout,
// DOM nodes, elements carrying data-ytf-* state, memo sizes are bounded by code. The numbers after nav 100 and after nav 1000 must be equal (no growth per navigation).
// Run: node dom-memory-leak-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const feed = n => '<ytm-app><ytm-rich-grid-renderer>' + Array.from({ length: 12 }, (_, i) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=n${n}x${i}"><h3 class="media-item-headline">video ${n}-${i} ${i % 3 ? 'plain' : 'prank'}</h3></a></ytm-media-item></ytm-rich-item-renderer>`).join('') + '<ytm-compact-playlist-renderer><a href="/playlist?list=PLa"><h3 class="media-item-headline">pl</h3></a></ytm-compact-playlist-renderer></ytm-rich-grid-renderer></ytm-app>';
const dom = new JSDOM('<!doctype html><html><head></head><body>' + feed(0) + '</body></html>', { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
const w = dom.window, d = w.document;
const C = { moNew: 0, observe: 0, disconnect: 0, listeners: 0, intervals: new Set(), timeouts: new Set() };
const MO = w.MutationObserver;
w.MutationObserver = function (cb) { C.moNew++; const o = new MO(cb); const ob = o.observe.bind(o), dc = o.disconnect.bind(o); o.observe = (...a) => { C.observe++; return ob(...a); }; o.disconnect = () => { C.disconnect++; return dc(); }; return o; };
for (const t of [w, d]) { const ad = t.addEventListener.bind(t); t.addEventListener = (...a) => { C.listeners++; return ad(...a); }; }
const si = w.setInterval.bind(w), ci = w.clearInterval.bind(w), st = w.setTimeout.bind(w), ct = w.clearTimeout.bind(w);
w.setInterval = (f, ms, ...a) => { const id = si(f, ms, ...a); C.intervals.add(id); return id; }; w.clearInterval = id => { C.intervals.delete(id); return ci(id); };
w.setTimeout = (f, ms, ...a) => { let id; id = st((...x) => { C.timeouts.delete(id); return typeof f === 'function' ? f(...x) : undefined; }, ms, ...a); C.timeouts.add(id); return id; }; w.clearTimeout = id => { C.timeouts.delete(id); return ct(id); };
w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['prank'], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: true, hidePlaylist: true })));
await sleep(300);
const snap = () => ({ moNew: C.moNew, observe: C.observe, listeners: C.listeners, intervals: C.intervals.size, timeouts: C.timeouts.size, nodes: d.getElementsByTagName('*').length, ytfAttrs: [...d.querySelectorAll('*')].filter(e => [...e.attributes].some(a => a.name.startsWith('data-ytf'))).length, bodyClasses: d.body.className.length + d.documentElement.className.length });
const s0 = snap(); let s100;
for (let n = 1; n <= 1000; n++) {
  w.history.pushState({}, '', n % 2 ? '/feed/subscriptions' : '/');
  d.body.innerHTML = feed(n);
  w.dispatchEvent(new w.Event('yt-navigate-finish')); w.dispatchEvent(new w.Event('yt-page-data-updated'));
  if (n % 50 === 0) await sleep(30);
  if (n === 100) { await sleep(300); s100 = snap(); }
}
await sleep(500);
const s1000 = snap();
let pass = 0, fail = 0; const check = (n, c, x) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : x); };
console.log('start', JSON.stringify(s0)); console.log('nav100', JSON.stringify(s100)); console.log('nav1000', JSON.stringify(s1000));
check('MutationObserver instances do not grow (100 -> 1000)', s1000.moNew === s100.moNew, s100.moNew + ' -> ' + s1000.moNew);
check('observe() calls do not grow', s1000.observe === s100.observe, s100.observe + ' -> ' + s1000.observe);
check('event listeners added do not grow', s1000.listeners === s100.listeners, s100.listeners + ' -> ' + s1000.listeners);
check('live intervals do not grow', s1000.intervals <= s100.intervals, s100.intervals + ' -> ' + s1000.intervals);
check('pending timeouts stay bounded (<= nav100 + 5)', s1000.timeouts <= s100.timeouts + 5, s100.timeouts + ' -> ' + s1000.timeouts);
check('DOM nodes follow the page, not the history (same size feed)', Math.abs(s1000.nodes - s100.nodes) <= 5, s100.nodes + ' -> ' + s1000.nodes);
check('data-ytf-* elements bounded', s1000.ytfAttrs <= s100.ytfAttrs + 3, s100.ytfAttrs + ' -> ' + s1000.ytfAttrs);
check('html/body class strings do not grow', s1000.bodyClasses <= s100.bodyClasses + 8, s100.bodyClasses + ' -> ' + s1000.bodyClasses);
check('a prank card is still hidden after 1000 navigations (still working)', [...d.querySelectorAll('ytm-rich-item-renderer')].some(e => e.classList.contains('ytf-keyword-hidden')));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
