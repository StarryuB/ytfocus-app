// Desktop Home layout with REAL list lockups (cards cut from fixtures/dom-lockup-3b1b-playlists + dom-lockup-search-playlist: PLAYLIST and COURSE) next to video lockups,
// Shorts and a Mix lockup, under hideShorts / hidePlaylist / hideMixes / keyword. injection.js REAL in jsdom. The Home page layout itself is CONSTRUCTED (no signed-in capture).
// Video lockups and the Mix lockup are CONSTRUCTED (weak). Run: node dom-lockup-home-test.mjs
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const fx = n => zlib.gunzipSync(readFileSync(HERE + 'fixtures/' + n)).toString();
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const cards = h => h.match(/<yt-lockup-view-model[\s\S]*?<\/yt-lockup-view-model>/g) || [];
const g = cards(fx('dom-lockup-3b1b-playlists.html.gz')), s = cards(fx('dom-lockup-search-playlist.html.gz'));
const PL = g[0], PL2 = g[1], COURSE = s[0];
const title = c => (new JSDOM(c).window.document.querySelector('h3, [class*="Title"], a[title]') || {}).textContent;
const lock = (id, href, thumb, t) => `<yt-lockup-view-model class="lockup"><div class="ytLockupViewModelHost content-id-${id}"><a href="${href}">${thumb}</a><h3>${t}</h3></div></yt-lockup-view-model>`;
const THUMB = '<yt-thumbnail-view-model></yt-thumbnail-view-model>', COLL = '<yt-collection-thumbnail-view-model></yt-collection-thumbnail-view-model>';
const item = (id, inner) => `<ytd-rich-item-renderer id="${id}">${inner}</ytd-rich-item-renderer>`;
const html = `<ytd-app><ytd-rich-grid-renderer>${item('pl', PL)}${item('pl2', PL2)}${item('course', COURSE)}${item('v1', lock('dQw4w9WgXcQ', '/watch?v=dQw4w9WgXcQ', THUMB, 'Cooking pasta'))}${item('v2', lock('abcdefghijk', '/watch?v=abcdefghijk&list=RDabcdefghijk', THUMB, 'Piano jam'))}${item('mix', lock('RDdQw4w9WgXcQ', '/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ', COLL, 'Mix - Chill'))}${item('sh', '<ytd-reel-item-renderer><a href="/shorts/abc123"><h3>funny short</h3></a></ytd-reel-item-renderer>')}</ytd-rich-grid-renderer></ytd-app>`;
const IDS = ['pl', 'pl2', 'course', 'v1', 'v2', 'mix', 'sh'];
const kw = (title(PL) || 'zzz-no-title').trim().split(/\s+/).slice(0, 2).join(' ');
const T = [
  ['no filters', {}, []],
  ['hidePlaylist', { hidePlaylist: true }, ['pl', 'pl2', 'course']],
  ['hideMixes only (playlists stay)', { hideMixes: true }, ['mix']],
  ['hideShorts only', { hideShorts: true }, ['sh']],
  ['keyword "pasta"', { keywords: ['pasta'] }, ['v1']],
  ['keyword = real playlist title, playlist switch off (JSON judges lockup titles by keyword)', { keywords: [kw] }, ['pl']],
  ['everything', { hideShorts: true, hidePlaylist: true, hideMixes: true, keywords: ['pasta'] }, ['pl', 'pl2', 'course', 'v1', 'mix', 'sh']],
];
for (const [name, cfg, want] of T) {
  const dom = new JSDOM(`<!doctype html><html><head></head><body>${html}</body></html>`, { url: 'https://www.youtube.com/', runScripts: 'outside-only' });
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(500);
  const d = dom.window.document;
  const gone = id => [...d.getElementById(id).querySelectorAll('*')].concat([d.getElementById(id)]).some(e => e.classList.contains('ytf-keyword-hidden')) && d.getElementById(id).classList.contains('ytf-keyword-hidden');
  const got = IDS.filter(gone);
  check(name + ' -> hidden wrapper ids ' + JSON.stringify(want), JSON.stringify(got) === JSON.stringify(want), 'got ' + JSON.stringify(got));
}
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
