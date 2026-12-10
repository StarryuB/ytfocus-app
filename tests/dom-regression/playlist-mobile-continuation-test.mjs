// Mobile playlist continuation (lane/playlist-mobile-continuation). REAL captures from rig Y (m.youtube.com/playlist?list=PLu0W_9lII9agq5TrH9XLIKQvv0iaF2X3w),
// fixtures/playlist-m-cont-s{0,1,2}.html.gz: 20 -> 63 -> 82 yt-lockup-view-model after scrolling; the continuation tag is yt-continuation-item-view-model.
// LIMIT: the rig ran YTFocus, so the original DOM was an INJECTED DOM; the rig stripped ytf-* classes/attrs (structure and lockup counts unchanged).
// These are clean-ish copies, not pristine pre-injection captures. Run: node playlist-mobile-continuation-test.mjs
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const URL_ = 'https://m.youtube.com/playlist?list=PLu0W_9lII9agq5TrH9XLIKQvv0iaF2X3w';
const raw = s => zlib.gunzipSync(readFileSync(HERE + `fixtures/playlist-m-cont-s${s}.html.gz`)).toString('utf8').replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
async function go(s, cfg) {
  const dom = new JSDOM(raw(s), { url: URL_, runScripts: 'outside-only', pretendToBeVisual: true });
  const d = dom.window.document; const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(700); return dom.window;
}
const hid = (w, e) => [e, ...e.querySelectorAll('*')].some(x => w.getComputedStyle(x).display === 'none') || !!e.closest('.ytf-keyword-hidden,[hidden]');
const hiddenIdx = w => [...w.document.querySelectorAll('yt-lockup-view-model')].map((l, i) => hid(w, l) ? i : -1).filter(i => i >= 0);
const tl = l => (l.querySelector('h3') || {}).textContent?.trim() || '';
const W = [0, 1, 2].map(s => new JSDOM(raw(s)).window.document);
const N = W.map(d => d.querySelectorAll('yt-lockup-view-model').length);
check('fixtures: lockups 20/63/82, one yt-continuation-item-view-model each in s0,s1', JSON.stringify(N) === '[20,63,82]' && W[0].querySelectorAll('yt-continuation-item-view-model').length === 1, JSON.stringify(N));
const T2 = [...W[2].querySelectorAll('yt-lockup-view-model')].map(tl);
const T0 = new Set(T2.slice(0, 20).map(t => t.toLowerCase()));
const words = t => t.split(/\s+/).map(x => x.toLowerCase()).filter(x => x.length > 3 && /^[\p{L}\p{N}]+$/u.test(x));
const uq = i => words(T2[i]).find(x => T2.every((t, j) => j === i || !t.toLowerCase().includes(x)));
const i1 = T2.findIndex((_, i) => i >= 63 && uq(i)), k1 = uq(i1);          // entry only present from s2
const i2 = T2.findIndex((_, i) => i >= 20 && i < 63 && uq(i)), k2 = uq(i2); // entry from s1 batch
let w = await go(2, { keywords: [k1] });
check('K1 s2: keyword "' + k1 + '" (only in entry ' + i1 + ', >63) hides exactly it', JSON.stringify(hiddenIdx(w)) === JSON.stringify([i1]), JSON.stringify(hiddenIdx(w)));
w = await go(2, { keywords: [k2] });
check('K2 s2: keyword "' + k2 + '" (only in entry ' + i2 + ', 20..62) hides exactly it', JSON.stringify(hiddenIdx(w)) === JSON.stringify([i2]), JSON.stringify(hiddenIdx(w)));
// load-more simulation: start on s0 with the filter running, then append the extra lockups of s2 to the same parent (what the continuation does)
{
  const dom = new JSDOM(raw(0), { url: URL_, runScripts: 'outside-only', pretendToBeVisual: true });
  const d = dom.window.document; const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [k1, k2], hideChannels: [], showKeywords: [], showChannels: [] })));
  await sleep(600);
  const first = d.querySelector('yt-lockup-view-model'), wrap0 = first.parentElement, par = wrap0.parentElement; /* real DOM: each lockup sits in its own wrapper div */
  const extra = [...W[2].querySelectorAll('yt-lockup-view-model')].slice(20);
  for (const e of extra) { const wd = d.importNode(e.parentElement, true); if (wd.tagName === wrap0.tagName) par.appendChild(wd); else { par.appendChild(d.importNode(e, true)); } }
  await sleep(800);
  const hh = [...d.querySelectorAll('yt-lockup-view-model')].map((l, i) => hid({ getComputedStyle: dom.window.getComputedStyle.bind(dom.window) }, l) ? i : -1).filter(i => i >= 0);
  check('K3 entries appended after load (continuation) are judged: hides exactly ' + i1 + ',' + i2, JSON.stringify(hh) === JSON.stringify([i2, i1].sort((a, b) => a - b)), JSON.stringify(hh));
}
// continuation item must stay when entries are hidden
const hitAll = words(T2[0]).filter(x => x.length > 2);
w = await go(1, { keywords: ['a', 'e', 'o', 'i'].map(() => 'zzz').concat([]) });
const ci = w.document.querySelector('yt-continuation-item-view-model');
check('K4 no hit: continuation item visible', ci && !hid(w, ci));
const kAll = words(T2.slice(0, 20).join(' ')); // many keywords hide most loaded entries
w = await go(1, { keywords: [...new Set(kAll)].slice(0, 60) });
const nh = hiddenIdx(w).length, ci2 = w.document.querySelector('yt-continuation-item-view-model');
check('K5 most loaded entries hidden (' + nh + '/63): continuation item NOT hidden (it must stay to load more)', nh > 5 && ci2 && !hid(w, ci2), 'hidden=' + nh + ' ci=' + (ci2 ? hid(w, ci2) : 'none'));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
