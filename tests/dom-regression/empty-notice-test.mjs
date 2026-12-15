// lane/watch-live: a fully blocked page stays blank. the owner decided on 2026-12-13 that when everything is blocked the app
// inserts no text of its own ("chặn hết thì để trắng, không chèn chữ nào do app tạo"), so this file used to demand a
// "Results hidden" notice on Search and now pins the opposite: no notice, no app-inserted element, nothing of YouTube's
// own UI hidden by mistake. Search, Home feed and Watch related all behave the same way now.
// Run: node empty-notice-test.mjs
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
const search = (q, body, extra = '') => new JSDOM(`<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>${body}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>`, { url: 'https://m.youtube.com/results?search_query=' + encodeURIComponent(q) + extra, runScripts: 'outside-only', pretendToBeVisual: true });
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const notice = d => d.getElementById('ytf-blocked-notice');
/* Any element the app would have inserted to speak: an id ending in "notice", or one of the texts the old notices used. */
const appNotice = d => !!d.querySelector('[id^="ytf-"][id$="notice"]') || /Results hidden|Kết quả đã bị ẩn|Hidden by YTFocus filter|Đã ẩn bởi bộ lọc YTFocus/.test(d.body.textContent);
/* Cards the user can still see: not hidden by the filter (the class sits on the card or on a wrapper). */
const visible = d => [...d.querySelectorAll('ytm-video-with-context-renderer, ytm-rich-item-renderer, ytm-compact-video-renderer, ytm-playlist-video-renderer')].filter(e => !e.closest('.ytf-keyword-hidden')).length;
{
  const w = run(search('lofi', vid('a', 'Prank 1') + vid('b', 'Prank 2')), { keywords: ['prank'] }); await sleep(700);
  check('N1 all results filtered -> no notice, nothing visible', !notice(w.document) && !appNotice(w.document) && visible(w.document) === 0);
  check('N2 no "Results hidden" text and the search chrome is untouched', !/Results hidden/.test(w.document.body.textContent) && !!w.document.querySelector('ytm-section-list-renderer'), w.document.body.textContent.slice(0, 80));
}
{
  const w = run(search('lofi', vid('a', 'Prank 1') + vid('b', 'Piano')), { keywords: ['prank'] }); await sleep(700);
  check('N3 some result visible -> no notice', !notice(w.document) && !appNotice(w.document) && visible(w.document) === 1);
}
{
  const w = run(search('prank videos', vid('a', 'Funny clip') + vid('b', 'Piano')), { keywords: ['prank'] }); await sleep(700);
  check('N4 blocked query -> no notice either', !notice(w.document) && !appNotice(w.document));
}
{
  const w = run(search('lofi', vid('a', 'Prank 1'), '&hl=vi'), { keywords: ['prank'] }); await sleep(700);
  check('N5 hl=vi -> no Vietnamese notice text', !notice(w.document) && !/Kết quả đã bị ẩn/.test(w.document.body.textContent), w.document.body.textContent.slice(0, 80));
}
{
  const w = run(search('lofi', ''), { keywords: ['prank'] }); await sleep(700);
  check('N6 no cards at all (YouTube empty) -> no notice from us', !notice(w.document) && !appNotice(w.document));
  const w2 = run(search('lofi', vid('a', 'Prank 1')), { keywords: [] }); await sleep(700);
  check('N7 no keywords -> no notice', !notice(w2.document) && visible(w2.document) === 1);
}
{
  // late-loaded results: first load visible, then continuation adds only blocked ones -> still a visible one remains -> no notice
  const w = run(search('lofi', vid('a', 'Piano')), { keywords: ['prank'] }); await sleep(500);
  w.document.querySelector('ytm-item-section-renderer').insertAdjacentHTML('beforeend', vid('c', 'Prank 3')); await sleep(700);
  check('N8 continuation with blocked card keeps visible card, no notice', !notice(w.document) && visible(w.document) === 1);
}
// Home feed and Watch related: every card filtered -> the page shows nothing and no notice appears (same rule as Search now).
{
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-watch><ytm-single-column-watch-next-results-renderer><ytm-item-section-renderer section-identifier="related-items"><lazy-list>${vid('a', 'Prank 1')}${vid('b', 'Prank 2')}</lazy-list></ytm-item-section-renderer></ytm-single-column-watch-next-results-renderer></ytm-watch></ytm-app></body></html>`, { url: 'https://m.youtube.com/watch?v=x', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = run(dom, { keywords: ['prank'] }); await sleep(700);
  const cs = [...w.document.querySelectorAll('ytm-video-with-context-renderer')];
  check('G1 watch related: all filtered, cards hidden', cs.length === 2 && cs.every(c => c.classList.contains('ytf-keyword-hidden')));
  check('G2 watch related: no empty-state notice and no app element inserted', !notice(w.document) && !appNotice(w.document) && visible(w.document) === 0);
}
{
  const card = (id, t) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-rich-item-renderer>`;
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="home"><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>${card('a', 'Prank 1')}${card('b', 'Prank 2')}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = run(dom, { keywords: ['prank'] }); await sleep(700);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('G3 home feed: all filtered, cards hidden', cs.length === 2 && cs.every(c => c.classList.contains('ytf-keyword-hidden')));
  check('G4 home feed: no empty-state notice and no app element inserted', !notice(w.document) && !appNotice(w.document) && visible(w.document) === 0);
}
console.log('empty-notice tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
