'use strict';
/* Shared-state claims for the proxy and the bridge (docs/PROXY_SHARED_STATE.md), read from the code. Nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const APP = 'app/src/main/java/com/ytfocus/app/';
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/^\s*\/\/.*$/gm, '');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const pool = strip(rd(APP + 'proxy/OriginPool.kt'));
const server = strip(rd(APP + 'proxy/ProxyServer.kt'));
const certs = strip(rd(APP + 'proxy/Certs.kt'));
/* lines that touch idle[...] or warming outside a synchronized block (brace depth tracking from the "synchronized(this) {" opener) */
function unlockedPoolAccess(src) {
  const bad = []; const lines = src.split('\n'); let depth = 0; const stack = [];
  lines.forEach((l, i) => {
    const touches = /\b(idle|warming)\b(?!\w)/.test(l) && !/private val (idle|warming)\b/.test(l) && !/\/\*\*/.test(l);
    const inSync = stack.length > 0 || /synchronized\(this\)/.test(l);
    if (touches && !inSync) bad.push((i + 1) + ': ' + l.trim());
    for (const ch of l) { if (ch === '{') { depth++; if (/synchronized\(this\)/.test(l) && !stack.length) stack.push(depth); } else if (ch === '}') { if (stack.length && stack[stack.length - 1] === depth) stack.pop(); depth--; } }
  });
  return bad;
}
function everyPublicSynchronized(src, fields) {
  const bad = []; const lines = src.split('\n');
  lines.forEach((l, i) => { if (fields.some(f => new RegExp('\\b' + f + '\\b').test(l)) && /^\s*(@Synchronized )?(private )?(fun|val size)/.test(l) === false) return; });
  const re = /^\s*(@Synchronized\s+)?(internal |private )?fun (\w+)/;
  lines.forEach((l, i) => { const m = re.exec(l); if (m && fields.some(f => l.includes(f)) && !m[1] && m[2] !== 'private ') bad.push(l.trim()); });
  return bad;
}
/* The other direction, and the one this gate was blind to: the access has to still BE there, and still inside the
   lock. A check that only looks for accesses OUTSIDE synchronized(this) goes quiet the moment the access is
   deleted - removing idle.clear() from shutdown() left this file green while the idle map grew forever. */
