// Mobile playlist page (lane/playlist-page-mobile-tag). REAL capture: fixtures/playlist-m-PLFgquLn.html.gz
// (m.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI, 20 entries, tag = yt-lockup-view-model, 0 ytm-playlist-video-renderer; census from rig Y).
// Run: node playlist-page-mobile-test.mjs
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const RAW = zlib.gunzipSync(readFileSync(HERE + 'fixtures/playlist-m-PLFgquLn.html.gz')).toString('utf8').replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
async function go(cfg) {
  const dom = new JSDOM(RAW, { url: 'https://m.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI', runScripts: 'outside-only', pretendToBeVisual: true });
  const d = dom.window.document; const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(700); return dom.window;
}
const W0 = await go({}); const D0 = W0.document;
const L = [...D0.querySelectorAll('yt-lockup-view-model')];
check('fixture: 20 real entries, 0 ytm-playlist-video-renderer', L.length === 20 && !D0.querySelector('ytm-playlist-video-renderer'), L.length);
const T = L.map(l => (l.querySelector('.yt-lockup-metadata-view-model__title, .yt-lockup-metadata-view-model-wiz__title, h3, a[title]') || {}).textContent?.trim() || '');
console.log(' titles', JSON.stringify(T.slice(0, 5)), 'empty=' + T.filter(x => !x).length);
const hid = (w, e) => [e, ...e.querySelectorAll('*')].some(x => w.getComputedStyle(x).display === 'none') || !!e.closest('.ytf-keyword-hidden,[hidden]');
const hiddenIdx = w => [...w.document.querySelectorAll('yt-lockup-view-model')].map((l, i) => hid(w, l) ? i : -1).filter(i => i >= 0);
check('B0 no filters: nothing hidden', hiddenIdx(W0).length === 0, JSON.stringify(hiddenIdx(W0)));
const words = t => t.split(/\s+/).map(x => x.toLowerCase()).filter(x => x.length > 3 && /^[\p{L}\p{N}]+$/u.test(x));
const uniq = i => words(T[i]).find(x => T.every((t, j) => j === i || !t.toLowerCase().includes(x)));
const i0 = T.findIndex((_, i) => uniq(i)); const k = uniq(i0);
const w1 = await go({ keywords: [k] });
check('B1 keyword from real title (' + k + ') hides only entry ' + i0, JSON.stringify(hiddenIdx(w1)) === JSON.stringify([i0]), JSON.stringify(hiddenIdx(w1)));
const w2 = await go({ keywords: ['zzznomatchzzz'] });
check('B2 no hit hides none', hiddenIdx(w2).length === 0, JSON.stringify(hiddenIdx(w2)));
const hdrT = (D0.querySelector('yt-page-header-renderer h1, yt-page-header-renderer [role=heading], yt-dynamic-text-view-model') || {}).textContent?.trim() || '';
const hk = words(hdrT)[0];
if (hk) { const w3 = await go({ keywords: [hk] }); const hh = w3.document.querySelector('yt-page-header-renderer');
  check('B3 keyword = playlist NAME word (' + hk + ') does not hide header; entries hit only by own title', !hid(w3, hh) && hiddenIdx(w3).every(i => T[i].toLowerCase().includes(hk)), JSON.stringify(hiddenIdx(w3))); }
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
