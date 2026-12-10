'use strict';
/* Notification and permission edge model: permanently denied POST_NOTIFICATIONS,
   a revoke while the app runs, and a blocked alert channel. The compensation is the
   Home note (running filter + hidden notifications) that opens the app's notification
   settings, and Setup step 1's Skip. The silent cases (alerts that cannot arrive while
   notifications are off) are inherent: no code can show them outside the app.
   Source-text and model checks; nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const ch = rd('app/src/main/java/com/ytfocus/app/vpn/NotifChannels.kt');
const note = rd('app/src/main/java/com/ytfocus/app/vpn/NotifNote.kt');
const reads = rd('app/src/main/java/com/ytfocus/app/ui/HomeReads.kt');
const setup = rd('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
const staleIds = (existing, legacy) => existing.filter(it => it === legacy);
T('channel migration deletes ONLY the legacy alert channel (a blocked new channel keeps the user choice)', () => {
  assert.ok(/fun staleIds\(existing: Collection<String>\): List<String> = existing\.filter \{ it == LEGACY_ALERTS \}/.test(ch));
  assert.deepStrictEqual(staleIds(['ytfocus_alert', 'ytfocus_alert2', 'ytfocus_info'], 'ytfocus_alert'), ['ytfocus_alert']);
  assert.deepStrictEqual(staleIds(['ytfocus_alert2'], 'ytfocus_alert'), []);
});
T('notifOn is re-read on every HomeReads.read (a revoke shows on the next resume)', () => {
  assert.ok(/notifOn = runCatching \{ com\.ytfocus\.app\.vpn\.NotifNote\.enabled\(ctx\) \}\.getOrDefault\(true\)/.test(reads));
});
T('a failed channel-state read assumes enabled (no false "notifications off" note)', () => {
  assert.ok(/\.getOrDefault\(true\)/.test(note));
});
T('a blocked ALERTS channel counts as notifications off (importance NONE)', () => {
  assert.ok(/appEnabled && alertsImportance != 0/.test(note));
});
T('below API 33 there is no notification permission to deny', () => {
  assert.ok(/Build\.VERSION\.SDK_INT < 33 \|\|/.test(setup));
  assert.ok(/checkSelfPermission\(Manifest\.permission\.POST_NOTIFICATIONS\) == PackageManager\.PERMISSION_GRANTED/.test(setup));
});
T('Setup step 1 always has the Skip escape (a permanent denial cannot wedge the wizard)', () => {
  const i = setup.indexOf('1 -> {');
  assert.ok(i > 0);
  const seg = setup.slice(i, i + 1600);  // step 1 now also carries the Open-settings action between Allow and Skip
  assert.ok(/BigButton\(stringResource\(R\.string\.setup_allow\)\) \{ onAllow\(\) \}/.test(seg));
  assert.ok(/Action\(stringResource\(R\.string\.setup_skip\)\) \{ onSkip\(\) \}/.test(seg));
});
T('the Home note string exists in English and Vietnamese', () => {
  const en = rd('app/src/main/res/values/strings.xml'), vi = rd('app/src/main/res/values-vi/strings.xml');
  assert.ok(/name="home_notifications_off">[^<]+</.test(en) && /name="home_notifications_off">[^<]+</.test(vi));
});
T('checks can fail', () => {
  assert.deepStrictEqual(staleIds(['ytfocus_alert2'], 'ytfocus_alert2').length, 1);
  assert.ok(!/appEnabled && alertsImportance != 0/.test('appEnabled'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
