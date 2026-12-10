'use strict';
/* Service lifecycle edge model: the events a running VPN service meets between start
   and stop. Each policy is read from the source and re-run as a model. The sure crash
   of this class (ForegroundServiceDidNotStartInTimeException) needs a start via
   startForegroundService with no startForeground within about 10 s: every accepted
   start calls startForegroundCompat before the CA load, the refused-start branch calls
   it inside runCatching, and Stop/Refresh never travel by startForegroundService.
   Source-text and model checks; nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const gate = rd('app/src/main/java/com/ytfocus/app/vpn/StartGate.kt');
const svc = rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const wd = rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt');
const proxy = rd('app/src/main/java/com/ytfocus/app/proxy/ProxyServer.kt');
const act = rd('app/src/main/java/com/ytfocus/app/MainActivity.kt');
const home = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
/* models, kept next to the pinned source lines */
const stickyStartAllowed = (hasIntent, armed) => hasIntent || armed;
const watchdogStartAllowed = (fromWatchdog, armed) => !fromWatchdog || armed;
const rescheduleMs = (running, stopRequested, armed) => (running && !stopRequested && armed) ? 5000 : null;
T('sticky restart after the user Stop (null intent, disarmed) is refused', () => {
  assert.ok(/fun stickyStartAllowed\(hasIntent: Boolean, armed: Boolean\): Boolean = hasIntent \|\| armed/.test(gate));
  assert.strictEqual(stickyStartAllowed(false, false), false);
  assert.strictEqual(stickyStartAllowed(false, true), true);
  assert.strictEqual(stickyStartAllowed(true, false), true);
});
T('a watchdog start is valid only while armed', () => {
  assert.ok(/fun watchdogStartAllowed\(fromWatchdog: Boolean, armed: Boolean\): Boolean = !fromWatchdog \|\| armed/.test(gate));
  assert.strictEqual(watchdogStartAllowed(true, false), false);
  assert.strictEqual(watchdogStartAllowed(false, false), true);
});
T('a refused start still calls startForeground inside runCatching, then stops itself', () => {
  const i = svc.indexOf('watchdog start after Stop ignored');
  assert.ok(i > 0);
  const seg = svc.slice(i, i + 700);
  assert.ok(/runCatching \{ startForegroundCompat/.test(seg));
  assert.ok(seg.indexOf('startForegroundCompat') < seg.indexOf('stopSelf(startId)'));
});
T('two consecutive starts: the second opens nothing and returns START_STICKY', () => {
  assert.ok(/fun step\(vpnUp: Boolean\): Step = if \(vpnUp\) Step\.NOTHING else Step\.OPEN/.test(gate));
  assert.ok(/StartGate\.Step\.NOTHING\) \{[^}]*return START_STICKY/.test(svc));
});
T('stop while the proxy binds: a socket published after stop() is closed, not leaked', () => {
  assert.ok(/publish\(server\)\s*if \(stopped\(\)\) \{ try \{ server\.close\(\)/.test(proxy));
  assert.ok(/fun stop\(\) \{\s*stopped = true/.test(proxy));
});
T('onTaskRemoved only pulls the watchdog alarm forward (5 s) when running and armed', () => {
  assert.ok(/fun rescheduleMs\(running: Boolean, stopRequested: Boolean, armed: Boolean\): Long\? =\s*if \(running && !stopRequested && armed\) SOON_MS else null/.test(wd));
  assert.strictEqual(rescheduleMs(true, false, true), 5000);
  assert.strictEqual(rescheduleMs(false, false, true), null);
  assert.strictEqual(rescheduleMs(true, true, true), null);
  assert.strictEqual(rescheduleMs(true, false, false), null);
});
T('Stop and Refresh never travel by startForegroundService', () => {
  assert.ok(!/getForegroundService/.test(svc) && !/getForegroundService/.test(act) && !/getForegroundService/.test(home));
  assert.ok(/PendingIntent\.getService\([\s\S]{0,120}ACTION_STOP/.test(svc));
  assert.ok(/PendingIntent\.getService[\s\S]{0,160}ACTION_REFRESH_NOTIF/.test(svc));
  assert.ok(/startService\(Intent\(this, YtVpnService::class\.java\)\.setAction\(YtVpnService\.ACTION_REFRESH_NOTIF\)/.test(act));
  assert.ok(/StopPolicy\.needsForegroundStart\(isStop = true\)/.test(home));
});
T('the notification permission is asked, never required for startForeground', () => {
  assert.ok(/POST_NOTIFICATIONS/.test(rd('app/src/main/AndroidManifest.xml')));
  assert.ok(/askNotif\.launch\(Manifest\.permission\.POST_NOTIFICATIONS\)/.test(act));
  assert.ok(/fun startForegroundCompat/.test(svc));
});
T('no dataSync type, so no onTimeout cap (systemExempted is the VPN type)', () => {
  const man = rd('app/src/main/AndroidManifest.xml');
  assert.ok(!/dataSync/.test(man) && /systemExempted\|specialUse/.test(man) && !/fun onTimeout/.test(svc));
});
T('checks can fail', () => {
  assert.ok(!/fun stickyStartAllowed\(hasIntent: Boolean, armed: Boolean\): Boolean = hasIntent \|\| armed/.test('fun stickyStartAllowed(hasIntent: Boolean, armed: Boolean): Boolean = hasIntent'));
  assert.ok(!/if \(running && !stopRequested && armed\) SOON_MS else null/.test('if (running && armed) SOON_MS else null'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
