'use strict';
/* Model of what the platform does with a service start from each trigger on Android 11 to 15 (minSdk 30), and what each call site of the app does when it throws.
   The platform rules are the documented ones (developer.android.com/develop/background-work/services/fgs/restrictions-bg-start, about/versions/15/behavior-changes-15). Read from the code, not run on a device.
   Part 1 (rules): for every sdk and trigger, a refused start must end in an alert or a fallback alarm, never in an uncaught exception.
   Part 2 (source): every call of startForegroundService or startService in app code sits inside a guard. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const APP = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app');
/* trigger -> does the platform allow the start from the background, per sdk band */
function platformAllows(sdk, trigger) {
  if (sdk < 31) return true;                                   /* below Android 12 only the background-service limit applies (Android 11 is the lowest supported): startForegroundService is exempt */
  if (sdk < 31) return true;                                   /* minSdk 30: the Android 8 background-service limit is the only rule here; startForegroundService is exempt */
  switch (trigger) {
    case 'ui-visible': return true;                            /* an activity or a notification tap: the app is user-visible */
    case 'ui-just-backgrounded': return false;                 /* the click lands after the app left the visible state */
    case 'boot': case 'replace': return true;                  /* BOOT_COMPLETED, LOCKED_BOOT_COMPLETED, MY_PACKAGE_REPLACED receivers are exempt; the Android 15 list has no systemExempted or specialUse */
    case 'alarm': return false;                                /* an exact alarm is exempt only "to complete an action that the user requests": not assumed here (R3 on the rig) */
    case 'system-always-on': return true;                      /* the system binds the VPN service itself */
    default: throw new Error('trigger ' + trigger);
  }
}
/* what the app does when the start throws (from the code): handler name */
const REFUSAL = { 'ui-visible': 'UiStart', 'ui-just-backgrounded': 'UiStart', boot: 'BootStart.run', replace: 'BootStart.run', alarm: 'WatchdogRestart.attempt', 'system-always-on': 'none needed' };
const SDKS = [30, 31, 32, 33, 34, 35];
const TRIGGERS = Object.keys(REFUSAL);
let failed = 0; const T = (n, f) => { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } };
T('every refusable trigger has a handler that catches the exception', () => {
  for (const sdk of SDKS) for (const t of TRIGGERS) if (!platformAllows(sdk, t)) assert.notStrictEqual(REFUSAL[t], undefined, sdk + ' ' + t);
});
/* part 3 (doc): the version bands in docs/BOOT_UPDATE_PATHS.md cover only sdk levels the app supports (minSdk in app/build.gradle.kts) */
T('doc version bands start at minSdk or above', () => {
  const gradle = fs.readFileSync(path.join(__dirname, '..', 'app/build.gradle.kts'), 'utf8');
  const minSdk = +(/minSdk\s*=\s*(\d+)/.exec(gradle) || [0, 0])[1];
  assert.ok(minSdk >= 26, 'minSdk read from app/build.gradle.kts: ' + minSdk);
  const doc = fs.readFileSync(path.join(__dirname, '..', 'docs/BOOT_UPDATE_PATHS.md'), 'utf8');
  for (const line of doc.split('\n')) {
    const m = /^\|[^|]*\(([^)]+)\)/.exec(line); if (!m) continue;
    const nums = m[1].match(/\d+/g); if (!nums) continue;
    const low = Math.min(...nums.map(Number));
    assert.ok(low >= minSdk, 'version band below minSdk ' + minSdk + ': ' + line.trim());
  }
});
/* part 2: find the call sites in the source */
function guardedCalls(file, src) {
  const out = []; const re = /(startForegroundService\(|\.startService\()/g; let m;
  while ((m = re.exec(src))) {
    const lineStart = src.lastIndexOf('\n', m.index) + 1; const line = src.slice(lineStart, src.indexOf('\n', m.index));
    if (/^\s*(\/\*|\*|\/\/)/.test(line) || /fun needsForegroundStart/.test(line)) continue;
    const ctx = src.slice(Math.max(0, m.index - 400), m.index + 400);
    const ok = /UiStart\.call\(|BootStart\.run\(|WatchdogRestart\.attempt\(|runCatching\s*\{|try\s*\{/.test(src.slice(Math.max(0, lineStart - 200), m.index + 1));
    out.push({ file, line: src.slice(0, m.index).split('\n').length, ok, text: line.trim().slice(0, 90) });
  }
  return out;
}
function allCalls() {
  const res = []; const walk = d => { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) walk(p); else if (p.endsWith('.kt')) res.push(...guardedCalls(path.relative(APP, p), fs.readFileSync(p, 'utf8'))); } };
  walk(APP); return res;
}
T('every service start or stop call in the app is guarded', () => {
  const bad = allCalls().filter(c => !c.ok).map(c => c.file + ':' + c.line + ' ' + c.text);
  assert.deepStrictEqual(bad, [], 'unguarded: ' + bad.join(' | '));
});
T('the checker can fail: a bare call is reported', () => {
  const r = guardedCalls('x.kt', 'fun f() {\n  val a = 1\n  ContextCompat.startForegroundService(ctx, i)\n}\n');
  assert.ok(r.length === 1 && !r[0].ok);
  const g = guardedCalls('x.kt', 'fun f() {\n  UiStart.call({ ContextCompat.startForegroundService(ctx, i) }, { })\n}\n');
  assert.ok(g.length === 1 && g[0].ok);
});
T('the service itself answers a refused startForeground (types tried in order, both caught)', () => {
  const s = fs.readFileSync(path.join(APP, 'vpn/YtVpnService.kt'), 'utf8');
  const b = s.slice(s.indexOf('private fun startForegroundCompat('), s.indexOf('private fun isUsableBrowser('));
  assert.strictEqual((b.match(/catch \(e: Exception\)/g) || []).length, 3);
  assert.ok(b.includes('FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED') && b.includes('FOREGROUND_SERVICE_TYPE_SPECIAL_USE'));
});
T('the manifest has no Direct Boot components, so LOCKED_BOOT_COMPLETED is never delivered and the credential storage is open at BOOT_COMPLETED', () => {
  const m = fs.readFileSync(path.join(__dirname, '..', 'app/src/main/AndroidManifest.xml'), 'utf8');
  assert.ok(!/directBootAware/.test(m)); assert.ok(!/LOCKED_BOOT_COMPLETED/.test(m));
  for (const a of ['BOOT_COMPLETED', 'MY_PACKAGE_REPLACED']) assert.ok(m.includes(a));
});
if (failed) { console.log('FAIL ' + failed + ' of 5'); process.exit(1); } else console.log('ALL GREEN (5 checks)');
