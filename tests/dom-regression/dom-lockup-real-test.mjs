// lane/dom-lockup-real: hidePlaylist / hideMixes on the DESKTOP lockup cards, injection.js REAL in jsdom.
// Real DOM (anonymous desktop capture, rig 2026-12-08): fixtures/dom-lockup-3b1b-playlists.html.gz = 26 yt-lockup-view-model from /@3blue1brown/playlists (22 PLAYLIST + 4 COURSE, every href is /watch?v=..&list=PL.., none is /playlist?list=),
// fixtures/dom-lockup-search-playlist.html.gz = 5 from a playlist search (all COURSE). What marks them: the host div class content-id-PL... and a yt-collection-thumbnail-view-model child.
// CONSTRUCTED (weak, no capture): a plain video lockup in a playlist context (href /watch?v=ID&list=RD..., content-id-<11 chars>, no collection thumbnail) and a Mix lockup (content-id-RD<more than 11 chars>, collection thumbnail).
// Mobile: <ytm-compact-playlist-renderer> (real mobile tag per the rig) is tested with hand-made wrappers. Run: node dom-lockup-real-test.mjs
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const fx = n => zlib.gunzipSync(readFileSync(HERE + 'fixtures/' + n)).toString();
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n); };
async function run(body, url, cfg) {
  const dom = new JSDOM(`<!doctype html><html><head></head><body>${body}</body></html>`, { url, runScripts: 'outside-only' });
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(500); return dom.window.document;
}
const hidden = d => [...d.querySelectorAll('yt-lockup-view-model')].filter(e => e.classList.contains('ytf-keyword-hidden')).length;
const lock = (id, href, extra) => `<yt-lockup-view-model class="ytd-item-section-renderer lockup ytLockupViewModelWrapper"><div class="ytLockupViewModelHost ytLockupViewModelHorizontal content-id-${id}"><a href="${href}" class="ytLockupViewModelContentImage">${extra}</a><div class="ytLockupViewModelMetadata"><h3><a href="${href}">title ${id}</a></h3></div></div></yt-lockup-view-model>`;
const COLL = '<yt-collection-thumbnail-view-model class="ytCollectionThumbnailViewModelHost"><yt-thumbnail-view-model></yt-thumbnail-view-model></yt-collection-thumbnail-view-model>';
const THUMB = '<yt-thumbnail-view-model class="ytThumbnailViewModelHost"></yt-thumbnail-view-model>';

