// hideMixes flag matrix, real injection.js in jsdom. Desktop lockup (yt-lockup-view-model) kind comes from the host class content-id-<id>: PL+10..32 chars = playlist, RD+10..32 chars = Mix (LOCKUP_MIX_RE).
// NOTE: the desktop RD markup is CONSTRUCTED from the PL captures (dom-lockup-real-test); there is NO real capture of a desktop Mix card, so this pins the code's behaviour, not YouTube's markup.
// Matrix: hideMixes on/off x hidePlaylist on/off x card kind. Rule pinned: a card is hidden iff (RD list card && hideMixes) || (PL list card && hidePlaylist); never a plain video, a video inside a Mix/playlist, a video whose id merely starts with RD/PL, or a title that says "mix".
// RED = hideMixes OFF and an RD card hidden (or any video hidden). Run: node hidemixes-flag-matrix-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
const id11 = 'aBcDeFgHiJk', rd11 = 'RD' + 'abcdefghijk', rd10 = 'RD' + 'abcdefghij', rd32 = 'RD' + 'a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5', pl11 = 'PL' + 'abcdefghijk', rd9 = 'RD' + 'abcdefghi', pl9 = 'PL' + 'abcdefghi';
const dl = (key, id, href, title, wrap) => { const c = `<yt-lockup-view-model id="${key}"><div class="yt-lockup-view-model-wiz content-id-${id}"><a href="${href}"><span id="video-title">${title}</span></a></div></yt-lockup-view-model>`; return wrap ? `<ytd-rich-item-renderer id="w_${key}"><div>${c}</div></ytd-rich-item-renderer>` : c; };
// [domId, markup builder, kind]: kind 'mix' | 'pl' | 'video'
const DESK = [
  ['rd11', w => dl('rd11', rd11, `/watch?v=${id11}&list=${rd11}`, 'Mix - Some Song', w), 'mix'],
  ['rd10', w => dl('rd10', rd10, `/watch?v=${id11}&list=${rd10}`, 'Mix - Other', w), 'mix'],
  ['rd32', w => dl('rd32', rd32, `/watch?v=${id11}&list=${rd32}`, 'Mix - Long id', w), 'mix'],
  ['pl11', w => dl('pl11', pl11, `/watch?v=${id11}&list=${pl11}`, 'A playlist', w), 'pl'],
  ['vid', w => dl('vid', 'vidAAAAAAAA', '/watch?v=vidAAAAAAAA', 'Plain video', w), 'video'],
  ['vidInMix', w => dl('vidInMix', 'vidBBBBBBBB', '/watch?v=vidBBBBBBBB&list=RDvidBBBBBBBB', 'Video opened in a Mix', w), 'video'],
  ['vidInPl', w => dl('vidInPl', 'vidCCCCCCCC', '/watch?v=vidCCCCCCCC&list=PLvidCCCCCCCC', 'Video opened in a playlist', w), 'video'],
  ['titleMix', w => dl('titleMix', 'vidDDDDDDDD', '/watch?v=vidDDDDDDDD', 'My Mix 2024 - best mix ever (RD mix)', w), 'video'],
  ['idRD9', w => dl('idRD9', rd9, `/watch?v=${rd9}`, 'Video whose 11-char id starts with RD', w), 'video'],
  ['idPL9', w => dl('idPL9', pl9, `/watch?v=${pl9}`, 'Video whose 11-char id starts with PL', w), 'video'],
];
const MOB = [
  ['mrd', () => `<ytm-lockup-view-model id="mrd"><a href="/playlist?list=${rd11}">Mix</a></ytm-lockup-view-model>`, 'mix'],
  ['mpl', () => `<ytm-lockup-view-model id="mpl"><a href="/playlist?list=${pl11}">List</a></ytm-lockup-view-model>`, 'pl'],
  ['mvid', () => `<ytm-lockup-view-model id="mvid"><a href="/watch?v=${id11}">Plain video</a></ytm-lockup-view-model>`, 'video'],
  ['mvidMix', () => `<ytm-lockup-view-model id="mvidMix"><a href="/watch?v=${id11}&list=${rd11}">Video in a Mix</a></ytm-lockup-view-model>`, 'video'],
  ['mtitleMix', () => `<ytm-lockup-view-model id="mtitleMix"><a href="/watch?v=${id11}">Best Mix</a></ytm-lockup-view-model>`, 'video'],
];
async function page(url, cards, cfg) {
  const dom = new JSDOM(`<!doctype html><body><div id="feed">${cards}</div></body>`, { url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideMixes: false, hidePlaylist: false, hideShorts: false }, cfg))));
  await sleep(300); return dom.window;
}
const hid = (w, id) => w.document.getElementById(id).classList.contains('ytf-keyword-hidden');
for (const [ln, url, set] of [['desktop', 'https://www.youtube.com/feed/subscriptions', DESK], ['desktop-search', 'https://www.youtube.com/results?search_query=x', DESK], ['mobile', 'https://m.youtube.com/feed/subscriptions', MOB]]) {
  for (const hm of [false, true]) for (const hp of [false, true]) for (const wrap of ln === 'mobile' ? [false] : [false, true]) {
    const w = await page(url, set.map(([, b]) => b(wrap)).join(''), { hideMixes: hm, hidePlaylist: hp });
    for (const [id, , kind] of set) {
      const want = (kind === 'mix' && hm) || (kind === 'pl' && hp);
      const got = hid(w, id), gotWrap = wrap ? hid(w, 'w_' + id) : want;
      check(`${ln} hideMixes=${hm} hidePlaylist=${hp} wrapper=${wrap}: ${id} (${kind}) ${want ? 'hidden' : 'shown'}`, got === want && gotWrap === want, `got card=${got} wrapper=${wrap ? gotWrap : '-'}`);
    }
    w.close();
  }
}
/* library: a playlist card stays (own playlists); pin that a Mix is still hidden there when hideMixes is on (current code: only playlists are exempt) */
{ const w = await page('https://www.youtube.com/feed/library', set0(), { hideMixes: true, hidePlaylist: true });
  check('desktop /feed/library hideMixes+hidePlaylist: PL stays (own list), RD hidden (pins current code)', !hid(w, 'pl11') && hid(w, 'rd11') && !hid(w, 'vid'), JSON.stringify([hid(w, 'pl11'), hid(w, 'rd11'), hid(w, 'vid')])); w.close(); }
function set0() { return DESK.map(([, b]) => b(false)).join(''); }
/* flag flipped after the first scan is not supported (CFG is fixed per page load): not tested. */
console.log(`\nran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
