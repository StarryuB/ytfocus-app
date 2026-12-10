// Pins the R8 / signing / build-type facts of app/build.gradle.kts and app/proguard-rules.pro. Run from the repo root: node tools/gradle-pins-test.js
// Reads text only (no Gradle, no compiler). A missing build.gradle.kts is an ENOENT (run-node-checks.sh FAILs it unless the name is in its allowlist); everything else here FAILs.
const fs = require('fs'), path = require('path');
const root = process.cwd();
const rd = f => fs.readFileSync(path.join(root, f), 'utf8');
let fail = 0, ok = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ': ' + detail : '')); } }

const g = rd('app/build.gradle.kts');
// the text of a "name { ... }" block, by brace matching from the first "name {" after [from]
function block(src, name, from = 0) {
  const i = src.indexOf(name + ' {', from); if (i < 0) return null;
  let d = 0;
  for (let j = i + name.length; j < src.length; j++) { if (src[j] === '{') d++; else if (src[j] === '}' && --d === 0) return src.slice(i, j + 1); }
  return null;
}
const types = block(g, 'buildTypes');
const rel = types && block(types, 'release');
check('buildTypes.release block found', !!rel);
if (rel) {
  check('release: isMinifyEnabled = true', /isMinifyEnabled\s*=\s*true/.test(rel));
  check('release: isShrinkResources = true', /isShrinkResources\s*=\s*true/.test(rel));
  check('release: proguard-android-optimize.txt and proguard-rules.pro', /getDefaultProguardFile\("proguard-android-optimize\.txt"\)/.test(rel) && /"proguard-rules\.pro"/.test(rel));
  check('release: no isDebuggable', !/isDebuggable/.test(rel));
  check('release: signing only when YTF_KEYSTORE is set', /if\s*\(System\.getenv\("YTF_KEYSTORE"\)\s*!=\s*null\)\s*signingConfig\s*=\s*signingConfigs\.getByName\("release"\)/.test(rel));
}
check('no isDebuggable anywhere in the build file (debug builds are debuggable by default; Dbg logs only then)', !/isDebuggable/.test(g));
check('signing secrets come from the environment, not from the file', !/storePassword\s*=\s*"/.test(g) && !/keyPassword\s*=\s*"/.test(g) && /System\.getenv\("YTF_KS_PASS"\)/.test(g));
check('no keystore path in the build file', !/\.(jks|keystore|p12)\b/i.test(g));

// proguard-rules.pro: must exist (the build names it) and must not switch shrinking or renaming off, or keep everything
const pf = path.join(root, 'app/proguard-rules.pro');
check('app/proguard-rules.pro exists', fs.existsSync(pf));
if (fs.existsSync(pf)) {
  const rules = fs.readFileSync(pf, 'utf8').split('\n').filter(l => !l.trim().startsWith('#')).join('\n');
  for (const bad of ['-dontshrink', '-dontobfuscate', '-dontoptimize', '-ignorewarnings', /-dontwarn\s+\*\*/, /-keep[a-z]*\s+(public\s+)?class\s+\*\*/])
    check('proguard-rules.pro has no ' + bad, typeof bad === 'string' ? !rules.includes(bad) : !bad.test(rules));
}

// R8 keeps what the manifest names and what androidx ships rules for. What it cannot see is a class found by name at run time.
// Today the only reflection is two getMethod calls on the platform class android.net.LinkProperties (not renamed). A new one needs a keep rule: this fails until it is listed here on purpose.
const J = 'app/src/main/java';
function walk(d) { return fs.readdirSync(path.join(root, d), { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(d + '/' + e.name) : e.name.endsWith('.kt') ? [d + '/' + e.name] : []); }
const hits = [];
for (const f of walk(J)) rd(f).split('\n').forEach((l, i) => {
  if (/Class\.forName\(|\.getDeclared(Method|Field|Constructor)s?\(|ServiceLoader|Proxy\.newProxyInstance|\bgetIdentifier\(/.test(l)) hits.push(f + ':' + (i + 1) + ': ' + l.trim());
  if (/::class\.java\.get(Method|Field)\(/.test(l) && !/android\.net\.LinkProperties::class\.java\.getMethod\("(getAllLinkAddresses|getAllRoutes)"\)/.test(l)) hits.push(f + ':' + (i + 1) + ': ' + l.trim());
});
check('no reflection on an app class, no ServiceLoader, no getIdentifier (else add a keep rule and list it here)', hits.length === 0, hits.join(' | '));
const lp = walk(J).flatMap(f => rd(f).split('\n').filter(l => /android\.net\.LinkProperties::class\.java\.getMethod\(/.test(l)));
check('the two LinkProperties reflection calls are still the only ones (' + lp.length + ' found)', lp.length === 2);

// debug is minified and resource-shrunk too (same rules as release): a debug APK is a faithful R8 test of the release shape.
const dbg = types && block(types, 'debug');
check('buildTypes.debug block found', !!dbg);
if (dbg) {
  check('debug: isMinifyEnabled = true and isShrinkResources = true (same R8 shape as release)', /isMinifyEnabled\s*=\s*true/.test(dbg) && /isShrinkResources\s*=\s*true/.test(dbg));
  check('debug: same proguard files as release', /getDefaultProguardFile\("proguard-android-optimize\.txt"\)/.test(dbg) && /"proguard-rules\.pro"/.test(dbg));
}
// BouncyCastle ships no consumer rules (no META-INF/proguard in bcprov / bcpkix 1.87). With empty keep rules it is safe only while the app uses the
// lightweight builders over the platform JCA providers: BouncyCastleProvider (and addProvider / setProvider) finds algorithm classes by NAME strings, which R8 renames.
const bcFiles = walk(J);
const bcImports = [...new Set(bcFiles.flatMap(f => [...rd(f).matchAll(/^import (org\.bouncycastle\.[\w.]+)/gm)].map(m => m[1])))];
check('BouncyCastle is imported only from asn1.x500 / asn1.x509 / cert.jcajce / operator.jcajce (' + bcImports.length + ' classes); anything else needs a keep-rule review', bcImports.length >= 10 && bcImports.every(c => /^org\.bouncycastle\.(asn1\.x500|asn1\.x509|cert\.jcajce|operator\.jcajce)\./.test(c)), bcImports.filter(c => !/^org\.bouncycastle\.(asn1\.x500|asn1\.x509|cert\.jcajce|operator\.jcajce)\./.test(c)).join(' | '));
const bcProv = bcFiles.flatMap(f => rd(f).split('\n').map((l, i) => [f, i + 1, l]).filter(x => !/^\s*(\/\*|\*|\/\/)/.test(x[2]) && /BouncyCastleProvider|BouncyCastleJsseProvider|Security\.(addProvider|insertProviderAt)|\.setProvider\(|JceHelper/.test(x[2])).map(x => x[0] + ':' + x[1]));
check('no BouncyCastleProvider, Security.addProvider, insertProviderAt, setProvider( or JceHelper in app code (algorithms come from the platform JCA, no class-name lookup inside BC)', bcProv.length === 0, bcProv.join(' | '));
console.log((fail ? 'FAIL ' : 'OK ') + (ok + fail) + ' checks, ' + fail + ' failed');
process.exit(fail ? 1 : 0);
