'use strict';
/* Foreground service type claims (docs/FGS_TYPES_AND_STANDBY.md), read from the manifest, the code and the docs. Nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const man = rd('app/src/main/AndroidManifest.xml');
const svc = rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const REFUSED_AT_BOOT = ['dataSync', 'camera', 'mediaPlayback', 'phoneCall', 'mediaProjection', 'microphone'];
const TIMEOUT_TYPES = ['dataSync', 'mediaProcessing'];
function manifestTypes(m) { const x = /<service[^>]*YtVpnService[\s\S]*?foregroundServiceType="([^"]+)"/.exec(m); return x ? x[1].split('|') : []; }
function runtimeTypes(s) { return [...s.matchAll(/ServiceInfo\.FOREGROUND_SERVICE_TYPE_([A-Z_]+)/g)].map(x => x[1]); }
const camel = c => c.toLowerCase().replace(/_(.)/g, (_, k) => k.toUpperCase());
const declared = manifestTypes(man), used = runtimeTypes(svc).map(camel);
T('manifest declares systemExempted and specialUse', () => assert.deepStrictEqual(declared.sort(), ['specialUse', 'systemExempted']));
T('every type passed to startForeground is declared', () => { assert.ok(used.length >= 2); for (const u of used) assert.ok(declared.includes(u), u); });
T('no declared type is refused from BOOT_COMPLETED or has a timeout', () => { for (const t of declared) { assert.ok(!REFUSED_AT_BOOT.includes(t), t); assert.ok(!TIMEOUT_TYPES.includes(t), t); } });
T('matching permissions are declared', () => { for (const p of ['FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_SYSTEM_EXEMPTED', 'FOREGROUND_SERVICE_SPECIAL_USE', 'USE_EXACT_ALARM', 'RECEIVE_BOOT_COMPLETED']) assert.ok(man.includes('android.permission.' + p + '"'), p); });
T('specialUse subtype property is declared with a value', () => assert.ok(/PROPERTY_SPECIAL_USE_FGS_SUBTYPE"\s+android:value="[^"]+"/.test(man)));
T('the service has no onTimeout and is not stopped by the task', () => { assert.ok(!/fun onTimeout/.test(svc)); assert.ok(/android:stopWithTask="false"/.test(man)); });
T('below API 34 startForeground has no type argument', () => assert.ok(/SDK_INT < 34\) \{\s*return try \{ startForeground\(1, n\);/.test(svc)));
T('the doc has the table, the sources and no em dash', () => { const d = rd('docs/FGS_TYPES_AND_STANDBY.md'); assert.ok(/^\| Question \| Code or manifest/m.test(d)); assert.ok(!d.includes('\u2014')); for (const u of ['fgs/changes', 'fgs/service-types', 'versions/15/behavior-changes-15', 'versions/16/behavior-changes-16', 'topic/performance/appstandby']) assert.ok(d.includes('https://developer.android.com/' + (u.startsWith('fgs') ? 'develop/background-work/services/' : u.startsWith('topic') ? '' : 'about/') + u), u); });
T('checks can fail', () => {
  assert.deepStrictEqual(manifestTypes('<service android:name=".vpn.YtVpnService" android:foregroundServiceType="dataSync">'), ['dataSync']);
  assert.deepStrictEqual(manifestTypes('x'), []);
  assert.deepStrictEqual(runtimeTypes('ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE').map(camel), ['specialUse']);
  assert.ok(REFUSED_AT_BOOT.includes('dataSync') && !REFUSED_AT_BOOT.includes('specialUse'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
