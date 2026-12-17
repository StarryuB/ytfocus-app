// Oracle test for tools/dom-fuzz-real-cards.js: a metadata row's text is not always a channel NAME.
//
// On a Mix card the first byline row is the live viewer count ("498 watching"); on a playlist lockup it is the
// kind label ("playlist"). The app drops those before matching channels (injection.js STATS_CH), so a card whose
// only byline text is a stat line or a kind label has NO channel and cannot match a channel rule. The oracle used
// to take that text as the channel name, which made it claim three cards had to be hidden that the app (correctly)
// left visible: 2026-12-17, real-cards seeds 1..6, "MISS not hidden", fixtures search-mixcards-desktop (keyword
// "watching") and dom-lockup-3b1b-playlists (hideChannels ["playlist"]).
//
// Usage: NODE_PATH=<jsdom> node tools/real-cards-oracle-test.js      (REALCARDS=<path> to test another copy)
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const FUZZ = process.env.REALCARDS || path.join(__dirname, 'dom-fuzz-real-cards.js');
const src = fs.readFileSync(FUZZ, 'utf8');

const fail = [];
const ok = (cond, what) => { if (!cond) fail.push(what); };

/* ---- pull the oracle's channel-name rule out of the fuzz script ---- */
function grab(name) {
  const re = new RegExp('^(?:const|function|var|let) ' + name + '\\b[^\\n]*$', 'm');
  const m = re.exec(src);
  if (!m) return null;
  const line = m[0];
  if (/^function /.test(line)) {                       // multi-line function: take to the closing brace at column 0
    const i = src.indexOf(line), j = src.indexOf('\n}\n', i);
    if (j < 0) return null;
    return src.slice(i, j + 3);
  }
  return line;                                         // single-line const/var
}
const parts = [grab('fold'), grab('KIND_LABEL'), grab('COUNT_LINE'), grab('chanName')];
ok(parts.every(Boolean), 'oracle has no chanName()/KIND_LABEL/COUNT_LINE rule in ' + path.basename(FUZZ) +
   ' (the oracle still takes a stat line or a kind label as the channel name)');
if (fail.length) { console.log('FAIL real-cards-oracle-test: ' + fail.join('; ')); process.exit(1) }
const chanName = new Function(parts.join('\n') + '\nreturn chanName;')();

/* ---- 1. the rule itself ---- */
const table = [
  ['498 watching', ''], ['1.2M views', ''], ['1,2 Tr lượt xem', ''], ['Playlist', ''], ['mix', ''],
  ['3 hours ago', ''], ['12 videos', ''], ['2.5K', ''],
  ['lofi girl', 'lofi girl'], ['3Blue1Brown', '3blue1brown'], ['7clouds', '7clouds'], ['50 Cent', '50 cent'],
  ['Kurzgesagt – In a Nutshell', 'kurzgesagt – in a nutshell'], ['Playlist Music', 'playlist music'],
  ['498 watching lofi girl', '498 watching lofi girl'],
];
for (const [input, want] of table) {
  const got = chanName(input);
  ok(got === want, 'chanName(' + JSON.stringify(input) + ') = ' + JSON.stringify(got) + ', want ' + JSON.stringify(want));
}

/* ---- 2. the two real cards that produced the under-hide verdicts ---- */
const FX = path.join(root, 'tests/dom-regression/fixtures');
const SELO = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const inj = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const EXTRA_CH = (() => { const m = /var EXTRA_CHANNEL = (\[[^\]]*\]);/.exec(inj); return m ? new Function('return ' + m[1])() : [] })();
const CONT = SELO.containers.concat(['yt-lockup-view-model']).join(',');
const TSEL = SELO.title.join(','), CSEL = SELO.channel.concat(EXTRA_CH).join(',');
const fold = s => String(s || '').normalize('NFKD').replace(/\p{M}+/gu, '').normalize('NFC').toLowerCase().replace(/\s+/g, ' ').trim();

const cases = [
  // [fixture, title, plain byline text, channel the oracle should report, what the byline link reads]
  // a Mix card: the plain text is the viewer count, so the link names the channel
  ['search-mixcards-desktop.html.gz', /lofi house radio/i, '498 watching', 'lofi girl', 'lofi girl'],
  // a playlist lockup: the byline link points at /@3blue1brown but reads "Playlist", a label, so the card has no channel name
  ['dom-lockup-3b1b-playlists.html.gz', /^explainers$/i, 'playlist', '', 'playlist'],
];
for (const [f, titleRe, raw, wantChan, wantLink] of cases) {
  const p = path.join(FX, f);
  let h = fs.readFileSync(p); if (f.endsWith('.gz')) h = zlib.gunzipSync(h);
  const d = new JSDOM(h.toString('utf8')).window.document;
  let hit = null;
  for (const el of d.querySelectorAll(CONT)) {
    if (el.parentElement && el.parentElement.closest(CONT)) continue;
    const t = el.querySelector(TSEL); if (!t) continue;
    if (!titleRe.test((t.textContent || '').trim())) continue;
    const c = el.querySelector(CSEL);
    const row = c && c.closest ? c.closest('.ytContentMetadataViewModelMetadataRow') : null;
    const ba = row ? row.querySelector('a[href^="/channel/"],a[href^="/@"]') : null;
    const plain = fold(c ? c.textContent : ''), link = ba ? fold(ba.textContent) : '';
    hit = { raw: plain, link, chan: chanName(plain) || chanName(link) };
    break;
  }
  ok(hit, f + ': card ' + titleRe + ' not found');
  if (!hit) continue;
  ok(hit.raw === fold(raw), f + ': expected the byline row to read ' + JSON.stringify(raw) + ', read ' + JSON.stringify(hit.raw));
  ok(hit.chan === wantChan, f + ': oracle channel for ' + JSON.stringify(hit.raw) + ' is ' + JSON.stringify(hit.chan) + ', want ' + JSON.stringify(wantChan));
  ok(hit.link === wantLink, f + ': byline link reads ' + JSON.stringify(hit.link) + ', want ' + JSON.stringify(wantLink));
}

if (fail.length) { console.log('FAIL real-cards-oracle-test:\n  ' + fail.join('\n  ')); process.exit(1) }
console.log('PASS real-cards-oracle-test (' + table.length + ' rule rows, ' + cases.length + ' real cards)');
