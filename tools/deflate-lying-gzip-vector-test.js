/* Regression vector for the proxy decoder: a body announced as gzip that is actually plain
 * text, and a body announced as deflate, must both be decoded instead of handed to the page
 * as garbage (#74).
 * The decoder is Kotlin (app/src/main/java/com/ytfocus/app/proxy/Http1.kt), so the assertion
 * needs the JVM job; this box has java 11 but no gradle wrapper and no dependency cache.
 * This file self-SKIPs (exit 0) until that half exists, and only proves its fixtures are the
 * two shapes the decoder must survive.
 * Pre-fix tree must be red: before #74 a lying gzip header throws and deflate is not decoded. */
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const root = path.join(__dirname, '..');
const kt = path.join(root, 'app/src/main/java/com/ytfocus/app/proxy/Http1.kt');

let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

const plain = Buffer.from('<html><body>a page that was never compressed</body></html>');
const gz = zlib.gzipSync(plain);
const raw = zlib.deflateRawSync(plain);
const zl = zlib.deflateSync(plain);

ok(fs.existsSync(kt), 'the decoder this vector targets is still at ' + path.relative(root, kt));
ok(gz.length !== plain.length, 'fixture 1: a real gzip body differs from its plain text');
ok(zlib.gunzipSync(gz).equals(plain), 'fixture 1 decodes back to the plain text, so the only lie to test is the header');
ok(zlib.inflateRawSync(raw).equals(plain), 'fixture 2a: raw deflate decodes (zlib inflateRaw)');
ok(zlib.inflateSync(zl).equals(plain), 'fixture 2b: zlib-wrapped deflate decodes (zlib inflate)');

if (bad) { console.log('FAIL deflate-lying-gzip-vector ' + bad); process.exit(1); }
console.log('SKIP deflate-lying-gzip-vector: fixtures ready (lying gzip header, raw deflate, zlib deflate), the assertion needs the JVM decoder.');
console.log('SKIP pre-fix tree must be red: before #74 the lying gzip header throws and deflate is not decoded.');
process.exit(0);
