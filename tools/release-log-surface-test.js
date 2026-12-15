'use strict';
/* Release log surface: which source files may call android.util.Log directly, read from the code.
 *
 * Dbg.kt is the one place that writes logcat, and it writes only when the app is debuggable
 * (FLAG_DEBUGGABLE), so a release build prints nothing through it. Two lifecycle files keep their own
 * direct calls on purpose: those lines are the release diagnostics GUIDE.md lists (service start and
 * stop, watchdog, tun state, exception text) and they name no host, URL, keyword or topic. Every other
 * file, the CA scan included, must log through Dbg / ProxyLog / SwallowLog / TtfbLog.
 *
 * The regression this pins: proxy/Certs.kt used to call android.util.Log directly in isCaInstalledOrNull,
 * so a release build printed CA-scan counts and an exception class name that no other path prints.
 */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const APP = path.join(ROOT, 'app/src/main/java/com/ytfocus/app');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/^\s*\/\/.*$/gm, '');
const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : e.name.endsWith('.kt') ? [path.join(d, e.name)] : []);

/* A direct call: "android.util.Log.i(" or a bare "Log.i(" with no letter, dot or $ in front of it.
   That keeps the wrappers out: ProxyLog.w(, SwallowLog.w(, TtfbLog.i(, DropLog.shouldLog( are not matches. */
const CALL = /(?:android\.util\.Log\.[dviwe]\(|(?<![\w.$])Log\.[dviwe]\()/;

/* Files allowed to call android.util.Log directly. Adding one here is a deliberate act: a new entry is a
   new release line that the docs must then describe. */
const ALLOWED = ['Dbg.kt', 'vpn/YtVpnService.kt', 'vpn/Watchdog.kt'];

function directLogFiles(files) {
  const out = [];
  for (const [name, src] of files) if (CALL.test(strip(src))) out.push(name);
  return out.sort();
}

let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };

const files = walk(APP).map(f => [path.relative(APP, f), fs.readFileSync(f, 'utf8')]);
const found = directLogFiles(files);
const read = f => strip(fs.readFileSync(path.join(APP, f), 'utf8'));

T('only Dbg.kt and the two documented lifecycle files call android.util.Log directly', () => {
  const extra = found.filter(f => !ALLOWED.includes(f));
  assert.deepStrictEqual(extra, [], 'direct android.util.Log in: ' + extra.join(', ') + ' (route it through Dbg instead)');
});

T('the allow list has exactly the three files (a fourth is a docs decision, not a quiet edit)', () => {
  assert.strictEqual(ALLOWED.length, 3);
  assert.deepStrictEqual(found, ALLOWED.slice().sort());
});

T('the CA scan logs through Dbg, not android.util.Log (the regression this test exists for)', () => {
  const cert = read('proxy/Certs.kt');
  assert.ok(!/android\.util\.Log/.test(cert), 'Certs.kt still calls android.util.Log');
  assert.ok(/com\.ytfocus\.app\.Dbg\.i\("YTF-CA", "isCaInstalled total=/.test(cert), 'the CA scan count line is gone');
  assert.ok(/com\.ytfocus\.app\.Dbg\.w\("YTF-CA", "isCaInstalled failed: "/.test(cert), 'the CA scan failure line is gone');
});

T('Dbg writes only when the app is debuggable', () => {
  const dbg = read('Dbg.kt');
  assert.ok(/FLAG_DEBUGGABLE/.test(dbg), 'Dbg no longer checks FLAG_DEBUGGABLE');
  assert.ok(/fun init\(ctx: Context\) \{ on = \(ctx\.applicationInfo\.flags and ApplicationInfo\.FLAG_DEBUGGABLE\) != 0 \}/.test(dbg));
  for (const fn of ['i', 'w', 'd']) assert.ok(new RegExp('fun ' + fn + '\\(tag: String, m: String\\) \\{ if \\(on\\)').test(dbg), 'Dbg.' + fn + ' is not gated on on');
});

T('the detector can fail: a bare call is caught, the wrappers and comments are not', () => {
  assert.deepStrictEqual(directLogFiles([['A.kt', 'Log.w("t", "m")']]), ['A.kt']);
  assert.deepStrictEqual(directLogFiles([['A.kt', 'android.util.Log.e("t", "m", e)']]), ['A.kt']);
  assert.deepStrictEqual(directLogFiles([['A.kt', 'ProxyLog.w("m")']]), []);
  assert.deepStrictEqual(directLogFiles([['A.kt', 'SwallowLog.w("x", e)']]), []);
  assert.deepStrictEqual(directLogFiles([['A.kt', 'TtfbLog.i("m")']]), []);
  assert.deepStrictEqual(directLogFiles([['A.kt', '/* Log.w("t", "m") */']]), []);
  assert.deepStrictEqual(directLogFiles([['A.kt', '    // Log.w("t", "m")']]), []);
  assert.deepStrictEqual(directLogFiles([['A.kt', 'val s = "Log.w("']]), ['A.kt']);
});

T('the release lifecycle lines name no host, URL or keyword', () => {
  /* The two allowed lifecycle files: no message may interpolate a host, an SNI or a path. This is the property
     GUIDE.md's Logs paragraph claims for a release build, so it is pinned rather than trusted. */
  for (const f of ['vpn/YtVpnService.kt', 'vpn/Watchdog.kt']) {
    const src = read(f);
    for (const m of src.matchAll(/(?:Log\.[dviwe]|android\.util\.Log\.[dviwe])\(([^\n]*)/g)) {
      const msg = m[1];
      assert.ok(!/\$host|\$sni|\$path|\$url|\$keyword/i.test(msg), f + ' logs a host/sni/path/url/keyword: ' + msg.slice(0, 80));
    }
  }
});

if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
