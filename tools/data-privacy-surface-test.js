'use strict';
/* data-and-privacy-surface-audit: pins that complement privacy-sweep-test.js and gap-privacy-test.js
   (they cover hosts, logs through Dbg, exports, analytics, permission allowlist, backup). New here:
   request headers, per-permission use, notification text, who writes files, which files hold user text,
   raw Log with a Throwable. Source text only: NOT COMPILED, NOT RUN. Comments stripped, whitespace removed. */
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : [path.join(d, e.name)]);
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/(^|[^:])\/\/.*$/gm, '$1').replace(/\s+/g, '');
const src = walk(path.join(R, 'app/src/main/java')).filter(f => f.endsWith('.kt')).map(f => ({ f: path.relative(path.join(R, 'app/src/main/java/com/ytfocus/app'), f), t: strip(fs.readFileSync(f, 'utf8')) }));
const all = src.map(s => s.t).join('\n');
const of = n => src.find(s => s.f === n).t;
const MAN = fs.readFileSync(path.join(R, 'app/src/main/AndroidManifest.xml'), 'utf8');
let pass = 0, fail = 0;
const ok = (n, c) => { if (c) { pass++; console.log('PASS ' + n); } else { fail++; console.log('FAIL ' + n); } };
const sites = (re) => src.flatMap(s => (s.t.match(re) || []).map(m => s.f + ' ' + m));

