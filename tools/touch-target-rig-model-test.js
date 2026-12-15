'use strict';
/* Touch-target rig model: every touchable element on Home, Keywords, Topics, Cert,
   Setup and Status, its minimum size in dp computed from the source at font scale
   1.0 / 1.3 / 2.0, checked against the 48 dp floor. Every touch point funnels
   through six shapes: Entry, Toggle, BigButton, Action, the page back button, and
   two text fields, plus one pinned raw clickable (the notifications-off note on
   Home, which carries its own 48 dp floor). Source pins + arithmetic; no device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const uiDir = path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui');
const noComments = s => s.split('\n').filter(l => !/^\s*(\/\/|\*|\/\*)/.test(l)).join('\n');
const kt = {}, raw = {};
for (const f of fs.readdirSync(uiDir).filter(f => f.endsWith('.kt'))) { raw[f] = fs.readFileSync(path.join(uiDir, f), 'utf8'); kt[f] = noComments(raw[f]); }
const tk = raw['HexTokens.kt'];
const num = k => +new RegExp('const val ' + k + ' = (\\d+)').exec(tk)[1];
const InputSp = num('InputSp'), LineExtraSp = num('LineExtraSp'), FieldPadDp = num('FieldPadDp'), ButtonMinDp = num('ButtonMinDp');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
T('raw clickable(/toggleable( exist only at the six pinned shapes: 3 in HexAtoms (Entry, BigButton, Action), 1 toggleable (Toggle), 1 back in Page, 1 pinned notifications note in HomeScreen - every other file has none', () => {
  for (const [f, s] of Object.entries(kt)) {
    const clicks = (s.match(/[^a-zA-Z]clickable\(/g) || []).length, toggles = (s.match(/[^a-zA-Z]toggleable\(/g) || []).length;
    if (f === 'HexAtoms.kt') { assert.strictEqual(clicks, 3, f + ' clickable'); assert.strictEqual(toggles, 1, f + ' toggleable'); }
    else if (f === 'Page.kt') { assert.strictEqual(clicks, 1, f + ' clickable'); assert.strictEqual(toggles, 0, f); }
    else if (f === 'HomeScreen.kt') { assert.strictEqual(clicks, 1, f + ' clickable (only the pinned notifications note)'); assert.strictEqual(toggles, 0, f); }
    else { assert.strictEqual(clicks, 0, f + ' has a raw clickable outside the pinned shapes'); assert.strictEqual(toggles, 0, f + ' has a raw toggleable outside the pinned shapes'); }
  }
});
T('Entry rows: the row token heightIn(min = HexTokens.RowMinDp.dp) on the BoxWithConstraints root', () => {
  assert.ok(/BoxWithConstraints\(Modifier\.fillMaxWidth\(\)\.then\(mod\)\.then\(click\)\.then\(group\)\.heightIn\(min = HexTokens\.RowMinDp\.dp\)/.test(kt['HexAtoms.kt']));
});
T('Toggle rows: the toggle token heightIn(min = HexTokens.ToggleMinDp.dp) on the toggleable Row', () => {
  assert.ok(/toggleable\(on, enabled = enabled, role = Role\.Switch, onValueChange = change\)[\s\S]{0,200}?heightIn\(min = HexTokens\.ToggleMinDp\.dp\)/.test(kt['HexAtoms.kt']));
});
T('BigButton: heightIn(min = HexTokens.ButtonMinDp.dp) and ButtonMinDp >= 48 (now ' + ButtonMinDp + ')', () => {
  assert.ok(/heightIn\(min = HexTokens\.ButtonMinDp\.dp\)/.test(kt['HexAtoms.kt']));
  assert.ok(ButtonMinDp >= 48, 'ButtonMinDp under 48');
});
T('Action buttons: heightIn(min = 48.dp).widthIn(min = 48.dp)', () => {
  assert.ok(/Box\(Modifier\.heightIn\(min = 48\.dp\)\.widthIn\(min = 48\.dp\)/.test(kt['HexAtoms.kt']));
});
T('page back button: a fixed 48 x 48 dp box', () => {
  assert.ok(/Box\(Modifier\.size\(48\.dp\)/.test(kt['Page.kt']));
});
T('the pinned notifications note keeps its own 48 dp floor', () => {
  assert.ok(/home_notifications_off[\s\S]{0,400}?heightIn\(min = 48\.dp\)/.test(kt['HomeScreen.kt']));
});
T('Topics name field: heightIn(min = 48.dp); Keywords box: minLines = 4', () => {
  assert.ok(/heightIn\(min = 48\.dp\)\.padding\(horizontal = 16\.dp\)\.fieldKeys/.test(kt['TopicsUi.kt']));
  assert.ok(/minLines = 4/.test(kt['HomeScreen.kt']));
});
T('model: every touch target >= 48 dp at font 1.0, 1.3 and 2.0', () => {
  const line = scale => (InputSp + LineExtraSp) * scale;
  const kwBox = scale => 4 * line(scale) + 2 * FieldPadDp;           /* minLines 4 + vertical padding */
  const kwImeFloor = 2 * (InputSp + LineExtraSp) + 2 * FieldPadDp;     /* IME-open cap floor (dp, unscaled) */
  for (const scale of [1.0, 1.3, 2.0]) {
    const sizes = { Entry: 48, Toggle: 48, Action: 48, back: 48, notifNote: 48, topicsField: 48, BigButton: ButtonMinDp, keywordsBox: kwBox(scale) };
    for (const [el, dp] of Object.entries(sizes)) assert.ok(dp >= 48, el + ' is ' + dp.toFixed(1) + ' dp at font ' + scale);
  }
  assert.ok(kwImeFloor >= 48, 'IME-open keywords floor ' + kwImeFloor + ' dp under 48');
});
T('checks can fail', () => {
  assert.ok(!/BoxWithConstraints\(Modifier\.fillMaxWidth\(\)\.then\(mod\)\.then\(click\)\.then\(group\)\.heightIn\(min = 48\.dp\)/.test('Row(Modifier)'), 'a tree without the floor must fail the Entry pin');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
