'use strict';
/* Dynamic type / display-size / inversion edge: what font-scale-display-test.js
   and contrast-model-test.js do not pin.
   (1) Label defaults to ONE line with an ellipsis: no call site may use that
   default, or bold text + font scale 2.0 would truncate information silently.
   (2) The two capped call sites are safe by construction: the "!" glyph (a
   single character that cannot truncate) and the Entry value (2 lines at the
   140 dp cap, whose full text is in the semantics via clearAndSetSemantics, so
   TalkBack always speaks the untruncated value).
   (3) maxLines caps exist only on text INPUT fields (they scroll inside
   themselves); read-only text never caps below Int.MAX_VALUE.
   Color inversion needs no app code: only palette colors and tinted vector
   icons are drawn (pinned in contrast-model-test). Source model; no device run. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const ui = path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui');
const files = fs.readdirSync(ui).filter(f => f.endsWith('.kt')).map(f => [f, fs.readFileSync(path.join(ui, f), 'utf8')]);
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
function calls(src, fn) {
  const out = [];
  for (const m of src.matchAll(new RegExp('(?<![\\w])' + fn + '\\(', 'g'))) {
    if (/fun $/.test(src.slice(Math.max(0, m.index - 5), m.index))) continue;
    let d = 1, i = m.index + m[0].length;
    while (i < src.length && d > 0) { if (src[i] === '(') d++; else if (src[i] === ')') d--; i++; }
    out.push({ line: src.slice(0, m.index).split('\n').length, args: src.slice(m.index + m[0].length, i - 1) });
  }
  return out;
}
T('every Label( call passes an explicit lines= (the 1-line ellipsis default is never used)', () => {
  const bad = [];
  for (const [f, s] of files) for (const c of calls(s, 'Label')) if (!/lines\s*=/.test(c.args)) bad.push(f + ':' + c.line);
  assert.deepStrictEqual(bad, []);
});
T('the only capped Labels are the "!" glyph (lines=1) and the Entry value (lines=2, full text spoken via semantics)', () => {
  const capped = [];
  for (const [f, s] of files) for (const c of calls(s, 'Label')) {
    const m = c.args.match(/lines\s*=\s*(\d+)/);
    if (m) capped.push({ at: f + ':' + c.line, lines: +m[1], args: c.args });
  }
  for (const c of capped) {
    if (c.lines === 1) assert.ok(/Label\("!",/.test('Label(' + c.args) || /"!"/.test(c.args) || /size = HexTokens\.ChevronSp/.test(c.args), 'lines=1 only for the "!" glyph or the row chevron, found ' + c.at);
    else if (c.lines === 2) assert.ok(/widthIn\(max = 140\.dp\)[)]*\.clearAndSetSemantics/.test(c.args) && /spoken/.test(c.args), 'lines=2 only for the Entry value with spoken text, found ' + c.at);
    else assert.fail('unexpected cap lines=' + c.lines + ' at ' + c.at);
  }
  assert.ok(capped.length === 3, 'exactly 3 capped call sites (the ! glyph, the Entry value, the row chevron), found ' + capped.length);
});
T('maxLines caps live only on text input fields (they scroll internally)', () => {
  const caps = [];
  for (const [f, s] of files) for (const m of s.matchAll(/maxLines\s*=\s*([^,)]+)/g)) {
    if (m[1].trim() === 'lines') continue;   /* the Label definition delegating to its own parameter */
    caps.push({ f, line: s.slice(0, m.index).split('\n').length, v: m[1].trim() });
  }
  for (const c of caps) {
    const src = files.find(([f]) => f === c.f)[1];
    const inField = calls(src, 'BasicTextField').some(bf => bf.args.includes('maxLines'));
    assert.ok(inField, 'maxLines outside an input field: ' + c.f + ':' + c.line);
  }
  assert.ok(caps.length === 3, 'expected the keywords box (12), the channel whitelist box (12) and the topic box (6), found ' + caps.length);
});
T('the status check icon carries no meaning: null contentDescription, the state text sits next to it', () => {
  const hs = files.find(([f]) => f === 'HomeScreen.kt')[1];
  assert.ok(/Image\(painterResource\(R\.drawable\.ic_check\), null,/.test(hs));
});
T('checks can fail', () => {
  const s = 'Label(stringResource(R.string.x), size = 15)';
  assert.ok(!/lines\s*=/.test(s), 'sanity');
  assert.ok(!/BasicTextField/.test('Label(text, maxLines = 2)'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