/* 1. what leaves the app: request headers */
const headers = sites(/setRequestProperty\([^)]*\)/g);
ok('only request header set by app code: If-None-Match', headers.length === 1 && /If-None-Match/.test(headers[0]));
ok('no addRequestProperty and no Authorization/Cookie/User-Agent set on the filter fetch', !/addRequestProperty/.test(all) && !/setRequestProperty\("(Authorization|Cookie|User-Agent|Referer)"/i.test(all));
ok('filter fetch URLs carry no query string', !/raw\.githubusercontent\.com[^"]*\?|jsdelivr\.net[^"]*\?|api\.github\.com[^"]*\?/.test(all));
ok('only three public hosts are fetched (raw.githubusercontent, jsdelivr, api.github.com)', (() => {
  const hs = new Set([...all.matchAll(/https:\/\/([a-z0-9.\-]+)\//g)].map(m => m[1]).filter(h => !/play\.google\.com|developers\.cloudflare\.com|www\.w3\.org|schemas/.test(h)));
  return [...hs].sort().join() === 'api.github.com,cdn.jsdelivr.net,raw.githubusercontent.com'; })());
ok('no DoH client (DohBlock only blocks)', !/application\/dns-message/.test(all) && /DohBlock/.test(all));
/* 2. permissions: each declared one has a use site */
const use = {
  INTERNET: /ServerSocket|HttpURLConnection/, ACCESS_NETWORK_STATE: /ConnectivityManager/, FOREGROUND_SERVICE: /startForeground\(/,
  FOREGROUND_SERVICE_SYSTEM_EXEMPTED: /FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED/, FOREGROUND_SERVICE_SPECIAL_USE: /FOREGROUND_SERVICE_TYPE_SPECIAL_USE/,
  POST_NOTIFICATIONS: /Notification\.Builder/, USE_EXACT_ALARM: /setExactAndAllowWhileIdle/, SCHEDULE_EXACT_ALARM: /canScheduleExactAlarms/, RECEIVE_BOOT_COMPLETED: /BOOT_COMPLETED/
};
const declared = [...MAN.matchAll(/uses-permission android:name="android\.permission\.(\w+)"/g)].map(m => m[1]);
ok('declared permissions are exactly the nine', declared.sort().join() === Object.keys(use).sort().join());
for (const p of Object.keys(use)) ok('permission ' + p + ' has a use site', use[p].test(all) || (p === 'RECEIVE_BOOT_COMPLETED' && /BOOT_COMPLETED/.test(MAN)));
ok('SCHEDULE_EXACT_ALARM capped at API 32 (USE_EXACT_ALARM covers 33+)', /SCHEDULE_EXACT_ALARM" android:maxSdkVersion="32"/.test(MAN));
/* 3. notifications: text only from string resources */
const texts = sites(/set(ContentTitle|ContentText|SubText|Ticker)\([^)]*\)\)?/g);
ok('notification title/text args are all getString(R.string.*) or a resource id', texts.length >= 6 && texts.every(t => /getString\(/.test(t)));
ok('bigText args are getString; no setSubText / setTicker / Toast', sites(/bigText\([^)]*\)\)?/g).every(t => /getString\(|\bt\)/.test(t)) && !/setSubText|setTicker|Toast\.makeText/.test(all));
/* 4. what is written to disk */
const writers = sites(/\.(writeText|writeBytes|appendText|copyTo)\(|FileWriter|openFileOutput|bufferedWriter/g).map(x => x.split(' ')[0]);
/* SelectorHealth.kt keeps a sample of the page YouTube served (markup only, 24 KiB, newest 8) under filesDir/selector-health, for
   diagnosing a renamed selector. It never leaves the app: no upload, no network, and no keyword or topic text is written there. */
const wl = ['inject/FilterList.kt', 'proxy/Certs.kt', 'data/Settings.kt', 'inject/SelectorHealth.kt'];
ok('file writers are only FilterList (list), Certs (CA), Settings (corrupt copy), SelectorHealth (page sample)', writers.every(w => wl.includes(w)));
ok('selector-health holds page markup only (no keyword, topic or channel text)',
  !/keyword|topic|channelName|blockedChannel|CFG\./i.test(of('inject/SelectorHealth.kt')) && /SAMPLE_MAX/.test(of('inject/SelectorHealth.kt')));
const spUsers = [...new Set(sites(/getSharedPreferences\(/g).map(x => x.split(' ')[0]))].sort();
ok('SharedPreferences users: watchdog/always-on/language/setup flags only', spUsers.join() === 'L10n.kt,proxy/Certs.kt,ui/SetupFlow.kt,ui/SetupScreen.kt,vpn/AlwaysOn.kt,vpn/Watchdog.kt');
ok('those files never mention keyword/topic/channel', ['L10n.kt', 'proxy/Certs.kt', 'ui/SetupFlow.kt', 'ui/SetupScreen.kt', 'vpn/AlwaysOn.kt', 'vpn/Watchdog.kt'].every(f => !/keyword|topic|channelName|blockedChannel/i.test(of(f))));
ok('cacheDir holds only the filter-list undo copy', sites(/cacheDir/g).every(s => /inject\/FilterList\.kt/.test(s)) && /File\(ctx\.cacheDir,"filters-undo"\)/.test(of('inject/FilterList.kt')));
ok('filter list files hold the signed list only (json, sig, etag, checked, success, prev)', /"filters\.json"/.test(of('inject/FilterList.kt')) && !/history|watched|visited/i.test(of('inject/FilterList.kt')));
/* 5. keyword-bearing copy: the corrupt-settings copy (documented in results.md, not in README) */
const S = of('data/Settings.kt');
ok('damaged settings file is copied beside itself and the newest 3 kept', /from\.copyTo\(to,overwrite=true\)/.test(S) && /try\{copy\(file,dest\)\}catch\(e:Throwable\)\{dest\.delete\(\);throwe\}/.test(S) && /drop\(3\)/.test(S));
ok('nothing else deletes the .corrupt- copies (no clear/wipe path)', (all.match(/corrupt-/g) || []).length === (S.match(/corrupt-/g) || []).length);
/* 6. raw Log with a Throwable: only lifecycle code, never network code (exception text can hold a host) */
const rawThrow = sites(/(?<![\w.])(?:android\.util\.)?Log\.[wei]\([^;{}]*,(?:e|it)\)/g);
ok('raw Log with Throwable appears only in YtVpnService.kt', rawThrow.length >= 8 && rawThrow.every(s => /^vpn\/YtVpnService\.kt /.test(s)));
ok('proxy/ and inject/ code has no raw Log call at all', !src.filter(s => /^(proxy|inject)\//.test(s.f)).some(s => /(?<![\w.])Log\.[diwev]\(/.test(s.t.replace(/android\.util\.Log\.[iw]\("YTF-CA"/g, ''))));
ok('release-visible Certs lines carry counts and class names only', /Log\.i\("YTF-CA","isCaInstalledtotal=\$\{scan\.total\}user=\$\{scan\.userAliases\}matched=\$\{scan\.matched\}errors=\$\{scan\.errors\}"\)/.test(of('proxy/Certs.kt')) && /isCaInstalledfailed:"\+e\.javaClass\.simpleName/.test(of('proxy/Certs.kt')));
/* 7. docs: the corrupt-settings copy is told to the reader (EN + VI), and the exact-alarm Play policy note exists with its sources */
const rd = f => fs.readFileSync(path.join(R, f), 'utf8');
const priv = t => (t.split(/^## (?:Privacy|Quyền riêng tư)\s*$/m)[1] || '').split(/^## /m)[0];
const PEN = priv(rd('README.md')), PVI = priv(rd('README.vi.md'));
ok('README Privacy (EN) says a damaged settings file leaves up to 3 copies that can hold keywords', /damaged/i.test(PEN) && /up to 3 cop/i.test(PEN) && /keywords/i.test(PEN.split(/\n- /).find(b => /up to 3 cop/i.test(b)) || ''));
ok('README Privacy (VI) says the same', /hỏng/.test(PVI) && /tối đa 3 bản sao/.test(PVI) && /từ khóa/.test(PVI.split(/\n- /).find(b => /tối đa 3 bản sao/.test(b)) || ''));
ok('Privacy bullet count still equal EN/VI', (PEN.match(/^- /gm) || []).length === (PVI.match(/^- /gm) || []).length);
const XD = fs.existsSync(path.join(R, 'docs/EXACT_ALARM_PLAY_POLICY.md')) ? rd('docs/EXACT_ALARM_PLAY_POLICY.md') : '';
ok('docs/EXACT_ALARM_PLAY_POLICY.md names USE_EXACT_ALARM, SCHEDULE_EXACT_ALARM and the Play policy link', /USE_EXACT_ALARM/.test(XD) && /SCHEDULE_EXACT_ALARM/.test(XD) && /support\.google\.com\/googleplay\/android-developer\/answer\/9888170/.test(XD) && /developer\.android\.com\/develop\/background-work\/services\/alarms/.test(XD));
ok('RELEASING.md describes APK release by the coordinator and no Play upload step', /builds and signs the APK/.test(rd('RELEASING.md')) && !/Play Console|play\.google\.com\/console/i.test(rd('RELEASING.md')));
/* mutation self-tests */
const mut = (re, text) => re.test(text);
ok('MUTATION: an Authorization header is caught', /setRequestProperty\("(Authorization|Cookie|User-Agent|Referer)"/i.test(all + 'c.setRequestProperty("Authorization","x")'));
ok('MUTATION: a second request header is caught', (headers.concat(['x setRequestProperty("X-Id",id)'])).length !== 1);
ok('MUTATION: a notification text built from a variable is caught', !(['setContentText(c.getString(R.string.a))', 'setContentText(title)'].every(t => /getString\(/.test(t))));
ok('MUTATION: a new file writer in the proxy is caught', !['inject/FilterList.kt', 'proxy/Certs.kt', 'data/Settings.kt', 'proxy/Http1.kt'].every(w => wl.includes(w)));
ok('MUTATION: raw Log with exception in proxy code is caught', mut(/(?<![\w.])Log\.[diwev]\(/, 'Log.w("x",e)') && !/^vpn\/YtVpnService\.kt /.test('proxy/Http1.kt Log.w("x",e)'));
ok('MUTATION: README without the copy sentence is caught', !/up to 3 cop/i.test('Your settings stay in private storage.'));
ok('MUTATION: an undeclared extra permission is caught', declared.concat(['READ_CONTACTS']).sort().join() !== Object.keys(use).sort().join());
console.log(fail === 0 ? 'ALL PASS (' + pass + ')' : 'FAILURES: ' + fail + ' of ' + (pass + fail));
process.exit(fail === 0 ? 0 : 1);
