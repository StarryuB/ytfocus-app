// CONSTRUCTED mobile lockup model (no real mobile playlist/Mix lockup capture exists): <ytm-lockup-view-model> inside <ytm-rich-item-renderer>, kind read from its FIRST link
// (path /playlist?list=PL.. = playlist, /playlist?list=RD.. = Mix), the only rule injection.js listKind has for the ytm tag. Tests the code's own model, not YouTube's markup. injection.js REAL in jsdom.
// Run: node dom-mobile-lockup-model-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const lock = (href, t, extra = '') => `<ytm-rich-item-renderer id="w"><ytm-lockup-view-model id="l"><a href="${href}"><h3 class="media-item-headline">${t}</h3></a>${extra}</ytm-lockup-view-model></ytm-rich-item-renderer>`;
const hid = (d, id) => { for (let e = d.getElementById(id); e; e = e.parentElement) if (e.classList && e.classList.contains('ytf-keyword-hidden')) return true; return false; };
async function run(card, cfg, path = '/feed/subscriptions') {
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app>${card}</ytm-app></body></html>`, { url: 'https://m.youtube.com' + path, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(350); return dom.window.document;
}
let pass = 0, fail = 0; const check = (n, c) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n); };
const PL = '/playlist?list=PLabcdefghijklm', MIX = '/playlist?list=RDabcdefghijk';
let d;
d = await run(lock(PL, 'Study list'), { hidePlaylist: true }); check('playlist lockup + hidePlaylist: card and wrapper hidden', hid(d, 'l') && d.getElementById('w').classList.contains('ytf-keyword-hidden'));
d = await run(lock(PL, 'Study list'), {}); check('playlist lockup, switches off: kept', !hid(d, 'l'));
d = await run(lock(PL, 'Study list'), { hideMixes: true }); check('playlist lockup + hideMixes only: kept', !hid(d, 'l'));
d = await run(lock(MIX, 'Mix - Chill'), { hideMixes: true }); check('Mix lockup + hideMixes: card and wrapper hidden', hid(d, 'l') && d.getElementById('w').classList.contains('ytf-keyword-hidden'));
d = await run(lock(MIX, 'Mix - Chill'), { hidePlaylist: true }); check('Mix lockup + hidePlaylist only: kept', !hid(d, 'l'));
d = await run(lock(PL, 'Study list'), { hidePlaylist: true }, '/feed/playlists'); check('playlist lockup on Library path /feed/playlists: kept (own content)', !hid(d, 'l'));
d = await run(lock(MIX, 'Mix - Chill'), { hideMixes: true }, '/feed/playlists'); check('Mix lockup on Library path: still hidden (JSON has no Library exemption for Mixes)', hid(d, 'l'));
d = await run(lock('/watch?v=dQw4w9WgXcQ&list=PLabcdefghijklm', 'A video in a playlist'), { hidePlaylist: true, hideMixes: true }); check('video lockup with watch?v&list=PL: kept', !hid(d, 'l'));
/* same markup as the Mix lockup pinned KEPT in playlist-cards-test.mjs (by-design: DOM cannot tell them apart, JSON removes the real Mix upstream) */
d = await run(lock('/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ', 'A video in a Mix'), { hidePlaylist: true, hideMixes: true }); check('video lockup with watch?v&list=RD: kept', !hid(d, 'l'));
d = await run(lock('/@chef', 'Chef', `<a href="${PL}">list</a>`), { hidePlaylist: true, hideMixes: true }); check('channel link first, playlist link later: kept', !hid(d, 'l'));
d = await run(lock(PL, 'Study prank list'), { keywords: ['prank'] }); check('keyword hides a playlist lockup by title when switches are off (JSON judges lockup titles)', hid(d, 'l'));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
