// Pins the "no analytics / no crash reporting / permissions / backup / network targets" claims of README.md (Privacy section) to the manifest, the Kotlin imports and the Gradle dependencies.
// Run from the repo root: node tools/privacy-claims-test.js. Text only, no build. Gradle file: app/build.gradle.kts if the tree has it, else the check is SKIPped (prints SKIP, not ok).
const fs = require('fs'), path = require('path');
const root = process.cwd();
const rd = f => fs.readFileSync(path.join(root, f), 'utf8');
const ex = f => fs.existsSync(path.join(root, f));
const J = 'app/src/main/java/com/ytfocus/app/';
let fail = 0, ok = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ': ' + detail : '')); } }
function walk(d, out = []) { for (const e of fs.readdirSync(path.join(root, d), { withFileTypes: true })) { const p = d + e.name; if (e.isDirectory()) walk(p + '/', out); else if (p.endsWith('.kt')) out.push(p); } return out; }
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/(^|[^:"'\\])\/\/.*$/gm, '$1');
const files = walk(J), src = Object.fromEntries(files.map(f => [f, rd(f)])), code = Object.fromEntries(files.map(f => [f, strip(src[f])]));
const readme = rd('docs/GUIDE.md');
// 1. Permissions: exactly this set, and README names each group
const man = rd('app/src/main/AndroidManifest.xml');
const perms = [...man.matchAll(/<uses-permission android:name="android\.permission\.(\w+)"/g)].map(m => m[1]).sort();
const allowed = ['ACCESS_NETWORK_STATE', 'FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_SPECIAL_USE', 'FOREGROUND_SERVICE_SYSTEM_EXEMPTED', 'INTERNET', 'POST_NOTIFICATIONS', 'RECEIVE_BOOT_COMPLETED', 'SCHEDULE_EXACT_ALARM', 'USE_EXACT_ALARM'].sort();
check('manifest permissions are exactly the documented set', JSON.stringify(perms) === JSON.stringify(allowed), 'found ' + perms.join(','));
const priv = readme.slice(readme.indexOf('- **Permissions.**'));
for (const [perm, words] of [['INTERNET', 'INTERNET'], ['ACCESS_NETWORK_STATE', 'network state'], ['FOREGROUND_SERVICE', 'foreground service'], ['POST_NOTIFICATIONS', 'notifications'], ['USE_EXACT_ALARM', 'exact alarm'], ['RECEIVE_BOOT_COMPLETED', 'boot completed']])
  check('README Permissions line names ' + perm, perms.includes(perm) && priv.slice(0, priv.indexOf('\n')).includes(words), 'missing "' + words + '"');
check('README says no location, contacts, storage, camera, microphone', priv.slice(0, priv.indexOf('\n')).includes('No location, contacts, storage, camera or microphone'));
check('manifest has no location/contacts/storage/camera/microphone/phone/accounts/all-packages permission', !/LOCATION|CONTACTS|STORAGE|CAMERA|RECORD_AUDIO|READ_PHONE|GET_ACCOUNTS|QUERY_ALL_PACKAGES|READ_MEDIA/.test(man));
// 2. Backup
check('allowBackup="false"', /android:allowBackup="false"/.test(man) && readme.includes('allowBackup="false"'));
const dx = rd('app/src/main/res/xml/data_extraction_rules.xml');
for (const sec of ['cloud-backup', 'device-transfer']) { const b = (dx.match(new RegExp('<' + sec + '>([\\s\\S]*?)</' + sec + '>')) || [])[1] || ''; const dom = [...b.matchAll(/<exclude domain="(\w+)"/g)].map(m => m[1]).sort(); check('data extraction rules exclude every domain in ' + sec, JSON.stringify(dom) === JSON.stringify(['database', 'device_file', 'device_root', 'external', 'file', 'root', 'sharedpref']) && !/<include/.test(b), dom.join(',')); }
check('manifest references the data extraction rules', /android:dataExtractionRules="@xml\/data_extraction_rules"/.test(man));
// 3. No analytics / crash reporting / ads / extra network library: imports
const okImport = /^(android|androidx|kotlin|kotlinx|java|javax|org\.json|org\.bouncycastle|com\.ytfocus)\./;
// okio is not a direct dependency: it comes with DataStore. Allowed ONLY as okio.source + okio.buffer in data/Settings.kt, which read the local settings file (PreferencesSerializer.readFrom); no okio network or socket API.
const okioLocalRead = (f, imp) => /(^|\/)data\/Settings\.kt$/.test(f) && (imp === 'okio.buffer' || imp === 'okio.source');
const badImports = []; for (const f of files) for (const m of src[f].matchAll(/^import ([\w.]+)/gm)) if (!okImport.test(m[1]) && !okioLocalRead(f, m[1])) badImports.push(f.replace(J, '') + ': ' + m[1]);
check('every Kotlin import is android/androidx/kotlin/java/org.json/bouncycastle/own code', badImports.length === 0, badImports.slice(0, 5).join('; '));
const badApi = /(Crashlytics|FirebaseApp|Sentry|Bugsnag|Analytics|AdView|MobileAds|OkHttp|Retrofit|WebView|setDefaultUncaughtExceptionHandler|UncaughtExceptionHandler)/;
const hits = files.filter(f => badApi.test(code[f]));
check('no analytics, ads, crash-report, WebView or uncaught-exception-handler API in the code', hits.length === 0, hits.join(', '));
check('README says no crash-reporting library and no uncaught-exception handler', readme.includes('There is no crash-reporting library and no uncaught-exception handler.'));
check('README says no account, no analytics, no ads, no crash reporting', readme.includes('There is no account, no analytics, no ads and no crash reporting.'));
// 4. Network targets: URL literals and who opens sockets to the outside
const urlHosts = new Set(); for (const f of files) for (const m of code[f].matchAll(/"(https?):\/\/([A-Za-z0-9.-]+)/g)) urlHosts.add(m[2]);
const allowHosts = ['raw.githubusercontent.com', 'cdn.jsdelivr.net', 'api.github.com', 'play.google.com'];
const extra = [...urlHosts].filter(h => !allowHosts.includes(h));
check('URL literals in code name only the filter-list hosts and the Play store page', extra.length === 0, 'extra: ' + extra.join(','));
for (const h of ['raw.githubusercontent.com', 'cdn.jsdelivr.net', 'api.github.com']) check('README names ' + h, readme.includes(h));
const urlOpeners = files.filter(f => /URL\(/.test(code[f]) && /openConnection/.test(code[f]));
check('only FilterList.kt opens a URL connection', JSON.stringify(urlOpeners) === JSON.stringify([J + 'inject/FilterList.kt']), urlOpeners.join(','));
check('no User-Agent is set in the code', files.every(f => !/User-Agent/i.test(code[f])));
const dns = code[J + 'vpn/YtVpnService.kt'].match(/UPSTREAM_DNS = listOf\(([^)]*)\)/);
check('upstream DNS is 8.8.8.8 then 1.1.1.1 and README says so', !!dns && /"8\.8\.8\.8", "1\.1\.1\.1"/.test(dns[1]) && readme.includes('8.8.8.8') && readme.includes('1.1.1.1'));
check('proxy listens on loopback only, on a port the OS picks (README)', /internal fun bindLoopback\(backlog: Int = 64\): ServerSocket = ServerSocket\(0, backlog, InetAddress\.getByName\("127\.0\.0\.1"\)\)/.test(code[J + 'proxy/ProxyServer.kt']) && !/PROXY_PORT/.test(code[J + 'vpn/YtVpnService.kt']) && readme.includes('on a port the OS picks when it starts'));
check('proxy needs a per-process random token', /SecureRandom\(\)\.nextBytes/.test(code[J + 'proxy/ProxyAuth.kt']) && readme.includes('random per-process token'));
const inj = rd('app/src/main/assets/injection.js');
check('injection.js is present and non-trivial (an empty file would pass the beacon check vacuously)', inj.length > 10000, inj.length + ' bytes');
check('page script sends only a relative beacon (answered by the proxy, never upstream)', !/(fetch\(|XMLHttpRequest|WebSocket|https?:\/\/(?!www\.w3\.org))/.test(inj.replace(/\/\/.*$/gm, '')) && /startsWith\("\/__ytf_canary"\)/.test(code[J + 'proxy/Http1.kt']));
// 5. Files and logs
const w = files.filter(f => /FileWriter|appendText|printWriter|openFileOutput/.test(code[f]));
check('no log file writer (no FileWriter/appendText/printWriter/openFileOutput)', w.length === 0, w.join(','));
check('only the TUN descriptor and filters/CA files are written (FileOutputStream only in the VPN code)', files.filter(f => /FileOutputStream\(/.test(code[f])).every(f => f.startsWith(J + 'vpn/')));
check('CA key is a private file files/ca/key.der (README)', /File\(ctx\.applicationContext\.filesDir, "ca"\)/.test(code[J + 'proxy/Certs.kt']) && /File\(dir, "key\.der"\)/.test(code[J + 'proxy/Certs.kt']) && readme.includes('files/ca/key.der'));
check('Debug logs only in a debuggable build (Dbg)', /FLAG_DEBUGGABLE/.test(code[J + 'Dbg.kt']));
// 6. Gradle dependencies
if (ex('app/build.gradle.kts')) { const g = rd('app/build.gradle.kts'); const dep = (g.match(/dependencies \{[\s\S]*$/) || [''])[0]; check('Gradle dependencies hold no analytics, crash, ads, network or google-services library', !/firebase|crashlytics|sentry|bugsnag|analytics|admob|play-services|okhttp|retrofit|volley|ktor|google-services|appcenter|datadog/i.test(dep + g.match(/plugins \{[\s\S]*?\}/)));
} else console.log('SKIP gradle dependency check (app/build.gradle.kts not in this tree)');
console.log((fail ? 'FAILED ' : 'PASSED ') + ok + ' ok, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
