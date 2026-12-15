// lane/watch-live: a fully blocked Watch related / Home / Subscriptions page stays blank. the owner decided on 2026-12-13 that
// when everything is blocked the app inserts no text of its own, so the one-line "Hidden by YTFocus filter" notice this file
// used to demand is gone; the file now pins that no notice appears on any of those surfaces, that the cards are still hidden
// correctly, and that a page YouTube itself serves empty never gets an app element either.
// Run: node empty-notice2-test.mjs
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
const vid = (id, t) => `<ytm-video-with-context-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-video-with-context-renderer>`;
const rich = (id, t) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-rich-item-renderer>`;
const watch = (cards, lang = 'en') => new JSDOM(`<!doctype html><html lang="${lang}"><head></head><body><ytm-app><ytm-watch><ytm-single-column-watch-next-results-renderer><ytm-slim-video-metadata-section-renderer><h2>Cur</h2></ytm-slim-video-metadata-section-renderer><ytm-item-section-renderer section-identifier="related-items"><div class="related-items-spinner"></div><lazy-list>${cards}</lazy-list></ytm-item-section-renderer></ytm-single-column-watch-next-results-renderer></ytm-watch></ytm-app></body></html>`, { url: 'https://m.youtube.com/watch?v=x', runScripts: 'outside-only', pretendToBeVisual: true });
const home = (cards, lang = 'en') => new JSDOM(`<!doctype html><html lang="${lang}"><head></head><body><ytm-app><ytm-browse><ytm-rich-grid-renderer>${cards}</ytm-rich-grid-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
const subs = (cards) => new JSDOM(`<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-browse><ytm-section-list-renderer><ytm-item-section-renderer>${cards}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const note = d => d.getElementById('ytf-empty-notice');
/* Any element the app would have inserted to speak: an id ending in "notice", or one of the texts the old notices used. */
const appNotice = d => !!d.querySelector('[id^="ytf-"][id$="notice"]') || /Hidden by YTFocus filter|Đã ẩn bởi bộ lọc YTFocus|Results hidden|Kết quả đã bị ẩn/.test(d.body.textContent);
/* Cards the user can still see: not hidden by the filter (the class sits on the card or on a wrapper). */
const visible = d => [...d.querySelectorAll('ytm-video-with-context-renderer, ytm-rich-item-renderer, ytm-compact-video-renderer, ytm-playlist-video-renderer')].filter(e => !e.closest('.ytf-keyword-hidden')).length;
const K = { keywords: ['prank'] };
{ // E1/E2 watch: all cards filtered
  const w = run(watch(vid('a', 'Prank 1') + vid('b', 'Prank 2')), K); await sleep(1200);
  check('E2 watch: no notice before 3 s of emptiness', !note(w.document) && !appNotice(w.document));
  await sleep(2600);
  check('E1 watch: all related filtered -> still no notice after >=3 s, nothing visible', !note(w.document) && !appNotice(w.document) && visible(w.document) === 0);
  check('E1b the related section is YouTube\'s own container, left in place', !!w.document.querySelector('ytm-item-section-renderer[section-identifier="related-items"]'));
  w.document.querySelector('lazy-list').insertAdjacentHTML('beforeend', vid('c', 'Piano')); await sleep(900);
  check('E9 a visible card arrives later -> still no notice, card visible', !note(w.document) && visible(w.document) === 1);
}
{ // E3 hideRecommended ON
  const w = run(watch(vid('a', 'Prank 1')), Object.assign({ hideRecommended: true }, K)); await sleep(3800);
  check('E3 hideRecommended ON -> no notice (section hidden on purpose)', !note(w.document) && !appNotice(w.document));
}
{ // E4 data filter emptied lazy-list (show-only)
  const w = run(watch(''), { showKeywords: ['kotlin'] }); await sleep(3800);
  check('E4 related emptied by data filter (topic active) -> no notice', !note(w.document) && !appNotice(w.document));
  const w2 = run(watch(''), {}); await sleep(3800);
  check('E4b empty related but no filter configured -> no notice', !note(w2.document) && !appNotice(w2.document));
}
{ // E5 some visible
  const w = run(watch(vid('a', 'Prank 1') + vid('b', 'Piano')), K); await sleep(3800);
  check('E5 one visible card -> no notice', !note(w.document) && visible(w.document) === 1);
}
{ // E6 home
  const w = run(home(rich('a', 'Prank 1') + rich('b', 'Prank 2')), K); await sleep(3800);
  check('E6 home: all cards filtered -> no notice, nothing visible', !note(w.document) && !appNotice(w.document) && visible(w.document) === 0);
  const w2 = run(home(rich('a', 'Prank 1')), Object.assign({ hideHome: true }, K)); await sleep(3800);
  check('E6b home with hideHome ON -> no notice', !note(w2.document) && !appNotice(w2.document));
  const w3 = run(home(''), K); await sleep(3800);
  check('E10 home empty by YouTube itself (no cards) -> no notice', !note(w3.document) && !appNotice(w3.document));
}
{ // E7 subs
  const w = run(subs(vid('a', 'Prank 1')), K); await sleep(3800);
  check('E7 subscriptions: all filtered -> no notice, nothing visible', !note(w.document) && !appNotice(w.document) && visible(w.document) === 0);
}
{ // E8 VI
  const w = run(home(rich('a', 'Prank 1'), 'vi'), K); await sleep(3800);
  check('E8 vi page -> no "Đã ẩn bởi bộ lọc YTFocus" text', !note(w.document) && !/Đã ẩn bởi bộ lọc YTFocus/.test(w.document.body.textContent), w.document.body.textContent.slice(0, 80));
}
console.log('empty-notice2 tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
