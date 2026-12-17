// A lockup's byline row can put the channel name in a link while the row's metadata-text span holds the live
// viewer count. search-mixcards-desktop: the Mix card "lofi house radio" shows <a href="/channel/UCSJ4...">Lofi Girl</a>
// and then <span class="...MetadataText">498 watching</span>. The app read the span, STATS_CH dropped it as a stat
// line, and the card ended up with NO channel: hiding the channel "Lofi Girl" (or a keyword in that name) left the
// card visible. Real-cards seeds 1..6, 2026-12-17: "MISS not hidden" on that card.
//
// Also pinned here so a later change cannot swing back: a stat line ("498 watching") and a kind label ("Playlist",
// which is what a playlist lockup's byline link to /@3blue1brown reads) are not channel names.
//
// Usage: NODE_PATH=<jsdom> node tools/mixcard-channel-test.js      (INJ=<path> to test another injection.js)
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors);
const FX = path.join(root, 'tests/dom-regression/fixtures');
const wait = ms => new Promise(r => setTimeout(r, ms));
const fold = s => String(s || '').normalize('NFKD').replace(/\p{M}+/gu, '').normalize('NFC').toLowerCase().replace(/\s+/g, ' ').trim();

function cards(fixture, titleRe) {
  let h = fs.readFileSync(path.join(FX, fixture)); if (fixture.endsWith('.gz')) h = zlib.gunzipSync(h);
  const d = new JSDOM(h.toString('utf8')).window.document;
  const out = [];
  for (const el of d.querySelectorAll('yt-lockup-view-model, ytd-video-renderer, ytm-video-with-context-renderer')) {
    if (el.parentElement && el.parentElement.closest('yt-lockup-view-model, ytd-video-renderer')) continue;
    const t = el.querySelector('h3'); if (!t) continue;
    const title = (t.textContent || '').trim();
    if (!titleRe.test(title)) continue;
    out.push(el.outerHTML);
  }
  return out;
}

const MIX = cards('search-mixcards-desktop.html.gz', /^lofi house radio 🌅/i)[0];
const PL = cards('dom-lockup-3b1b-playlists.html.gz', /^Explainers$/i)[0];
if (!MIX || !PL) { console.log('FAIL mixcard-channel-test: fixture cards not found'); process.exit(1) }

async function run(cfg, htmls) {
  const errs = [], vc = new VirtualConsole();
  vc.on('jsdomError', e => errs.push(String(e.message || e).split('\n')[0]));
  const dom = new JSDOM('<!doctype html><body><div id="hostA"></div><div id="hostB"></div></body>',
    { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: vc });
  const w = dom.window, d = w.document, A = d.getElementById('hostA');
  const els = htmls.map(h => { const t = d.createElement('div'); t.innerHTML = h; const el = t.firstElementChild; A.appendChild(el); return el });
  try { w.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify(cfg))) } catch (e) { errs.push('eval ' + e.message) }
  await wait(120);
  const hid = els.map(el => el.classList.contains('ytf-keyword-hidden'));
  w.close(); return { hid, errs };
}

const fail = [];
const check = (cond, what) => { if (!cond) fail.push(what) };
(async () => {
  // 1. the byline link names the channel: hiding it hides the Mix card
  let r = await run({ keywords: [], hideChannels: ['lofi girl'], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: false }, [MIX, PL]);
  check(r.errs.length === 0, 'page error with hideChannels [lofi girl]: ' + (r.errs[0] || ''));
  check(r.hid[0] === true, 'Mix card not hidden by hideChannels ["lofi girl"] (its byline link reads "Lofi Girl")');
  check(r.hid[1] === false, 'playlist card hidden by hideChannels ["lofi girl"] (its byline link is /@3blue1brown)');

  // 2. a keyword on the channel name reaches the Mix card
  r = await run({ keywords: ['lofi girl'], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: false }, [MIX, PL]);
  check(r.errs.length === 0, 'page error with keywords [lofi girl]: ' + (r.errs[0] || ''));
  check(r.hid[0] === true, 'Mix card not hidden by keyword "lofi girl"');

  // 3. a stat line is not a channel name: keyword "watching" leaves the card alone
  r = await run({ keywords: ['watching'], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: false }, [MIX, PL]);
  check(r.errs.length === 0, 'page error with keywords [watching]: ' + (r.errs[0] || ''));
  check(r.hid[0] === false, 'Mix card hidden by keyword "watching" (that is the viewer count, not the channel)');

  // 4. a kind label is not a channel name: hideChannels ["playlist"] leaves the playlist lockup alone
  r = await run({ keywords: [], hideChannels: ['playlist'], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: false }, [PL, MIX]);
  check(r.errs.length === 0, 'page error with hideChannels [playlist]: ' + (r.errs[0] || ''));
  check(r.hid[0] === false, 'playlist lockup hidden by hideChannels ["playlist"] (the byline reads "Playlist", which is a label)');

  // 5. the plain hidePlaylist switch still hides that lockup
  r = await run({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: true }, [PL]);
  check(r.hid[0] === true, 'playlist lockup not hidden by hidePlaylist');

  if (fail.length) { console.log('FAIL mixcard-channel-test:\n  ' + fail.join('\n  ')); process.exit(1) }
  console.log('PASS mixcard-channel-test (5 cases)');
})();
