// False-positive audit on REAL captures. For each fixture: injection.js (real) in jsdom with (A) default-ish switches (hideShorts, hidePlaylist) and (B) A + broad keywords "a","the".
// Independent oracle: card = innermost filters.json container with a title (first non-empty TITLE selector; keywords are matched on title AND channel text, as cardBlocked does: first non-empty channel selector); kind by tag/link/class; plain keywords are CONTAINS (default mode), '=kw' is exact whole word; oracle: contains = normalized substring, exact = equals a whole word
// (lowercase, diacritics stripped, split on non letter/digit/mark). Expected hidden(A) = shorts + playlist kinds; expected hidden(B) = A or word match. Counts must be EXACT.
// On /watch the page itself is blocked when the PLAYING video matches a keyword (design, checkWatchPage), so watch fixtures use the keyword 'the' and must not be blocked.
// Run: node dom-negative-real-test.mjs  (prints per-fixture counts; FAIL lines list the first offenders)
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SEL = JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors;
const SELJ = JSON.stringify(SEL);
const rd = p => { const b = readFileSync(p); return p.endsWith('.gz') ? zlib.gunzipSync(b).toString() : b.toString(); };
const F = n => rd(HERE + 'fixtures/' + n), T = n => rd(HERE + '../../tools/fixtures/' + n);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const FIX = [
  ['home (anonymous)', F('home.html.gz'), 'https://m.youtube.com/'],
  ['subscriptions', F('subscriptions.html.gz'), 'https://m.youtube.com/feed/subscriptions'],
  ['m-search', F('m-search.html.gz'), 'https://m.youtube.com/results?search_query=x'],
  ['search desktop', F('search.html.gz'), 'https://www.youtube.com/results?search_query=x'],
  ['watch', F('watch.html.gz'), 'https://m.youtube.com/watch?v=abc'],
  ['watch playlist hydrated', F('watch-playlist-hydrated.html.gz'), 'https://m.youtube.com/watch?v=abc&list=PLabcdefghijklm'],
  ['watch mix desktop', T('watch-mix-desktop.html.gz'), 'https://www.youtube.com/watch?v=aqz-KE-bpKQ&list=RDaqz-KE-bpKQ'],
  ['watch mix mobile', T('watch-mix-mobile.html.gz'), 'https://m.youtube.com/watch?v=abc&list=RDabc'],
  ['channel', F('channel.html.gz'), 'https://m.youtube.com/@x'],
  ['channel videos', F('channel-videos.html.gz'), 'https://m.youtube.com/@x/videos'],
  ['channel videos real', F('channel-videos-real.html.gz'), 'https://m.youtube.com/@x/videos'],
  ['channel shorts', F('channel-shorts.html.gz'), 'https://m.youtube.com/@x/shorts'],
  ['dom-lockup 3b1b playlists', F('dom-lockup-3b1b-playlists.html.gz'), 'https://www.youtube.com/@3blue1brown/playlists'],
  ['dom-lockup search playlist', F('dom-lockup-search-playlist.html.gz'), 'https://www.youtube.com/results?search_query=x&sp=EgIQAw%253D%253D'],
];
const CONT = SEL.containers.join(','), TITLE = SEL.title, SHORTS_TAGS = SEL.shortsTags.map(t => t.toUpperCase());
let KWS = { contains: ['a', 'the'], exact: ['=a', '=the'] };
const WATCH_KWS = { contains: ['the'], exact: ['=the'] };
const ALL_KWS = KWS;
const contains = s => { const n = (s || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase(); return KWS.contains.some(k => n.includes(k)); };
const words = s => (s || '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(Boolean);
const chanOf = c => { for (const s of SEL.channel) { let e; try { e = c.querySelector(s); } catch (x) { continue; } const t = e && e.textContent.trim(); if (t) return t; } return ''; };
const titleOf = c => { for (const s of TITLE) { let e; try { e = c.querySelector(s); } catch (x) { continue; } const t = e && e.textContent.trim(); if (t) return t; } return ''; };
function cards(d) {
  const all = [...d.querySelectorAll(CONT)];
  return all.filter(c => titleOf(c) && !all.some(o => o !== c && c.contains(o) && titleOf(o))).map(c => {
    const first = c.querySelector('a[href]'), h = first ? first.getAttribute('href') || '' : '';
    let kind = 'video';
    if (SHORTS_TAGS.includes(c.tagName) || /^\/shorts\//.test(h)) kind = 'shorts';
    else if (/COMPACT-PLAYLIST-RENDERER$/.test(c.tagName) || c.querySelector('compact-playlist-renderer,ytm-compact-playlist-renderer,ytd-compact-playlist-renderer') || (c.tagName === 'YT-LOCKUP-VIEW-MODEL' && c.querySelector('[class*="content-id-PL"]'))) kind = 'playlist';
    return { c, kind, title: titleOf(c), chan: chanOf(c), tag: c.tagName.toLowerCase() };
  });
}
const hid = c => { for (let e = c; e; e = e.parentElement) if (e.classList && e.classList.contains('ytf-keyword-hidden')) return true; return false; };
let pass = 0, fail = 0, total = 0;
for (const [name, html, url] of FIX) {
  const isWatch = /\/watch\?/.test(url); KWS = isWatch ? WATCH_KWS : ALL_KWS;
  for (const [mode, cfg, om] of [['A defaults', { hideShorts: true, hidePlaylist: true }], ['B keywords a,the (contains)', { hideShorts: true, hidePlaylist: true, keywords: KWS.contains }, 'c'], ['C keywords =a,=the (exact words)', { hideShorts: true, hidePlaylist: true, keywords: KWS.exact }, 'w']]) {
    const dom = new JSDOM(html, { url, runScripts: 'outside-only' });
    dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
    await sleep(500);
    const cs = cards(dom.window.document); total += cs.length;
    const fp = [], miss = [];
    for (const k of cs) {
      const want = k.kind !== 'video' ? true : (!cfg.keywords ? false : om === 'c' ? contains(k.title + ' ' + k.chan) : words(k.title + ' ' + k.chan).some(w => (isWatch ? ['the'] : ['a', 'the']).includes(w)));
      const got = hid(k.c);
      if (got && !want) fp.push(k); else if (!got && want) miss.push(k);
    }
    const by = a => { const m = {}; a.forEach(k => m[k.kind + ':' + k.tag] = (m[k.kind + ':' + k.tag] || 0) + 1); return JSON.stringify(m); };
    const blocked = !/ytf-blocked/.test(html) && dom.window.document.documentElement.classList.contains('ytf-blocked'); /* fixture captured with ytf-blocked already in its html: not judged */
    const ok = !fp.length && !miss.length && !blocked; ok ? pass++ : fail++;
    console.log(ok ? ' PASS' : ' FAIL', name, '|', mode, '| cards', cs.length, 'videos', cs.filter(k => k.kind === 'video').length, '| hidden by mistake', fp.length, '| not hidden but should', miss.length, blocked ? '| WATCH PAGE BLOCKED' : '');
    if (fp.length) console.log('    FALSE POSITIVE', by(fp), fp.slice(0, 3).map(k => JSON.stringify(k.title.slice(0, 40) + ' | ' + k.chan.slice(0, 40))).join(' '));
    if (miss.length) console.log('    MISS', by(miss), miss.slice(0, 3).map(k => JSON.stringify(k.title.slice(0, 40) + ' | ' + k.chan.slice(0, 40))).join(' '));
  }
}
console.log(`ran ${pass + fail} cases (${total} card judgements): ${pass} pass, ${fail} fail`);
process.exit(fail || !pass ? 1 : 0);
