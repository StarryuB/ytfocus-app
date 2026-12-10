// Search gap cards (lane/search-gap-cards). REAL: the 5 playlist(COURSE) lockups cut from fixtures/dom-lockup-search-playlist.html.gz
// (desktop playlist search). The results-page wrapper (ytd-search > ytd-two-column-search-results-renderer > ytd-section-list-renderer >
// ytd-item-section-renderer) is CONSTRUCTED. "People also watched": NO capture in repo has it (grep over all fixtures/wire/json-corpus/real3: only
// the synthetic-shelves.json.gz placeholder), so the shelf case is a SYNTHETIC shape (ytd-shelf-renderer, title invented) and marked so.
// Run: node search-gap-cards-test.mjs
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const fx = n => zlib.gunzipSync(readFileSync(HERE + 'fixtures/' + n)).toString();
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const S = (fx('dom-lockup-search-playlist.html.gz').match(/<yt-lockup-view-model[\s\S]*?<\/yt-lockup-view-model>/g) || []);
check('real fixture has 5 playlist lockups', S.length === 5, S.length);
const ttl = c => { const e = new JSDOM(c).window.document.querySelector('h3, [class*="Title"], a[title]'); return (e.textContent || '').trim(); };
const words = t => t.split(/\s+/).filter(x => x.length > 3 && /^[\p{L}\p{N}]+$/u.test(x));
const titles = S.map(ttl); console.log(' titles', JSON.stringify(titles));
const VID = '<yt-lockup-view-model><div class="ytLockupViewModelHost content-id-dQw4w9WgXcQ"><a href="/watch?v=dQw4w9WgXcQ"><yt-thumbnail-view-model></yt-thumbnail-view-model></a><h3>Cooking pasta</h3></div></yt-lockup-view-model>';
const wrap = inner => `<ytd-app><ytd-search><ytd-two-column-search-results-renderer><ytd-section-list-renderer><ytd-item-section-renderer id="isr">${inner}</ytd-item-section-renderer></ytd-section-list-renderer></ytd-two-column-search-results-renderer></ytd-search></ytd-app>`;
const cards = S.map((c, i) => `<div id="c${i}">${c}</div>`).join('') + `<div id="v">${VID}</div>`;
const IDS = [...S.map((_, i) => 'c' + i), 'v'];
async function go(html, cfg) {
  const dom = new JSDOM(`<!doctype html><html><head></head><body>${html}</body></html>`, { url: 'https://www.youtube.com/results?search_query=x&sp=EgIQAw%253D%253D', runScripts: 'outside-only', pretendToBeVisual: true });
  const d = dom.window.document; const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(600); return dom.window;
}
const hid = (w, id) => { const e = w.document.getElementById(id); return [e, ...e.querySelectorAll('*')].some(x => w.getComputedStyle(x).display === 'none'); };
const hidden = w => IDS.filter(i => hid(w, i));
const H = (a) => JSON.stringify(a);
let w = await go(wrap(cards), {});
check('P0 no filters: nothing hidden', H(hidden(w)) === '[]', H(hidden(w)));
w = await go(wrap(cards), { hidePlaylist: true });
check('P1 hidePlaylist hides all 5 real playlist cards, keeps video', H(hidden(w)) === H(['c0', 'c1', 'c2', 'c3', 'c4']), H(hidden(w)));
w = await go(wrap(cards), { keywords: ['stiffness'] }); check('P2 keyword from card4 real title hides only card4', H(hidden(w)) === H(['c4']), H(hidden(w)));
w = await go(wrap(cards), { keywords: ['programming'] }); check('P2b keyword programming (titles 0 and 2) hides c0,c2', H(hidden(w)) === H(['c0', 'c2']), H(hidden(w)));
w = await go(wrap(cards), { keywords: ['pasta'] });
check('P3 keyword pasta hides only the video, playlists stay', H(hidden(w)) === H(['v']), H(hidden(w)));
w = await go(wrap(cards), { keywords: ['zzznomatch'], hidePlaylist: false });
check('P4 no hit keeps all', H(hidden(w)) === '[]', H(hidden(w)));
// SYNTHETIC "People also watched" shelf (shape invented: ytd-shelf-renderer + title text) - no real capture exists
const shelf = (t) => `<ytd-shelf-renderer id="pw"><div id="dismissible"><div id="title-container"><h2><yt-formatted-string id="title">${t}</yt-formatted-string></h2></div><div id="contents"><div id="pv">${VID.replace('Cooking pasta', 'Piano jam')}</div></div></div></ytd-shelf-renderer>`;
w = await go(wrap(shelf('People also watched') + '<div id="v">' + VID + '</div>'), { keywords: ['piano'] });
check('S1 SYNTH shelf: keyword hit on inner card hides it', hid(w, 'pv') && !hid(w, 'v'));
w = await go(wrap(shelf('People also watched')), { keywords: ['watched'] });
check('S2 SYNTH shelf: keyword equal to the shelf TITLE does not hide it (design: KEYWORD-SURFACE-AUDIT, a shelf title is not a card)', !hid(w, 'pw'));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
