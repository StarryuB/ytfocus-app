// Mobile playlist page (lane/playlist-mobile-continuation). REAL capture: fixtures/playlist-m-PLFgquLn.html.gz
// (m.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI, 20 entries, tag = yt-lockup-view-model, 0 ytm-playlist-video-renderer; census from rig Y).
// Run: node playlist-mobile-channel-test.mjs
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
const CH = L.map(l => (l.querySelector('.ytContentMetadataViewModelMetadataRow .ytContentMetadataViewModelMetadataText') || {}).textContent?.trim() || '');
console.log(' channels', JSON.stringify(CH.slice(0, 6)), 'empty=' + CH.filter(x => !x).length);
check('C0 every real entry has a channel name in the first metadata row', CH.every(x => x), JSON.stringify(CH));
const name = CH[0]; const want = CH.map((c, i) => c === name ? i : -1).filter(i => i >= 0);
const wa = await go({ hideChannels: [name] });
check('C1 hideChannels [' + name + '] hides exactly its entries ' + JSON.stringify(want), JSON.stringify(hiddenIdx(wa)) === JSON.stringify(want), JSON.stringify(hiddenIdx(wa)));
const wb = await go({ hideChannels: ['Zzz No Such Channel'] });
check('C2 hideChannels no hit hides none', hiddenIdx(wb).length === 0, JSON.stringify(hiddenIdx(wb)));
const wc = await go({ showChannels: [name] });
check('C3 show-only channel does NOT apply on /playlist (LIB_RE: user content, by design): nothing hidden', hiddenIdx(wc).length === 0, JSON.stringify(hiddenIdx(wc)));
const wd = await go({ showChannels: [name], hideChannels: [CH[1]] });
check('C4 hideChannels still applies with show-only set: hides only ' + CH[1], JSON.stringify(hiddenIdx(wd)) === JSON.stringify(CH.map((c, i) => c === CH[1] ? i : -1).filter(i => i >= 0)), JSON.stringify(hiddenIdx(wd)));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
