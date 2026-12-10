// lane/watch-live: Vietnamese keyword matching (diacritics, case, NFC/NFD, đ/Đ) on mobile Home and Subscriptions DOM.
// Run: node vi-keywords-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const nfc = s => s.normalize('NFC'), nfd = s => s.normalize('NFD');
const rich = (id, t) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">Kênh X</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>`;
const ctx = (id, t) => `<ytm-video-with-context-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-video-with-context-renderer>`;
function page(url, body, wrap) {
  return new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-browse class="YtmBrowseHost"><ytm-single-column-browse-results-renderer>${wrap(body)}</ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`, { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
const home = b => page('https://m.youtube.com/', b, x => '<ytm-rich-grid-renderer>' + x + '</ytm-rich-grid-renderer>');
const subs = b => page('https://m.youtube.com/feed/subscriptions', b, x => '<ytm-section-list-renderer><ytm-item-section-renderer>' + x + '</ytm-item-section-renderer></ytm-section-list-renderer>');
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hid = el => !!el && el.classList.contains('ytf-keyword-hidden');
const TITLES = {
  nfcLower: nfc('Cách nấu ăn ngon tại nhà'),
  nfdLower: nfd('Cách nấu ăn ngon tại nhà'),
  upper: nfc('CÁCH NẤU ĂN NGON'),
  upperNfd: nfd('CÁCH NẤU ĂN NGON'),
  noAccent: 'Cach nau an ngon',
  other: nfc('Học piano cơ bản'),
};
for (const [pname, mk, mkcard] of [['Home', home, rich], ['Subs', subs, ctx]]) {
  for (const [kwname, kw] of [['NFC', nfc('nấu ăn')], ['NFD', nfd('nấu ăn')], ['UPPER', nfc('NẤU ĂN')], ['noaccent', 'nau an']]) {
    const keys = Object.keys(TITLES);
    const w = run(mk(keys.map((k, i) => mkcard('v' + i, TITLES[k])).join('')), { keywords: [kw] }); await sleep(450);
    const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer')];
    const res = Object.fromEntries(keys.map((k, i) => [k, hid(cs[i])]));
    for (const k of ['nfcLower', 'nfdLower', 'upper', 'upperNfd']) check(`${pname} kw=${kwname}: "${k}" hidden`, res[k], JSON.stringify(res));
    check(`${pname} kw=${kwname}: unrelated stays`, !res.other);
    // diacritic-less title vs accented keyword (accent folding is by design) - informational, must not hide unrelated
  }
  // đ / Đ
  const w2 = run(mk(mkcard('d1', nfc('Đánh giá điện thoại')) + mkcard('d2', nfd('ĐÁNH GIÁ máy ảnh')) + mkcard('d3', 'Danh gia laptop') + mkcard('d4', nfc('Học piano'))), { keywords: [nfc('đánh giá')] }); await sleep(450);
  const c2 = [...w2.document.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer')];
  check(`${pname}: đ keyword matches Đ upper + NFD`, hid(c2[0]) && hid(c2[1]), c2.map(hid).join());
  check(`${pname}: đ keyword matches non-accent "Danh gia" (fold)`, hid(c2[2]), c2.map(hid).join());
  check(`${pname}: unrelated stays (đ)`, !hid(c2[3]));
  // show-only with VI keyword
  const w3 = run(mk(mkcard('s1', nfd('Học Lập Trình Kotlin')) + mkcard('s2', nfc('Nấu ăn')) ), { showKeywords: [nfc('lập trình')] }); await sleep(450);
  const c3 = [...w3.document.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer')];
  check(`${pname}: show-only VI (NFD title, NFC kw) keeps match, hides rest`, !hid(c3[0]) && hid(c3[1]), c3.map(hid).join());
}
console.log('vi-keywords tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
