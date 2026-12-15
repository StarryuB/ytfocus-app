/* browser-variants: Browsers.ALLOWED, the manifest <queries>, the README claims and
   docs/BROWSERS.md must agree on which apps are filtered and why. Pure node. */
const fs = require('fs'); const path = require('path');
const R = p => fs.readFileSync(path.join(__dirname, '..', p), 'utf8');
let f = 0; const ok = (n, c) => { if (!c) { f++; console.log('FAIL', n); } else console.log('PASS', n); };

/* lane/rc-browsers: the catalog is every browser the picker offers; which of them the tun covers is the user's choice. */
const PKGS = ['com.android.chrome', 'com.chrome.beta', 'com.chrome.dev', 'com.chrome.canary', 'org.cromite.cromite',
  'com.brave.browser', 'com.microsoft.emmx', 'com.vivaldi.browser', 'com.sec.android.app.sbrowser', 'com.opera.browser',
  'org.mozilla.firefox', 'org.mozilla.firefox_beta', 'org.mozilla.fenix'];

const kt = R('app/src/main/java/com/ytfocus/app/vpn/Browsers.kt');
const ktPkgs = [...kt.matchAll(/"(com\.[^"]+|org\.[^"]+)"/g)].map(m => m[1]);
ok('Browsers.kt CATALOG lists exactly the thirteen packages', PKGS.every(p => ktPkgs.includes(p)) && ktPkgs.length === PKGS.length);

const mf = R('app/src/main/AndroidManifest.xml');
function manifestPkgs(text) {
  const q = text.match(/<queries>([\s\S]*?)<\/queries>/); if (!q) return null;
  return [...q[1].matchAll(/android:name="([^"]+)"/g)].map(m => m[1]);
}
function sameSet(a, b) { return !!a && !!b && a.length === b.length && a.every(x => b.includes(x)); }
ok('manifest <queries> matches Browsers.ALLOWED', sameSet(manifestPkgs(mf), PKGS));

const svc = R('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
ok('YtVpnService routes per app (addAllowedApplication)', svc.includes('addAllowedApplication'));

const str = R('app/src/main/res/values/strings.xml');
const bm = (str.match(/<string name="browser_missing">([^<]*)<\/string>/) || [])[1] || '';
ok('browser_missing names no brand (the covered set is the user picker)', bm.includes('No browser YTFocus can filter is installed') && !bm.includes('Cromite'));

const rd = R('README.md'), rv = R('README.vi.md');
ok('README EN: the picker decides which browsers are filtered', rd.includes('Only the browsers you turn on are filtered'));
ok('README VI: same claim', rv.includes('Chỉ những trình duyệt bạn bật mới được lọc'));

const ROWS = [
  ['Chrome (stable)', true], ['Chrome Beta/Dev/Canary', true], ['Cromite', true],
  ['Firefox', true], ['Brave', true], ['Edge', true], ['Samsung Internet', true],
  ['Vivaldi', true], ['Opera', true], ['DuckDuckGo', false], ['WebView', false], ['YouTube app', false]
];
function checkTable(text) {
  const bad = [];
  const body = text.split('\n').filter(l => l.startsWith('|'))
    .map(l => l.split('|').slice(1, -1).map(c => c.trim()))
    .filter(r => r.length >= 5 && r[0] !== 'Browser' && !/^-+$/.test(r[0]));
  for (const [name, allowed] of ROWS) {
    const row = body.find(r => r[0].startsWith(name));
    if (!row) { bad.push('missing row ' + name); continue; }
    const flag = row[1].toLowerCase();
    if (allowed && !flag.startsWith('yes')) bad.push(name + ' should be in-list');
    if (!allowed && !flag.startsWith('no')) bad.push(name + ' should be out-of-list');
    if (!row[4]) bad.push(name + ' has no sources cell');
  }
  return bad;
}
const bd = R('docs/BROWSERS.md');
ok('BROWSERS.md covers all 12 apps and the In-list column matches the code', checkTable(bd).length === 0);
ok('BROWSERS.md DuckDuckGo row cites the WebView evidence', bd.includes('duckduckgo/Android/issues/834') && bd.includes('duckduckgo/Android/issues/7128'));
ok('BROWSERS.md WebView row cites the API-24 user-CA default', bd.includes('developer.android.com/privacy-and-security/security-config'));
ok('BROWSERS.md YouTube app row: bypass, neither blocked nor tunnelled', /YouTube app[^\n]*never enters the VPN/.test(bd));
ok('BROWSERS.md Chrome row cites the QUIC/HTTP3 rollout', bd.includes('blog.chromium.org/2020/10/chrome-is-deploying-http3-and-ietf-quic.html'));

ok('mutation: a dropped row is detected', checkTable(bd.split('\n').filter(l => !l.startsWith('| DuckDuckGo')).join('\n')).some(e => e.includes('DuckDuckGo')));
ok('mutation: a flipped In-list cell is detected', checkTable(bd.replace('| Firefox | yes', '| Firefox | no')).some(e => e.includes('Firefox')));
ok('mutation: a manifest without Canary mismatches', !sameSet(manifestPkgs(mf.replace('        <package android:name="com.chrome.canary" />\n', '')), PKGS));

process.exit(f ? 1 : 0);
