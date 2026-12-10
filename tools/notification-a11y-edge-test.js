'use strict';
/* Notification a11y edges that notification-alerts-test.js does not pin:
   the full id inventory (who shares an id), the "install again" notice
   (id 8, CA replaced), the fact that cert EXPIRING never notifies (the Home
   row only; a replaced CA is what notifies), and the action-name question
   (exactly one action exists, so no two actions can share a name).
   Source model; no device, no TalkBack, no shade run. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
const svc = rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const wd = rd('app/src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt');
const parse = x => { const o = {}; for (const m of x.matchAll(/<string\s+name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g)) o[m[1]] = m[2]; return o; };
const en = parse(rd('app/src/main/res/values/strings.xml')), vi = parse(rd('app/src/main/res/values-vi/strings.xml'));
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
T('the notification ids are exactly 1 (running), 2 (stopped / CA-failed), 3 (consent), 4, 5, 6, 7, 8 via post()', () => {
  const direct = [...svc.matchAll(/nm\.notify\((\d),/g)].map(m => +m[1]);
  assert.deepStrictEqual(direct, [1, 2, 3], 'direct ids: ' + direct.join(','));
  const ids = [...wd.matchAll(/const val (\w+_ID|ID) = (\d+)/g)].map(m => +m[2]); // ID=2 (stopped/CA-failed), CONSENT=3, NOALARM=4, LOCKDOWN=5, BROWSER=6, IPV6=7, CA_REPLACED=8
  assert.deepStrictEqual(ids.sort((a, b) => a - b), [2, 3, 4, 5, 6, 7, 8], 'post() ids: ' + ids.join(','));
  assert.ok(!/nm\.notify\((?!1,|2,|3,)/.test(svc) && (wd.match(/nm\.notify\(/g) || []).length === 1, 'a notify outside the known sites');
});
T('the "install again" notice (id 8, a replaced CA) reads "Filter needs the certificate" + the install-again text and opens Certificate', () => {
  assert.ok(/fun showCaReplaced\(ctx: Context\) = post\(ctx, CA_REPLACED_ID, R\.string\.vpn_cert_needed, R\.string\.home_cert_paused, NotifTargets\.CERT\)/.test(wd));
  assert.ok(/replacedExisting\) runCatching \{ com\.ytfocus\.app\.vpn\.StopAlert\.showCaReplaced/.test(rd('app/src/main/java/com/ytfocus/app/proxy/Certs.kt')));
  for (const k of ['vpn_cert_needed', 'home_cert_paused']) {
    assert.ok(en[k] && vi[k] && en[k].trim() && vi[k].trim(), k + ' missing a language');
    assert.ok(en[k] !== vi[k], k + ' untranslated');
  }
  assert.ok(en.vpn_cert_needed.length <= 40 && vi.vpn_cert_needed.length <= 40, 'title too long for a collapsed notice');
  assert.ok(/[.]$/.test(en.home_cert_paused.trim()) && /[.]$/.test(vi.home_cert_paused.trim()), 'text must be a full sentence in both languages');
  assert.ok(en.home_cert_paused.includes('install again'), 'EN text lost the install-again guidance');
});
T('a certificate near expiry never posts a notification (the Home row only); a REPLACED one does', () => {
  const vpnDir = ['YtVpnService.kt', 'WatchdogRestart.kt', 'Watchdog.kt', 'NotifChannels.kt', 'NotifNote.kt'].map(f => rd('app/src/main/java/com/ytfocus/app/vpn/' + f)).join('\n');
  assert.ok(!/expiring/i.test(vpnDir.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '')), 'an expiring notify appeared in the notification code');
});
T('exactly one notification action exists (Stop), so no two actions can share a name; its label is in both languages', () => {
  const all = svc + wd;
  const actions = (all.match(/addAction\(Notification\.Action\.Builder/g) || []).length;
  assert.strictEqual(actions, 1, 'actions: ' + actions);
  assert.ok(/addAction\(Notification\.Action\.Builder\(null, c\.getString\(R\.string\.stop_vpn\), stop\)\.build\(\)\)/.test(svc));
  assert.ok(en.stop_vpn && vi.stop_vpn && en.stop_vpn !== vi.stop_vpn);
});
T('every alert text posted through post() is a full sentence in EN and VI (read alone in the shade)', () => {
  const texts = ['alert_stopped_text', 'ca_failed', 'alert_consent_text', 'alert_noalarm_text', 'alert_lockdown_text', 'alert_browser_text', 'alert_ipv6_text', 'home_cert_paused'];
  for (const k of texts) {
    assert.ok(/[.]$/.test(en[k].trim()) && /[.]$/.test(vi[k].trim()), k + ' is a fragment');
  }
});
T('checks can fail', () => {
  assert.ok(!/[.]$/.test('Tap to install again'), 'fragment sample must fail the sentence rule');
  assert.deepStrictEqual([1, 2], [1, 2]);
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
