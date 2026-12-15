// README item 4 (EN + VI) restart timings must match the constants in Watchdog.kt / RebuildGate.kt.
// Pinned: running tick (RUNNING_MS), lockdown tick (INTERVAL_MS), back-off 1,2,4,8,10 min (INTERVAL_MS << n, cap MAX_MS), boot restart (BOOT_RESTART_MS),
// "a few seconds" (RESTART_MS first crash, SOON_MS swipe-away: both must stay <= 5 s). Plus EN and VI carry the same numbers in the same order.
// Self-test: the same checker is run on mutated constants and on mutated README text and must report failures (so a green run is not vacuous).
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
function constMs(src, name) {
  const m = strip(src).match(new RegExp('\\bconst\\s+val\\s+' + name + '\\s*=\\s*([0-9_]+(?:\\s*\\*\\s*[0-9_]+)*)L'));
  if (!m) throw new Error('constant not found: ' + name);
  return m[1].split('*').map(x => parseInt(x.replace(/_/g, ''), 10)).reduce((a, b) => a * b, 1);
}
function loadConsts() {
  const wd = rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt'), rg = rd('app/src/main/java/com/ytfocus/app/vpn/RebuildGate.kt');
  return { INTERVAL_MS: constMs(wd, 'INTERVAL_MS'), MAX_MS: constMs(wd, 'MAX_MS'), RUNNING_MS: constMs(wd, 'RUNNING_MS'),
           BOOT_RESTART_MS: constMs(wd, 'BOOT_RESTART_MS'), SOON_MS: constMs(wd, 'SOON_MS'), RESTART_MS: constMs(rg, 'RESTART_MS') };
}
const item4 = (t, pre) => { const l = t.split('\n').filter(x => x.startsWith(pre)); if (l.length !== 1) throw new Error('item 4 not unique: ' + pre + ' ' + l.length); return l[0]; };
const min = ms => ms / 60000;
function backoff(c) { const o = []; for (let n = 0; ; n++) { const v = Math.min(c.MAX_MS, c.INTERVAL_MS * 2 ** n); o.push(min(v)); if (v >= c.MAX_MS) return o; } }
function check(c, en, vi) {
  const f = []; const need = (lang, s, what) => { if (!(lang === 'EN' ? en : vi).includes(s)) f.push(lang + ' missing ' + JSON.stringify(s) + ' (' + what + ')'); };
  const b = backoff(c); const last = b[b.length - 1], init = b[0], mid = b.slice(1, -1);
  if (c.RESTART_MS > 5000 || c.SOON_MS > 5000) f.push('"a few seconds" no longer holds: RESTART_MS=' + c.RESTART_MS + ' SOON_MS=' + c.SOON_MS);
  need('EN', 'up to ' + min(c.RUNNING_MS) + ' minutes later', 'RUNNING_MS');
  need('VI', 'chậm nhất ' + min(c.RUNNING_MS) + ' phút sau', 'RUNNING_MS');
  need('EN', '(up to ' + min(c.INTERVAL_MS) + ' minute with', 'lockdown INTERVAL_MS');
  need('VI', 'chậm nhất ' + min(c.INTERVAL_MS) + ' phút.', 'lockdown INTERVAL_MS');
  need('EN', 'grow from ' + init + ' to ' + mid.join(', ') + ' and then ' + last + ' minutes', 'back-off');
  need('VI', 'tăng từ ' + init + ' phút lên ' + mid.join(', ') + ' rồi ' + last + ' phút', 'back-off');
  need('EN', 'tries every minute', 'lockdown INTERVAL_MS'); need('VI', 'mỗi phút khi bật', 'lockdown INTERVAL_MS');
  if (c.INTERVAL_MS !== 60000) f.push('INTERVAL_MS is no longer 1 minute: the "every minute" wording needs review');
  need('EN', 'about ' + c.BOOT_RESTART_MS / 1000 + ' seconds later', 'BOOT_RESTART_MS');
  need('VI', 'khoảng ' + c.BOOT_RESTART_MS / 1000 + ' giây', 'BOOT_RESTART_MS');
  need('EN', 'within a few seconds', 'RESTART_MS/SOON_MS'); need('VI', 'sau vài giây', 'RESTART_MS/SOON_MS');
  const nums = s => (s.match(/\d+/g) || []).join(',');
  const cut = (s, a, z) => s.slice(s.indexOf(a), s.indexOf(z));
  const ne = nums(cut(en, 'watchdog', 'Alerts')), nv = nums(cut(vi, 'watchdog', 'Cảnh báo'));
  if (ne !== nv) f.push('EN and VI restart sentences carry different numbers: EN ' + ne + ' vs VI ' + nv);
  return f;
}
let fail = 0, pass = 0;
const ok = (n, c) => { if (c) { pass++; console.log('ok', n); } else { fail++; console.log('FAIL', n); } };
const C = loadConsts();
const EN = item4(rd('docs/GUIDE.md'), '4. **Battery.**'), VI = item4(rd('docs/GUIDE.vi.md'), '4. **Pin.**');
console.log('constants', JSON.stringify(C), 'backoff min', backoff(C).join(','));
const real = check(C, EN, VI); real.forEach(x => console.log('  ' + x));
ok('README item 4 EN+VI match Watchdog.kt / RebuildGate.kt', real.length === 0);
// self-test: each mutation must be caught
const mut = (n, c2, en2, vi2) => ok('self-test RED: ' + n, check(c2 || C, en2 || EN, vi2 || VI).length > 0);
mut('RUNNING_MS 7 min', Object.assign({}, C, { RUNNING_MS: 7 * 60000 }));
mut('MAX_MS 15 min', Object.assign({}, C, { MAX_MS: 15 * 60000 }));
mut('BOOT_RESTART_MS 30 s', Object.assign({}, C, { BOOT_RESTART_MS: 30000 }));
mut('RESTART_MS 9 s', Object.assign({}, C, { RESTART_MS: 9000 }));
mut('SOON_MS 8 s', Object.assign({}, C, { SOON_MS: 8000 }));
mut('INTERVAL_MS 2 min', Object.assign({}, C, { INTERVAL_MS: 120000 }));
mut('EN text says 10 minutes later', null, EN.replace('up to 5 minutes later', 'up to 10 minutes later'));
mut('VI text says 1 phút first (old text)', null, null, VI.replace('chậm nhất 5 phút sau', 'sau khoảng một phút'));
mut('VI back-off drifted', null, null, VI.replace('2, 4, 8 rồi 10', '3, 6 rồi 10'));
console.log('readme-timing-pin: ' + pass + ' pass, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
