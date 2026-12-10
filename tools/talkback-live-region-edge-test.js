'use strict';
/* Live-region edge: the announcements not pinned by live-regions-test.js /
   refresh-announce-test.js / error-semantics-test.js.
   (1) The Home status line is the one place a running/stopped filter is read
   aloud: polite live region, merged, but muted while the certificate state is
   still unknown (no premature "on").
   (2) The Undo cards (Settings Reset filter list, Topics delete) are live regions
   AND take focus: TalkBack hears them and lands on them.
   The spoken strings exist in EN and VI. Source-text checks; not run on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const hs = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const st = rd('app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt');
const tp = rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const en = rd('app/src/main/res/values/strings.xml'), vi = rd('app/src/main/res/values-vi/strings.xml');
T('the Home filter on/off line is a merged polite live region, muted only while the certificate is still unknown', () => {
  assert.ok(/Row\(Modifier\.heightIn\(min = 26\.dp\)\.semantics\(mergeDescendants = true\) \{ if \(!\(isRunning && certInstalled == null\)\) liveRegion = LiveRegionMode\.Polite \}/.test(hs));
});
T('the status line speaks all five states', () => {
  assert.ok(/StatusLine\.ON -> R\.string\.vpn_running; StatusLine\.NEEDS_CERT -> R\.string\.vpn_cert_needed; StatusLine\.ON_IDLE -> R\.string\.vpn_on_idle; StatusLine\.CHECKING -> R\.string\.cert_state_checking; StatusLine\.OFF -> R\.string\.vpn_stopped/.test(hs));
});
T('the Settings Undo card is a live region and takes focus when it opens', () => {
  assert.ok(/if \(undoOpen\) Card\(Modifier\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\)/.test(st));
  assert.ok(/LaunchedEffect\(undoOpen\) \{ if \(undoOpen\) runCatching \{ undoFocus\.requestFocus\(\) \} \}/.test(st));
});
T('the Topics Undo card is a live region and takes focus when it opens', () => {
  const m = tp.match(/undo\?\.let \{ u ->\s*Card\(Modifier\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\)/);
  assert.ok(m, 'Topics undo card live region');
  assert.ok(/LaunchedEffect\(undo != null\) \{ if \(undo != null\) runCatching \{ undoFocus\.requestFocus\(\) \} \}/.test(tp));
});
T('the spoken strings exist in EN and VI', () => {
  for (const k of ['vpn_running', 'vpn_stopped', 'vpn_on_idle', 'vpn_cert_needed', 'cert_state_checking', 'filters_reset_done', 'topic_undo', 'topic_deleted']) {
    assert.ok(new RegExp('<string name="' + k + '"').test(en), 'EN ' + k);
    assert.ok(new RegExp('<string name="' + k + '"').test(vi), 'VI ' + k);
  }
});
T('checks can fail', () => {
  assert.ok(!/liveRegion = LiveRegionMode\.Polite/.test('Row(Modifier.heightIn(min = 26.dp).semantics(mergeDescendants = true) { }'));
  assert.ok(!/if \(undoOpen\) Card\(Modifier\.semantics \{ liveRegion/.test('if (undoOpen) Card {'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
