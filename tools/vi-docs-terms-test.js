// Vietnamese docs must use the standard terms of docs/TERMINOLOGY.md in their own prose.
// Checked: README.vi.md and docs/*.vi.md except docs/GLOSSARY.vi.md (it lists the English words on purpose).
// Not checked: `code`, "quoted" and “quoted” text (labels, log lines, commands), and lines that carry an English original ("EN:").
// A leftover is red unless it is pinned in ALLOW below with the file and a fragment of the line; a pinned leftover that is gone is red too.
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const files = ['docs/GUIDE.vi.md'].concat(fs.readdirSync(path.join(R, 'docs')).filter(f => f.endsWith('.vi.md') && f !== 'GLOSSARY.vi.md').map(f => 'docs/' + f));
const W = w => '(?<![\\p{L}\\p{N}/._-])(?:' + w + ')(?![\\p{L}\\p{N}/_-]|\\.[a-z])';
const BAN = [
  ['app', W('[Aa]pp'), 'ứng dụng'],
  ['filter', W('[Ff]ilter'), 'bộ lọc'],
  ['filters', W('[Ff]ilters'), 'danh sách lọc'],
  ['topic', W('[Tt]opics?'), 'chủ đề'],
  ['preset', W('[Pp]resets?'), 'mẫu có sẵn'],
  ['certificate', W('[Cc]ertificates?'), 'chứng chỉ'],
  ['keyword', W('[Kk]eywords?'), 'từ khóa'],
  ['channel', W('[Cc]hannels?'), 'kênh'],
  ['tap', W('[Tt]ap'), 'chạm'],
  ['browser', W('[Bb]rowsers?'), 'trình duyệt'],
  ['notification', W('[Nn]otifications?'), 'thông báo'],
  ['undo', W('[Uu]ndo'), 'hoàn tác'],
  ['hide', W('[Hh]ide'), 'ẩn'],
  ['battery', W('[Bb]attery'), 'pin'],
  ['Home', W('Home'), 'Màn hình chính (trang chủ khi nói về YouTube)'],
  ['running/stopped', W('running|stopped'), 'trích "Bộ lọc đang bật" / "Bộ lọc đang tắt" / "Bộ lọc đã dừng"'],
  ['Start/Stop', W('Start|Stop'), '"Bật bộ lọc" / "Dừng"'],
  ['wizard', W('wizard'), 'trình hướng dẫn cài đặt'],
  ['revoke', W('revoke'), 'bị Android đặt lại quyền VPN'],
  ['kill', W('[Kk]ill(?:ed)?'), 'kết thúc tiến trình'],
  ['force-stop', W('[Ff]orce-stop'), 'buộc dừng'],
  ['reboot', W('[Rr]eboot'), 'khởi động lại máy'],
  ['restart', W('[Rr]estart'), 'khởi động lại'],
  ['alarm', W('[Aa]larms?'), 'hẹn giờ (exact alarm: báo thức chính xác)'],
  ['lockdown', W('lockdown'), 'chế độ chặn kết nối'],
  ['consent', W('consent'), 'màn hình xin quyền VPN'],
  ['watchdog', W('[Ww]atchdog'), 'bộ canh chừng (lần đầu trong README: bộ canh chừng (watchdog))'],
  ['Airplane mode', W('Airplane mode'), 'Chế độ máy bay'],
  ['store', W('store'), 'cửa hàng ứng dụng'],
  ['bấm', '(?<![\\p{L}])[Bb]ấm(?![\\p{L}])', 'chạm (phím hệ thống Space/Back thì được giữ "bấm")'],
  ['nhấn', '(?<![\\p{L}])[Nn]hấn(?! đúp| xuống)(?![\\p{L}])', 'chạm ("nhấn đúp" là từ của TalkBack, được giữ)'],
];
// [file, fragment of the line, why it stays]
const ALLOW = [
  ['docs/GUIDE.vi.md', '(watchdog)', 'English gloss in brackets at the first mention of bộ canh chừng, so readers can search the EN docs'],
  ['docs/RELEASE_NOTES_1.0.vi.md', '(exact alarm)', 'English gloss in brackets after báo thức chính xác'],
  ['docs/GUIDE.vi.md', '(filter list)', 'English gloss in brackets after the Vietnamese term'],
  ['docs/RC_CHECKLIST.vi.md', 'giữ key của filters', 'filters is the name of the filter-list repo and file'],
  ['docs/RC_CHECKLIST.vi.md', 'phiên bản filters, commit của filters', 'filters is the name of the filter-list repo'],
  ['docs/KNOWN_LIMITS.vi.md', 'cú bấm autonav', 'a click that the page script handles, not a tap on the screen'],
  ['docs/GUIDE.vi.md', 'Space bấm hàng', 'keyboard key, not a tap on the screen'],
  ['docs/RC_CHECKLIST.vi.md', 'KHÔNG bấm space', 'keyboard key'],
  ['docs/RC_CHECKLIST.vi.md', 'bấm Back ngay', 'system key'],
  ['docs/RC_CHECKLIST.vi.md', 'Bấm Back ngay', 'system key'],
  ['docs/RELEASE_NOTES_1.39.vi.md', 'alert tap and style assertion', 'English name of a test failure'],
  ['docs/RELEASE_NOTES_1.39.vi.md', 'trạng thái nhấn', 'the pressed state of a control, not a tap'],
  ['docs/a11y-device-checks.vi.md', 'nhấn đúp để bấm', 'TalkBack wording: double-tap to activate'],
  ['docs/PHONE_CHECKLIST.vi.md', 'không bấm space, bấm Back ngay', 'keyboard key and system key'],
  ['docs/device-checks.vi.md', 'chưa bấm dấu cách, bấm Quay lại', 'keyboard key and system key'],
];
const used = new Set(), bad = [];
for (const f of files) {
  const lines = fs.readFileSync(path.join(R, f), 'utf8').split('\n');
  lines.forEach((l, i) => {
    if (/EN:/.test(l)) return;
    const prose = l.replace(/`[^`]*`/g, m => ' '.repeat(m.length)).replace(/"[^"]*"/g, m => ' '.repeat(m.length)).replace(/“[^”]*”/g, m => ' '.repeat(m.length));
    for (const [name, re, use] of BAN) for (const m of prose.matchAll(new RegExp(re, 'gu'))) {
      const ctx = l.slice(Math.max(0, m.index - 30), m.index + m[0].length + 30);
      const ai = ALLOW.findIndex(a => a[0] === f && l.includes(a[1]) && a[1].includes(m[0]));
      if (ai >= 0) used.add(ai); else bad.push(f + ':' + (i + 1) + ': "' + m[0] + '" should be "' + use + '"  | ' + l.trim().slice(Math.max(0, m.index - 25), m.index + 40));
    }
  });
}
const unused = ALLOW.map((a, i) => i).filter(i => !used.has(i)).map(i => 'ALLOW entry no longer needed (remove it): ' + ALLOW[i][0] + ' "' + ALLOW[i][1] + '"');
console.log('files ' + files.length + ', banned words ' + BAN.length + ', leftovers ' + bad.length + ', allowed ' + used.size + '/' + ALLOW.length);
bad.concat(unused).forEach(x => console.log(x));
if (bad.length || unused.length) { console.log('FAIL'); process.exit(1); }
console.log('Vietnamese docs follow docs/TERMINOLOGY.md');
