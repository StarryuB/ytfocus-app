'use strict';
/* IPC edge: the parts of the intent surface manifest-exposure-test.js does not pin.
   MainActivity is the one exported component, so an outside caller controls the
   extras: a forged or broken bundle must not crash the app, the one start action
   must run once (not again on a second delivery or a rotation), and the alarm
   receivers must check the action before acting. Source-text checks; not run on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const act = rd('app/src/main/java/com/ytfocus/app/MainActivity.kt');
const nt = rd('app/src/main/java/com/ytfocus/app/vpn/NotifTargets.kt');
const wd = rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt');
T('every extra read on the exported activity goes through safeExtra (runCatching): a broken bundle cannot crash it', () => {
  assert.ok(/fun safeExtra\(read: \(\) -> String\?\): String\? = runCatching\(read\)\.getOrNull\(\)/.test(nt));
  const reads = act.match(/intent\.getStringExtra\(NotifTargets\.EXTRA_(SCREEN|ACTION)\)/g) || [];
  assert.ok(reads.length >= 2, 'expected screen and action extra reads');
  assert.ok(!/[^e]intent\.getStringExtra\(NotifTargets\.EXTRA_(SCREEN|ACTION)\)/.test(act.replace(/safeExtra \{ intent\?*\.getStringExtra\(NotifTargets\.EXTRA_(SCREEN|ACTION)\) \}/g, '')), 'an extra read outside safeExtra');
});
T('the start extra is consumed once: removed from the intent before it is acted on', () => {
  const m = act.match(/private fun takeStartExtra\(intent: Intent\) \{([\s\S]*?)\n    \}/);
  assert.ok(m, 'takeStartExtra');
  const body = m[1];
  assert.ok(body.indexOf('removeExtra(NotifTargets.EXTRA_ACTION)') < body.indexOf('launchAction'), 'removeExtra before launchAction');
  assert.ok(body.indexOf('removeExtra(NotifTargets.EXTRA_ACTION)') > body.indexOf('getStringExtra(NotifTargets.EXTRA_ACTION)'), 'read before removeExtra');
});
T('the start extra is not re-read from the recreated intent: onCreate reads it only without a saved bundle', () => {
  assert.ok(/if \(savedInstanceState == null\) takeStartExtra\(intent\)/.test(act));
});
T('the exact-alarm receiver checks the action before re-arming the watchdog', () => {
  assert.ok(/if \(!exactAlarmActions\.contains\(intent\.action\)\) return/.test(wd));
  assert.ok(/val exactAlarmActions = setOf\(\s*"android\.app\.action\.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",\s*"android\.app\.action\.SCHEDULE_EXACT_ALARM_PERMISSION_GRANTED"\)/.test(wd));
});
T('the boot and replace receivers check the action before starting the service', () => {
  assert.ok(/if \(intent\.action != Intent\.ACTION_BOOT_COMPLETED\) return/.test(wd));
  assert.ok(/if \(intent\.action != Intent\.ACTION_MY_PACKAGE_REPLACED\) return/.test(wd));
});
T('a forged start extra while the filter runs is ignored (launchAction needs !running), and the start path still goes through the VPN consent check', () => {
  assert.ok(/extra == ACTION_START && setupDone && !running/.test(nt));
  const home = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
  assert.ok(/if \(NotifTargets\.takeStartRequest\(\) && !isRunning\) startFilter\(\)/.test(home));
  assert.ok(/VpnService\.prepare\(ctx\)/.test(home));
});
T('checks can fail', () => {
  assert.ok(!/runCatching\(read\)\.getOrNull/.test('fun safeExtra(read: () -> String?): String? = read()'));
  assert.ok(!/ACTION_BOOT_COMPLETED\) return/.test('if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
