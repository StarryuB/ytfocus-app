// A "!" that is not followed by a word is a typographic exclamation mark, not the exclusion operator.
//
// The keyword box documents "space then !word" as an exclusion (docs/I18N-STRINGS.md, topic_syntax_hint), and warns
// that a glued "!" is plain text (kw_warn_glued_bang). Nothing covered a "!" with nothing word-like after it: parseKw
// read the "!" of a title's "!!" as an exclusion of the text "!", which then excluded the very card the keyword
// matched. 2026-12-17, corpus lane: real titles "The Vlog That You Guys Waited For !!", "Woodturning - It Was
// Supposed To Be A Lamp !!" and "Soft Glam Makeup Tutorial for BEGINNERS ‼️" (NFKC turns U+203C into "!!") were
// shown, not hidden, when their own title prefix was the keyword.
//
// Rule under test: an exclusion must hold at least one letter or digit. When it holds none, its "!" stays part of the
// keyword's text.
//
// Usage: NODE_PATH=<jsdom> node tools/kw-bang-literal-test.js      (INJ=<path> to test another injection.js)
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const SELO = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const sel = JSON.stringify(SELO), TSEL = SELO.title.join(',');
const CONT = SELO.containers.concat(['yt-lockup-view-model', 'ytd-video-renderer']).join(',');
const wait = ms => new Promise(r => setTimeout(r, ms));

const PAGES = {
  vlog: ['channel/channel-MisterSwishy-videos-8ec96ff5.html.gz', 'The Vlog That You Guys Waited For', 'https://m.youtube.com/@MisterSwishy/videos'],
  street: ['channel/channel-StreetFoodEveryday-f9p-videos-8805610f.html.gz', 'VIETNAM STREET FOOD COLLECTION', 'https://m.youtube.com/@StreetFoodEveryday/videos'],
  glam: ['search/search-results-a7daff1a.html.gz', 'Soft Glam Makeup Tutorial for BEGINNERS', 'https://m.youtube.com/results?search_query=x'],
  lamp: ['watch/watch-watch-bb1b6bce.html.gz', 'It Was Supposed To Be A Lamp', 'https://m.youtube.com/watch?v=bb1b6bce'],
};

function titleOf(f, prefix) {
  const h = zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-corpus/pages', f))).toString('utf8');
  const d = new JSDOM(h).window.document;
  for (const el of d.querySelectorAll(CONT)) {
    const t = el.querySelector(TSEL);
    if (t && (t.textContent || '').includes(prefix)) return (t.textContent || '').trim();
  }
  return null;
}

async function hidden(f, url, kw, prefix) {
  const h = zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-corpus/pages', f))).toString('utf8');
  const errs = [], vc = new VirtualConsole(); vc.on('jsdomError', e => errs.push(String(e.message || e).split('\n')[0]));
  const dom = new JSDOM(h, { url, runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: vc });
  const w = dom.window;
  try { w.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [kw], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: false }))) } catch (e) { errs.push('eval ' + e.message) }
  await wait(150);
  let card = null;
  for (const el of w.document.querySelectorAll(CONT)) { const t = el.querySelector(TSEL); if (t && t.textContent.includes(prefix)) { card = el; break } }
  const r = { hidden: card ? card.classList.contains('ytf-keyword-hidden') : null, err: errs[0] || null };
  w.close(); return r;
}

const fail = [];
const check = (cond, what) => { if (!cond) fail.push(what) };

(async () => {
  const t = {
    vlog: titleOf(...PAGES.vlog.slice(0, 2)),
    street: titleOf(...PAGES.street.slice(0, 2)),
    glam: titleOf(...PAGES.glam.slice(0, 2)),
    lamp: titleOf(...PAGES.lamp.slice(0, 2)),
  };
  if (!t.vlog || !t.street || !t.glam || !t.lamp) { console.log('FAIL kw-bang-literal-test: fixture card missing'); process.exit(1) }

  // --- the three cases that must hide (red before the rule) ---
  const mustHide = [
    ['vlog', t.vlog.slice(0, 60), 'a "!!" at the end of the keyword is text, not an exclusion'],
    ['lamp', t.lamp.slice(0, 60), 'a "!!" after a word is text, not an exclusion'],
    ['glam', t.glam.slice(0, 60), '"‼️" (NFKC -> "!!") is text, not an exclusion'],
  ];
  for (const [key, kw, why] of mustHide) {
    const [f, prefix, url] = PAGES[key];
    const r = await hidden(f, url, kw, prefix);
    check(!r.err, key + ': page error ' + r.err);
    check(r.hidden === true, key + ': card NOT hidden by its own title prefix ' + JSON.stringify(kw) + ' (' + why + ')');
  }

  // --- controls: the documented syntax must not move ---
  const c1 = await hidden(PAGES.vlog[0], PAGES.vlog[2], t.vlog.split(/\s+[!‼]/)[0] + ' !Waited', PAGES.vlog[1]);
  check(c1.hidden === false, 'control: " !Waited" no longer excludes (a word-like exclusion must still exclude)');
  const c2 = await hidden(PAGES.street[0], PAGES.street[2], 'VIETNAM STREET FOOD COLLECTION !33', PAGES.street[1]);
  check(c2.hidden === false, 'control: " !33" no longer excludes (an exclusion with digits must still exclude)');
  const c3 = await hidden(PAGES.lamp[0], PAGES.lamp[2], '=Woodturning', PAGES.lamp[1]);
  check(c3.hidden === true, 'control: "=Woodturning" no longer hides (whole-word mode must not be touched)');
  const c4 = await hidden(PAGES.lamp[0], PAGES.lamp[2], '=zqq', PAGES.lamp[1]);
  check(c4.hidden === false, 'control: "=zqq" hides a card it does not match');

  if (fail.length) { console.log('FAIL kw-bang-literal-test:\n  ' + fail.join('\n  ')); process.exit(1) }
  console.log('PASS kw-bang-literal-test (3 literal-bang cases, 4 syntax controls)');
})();
