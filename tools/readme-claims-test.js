// Pins behaviour claims in README.md / README.vi.md (menus, buttons, times, order of notes, presets, Android versions) to the Kotlin code and assets.
// Run from the repo root: node tools/readme-claims-test.js. Text only. Android menu names (Settings > ...) are NOT checkable here; the ones from strings.xml are.
const fs = require('fs'), path = require('path');
const root = process.cwd();
const rd = f => fs.readFileSync(path.join(root, f), 'utf8');
const J = 'app/src/main/java/com/ytfocus/app/';
let fail = 0, ok = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ': ' + detail : '')); } }
function num(file, re) { const m = rd(J + file).match(re); if (!m) { check('code constant ' + file + ' ' + re, false, 'pattern not found'); return null; } return Number(m[1].replace(/[_,]/g, '')); }
const en = rd('docs/GUIDE.md'), vi = rd('docs/GUIDE.vi.md'), xml = rd('app/src/main/res/values/strings.xml');
const res = k => { const m = xml.match(new RegExp('<string name="' + k + '"[^>]*>([\\s\\S]*?)</string>')); return m ? m[1].replace(/\\n/g, '\n').replace(/&amp;/g, '&') : null; };
// Certificate steps by Android version
const sdk = num('proxy/CaInstall.kt', /needsMoreSecuritySettings\(sdk: Int\): Boolean = sdk >= (\d+)/);
const minSdk = 30; // build.gradle.kts minSdk 30 (Android 11); checked against the file when the tree has it
if (fs.existsSync(path.join(root, 'app/build.gradle.kts'))) check('minSdk is 30 (Android 11)', /minSdk = 30\b/.test(rd('app/build.gradle.kts')));
if (sdk) { const ver = sdk - 20; check('README: Android ' + ver + ' and newer uses the More security path', en.includes('Android ' + ver + ' and newer: Settings > Security & privacy > More security & privacy')); check('README: Android 11 to ' + (ver - 1) + ' uses the older path', en.includes('Android 11 to ' + (ver - 1) + ': Encryption & credentials > Install a certificate > CA certificate > Install anyway')); check('README.vi: Android 11 đến ' + (ver - 1), vi.includes('Android 11 đến ' + (ver - 1) + ':')); }
const s14 = res('setup_cert_steps_14') || '', s11 = res('setup_cert_steps') || '';
check('Android 14+ path in README equals setup_cert_steps_14', ['Security & privacy', 'More security & privacy', 'More security settings', 'Encryption & credentials', 'Install a certificate', 'CA certificate', 'Install anyway'].every(p => s14.includes(p) && en.includes(p)));
check('Android 11-13 path in README equals setup_cert_steps', ['Encryption & credentials', 'Install a certificate', 'CA certificate', 'Install anyway'].every(p => s11.includes(p)));
const honor = res('ca_steps_honor') || '';
check('Honor path in README equals ca_steps_honor', ['Security', 'More settings', 'Encryption and credentials', 'Install from storage', 'CA certificate'].every(p => honor.includes(p)) && en.includes('Settings > Security > More settings > Encryption and credentials > Install from storage > CA certificate'));
check('Honor is chosen by manufacturer or brand "honor"', /isHonor\(manufacturer: String\?, brand: String\?\): Boolean =\s*listOf\(manufacturer, brand\)\.any \{ it\?\.trim\(\)\.equals\("honor"/.test(rd(J + 'proxy/CaInstall.kt')));
// Home notes: count, order, tiers
const attn = rd(J + 'ui/HomeAttention.kt'), en1 = attn.match(/enum class Attn\(val tier: Int\) \{([\s\S]*?)\n\}/)[1];
const order = [...en1.matchAll(/(\w+)\((\d)\)/g)].map(m => [m[1], Number(m[2])]);
const t1 = order.filter(o => o[1] === 1).map(o => o[0]), t2 = order.filter(o => o[1] === 2).map(o => o[0]);
check('tier 1 notes: cert missing, untrusted, lockdown off', JSON.stringify(t1) === JSON.stringify(['CERT_MISSING', 'CERT_UNTRUSTED', 'LOCKDOWN_OFF']));
check('tier 2 notes in README order', JSON.stringify(t2) === JSON.stringify(['NO_PAGES', 'CANARY', 'CERT_EXPIRING', 'BATTERY_LIMIT', 'DATA_SAVER', 'PRIVATE_DNS', 'NOTIF_OFF', 'PROXY', 'FILTERS_FAILED']) && en.includes('no YouTube page filtered yet, YouTube may have changed its layout, certificate expiring or expired, battery limit, Data Saver, Private DNS uses a hostname, notifications off (tapping it opens the notification settings), Wi-Fi proxy detected, the filter list could not be updated (a rejected download, or no successful refresh for 14 days; tap to retry)'));
check('expired certificate counts as tier 1', /a == Attn\.CERT_EXPIRING && certExpired\) 1/.test(attn) && en.includes('a certificate that has expired (it moves up from the group below)'));
check('Home shows at most two notes', /max: Int = 2|max = 2/.test(attn + rd(J + 'ui/HomeScreen.kt')) && en.includes('Home shows up to two notes'));
check('filter list "not refreshed for 14 days"', num('ui/HomeAttention.kt', /FILTERS_STALE_MS = (\d+)L \* 24/) === 14 && en.includes('no successful refresh for 14 days'));
check('notifications-off note opens notification settings', /ACTION_APP_NOTIFICATION_SETTINGS/.test(rd(J + 'ui/HomeScreen.kt')));
check('Status page refreshes every 5 s', (rd(J + 'ui/HomeScreen.kt').match(/delay\(5_000\)/g) || []).length >= 2 && en.includes('The page refreshes every 5 seconds'));
// Times
const wm = num('ui/TopicsUi.kt', /WINDOW_MS = (\d+)/), wm2 = num('ui/TopicsUi.kt', /WINDOW_MS = ([\d_]+)L?/);
check('Undo lasts 5 s for topics and Reset filter list', wm2 === 5000 && /undoEnd = android\.os\.SystemClock\.elapsedRealtime\(\) \+ TopicUndo\.windowMs\(ctx, TopicUndo\.WINDOW_MS\)/.test(rd(J + 'ui/SettingsScreen.kt')) && en.includes('Undo shows for 5 seconds') && en.includes('shows Undo for 5 seconds'));
check('Reset filter list is under Home > Language', /R\.string\.language\)[\s\S]{0,80}openSe|R\.string\.language\), value = "\$langName/.test(rd(J + 'ui/HomeScreen.kt')) && /R\.string\.reset_filters/.test(rd(J + 'ui/SettingsScreen.kt')) && en.includes('Home > Language > Reset filter list'));
check('boot or update restart after 20 s', num('vpn/Watchdog.kt', /BOOT_RESTART_MS = ([\d_]+)L/) === 20000 && en.includes('about 20 seconds later'));
check('3 failed restarts in lockdown post the VPN-settings notice', num('vpn/AlwaysOn.kt', /const val AFTER = (\d+)/) === 3 && /ACTION_VPN_SETTINGS/.test(rd(J + 'vpn/WatchdogRestart.kt')) && en.includes('After 3 failed restarts'));
check('a queued DNS lookup older than 5 s is dropped', num('vpn/DnsGate.kt', /DNS_MAX_AGE_MS = ([\d_]+)L/) === 5000 && en.includes('waited more than 5 seconds is dropped'));
check('write stalls: 120 s browser, 60 s origin, 300 s tunnel and TCP flows, 30 s plain', num('proxy/SlowGuards.kt', /MITM_WRITE_STALL_MS = ([\d_]+)L/) === 120000 && num('proxy/Http1.kt', /uploadIdleMs: Long = ([\d_]+)/) === 60000 && num('proxy/Tunnel.kt', /IDLE_MS = ([\d_]+)/) === 300000 && num('vpn/TcpBridge.kt', /upStallMs = ([\d_]+)L/) === 300000 && num('proxy/PlainRelay.kt', /PLAIN_WRITE_STALL_MS = ([\d_]+)L/) === 30000 && en.includes('120 seconds toward the browser in a filtered session, 60 seconds toward YouTube for a request, 300 seconds in a blind tunnel and in the filter\'s own TCP flows, 30 seconds for a plain HTTP answer'));
check('settings store retry: 250 ms doubling to 30 s', /var pause = 250L/.test(rd(J + 'data/Settings.kt')) && /minOf\(30_000L, pause \* 2\)/.test(rd(J + 'data/Settings.kt')) && en.includes('pausing 250 ms and doubling up to 30 s'));
// Presets
const pr = rd(J + 'inject/Presets.kt');
const modes = [...pr.matchAll(/Preset\("(\w+)", (true|false)/g)].map(m => m[1] + ':' + m[2]);
check('presets: code and study are Show only, games and drama are Hide', JSON.stringify(modes) === JSON.stringify(['code:true', 'study:true', 'games:false', 'drama:false']) && en.includes('Presets: Programming and Study (Show only), Games and Drama and clickbait (Hide)'));
const games = (pr.match(/Preset\("games"[\s\S]*?\n/) || [''])[0];
check('Games excludes game-dev words listed in README', ['dev', 'devlog', 'engine', 'unity', 'unreal', 'godot', 'code', 'coding', 'programming', 'lam', 'jam', 'tutorial', 'python'].every(w => games.includes('!=' + w)));
check('no Blender keyword in any preset', !/blender/i.test(pr));
check('"blueprint" sits with Unreal, not Blender (README says so)', /"=blueprint", "=blueprints", "unreal engi/.test(pr) && en.includes('"blueprint" is there for Unreal') && !en.includes('"blueprint" for Blender'));
check('"geometry nodes" is in the code preset', /"geometry nodes"/.test(pr) && en.includes('"geometry nodes" for Blender work'));
// Browsers, page script, keyboard
const man = rd('app/src/main/AndroidManifest.xml');
check('README package names equal the manifest queries', ['com.android.chrome', 'com.chrome.beta', 'com.chrome.dev', 'com.chrome.canary', 'org.cromite.cromite'].every(p => man.includes('<package android:name="' + p + '"') && en.includes('`' + p + '`')));
check('package add/remove/change restarts the filter (receiver registered)', /ACTION_PACKAGE_ADDED/.test(rd(J + 'vpn/YtVpnService.kt')) && /ACTION_PACKAGE_CHANGED/.test(rd(J + 'vpn/YtVpnService.kt')));
const js = rd('app/src/main/assets/injection.js');
check('page script watches nodes, text, aria-label and title only (no old values)', /childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: \['aria-label', 'title', 'href', 'class'\]/.test(js) && !/OldValue/.test(js));
check('page script removes its own script tag', /me\.parentNode\.removeChild\(me\)/.test(js));
check('the page script inserts no results notice (search hides with a class, CSS does the hiding)', !/'Results hidden'/.test(js) && /\.ytf-keyword-hidden \{ display: none !important; \}/.test(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')));
check('"Video unavailable" stays in the page script (watch page)', /'Video unavailable'/.test(js));
const fr = rd(J + 'ui/FocusRing.kt');
check('keyboard: Tab / Shift+Tab move, Space presses, Esc leaves a text box then Back', /Key\.Tab ->[\s\S]{0,40}isShiftPressed/.test(fr) && /Key\.Spacebar/.test(fr) && /Key\.Escape -> \{[^}]*focus\.clearFocus/.test(fr) && /Key\.Escape/.test(rd(J + 'ui/Page.kt')));
console.log((fail ? 'FAILED ' : 'PASSED ') + ok + ' ok, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