const g = fx('dom-lockup-3b1b-playlists.html.gz'), s = fx('dom-lockup-search-playlist.html.gz');
const nG = (g.match(/<yt-lockup-view-model/g) || []).length, nS = (s.match(/<yt-lockup-view-model/g) || []).length;
check(`real 3b1b playlists fixture has 26 lockups (${nG})`, nG === 26); check(`real search fixture has 5 lockups (${nS})`, nS === 5);
let d = await run(`<ytd-app><ytd-grid-renderer>${g}</ytd-grid-renderer></ytd-app>`, 'https://www.youtube.com/@3blue1brown/playlists', { hidePlaylist: true });
check(`REAL 3b1b playlists, hidePlaylist on: hidden ${hidden(d)} of 26`, hidden(d) === 26);
d = await run(`<ytd-app><ytd-grid-renderer>${g}</ytd-grid-renderer></ytd-app>`, 'https://www.youtube.com/@3blue1brown/playlists', { hidePlaylist: false });
check(`REAL 3b1b playlists, hidePlaylist off: hidden ${hidden(d)} of 26`, hidden(d) === 0);
d = await run(`<ytd-app><ytd-item-section-renderer>${s}</ytd-item-section-renderer></ytd-app>`, 'https://www.youtube.com/results?search_query=3blue1brown+playlist&sp=EgIQAw%253D%253D', { hidePlaylist: true });
check(`REAL search playlists, hidePlaylist on: hidden ${hidden(d)} of 5`, hidden(d) === 5);
d = await run(`<ytd-app><ytd-grid-renderer>${g}</ytd-grid-renderer></ytd-app>`, 'https://www.youtube.com/feed/playlists', { hidePlaylist: true });
check(`REAL cards on the library path /feed/playlists keep (own content): hidden ${hidden(d)}`, hidden(d) === 0);
// constructed: videos and mixes next to playlists
const vid = lock('dQw4w9WgXcQ', '/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ', THUMB), vid2 = lock('RDabcdefgh1', '/watch?v=RDabcdefgh1', THUMB), mix = lock('RDdQw4w9WgXcQ', '/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ', COLL);
const first = (g.match(/<yt-lockup-view-model[\s\S]*?<\/yt-lockup-view-model>/) || [''])[0];
const mixed = `<ytd-app><ytd-item-section-renderer>${vid}${vid2}${mix}${first}</ytd-item-section-renderer></ytd-app>`;
const ids = d => [...d.querySelectorAll('yt-lockup-view-model')].map(e => e.classList.contains('ytf-keyword-hidden'));
d = await run(mixed, 'https://www.youtube.com/watch?v=abc', { hidePlaylist: true });
let h = ids(d); check(`CONSTRUCTED hidePlaylist only: [video(list=RD), video id starting RD, mix (not asserted), real playlist] hidden = ${h}`, h[0]===false && h[1]===false && h[3]===true);
// hideMixes on a Mix LOCKUP: no real DOM capture of one, so no selector is invented; the constructed mix card is not asserted here. The /watch?v&list=RD form is pinned KEPT by design in playlist-cards-test.mjs (not an open gap).
d = await run(mixed, 'https://www.youtube.com/watch?v=abc', {});
h = ids(d); check(`CONSTRUCTED neither: hidden = ${h}`, JSON.stringify(h) === '[false,false,false,false]');
// an 11-char video id that merely starts with PL is not a playlist
d = await run(`<ytd-app><ytd-item-section-renderer>${lock('PLabcdefghi','/watch?v=PLabcdefghi',THUMB)}</ytd-item-section-renderer></ytd-app>`, 'https://www.youtube.com/results?search_query=x', { hidePlaylist: true });
check('CONSTRUCTED video whose 11-char id starts with PL stays', hidden(d) === 0);
// mobile tag
const mp = '<ytm-compact-playlist-renderer id="p"><a href="/playlist?list=PLx"><h3 class="media-item-headline">list</h3></a></ytm-compact-playlist-renderer>';
const mv = '<ytm-compact-video-renderer id="v"><a href="/watch?v=abc"><h3 class="media-item-headline">vid</h3></a></ytm-compact-video-renderer>';
const mw = '<ytm-rich-item-renderer id="w"><ytm-compact-playlist-renderer><a href="/playlist?list=PLy"><h3 class="media-item-headline">l2</h3></a></ytm-compact-playlist-renderer></ytm-rich-item-renderer>';
const mb = `<ytm-app><ytm-rich-grid-renderer>${mp}${mv}${mw}</ytm-rich-grid-renderer></ytm-app>`;
const cls = (d, id) => d.getElementById(id).classList.contains('ytf-keyword-hidden');
d = await run(mb, 'https://m.youtube.com/results?search_query=x', { hidePlaylist: true });
check('MOBILE ytm-compact-playlist-renderer hidden, video stays, wrapper whose first item is a playlist hidden', cls(d, 'p') && !cls(d, 'v') && cls(d, 'w'));
d = await run(mb, 'https://m.youtube.com/results?search_query=x', { hidePlaylist: false });
check('MOBILE hidePlaylist off: nothing hidden', !cls(d, 'p') && !cls(d, 'v') && !cls(d, 'w'));
d = await run(mb, 'https://m.youtube.com/feed/library', { hidePlaylist: true });
check('MOBILE library path keeps its own playlists', !cls(d, 'p') && !cls(d, 'w'));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
