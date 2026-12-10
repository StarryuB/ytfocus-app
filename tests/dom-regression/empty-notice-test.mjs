// lane/watch-live: empty-state notice on Search results ("Results hidden" / "Kết quả đã bị ẩn") + where none exists (Home, Watch related).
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
{
  const w = run(search('lofi', vid('a', 'Prank 1') + vid('b', 'Prank 2')), { keywords: ['prank'] }); await sleep(700);
  const n = notice(w.document);
  check('N1 all results filtered -> notice shown', !!n);
  check('N2 notice text EN "Results hidden"', n && /Results hidden/.test(n.textContent) && /YTFocus keyword filter/.test(n.textContent), n && n.textContent);
}
{
  const w = run(search('lofi', vid('a', 'Prank 1') + vid('b', 'Piano')), { keywords: ['prank'] }); await sleep(700);
  check('N3 some result visible -> no notice', !notice(w.document));
}
{
  const w = run(search('prank videos', vid('a', 'Funny clip') + vid('b', 'Piano')), { keywords: ['prank'] }); await sleep(700);
  check('N4 blocked query -> notice even if titles clean', !!notice(w.document));
}
{
  const w = run(search('lofi', vid('a', 'Prank 1'), '&hl=vi'), { keywords: ['prank'] }); await sleep(700);
  const n = notice(w.document);
  check('N5 hl=vi -> Vietnamese notice', n && /Kết quả đã bị ẩn/.test(n.textContent) && /bộ lọc từ khóa YTFocus/.test(n.textContent), n && n.textContent);
}
{
  const w = run(search('lofi', ''), { keywords: ['prank'] }); await sleep(700);
  check('N6 no cards at all (YouTube empty) -> no notice from us', !notice(w.document));
  const w2 = run(search('lofi', vid('a', 'Prank 1')), { keywords: [] }); await sleep(700);
  check('N7 no keywords -> no notice', !notice(w2.document));
}
{
  // late-loaded results: first load visible, then continuation adds only blocked ones -> still a visible one remains -> no notice
  const w = run(search('lofi', vid('a', 'Piano')), { keywords: ['prank'] }); await sleep(500);
  w.document.querySelector('ytm-item-section-renderer').insertAdjacentHTML('beforeend', vid('c', 'Prank 3')); await sleep(700);
  check('N8 continuation with blocked card keeps visible card, no notice', !notice(w.document));
}
// BY DESIGN (pinned, asserts current behaviour): when every card on the Home feed or Watch related is filtered, the page shows nothing and no notice appears.
// That matches YouTube's own behaviour and Unhook's. An empty-state notice there would need new UI strings: a separate product decision for the user, not a test fix.
// Only Search has a notice (above).
{
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-watch><ytm-single-column-watch-next-results-renderer><ytm-item-section-renderer section-identifier="related-items"><lazy-list>${vid('a', 'Prank 1')}${vid('b', 'Prank 2')}</lazy-list></ytm-item-section-renderer></ytm-single-column-watch-next-results-renderer></ytm-watch></ytm-app></body></html>`, { url: 'https://m.youtube.com/watch?v=x', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = run(dom, { keywords: ['prank'] }); await sleep(700);
  const cs = [...w.document.querySelectorAll('ytm-video-with-context-renderer')];
  check('G1 watch related: all filtered, cards hidden', cs.length === 2 && cs.every(c => c.classList.contains('ytf-keyword-hidden')));
  check('G2 by design: watch related shows no empty-state notice (empty area)', !notice(w.document) && !w.document.querySelector('[id^="ytf-"][id$="notice"]'));
}
// Home-feed half, mirror of the watch one. SYNTHETIC page (no signed-in Home capture): ytm-browse home > ytm-rich-grid-renderer > ytm-rich-item-renderer > ytm-media-item, the layout synthetic-home.mjs uses.
{
  const card = (id, t) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-rich-item-renderer>`;
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="home"><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>${card('a', 'Prank 1')}${card('b', 'Prank 2')}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = run(dom, { keywords: ['prank'] }); await sleep(700);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('G3 home feed: all filtered, cards hidden', cs.length === 2 && cs.every(c => c.classList.contains('ytf-keyword-hidden')));
  check('G4 by design: home feed shows no empty-state notice (empty area)', !notice(w.document) && !w.document.querySelector('[id^="ytf-"][id$="notice"]'));
}
console.log('empty-notice tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
