// lane/empty-results-notice. The Kotlin layer cuts items out of ytInitialData, so the DOM can end with 0 cards and a DOM-only
// notice would never fire. Kotlin marks the document: top-level "ytfRemoved": n in ytInitialData (JsonFilter.processInitialDataChecked)
// and injection.js reads window.ytInitialData.ytfRemoved.
// the owner decided on 2026-12-13 that a fully blocked page stays blank — the app inserts no text of its own — so this file now pins
// the opposite of what it used to: with RM>0 and no card visible there is NO notice on Search, Home or Subscriptions, and the
// document is left as YouTube returned it. The checks that the notice is absent when a card is visible, when RM is 0, when
// ytfRemoved is missing, and after an SPA navigation are kept.
// Run: node empty-results-rm-test.mjs  (JSDOM_DIR=<dir holding node_modules/jsdom>, default /work/ytf-js/)
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url'; import { createRequire } from 'node:module';
const here = path.dirname(fileURLToPath(import.meta.url)); const root = path.join(here, '../..');
const { JSDOM } = createRequire(process.env.JSDOM_DIR || '/work/ytf-js/')('jsdom');
const js = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8'), css = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.css'), 'utf8');
const SELJ = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const vid = (id, t) => `<ytm-video-with-context-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-video-with-context-renderer>`;
const rich = (id, t) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a></ytm-media-item></ytm-rich-item-renderer>`;
const search = (body, url = 'https://m.youtube.com/results?search_query=lofi', lang = 'en') => new JSDOM(`<!doctype html><html lang="${lang}"><head></head><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>${body}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>`, { url, pretendToBeVisual: true, runScripts: 'outside-only' });
const home = body => new JSDOM(`<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-browse><ytm-rich-grid-renderer>${body}</ytm-rich-grid-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', pretendToBeVisual: true, runScripts: 'outside-only' });
const run = (dom, cfg, rm) => { const w = dom.window, d = w.document; const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  if (rm !== undefined) w.eval('window.ytInitialData = ' + JSON.stringify({ contents: {}, ytfRemoved: rm }));
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg)))); return w; };
/* No element the app would have inserted to speak, and none of the old notice texts anywhere in the page. */
const appNotice = d => !!d.querySelector('[id^="ytf-"][id$="notice"]') || /Results hidden|Kết quả đã bị ẩn|Hidden by YTFocus filter|Đã ẩn bởi bộ lọc YTFocus/.test(d.body.textContent);
const visible = d => [...d.querySelectorAll('ytm-video-with-context-renderer, ytm-rich-item-renderer, ytm-compact-video-renderer, ytm-playlist-video-renderer')].filter(e => !e.closest('.ytf-keyword-hidden')).length;
const SO = { showKeywords: ['zzqqxx'] };
{ const w = run(search(''), SO, 12); await sleep(3800);
  check('R1 search, 0 cards in DOM, Kotlin cut 12 (Show-only) -> no notice, nothing visible', !appNotice(w.document) && visible(w.document) === 0); }
{ const w = run(search(''), { keywords: ['prank'] }, 5); await sleep(3800); check('R2 same with a Hide keyword -> no notice', !appNotice(w.document) && visible(w.document) === 0); }
{ const w = run(search('', undefined, 'vi'), SO, 12); await sleep(3800); check('R3 Vietnamese page -> no "Kết quả đã bị ẩn" text', !appNotice(w.document) && !/Kết quả đã bị ẩn/.test(w.document.body.textContent), w.document.body.textContent.slice(0, 80)); }
{ const w = run(search(''), SO, 0); await sleep(3800); check('R4 RM = 0 (YouTube itself had no results) -> no notice', !appNotice(w.document)); }
{ const w = run(search('')); const w2 = w; await sleep(3800); check('R5 no ytfRemoved at all -> no notice', !appNotice(w2.document)); }
{ const w = run(search(vid('a', 'zzqqxx tutorial')), SO, 12); await sleep(3800); check('R6 a card is visible -> no notice, card stays visible', !appNotice(w.document) && visible(w.document) === 1); }
{ const dom = search(''); const w = run(dom, SO, 12); await sleep(600); w.history.pushState({}, '', '/results?search_query=other'); await sleep(3800);
  check('R7 SPA navigation to another search: the old document count is stale -> no notice', !appNotice(w.document)); }
{ const w = run(search(''), SO, 12); await sleep(1000); check('R8 not before 3 s of emptiness (page may still load)', !appNotice(w.document)); }
{ const w = run(search(''), SO, 12); await sleep(3800); const n = w.document.querySelectorAll('[id^="ytf-"][id$="notice"]').length; await sleep(1200);
  check('R9 never an app notice, and none appears later', n === 0 && w.document.querySelectorAll('[id^="ytf-"][id$="notice"]').length === 0); }
{ const w = run(home(''), SO, 9); await sleep(3800); check('R10 Home, 0 cards, Kotlin cut 9 -> no notice, nothing visible', !appNotice(w.document) && visible(w.document) === 0); }
{ const w = run(home(''), Object.assign({ hideHome: true }, SO), 9); await sleep(3800); check('R11 Home with hideHome ON -> no notice', !appNotice(w.document)); }
{ const w = run(home(rich('a', 'zzqqxx x')), SO, 9); await sleep(3800); check('R12 Home with a visible card -> no notice, card stays visible', !appNotice(w.document) && visible(w.document) === 1); }
console.log(`${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
