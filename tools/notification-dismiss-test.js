'use strict';
/* Notification swipe and permission-denied claims (docs/NOTIFICATION_DISMISS_AND_DENIED.md), read from the code and the docs. Nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const V = 'app/src/main/java/com/ytfocus/app/';
const svc = rd(V + 'vpn/YtVpnService.kt');
const note = rd(V + 'vpn/NotifNote.kt');
function builderHas(s) { const i = s.indexOf('private fun buildRunningNotification'); const b = s.slice(i, i + 3500); return { ongoing: /\.setOngoing\(true\)/.test(b), del: /\.setDeleteIntent\(PendingIntent\.getService\(this, 3, Intent\(this, YtVpnService::class\.java\)\.setAction\(ACTION_REFRESH_NOTIF\)/.test(b), once: /\.setOnlyAlertOnce\(true\)/.test(b) }; }
function showRule(s) { return /fun show\(enabled: Boolean, running: Boolean\): Boolean = running && !enabled/.test(s); }
T('running notice is ongoing, has a delete intent to refresh, and is alert-once', () => assert.deepStrictEqual(builderHas(svc), { ongoing: true, del: true, once: true }));
T('a refresh with a tun re-posts id 1 and keeps the service', () => assert.ok(/nm\.notify\(1, buildRunningNotification\(nm\)\)[\s\S]{0,200}return START_STICKY/.test(svc)));
T('a refresh without a tun does not start anything', () => assert.ok(/refresh ignored, no tun"\)\s*stopSelf\(startId\)\s*return START_NOT_STICKY/.test(svc)));
T('the refresh is sent with startService, not the foreground variant', () => assert.ok(/ACTION_REFRESH_NOTIF/.test(rd(V + 'MainActivity.kt')) && /startService\(Intent\(this, YtVpnService::class\.java\)\.setAction\(YtVpnService\.ACTION_REFRESH_NOTIF/.test(rd(V + 'MainActivity.kt'))));
T('the Home note shows only while the filter runs with notifications off', () => { assert.ok(showRule(note)); assert.ok(/appEnabled && alertsImportance != 0/.test(note)); });
T('the note opens this app notification settings', () => assert.ok(/ACTION_APP_NOTIFICATION_SETTINGS/.test(rd(V + 'ui/HomeScreen.kt'))));
T('the filter start does not require the notification permission', () => assert.ok(!/POST_NOTIFICATIONS/.test(svc)));
T('the doc has the table, both sources and no em dash', () => { const d = rd('docs/NOTIFICATION_DISMISS_AND_DENIED.md'); assert.ok(/^\| Case \| Code/m.test(d)); assert.ok(!d.includes('\u2014')); assert.ok(d.includes('https://developer.android.com/about/versions/14/behavior-changes-all')); assert.ok(d.includes('https://developer.android.com/about/versions/13/changes/notification-permission')); assert.ok(d.includes("Notifications are off. You won't know if the filter stops.")); });
T('checks can fail', () => { assert.deepStrictEqual(builderHas('x'), { ongoing: false, del: false, once: false }); assert.ok(!showRule('fun show(enabled: Boolean, running: Boolean): Boolean = !enabled')); });
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
