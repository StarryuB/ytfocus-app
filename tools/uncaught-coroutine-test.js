'use strict';
/* Two facts the coroutine audit rests on (docs/UNCAUGHT_COROUTINES.md). Read from the code, not run on a device.
   1. Every store write that the screens launch goes through guarded() or guardedOr() (the same swallow, the second one also
      answering whether the write landed), so a failing write cannot end the app from a UI coroutine.
   2. The tun is built with addAllowedApplication only. The app's own sockets are outside it, so a protect() that returns false cannot loop traffic into the tun.
      If a disallowed-list or an all-apps tun is ever built, protect() must be checked and this test must be revisited. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const APP = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app');
const real = f => fs.readFileSync(path.join(APP, f), 'utf8');
function unguardedWrites(src) {
  const out = []; const lines = src.split('\n');
  for (let i = 0; i < lines.length; i++) {
    const m = /^\s*suspend fun (\w+)\(ds: DataStore<Preferences>/.exec(lines[i]); if (!m) continue;
    let j = i + 1, body = '';
    while (j < lines.length && !/^\s*(suspend fun|\/\*\*)/.test(lines[j]) && !/^}/.test(lines[j])) body += lines[j++] + '\n';
    if (!/\.edit\s*[{(]/.test(body)) continue;   /* a read (ds.data.first()) is not a write; only ds.edit throws from a write */
    if (!/guarded(?:Or)?\(/.test(body)) out.push(m[1]);
  }
  return out;
}
function tunScope(svc, others) {
  const p = [];
  if (!/builder\.addAllowedApplication\(/.test(svc)) p.push('no addAllowedApplication: the tun would cover every app, protect() becomes load-bearing');
  for (const [f, s] of others) if (/addDisallowedApplication\(/.test(s)) p.push(f + ' uses addDisallowedApplication: the tun covers every app but the listed ones');
  if (/addDisallowedApplication\(/.test(svc)) p.push('YtVpnService uses addDisallowedApplication');
  return p;
}
let failed = 0; const T = (n, f) => { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } };
const settings = real('data/Settings.kt');
const svc = real('vpn/YtVpnService.kt');
const vpnDir = fs.readdirSync(path.join(APP, 'vpn')).filter(f => f.endsWith('.kt') && f !== 'YtVpnService.kt').map(f => ['vpn/' + f, real('vpn/' + f)]);
T('every SettingsStore write is guarded', () => { assert.deepStrictEqual(unguardedWrites(settings), []); assert.ok((settings.match(/suspend fun \w+\(ds: DataStore<Preferences>/g) || []).length >= 10); });
T('the tun is built per allowed app only', () => assert.deepStrictEqual(tunScope(svc, vpnDir), []));
T('the write check can fail', () => {
  assert.deepStrictEqual(unguardedWrites('    suspend fun a(ds: DataStore<Preferences>, x: Int) {\n        ds.edit { }\n    }\n    suspend fun b(ds: DataStore<Preferences>) {\n        guarded("e") { }\n    }\n'), ['a']);
});
T('the tun check can fail', () => {
  assert.strictEqual(tunScope('builder.addDisallowedApplication(pkg)', []).length, 2);
  assert.strictEqual(tunScope('x', []).length, 1);
  assert.deepStrictEqual(tunScope('builder.addAllowedApplication(pkg)', [['vpn/A.kt', 'y']]), []);
});
if (failed) { console.log('FAIL ' + failed + ' of 4'); process.exit(1); } else console.log('ALL GREEN (4 checks)');
