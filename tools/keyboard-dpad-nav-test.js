'use strict';
/* D-pad / hardware-keyboard navigation edges that keyboard-complete-test.js,
   esc-keyup-test.js and setup-focus-test.js do not pin.
   (1) Back-chain model: from every screen, Back reaches home (no cycle, no
   dead end): a keyboard user can always leave.
   (2) Initial focus: no screen grabs focus on first composition; every one of
   the 13 requestFocus sites fires only under a condition (returning from a
   child page, an Undo row opening, a retried error clearing, a wizard step
   changed from the keyboard, a language pick recreated, the Topics box and the
   Home keyword box that had the cursor before a restore asking for it once). A D-pad press picks
   the top control; a touch user never sees an unasked focus ring.
   (3) Back while the IME composes: the code has no Key.Back handling at all,
   so the key goes to the IME (close keyboard) or to BackHandler; the text
   boxes intercept only Tab and Escape.
   Source model; no hardware keyboard, D-pad or IME run. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
const ui = f => rd('app/src/main/java/com/ytfocus/app/ui/' + f);
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
T('model: the Back chain from every screen reaches home (topic -> topics -> home; cert -> home or status -> home)', () => {
  const nb = rd('app/src/main/java/com/ytfocus/app/NavBack.kt');
  assert.ok(/"topic" -> "topics"/.test(nb) && /"cert" -> if \(certFrom == "status"\) "status" else "home"/.test(nb) && /else -> "home"/.test(nb));
  const target = (s, certFrom) => s === 'topic' ? 'topics' : s === 'cert' ? (certFrom === 'status' ? 'status' : 'home') : 'home';
  for (const s of ['blocks', 'topics', 'topic', 'keywords', 'status', 'cert', 'settings']) {
    const seen = new Set(); let cur = s;
    while (cur !== 'home' && cur !== 'setup') { assert.ok(!seen.has(cur), 'cycle at ' + cur); seen.add(cur); cur = target(cur, 'status'); }
    assert.ok(cur === 'home', s + ' must reach home, reached ' + cur);
  }
});
T('every requestFocus site is one of the 11 known guarded sites and each fires only under a condition', () => {
  const sites = [];
  for (const f of ['TopicsUi.kt', 'HomeScreen.kt', 'SetupScreen.kt', 'SettingsScreen.kt', 'Page.kt', 'HexAtoms.kt', 'FocusRing.kt', 'CertScreen.kt']) {
    ui(f).split('\n').forEach((l, i) => { if (/requestFocus\(\)/.test(l) && !/^\s*(\/\/|\/\*|\*)/.test(l)) sites.push({ f, n: i + 1, l: l.trim() }); });
  }
  assert.strictEqual(sites.length, 13, 'requestFocus sites: ' + sites.length + ' (' + sites.map(s => s.f + ':' + s.n).join(', ') + ')');
  for (const s of sites) assert.ok(/if \(/.test(s.l) && s.l.indexOf('if (') < s.l.indexOf('requestFocus()'), s.f + ':' + s.n + ' requests focus without a guard on the same line');
});
T('no screen grabs focus on first composition: the two LaunchedEffect(Unit) focus sites are guarded (backTo, picked)', () => {
  const hs = ui('HomeScreen.kt');
  assert.ok(/LaunchedEffect\(Unit\) \{ if \(backTo != null\) runCatching \{ backFocus\.requestFocus\(\) \} \}/.test(hs));
  const st = ui('SettingsScreen.kt');
  assert.ok(/LaunchedEffect\(Unit\) \{ if \(picked\.isNotEmpty\(\)\) \{ runCatching \{ langFocus\.requestFocus\(\) \}; picked = "" \}/.test(st));
});
T('Back while the IME composes: no Key.Back handling anywhere (the IME or BackHandler takes the key)', () => {
  const all = ['TopicsUi.kt', 'HomeScreen.kt', 'SetupScreen.kt', 'SettingsScreen.kt', 'Page.kt', 'HexAtoms.kt', 'FocusRing.kt', 'CertScreen.kt'].map(ui).join('\n')
    + rd('app/src/main/java/com/ytfocus/app/MainActivity.kt');
  assert.ok(!/Key\.Back\b|KEYCODE_BACK/.test(all));
});
T('the text boxes intercept only Tab and Escape (never Back or Enter-as-back)', () => {
  const fr = ui('FocusRing.kt');
  const fk = fr.slice(fr.indexOf('fun Modifier.fieldKeys'), fr.indexOf('fun Modifier.fieldKeys') + 1600);
  const keys = [...fk.matchAll(/Key\.(\w+)/g)].map(m => m[1]).filter(k => k !== 'Escape' && k !== 'Tab');
  assert.deepStrictEqual(keys, [], 'fieldKeys touches ' + keys.join(','));
});
T('checks can fail', () => {
  const bad = 'LaunchedEffect(Unit) { runCatching { someFocus.requestFocus() } }';
  assert.ok(!(/if \(/.test(bad) && bad.indexOf('if (') < bad.indexOf('requestFocus()')), 'unguarded sample must fail the guard rule');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