function clearedInsideLock(src) {
  const lines = src.split('\n'); let depth = 0; const stack = []; const hits = [];
  lines.forEach((l, i) => {
    const isClear = /\bidle\.clear\(\)/.test(l);
    if (isClear) hits.push({ line: i + 1, inSync: stack.length > 0 || /synchronized\(this\)\s*\{/.test(l) });
    for (const ch of l) { if (ch === '{') { depth++; if (/synchronized\(this\)/.test(l) && !stack.length) stack.push(depth); } else if (ch === '}') { if (stack.length && stack[stack.length - 1] === depth) stack.pop(); depth--; } }
  });
  return hits;
}
const shutdownBody = pool.slice(pool.indexOf('fun shutdown()'), pool.indexOf('fun idleCount()'));
T('OriginPool idle and warming are only touched under synchronized(this)', () => assert.deepStrictEqual(unlockedPoolAccess(pool), []));
T('OriginPool.shutdown clears the idle map exactly once, inside synchronized(this)', () => {
  const hits = clearedInsideLock(shutdownBody);
  assert.strictEqual(hits.length, 1, 'shutdown() clears the idle map ' + hits.length + ' time(s); it must clear it once');
  assert.ok(hits[0].inSync, 'the clear in shutdown() (body line ' + hits[0].line + ') is outside synchronized(this)');
});
T('every idle.clear() in OriginPool sits inside synchronized(this)', () => {
  const hits = clearedInsideLock(pool);
  assert.ok(hits.length >= 2, 'the pool clears the idle map in the reset path and in shutdown(); found ' + hits.length);
  assert.deepStrictEqual(hits.filter(h => !h.inSync), [], 'an idle.clear() is outside the lock');
});
/* the two mutation cases below run on a fixed snippet, not on the live file: a self-test that reads the real source
   turns into "the fixture removed nothing" the moment the source is the thing being broken. */
const syncFixture = 'fun shutdown() {\n    val gone = synchronized(this) {\n        idle.clear()\n    }\n}\n';
T('the shutdown clear check can fail: deleting idle.clear() goes red', () => {
  const without = syncFixture.replace(/\n\s*idle\.clear\(\)/, '');
  assert.notStrictEqual(without, syncFixture, 'the fixture removed nothing');
  assert.strictEqual(clearedInsideLock(without).length, 0);
});
T('the shutdown clear check can fail: unwrapping the lock around it goes red', () => {
  const unwrapped = syncFixture.replace('synchronized(this) {', 'run {');
  assert.notStrictEqual(unwrapped, syncFixture, 'the fixture unwrapped nothing');
  const hits = clearedInsideLock(unwrapped);
  assert.strictEqual(hits.length, 1);
  assert.strictEqual(hits[0].inSync, false);
});
T('the lock check can fail', () => assert.strictEqual(unlockedPoolAccess('fun a() {\n  idle.clear()\n}').length, 1));
T('Certs lock is the contexts map itself', () => assert.ok(/private val lock: Any = contexts/.test(certs) && /synchronized\(contexts\) \{ contexts\.clear\(\) \}/.test(certs)));
T('MitmFailPolicy methods are all @Synchronized', () => { const s = strip(rd(APP + 'proxy/MitmFailPolicy.kt')); const fns = s.match(/^\s*(@Synchronized )?fun \w+/gm) || []; assert.ok(fns.length >= 5); for (const f of fns) assert.ok(/@Synchronized/.test(f), f); });
T('UdpNat and YtIpSet public methods are @Synchronized', () => { for (const f of ['vpn/UdpNat.kt', 'vpn/YtIpSet.kt']) { const s = strip(rd(APP + f)).split(/^object UdpPolicy/m)[0]; const fns = (s.match(/^    (@Synchronized )?fun \w+/gm) || []).filter(x => !/evict|learnFromDns|learnFromSni/.test(x)); assert.ok(fns.length >= 4, f); for (const x of fns) assert.ok(/@Synchronized/.test(x), f + ' ' + x); } });
T('shared flags in ProxyServer are volatile', () => { for (const v of ['serverSocket', 'idleSweep', 'stopped']) assert.ok(new RegExp('@Volatile private var ' + v).test(server), v); });
T('stop() ends the origin pool after closing the live sockets', () => { const i = server.indexOf('fun stop()'); const b = server.slice(i, server.indexOf('private val live', i)); assert.ok(b.includes('origins.shutdown()')); assert.ok(b.indexOf('origins.shutdown()') > b.indexOf('live.closeAll()')); });
T('OriginPool.shutdown bumps the generation and closes the raw socket first', () => { const i = pool.indexOf('fun shutdown()'); assert.ok(i > 0); const b = pool.slice(i, pool.indexOf('fun idleCount()', i)); assert.ok(/generation\+\+/.test(b) && /idle\.clear\(\)/.test(b)); const r = b.indexOf('raw(it)?.close()'); assert.ok(r >= 0 && b.indexOf('it.close()', r + 5) > r); });
T('BodyHold is not used from the watch thread', () => { const h = strip(rd(APP + 'proxy/Http1.kt')); for (const m of h.matchAll(/StallGuardOut\([^\n]*/g)) assert.ok(!/(hold|reqHold)\./.test(m[0]), m[0].slice(0, 80)); });
T('the doc has the table and no em dash', () => { const d = rd('docs/PROXY_SHARED_STATE.md'); assert.ok(/^\| State \| Type/m.test(d)); assert.ok(!d.includes('\u2014')); assert.ok(d.includes('OriginPool.shutdown()')); });
T('checks can fail', () => { assert.ok(!/origins\.shutdown\(\)/.test('fun stop() { pool.shutdownNow() }')); assert.deepStrictEqual(everyPublicSynchronized('  fun get() = 1', ['table']).length, 0); });
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
