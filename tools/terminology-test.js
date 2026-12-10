// Terminology gate. docs/TERMINOLOGY.md lists the standard EN<->VI terms; this test enforces them on every string pair.
// Rule: if the EN string (or plural item) matches a term's EN pattern, the VI string with the same key must match that term's VI pattern.
// A string that breaks the rule is red unless it is pinned in tools/terminology-exceptions.pin as "key | term | reason" (warn-list).
// A pinned exception that no longer breaks the rule is red too (remove it). The table in docs/TERMINOLOGY.md must list exactly the terms below.
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const un = s => s.replace(/&apos;|\\'/g, "'").replace(/\\"/g, '"').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/\\n/g, ' ');
const load = v => {
  const x = fs.readFileSync(path.join(R, 'app/src/main/res', v, 'strings.xml'), 'utf8'), d = {};
  for (const m of x.matchAll(/<string name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) d[m[1]] = un(m[2]);
  for (const m of x.matchAll(/<plurals name="([^"]+)">([\s\S]*?)<\/plurals>/g)) for (const i of m[2].matchAll(/<item quantity="(\w+)">([\s\S]*?)<\/item>/g)) d[m[1] + '#' + i[1]] = un(i[2]);
  return d;
};
const EN = load('values'), VI = load('values-vi');
// [EN term, VI term, EN pattern, VI pattern, sample key]
const TERMS = [
  ['filter', 'bộ lọc', /\b[Ff]ilter\b(?! (keywords|list))/, /bộ lọc/i, 'vpn_running'],
  ['filters, filter list', 'danh sách lọc', /\b[Ff]ilters\b|Filter list/, /danh sách lọc/i, 'filters_title'],
  ['topic', 'chủ đề', /\b[Tt]opics?\b/, /chủ đề/i, 'topics_title'],
  ['keyword', 'từ khóa', /\b[Kk]eywords?\b/, /từ khóa/i, 'topic_keywords'],
  ['channel', 'kênh', /\b[Cc]hannels?\b/, /kênh/i, 'topic_channels'],
  ['certificate', 'chứng chỉ', /\b[Cc]ertificates?\b/, /chứng chỉ/i, 'cert_title'],
  ['preset', 'mẫu có sẵn', /\b[Pp]resets?\b/, /mẫu có sẵn/i, 'topics_presets'],
  ['tap', 'chạm', /\bTap\b/, /\bChạm\b/, 'setup_b3'],
  ['app', 'ứng dụng', /\b[Aa]pp\b/, /ứng dụng/i, 'blocks_group_app'],
  ['browser', 'trình duyệt', /\bbrowsers?\b/i, /trình duyệt/i, 'status_doh_hint'],
  ['private DNS (Android)', 'DNS riêng tư', /\bPrivate DNS\b/, /DNS riêng tư/, 'home_private_dns_strict'],
  ['secure DNS (browser)', 'DNS bảo mật', /\b[Ss]ecure DNS\b/, /DNS bảo mật/, 'status_doh_blocked'],
  ['undo', 'hoàn tác', /\bUndo\b/, /Hoàn tác/, 'topic_undo'],
  ['hide', 'ẩn', /\bHide\b/, /(^|\s)Ẩn(\s|$)/, 't_hideShorts'],
  ['show only', 'chỉ hiện', /\b[Ss]how[ -]only\b/i, /Chỉ hiện/, 'topic_mode_show'],
  ['settings', 'cài đặt', /\b[Ss]ettings\b/, /cài đặt/i, 'setup_open_settings'],
  ['notification', 'thông báo', /\b[Nn]otifications?\b/, /thông báo/i, 't_hideNotifications'],
  ['subscriptions (YouTube tab)', 'kênh đăng ký', /\bSubscriptions\b/, /Kênh đăng ký/, 't_hideSubscriptions'],
  ['always-on VPN', 'VPN luôn bật', /\bAlways-on VPN\b/, /VPN luôn bật/, 'always_on_title'],
  ['battery', 'pin', /\b[Bb]attery\b/, /\bpin\b/i, 'setup_allow_unrestricted'],
  ['comments', 'bình luận', /\b[Cc]omments?\b/, /bình luận/i, 't_hideComments'],
  ['expire, expiry', 'hết hạn', /\b[Ee]xpir\w*\b/, /hết hạn|ngày hết hạn/i, 'cert_expires'],
  ['try again', 'thử lại', /\b[Tt]ry again\b/, /[Tt]hử lại/, 'vpn_try_again'],
  ['install', 'cài', /\b[Ii]nstall\b/, /\b[Cc]ài/, 'cert_install'],
  ['network', 'mạng', /\b[Nn]etwork\b/, /\bmạng\b/i, 'alert_lockdown_title'],
  ['Downloads (folder)', 'Tải xuống', /\bDownloads\b/, /Tải xuống/, 'cert_export_failed'],
  ['Data Saver', 'trình tiết kiệm dữ liệu', /\bData Saver\b/, /Trình tiết kiệm dữ liệu/, 'attn_data_saver'],
  ['screen lock', 'khóa màn hình', /\bscreen lock\b/, /khóa màn hình/, 'ca_steps_honor'],
];
const bad = [], found = [];
for (const [en, vi, pe, pv] of TERMS) for (const k in EN) {
  if (!(k in VI) || !pe.test(EN[k])) continue;
  if (!pv.test(VI[k])) bad.push(k + ' | ' + en);
}
const exPath = path.join(__dirname, 'terminology-exceptions.pin');
const ex = fs.readFileSync(exPath, 'utf8').split('\n').filter(l => l.trim() && !l.startsWith('#'));
const exKeys = ex.map(l => l.split(' | ').slice(0, 2).join(' | '));
if (process.argv[2] === '--print') { console.log(bad.join('\n')); process.exit(0); }
const fails = [];
bad.filter(b => !exKeys.includes(b)).forEach(b => fails.push('BREAKS TERM (not pinned): ' + b + '  EN: ' + EN[b.split(' | ')[0]] + '  VI: ' + VI[b.split(' | ')[0]]));
exKeys.filter(e => !bad.includes(e)).forEach(e => fails.push('PINNED EXCEPTION NO LONGER BREAKS (remove from pin): ' + e));
ex.filter(l => l.split(' | ').length < 3 || !l.split(' | ')[2].trim()).forEach(l => fails.push('PINNED EXCEPTION WITHOUT REASON: ' + l));
// samples really use the terms
for (const [en, vi, pe, pv, k] of TERMS) if (!(k in EN && pe.test(EN[k]) && pv.test(VI[k]))) fails.push('SAMPLE KEY ' + k + ' does not show the term "' + en + '"');
// doc table lists exactly these terms
const doc = fs.readFileSync(path.join(R, 'docs/TERMINOLOGY.md'), 'utf8');
const rows = doc.split('\n').filter(l => /^\| /.test(l) && !/^\| (English|---)/.test(l)).map(l => l.split('|').slice(1, 3).map(s => s.trim()).join(' | '));
const want = TERMS.map(t => t[0] + ' | ' + t[1]);
want.filter(w => !rows.includes(w)).forEach(w => fails.push('docs/TERMINOLOGY.md missing row: ' + w));
rows.filter(r => !want.includes(r)).forEach(r => fails.push('docs/TERMINOLOGY.md row not in the test: ' + r));
console.log('terms ' + TERMS.length + ', EN keys ' + Object.keys(EN).length + ', VI keys ' + Object.keys(VI).length + ', term breaks ' + bad.length + ', pinned ' + ex.length);
fails.forEach(f => console.log(f));
if (fails.length) { console.log('FAIL'); process.exit(1); }
console.log('all strings follow the terminology table');
