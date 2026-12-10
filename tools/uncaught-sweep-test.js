'use strict';
/* Sweep of system calls that can throw on Android 11 to 15 (minSdk 30) and end the process when nothing catches them (docs/UNCAUGHT_SWEEP.md has the table).
   Each rule names a call and the guard that must stand before it on the same line. Read from the code, not run on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const APP = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app');
const GUARD = /(UiStart\.call\(|runCatching\s*\{|try\s*\{|Uncaught\.guard\()/;
/* file, call (regex), why it can throw */
const RULES = [
  ['ui/HomeScreen.kt', /vpnPerm\.launch\(/, 'ActivityNotFoundException: no VPN consent dialog on the device'],
  ['ui/HomeScreen.kt', /VpnService\.prepare\(/, 'SecurityException or IllegalStateException from the connectivity service'],
  ['ui/SetupScreen.kt', /vpnLauncher\.launch\(/, 'ActivityNotFoundException: no VPN consent dialog on the device'],
  ['ui/SetupScreen.kt', /VpnService\.prepare\(/, 'SecurityException or IllegalStateException from the connectivity service'],
  ['ui/SetupScreen.kt', /askNotif\.launch\(/, 'ActivityNotFoundException: no permission controller'],
  ['MainActivity.kt', /askNotif\.launch\(/, 'ActivityNotFoundException: no permission controller'],
  ['vpn/YtVpnService.kt', /nm\.notify\(1, buildRunningNotification\(nm\)\)/, 'RuntimeException from the notification service in onStartCommand'],
];
function holes(read) {
  const h = [];
  for (const [file, re, why] of RULES) {
    const lines = read(file).split('\n'); let seen = 0;
    lines.forEach((l, i) => { const m = re.exec(l); if (!m) return; if (/^\s*(\/\/|\/\*|\*)/.test(l)) return; seen++;
      if (!GUARD.test(l.slice(0, m.index))) h.push(file + ':' + (i + 1) + ' ' + m[0] + ' unguarded (' + why + ')'); });
    if (!seen) h.push(file + ': call ' + re + ' not found (rule is stale)');
  }
  return h;
}
let failed = 0; const T = (n, f) => { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } };
const real = f => fs.readFileSync(path.join(APP, f), 'utf8');
T('every listed system call is guarded on its line', () => assert.deepStrictEqual(holes(real), []));
T('the checker can fail: an unguarded call is reported, a guarded one is not', () => {
  assert.strictEqual(holes(f => 'x\nif (prep != null) vpnPerm.launch(prep)\nval q = VpnService.prepare(ctx)\naskNotif.launch(p)\nnm.notify(1, buildRunningNotification(nm))\nvpnLauncher.launch(p)\n').length > 0, true);
  const ok = f => 'UiStart.call({ vpnPerm.launch(prep) }, { })\nrunCatching { VpnService.prepare(ctx) }.getOrNull()\nrunCatching { askNotif.launch(p) }\nrunCatching { nm.notify(1, buildRunningNotification(nm)) }\nUiStart.call({ vpnLauncher.launch(p) }, { })\n';
  assert.deepStrictEqual(holes(ok), []);
});
if (failed) { console.log('FAIL ' + failed + ' of 2'); process.exit(1); } else console.log('ALL GREEN (2 checks)');
