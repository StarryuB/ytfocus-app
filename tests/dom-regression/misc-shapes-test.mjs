// lane/watch-live: Shorts shelf, Search results, Playlist/Mix cards, regex-special keywords (c++, (live), a|b, [x], .*, \, ^$?).
// Run: node misc-test.mjs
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
const shelf = '<ytm-reel-shelf-renderer><h2>Shorts</h2><ytm-shorts-lockup-view-model><a href="/shorts/s1"><span>short one</span></a></ytm-shorts-lockup-view-model></ytm-reel-shelf-renderer>';
const playlistCard = (t) => `<ytm-compact-playlist-renderer><a href="/playlist?list=PL1"><h3 class="media-item-headline">${t}</h3></a></ytm-compact-playlist-renderer>`;
const radioCard = (t) => `<ytm-radio-renderer><a href="/watch?v=r1&list=RDr1"><h3 class="media-item-headline">${t}</h3></a></ytm-radio-renderer>`;
function page(url, body) {
  return new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>${body}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>`, { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hid = el => !!el && el.classList.contains('ytf-keyword-hidden');
const gone = (w, el) => hid(el) || w.getComputedStyle(el).display === 'none';
const SEARCH = 'https://m.youtube.com/results?search_query=x';
// --- Search results
{
  const w = run(page(SEARCH, vid('a', 'Prank gone wrong') + shelf + vid('b', 'Calm piano') + playlistCard('Best prank playlist') + radioCard('Mix - prank songs')), { keywords: ['prank'], hideShorts: true, hideMixes: true }); await sleep(500);
  const d = w.document;
  const v = [...d.querySelectorAll('ytm-video-with-context-renderer')];
  check('S1 search: keyword video hidden', hid(v[0]));
  check('S2 search: other video stays', !hid(v[1]));
  check('S3 search: Shorts shelf hidden (hideShorts)', gone(w, d.querySelector('ytm-reel-shelf-renderer')));
  check('S4 search: keyword playlist card hidden', gone(w, d.querySelector('ytm-compact-playlist-renderer')));
  check('S5 search: Mix card hidden (hideMixes or keyword)', gone(w, d.querySelector('ytm-radio-renderer')));
}
{
  const w = run(page(SEARCH, vid('a', 'Calm piano') + playlistCard('Piano playlist') + radioCard('Mix - piano')), { keywords: ['prank'], hideShorts: false, hideMixes: false }); await sleep(500);
  const d = w.document;
  check('S6 no keyword match: playlist card stays', !gone(w, d.querySelector('ytm-compact-playlist-renderer')));
  check('S7 hideMixes off: Mix card stays', !gone(w, d.querySelector('ytm-radio-renderer')));
}
// --- Shorts shelf on Home
{
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-browse><ytm-rich-grid-renderer><ytm-rich-section-renderer>${shelf}</ytm-rich-section-renderer><ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=n1"><h3 class="media-item-headline">Normal</h3></a></ytm-media-item></ytm-rich-item-renderer></ytm-rich-grid-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = run(dom, { hideShorts: true }); await sleep(500);
  const d = w.document;
  check('H1 home: Shorts shelf hidden', gone(w, d.querySelector('ytm-reel-shelf-renderer')));
  check('H2 home: normal card stays', !hid(d.querySelector('ytm-rich-item-renderer')));
}
// --- regex specials: must match literally, never throw, never hide everything
const SPECIAL = [
  ['c++', 'Learn C++ in 1 hour', 'Learn C in 1 hour'],
  ['(live)', 'Concert (LIVE) 2026', 'Concert live 2026'],
  ['a|b', 'what is a|b here', 'only a here'],
  ['[x]', 'Episode [X] final', 'Episode x final'],
  ['.*', 'regex .* guide', 'plain guide'],
  ['a\\b', 'path a\\b dir', 'path ab dir'],
  ['$?^', 'cost $?^ weird', 'cost weird'],
  ['^cost', 'cost ok', 'the cost ok'] /* ^ prefix = starts-with by design */,
  ['\\d+', 'use \\d+ here', 'number 123 here'],
];
for (const [kw, hitT, missT] of SPECIAL) {
  let err = null; let w;
  try { w = run(page(SEARCH, vid('h', hitT) + vid('m', missT)), { keywords: [kw] }); await sleep(450); } catch (e) { err = e; }
  if (err) { check(`R "${kw}": no throw`, false, String(err)); continue; }
  const v = [...w.document.querySelectorAll('ytm-video-with-context-renderer')];
  check(`R "${kw}": literal match hidden`, hid(v[0]));
  check(`R "${kw}": non-literal stays (no regex interpretation)`, !hid(v[1]), 'hidden miss title=' + missT);
}
console.log('misc tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
