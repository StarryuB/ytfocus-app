// Alerts 1..8 (and the certificate variant of 2): what the CODE posts must equal what docs/NOTIFICATIONS.md, docs/NOTIFICATION_PARITY.md and README item 4 (EN + VI) say.
// Model is read from WatchdogRestart.kt (StopAlert.post helpers), YtVpnService.kt (ids 1, 2, 3 built by hand), NotifChannels.kt, strings.xml (values, values-vi). Docs are read last.
// Compared: title and body (EN, VI), channel and importance, tap target (Home / Home+start / Certificate page / system VPN settings), visibility, buttons.
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
let fail = 0; const ck = (n, ok, extra) => { if (!ok) { fail++; console.log('FAIL', n, extra || ''); } else console.log('ok', n); };
const J = 'app/src/main/java/com/ytfocus/app/';
const strs = lang => { const o = {}; for (const m of rd('app/src/main/res/' + lang + '/strings.xml').matchAll(/<string name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g)) o[m[1]] = m[2].replace(/\\'/g, "'").replace(/\\"/g, '"').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>'); return o; };
const EN = strs('values'), VI = strs('values-vi');
const wr = rd(J + 'vpn/WatchdogRestart.kt'), svc = rd(J + 'vpn/YtVpnService.kt'), ch = rd(J + 'vpn/NotifChannels.kt');
const ALERTS = ch.match(/const val ALERTS = "(\w+)"/)[1], INFO = ch.match(/const val INFO = "(\w+)"/)[1];
const IMPVALS = { HIGH: 4, DEFAULT: 3, LOW: 2, MIN: 1, NONE: 0 };
const impVal = name => { const m = ch.match(new RegExp(name + ' = (\\d+|NotificationManager\\.IMPORTANCE_(\\w+))')); return m ? (m[2] !== undefined ? IMPVALS[m[2]] : +m[1]) : undefined; };
const imp = { [ALERTS]: ({ 4: 'high' })[impVal('ALERTS_IMPORTANCE')], [INFO]: ({ 3: 'default' })[impVal('INFO_IMPORTANCE')] };
const RUN = svc.match(/private const val CHANNEL_ID = "(\w+)"/)[1];
const consts = {}; for (const m of wr.matchAll(/const val (\w*ID) = (\d)/g)) consts[m[1]] = +m[2];
// model
const model = {};
for (const m of wr.matchAll(/fun (show\w*)\(ctx: Context\) = post\(ctx, (\w+), R\.string\.(\w+), R\.string\.(\w+)([\s\S]*?)(?=\n\s*(?:fun|\/\*\*|const)|\n\n)/g)) {
  const id = consts[m[2]], tail = m[5];
  const tap = /target = Intent\(android\.provider\.Settings\.ACTION_VPN_SETTINGS\)/.test(tail) ? 'vpn' : /NotifTargets\.CERT/.test(tail) ? 'cert' : /start = true/.test(tail) ? 'start' : 'home';
  const e = { fn: m[1], id, title: m[3], text: m[4], channel: /info = true/.test(tail) ? INFO : ALERTS, tap, vis: 'private' };
  if (m[1] === 'showCaFailed') model.cert = e; else model[id] = e;
}
const postBody = wr.slice(wr.indexOf('private fun post('));
ck('model: helper posts ids 2,4,5,6,7,8 and the certificate variant of 2', [2, 4, 5, 6, 7, 8].every(i => model[i]) && model.cert && Object.keys(model).length === 7, Object.keys(model).join());
ck('helper: VISIBILITY_PRIVATE, autoCancel, onlyAlertOnce, BigTextStyle, no buttons', /VISIBILITY_PRIVATE/.test(postBody) && /setAutoCancel\(true\)/.test(postBody) && /setOnlyAlertOnce\(true\)/.test(postBody) && /BigTextStyle/.test(postBody) && !/addAction|Action\.Builder/.test(postBody));
const hand = (fn, nextFn) => { const i = svc.indexOf('private fun ' + fn), j = svc.indexOf(nextFn ? '\n    /*' : '\n    override fun onDestroy', i + 10); return svc.slice(i, j > i ? j : i + 2500); };
const s2 = hand('notifyStoppedIfUnexpected', true), s3 = hand('notifyConsentMissing', true);
model[2] = { ...model[2], hand: s2 }; model[3] = { id: 3, title: (s3.match(/R\.string\.(alert_consent_title)/) || [])[1], text: (s3.match(/R\.string\.(alert_consent_text)/) || [])[1], channel: /INFO_CHANNEL_ID/.test(s3) ? INFO : ALERTS, tap: /start = true/.test(s3) ? 'start' : 'home', vis: /VISIBILITY_PRIVATE/.test(s3) ? 'private' : '?' };
ck('service id 2 (own post) agrees with the helper: same title, text, channel, start tap, private', /R\.string\.alert_stopped_title/.test(s2) && /R\.string\.alert_stopped_text/.test(s2) && /ALERT_CHANNEL_ID/.test(s2) && /start = true/.test(s2) && /VISIBILITY_PRIVATE/.test(s2) && model[2].title === 'alert_stopped_title' && model[2].tap === 'start');
const rn = svc.slice(svc.indexOf('private fun buildRunningNotification'), svc.indexOf('private fun startForegroundCompat'));
model[1] = { id: 1, title: (rn.match(/setContentTitle\(c\.getString\(R\.string\.(\w+)/) || [])[1], text: null, channel: RUN, tap: 'home', vis: /VISIBILITY_SECRET/.test(rn) ? 'secret' : '?', button: (rn.match(/Action\.Builder\(null, c\.getString\(R\.string\.(\w+)\)/) || [])[1] };
ck('id 1: title notif_title, no body, running channel, SECRET, one button stop_vpn (ACTION_STOP service intent), ongoing, tap Home', model[1].title === 'notif_title' && model[1].button === 'stop_vpn' && model[1].vis === 'secret' && /ACTION_STOP/.test(rn) && /setOngoing\(true\)/.test(rn) && !/setContentText/.test(rn) && /NotifTargets\.pending\(this, NotifTargets\.HOME\)/.test(rn));
ck('every alert text exists in EN and VI', [1, 2, 3, 4, 5, 6, 7, 8].every(i => EN[model[i].title] && VI[model[i].title] && (i === 1 || (EN[model[i].text] && VI[model[i].text]))));
// docs
const nd = rd('docs/NOTIFICATIONS.md'), rowOf = id => nd.split('\n').find(l => l.startsWith('| ' + id + ' |')) || '';
const tapWord = { home: 'opens Home', start: 'starts the filter', cert: 'Certificate page', vpn: 'VPN settings' };
for (const id of [1, 2, 3, 4, 5, 6, 7, 8]) {
  const m = model[id], row = rowOf(id);
  ck('NOTIFICATIONS.md row ' + id + ': channel ' + m.channel + ' ' + (imp[m.channel] || 'low'), row.includes('`' + m.channel + '`') && row.toLowerCase().includes(m.channel === RUN ? 'low' : imp[m.channel]));
  ck('NOTIFICATIONS.md row ' + id + ': title EN and VI', row.includes('"' + EN[m.title] + '"') && row.includes('"' + VI[m.title] + '"'));
  ck('NOTIFICATIONS.md row ' + id + ': tap says "' + tapWord[m.tap] + '"', row.includes(tapWord[m.tap]));
  if (id > 1) {
    const line = nd.split('\n').find(l => l.startsWith('- ' + id + ': "'));
    ck('NOTIFICATIONS.md body ' + id + ': EN and VI equal strings.xml', !!line && line.includes('"' + EN[m.text] + '"') && line.includes('"' + VI[m.text] + '"'), line ? '' : 'no line');
  }
}
ck('NOTIFICATIONS.md row 2: certificate variant opens the Certificate page and shows ca_failed (code: showCaFailed, CERT)', model.cert.tap === 'cert' && model.cert.text === 'ca_failed' && rowOf(2).includes('Certificate page') && nd.includes('`ca_failed`'));
ck('NOTIFICATIONS.md lock screen: ids 2 to 8 private, id 1 secret (code)', /ids 2 to 8 use private visibility/.test(nd) && /Id 1 is secret/.test(nd));
ck('NOTIFICATIONS.md: only id 1 has a button (the Stop button)', /Stop button/.test(rowOf(1)));
// README item 4
// The Vietnamese twin of the guide was removed with the other Vietnamese documents; the guide is pinned once.
for (const [f, L, S] of [['docs/GUIDE.md', 'EN', EN]]) {
  const line = rd(f).split('\n').find(l => l.startsWith('4. **')) || '';
  for (const id of [2, 3, 4, 5, 6, 7, 8]) ck(f + ' item 4 names alert ' + id + ' title', line.includes('"' + S[model[id].title] + '"'));
  ck(f + ' item 4: the "Network is blocked" alert opens VPN settings, not the app (code: ACTION_VPN_SETTINGS)', model[5].tap === 'vpn' && line.includes('"' + S[model[5].title] + '" ' + (L === 'EN' ? 'opens VPN settings' : 'mở cài đặt VPN')));
}
// id 8: a replaced CA (Certs.kt caMaterial -> StopAlert.showCaReplaced), helper post, alerts channel, tap opens the Certificate page, nothing clears it but the tap
ck('code: id 8 = vpn_cert_needed / home_cert_paused, alerts channel, tap Certificate page, posted from Certs.kt when the CA was replaced', model[8] && model[8].title === 'vpn_cert_needed' && model[8].text === 'home_cert_paused' && model[8].channel === ALERTS && model[8].tap === 'cert' && /if \(load\.replacedExisting\) runCatching \{ com\.ytfocus\.app\.vpn\.StopAlert\.showCaReplaced/.test(rd(J + 'proxy/Certs.kt')));
ck('code: StopAlert.clearCaReplaced cancels id 8', /fun clearCaReplaced\(ctx: Context\) \{ runCatching \{[^}]*cancel\(CA_REPLACED_ID\)/.test(wr));
ck('code: the store scan clears id 8 when the verdict says installed (Certs.isCaInstalledOrNull)', /CaInstall\.verdict\(scan\)\.also \{ if \(it == true\) runCatching \{ com\.ytfocus\.app\.vpn\.StopAlert\.clearCaReplaced\(/.test(rd(J + 'proxy/Certs.kt')));
ck('code: nothing else cancels id 8 (Watchdog.disarm and the service do not)', !/CA_REPLACED_ID|clearCaReplaced/.test(rd(J + 'vpn/Watchdog.kt') + svc));
ck('NOTIFICATIONS.md row 8: cleared when the store scan finds the certificate installed, or the tap', /finds the certificate installed/.test(rowOf(8)) && /or the tap/.test(rowOf(8)) && !/nothing else/.test(rowOf(8)));
ck('NOTIFICATIONS.md: where-posted line 8 names the clear (Certs.kt, clearCaReplaced) and no longer says nothing clears it', /^- 8: .*clearCaReplaced/m.test(nd) && !/Nothing clears it/.test(nd));
ck('NOTIFICATIONS.md: no "left as is" note that id 8 stays after the install', !/Id 8 stays on the shade/.test(nd));
ck('NOTIFICATIONS.md: "Where each one is posted" has a line for id 8 naming Certs.kt', /^- 8: .*Certs\.kt/m.test(nd));
ck('NOTIFICATIONS.md: helper sentence covers ids 2 and 4 to 8', /Ids 2 and 4 to 8 posted by the helper use autoCancel/.test(nd));
// parity table
const pt = fs.existsSync(path.join(R, 'docs/NOTIFICATION_PARITY.md')) ? rd('docs/NOTIFICATION_PARITY.md') : '';
ck('docs/NOTIFICATION_PARITY.md exists', pt.length > 500);
for (const id of [1, 2, 3, 4, 5, 6, 7, 8]) { const row = pt.split('\n').find(l => l.startsWith('| ' + id + ' |')) || ''; ck('PARITY row ' + id + ': title EN, VI, channel, tap', row.includes(EN[model[id].title]) && row.includes(VI[model[id].title]) && row.includes('`' + model[id].channel + '`') && row.includes(tapWord[model[id].tap]) && /\| (yes|fixed) \|\s*$/.test(row)); }
const cw = pt.slice(pt.indexOf('## Cleared when'));
ck('PARITY: "Cleared when" section has rows 1 to 8', pt.includes('## Cleared when') && [1, 2, 3, 4, 5, 6, 7, 8].every(i => new RegExp('^\\| ' + i + ' \\|', 'm').test(cw)));
ck('PARITY: id 8 cleared when the store scan (isCaInstalledOrNull) finds the CA installed, or by the tap', /^\| 8 \|.*isCaInstalledOrNull.*finds the CA installed.*tap/m.test(cw));
console.log(fail ? fail + ' FAILED' : 'ALL GREEN'); process.exit(fail ? 1 : 0);
