// Pins the three YouTube-feature lines in docs/KNOWN_LIMITS.md (EN) and docs/KNOWN_LIMITS.vi.md (VI):
// (1) youtube-nocookie.com embeds are not filtered (Name Constraints reason), (2) cast device
// discovery can fail while the filter runs (TV code still works), (3) live chat popout / Studio /
// Community posts unverified, (4) back-forward cache restore unchecked.
// Both files must carry the same number of bullets in that section.
// Includes a mutation self-test: the checker must fail on doctored copies.
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');

const EN_HEAD = '## YouTube feature paths';
const VI_HEAD = '## Đường đi của các tính năng YouTube';
const EN_LINES = [
  'Embeds on youtube-nocookie.com are not filtered',
  'finding a device on the local network can fail',
  'Live chat popout, YouTube Studio and Community posts are not verified',
  'Returning to a page from the back-forward cache is not checked',
];
const VI_LINES = [
  'youtube-nocookie.com không được lọc',
  'có thể không tìm thấy thiết bị trong mạng nội bộ',
  'Live chat popout, YouTube Studio và bài đăng Cộng đồng chưa được kiểm chứng',
  'Quay lại một trang từ bộ nhớ đệm tiến-lùi (back-forward cache) chưa được kiểm tra',
];
const README_EN = 'linking with a TV code still works';
const README_VI = 'nhập mã TV vẫn dùng được';

function check(en, vi, readmeEn, readmeVi) {
  const bad = [];
  for (const m of EN_LINES) {
    const n = en.split(m).length - 1;
    if (n !== 1) bad.push('KNOWN_LIMITS.md holds "' + m.slice(0, 40) + '..." x' + n + ' (want 1)');
  }
  for (const m of VI_LINES) {
    const n = vi.split(m).length - 1;
    if (n !== 1) bad.push('KNOWN_LIMITS.vi.md holds "' + m.slice(0, 40) + '..." x' + n + ' (want 1)');
  }
  // the feature-paths section (heading to the next ## heading) has the same number of bullets in both languages
  const tail = (doc, head) => { const i = doc.indexOf(head); if (i < 0) return null; const rest = doc.slice(i + head.length); const j = rest.indexOf('\n## '); return (j < 0 ? rest : rest.slice(0, j)).split('\n').filter(l => l.startsWith('- ')).length; };
  const te = tail(en, EN_HEAD), tv = tail(vi, VI_HEAD);
  if (te === null || tv === null) bad.push('feature-paths heading missing (EN=' + te + ' VI=' + tv + ')');
  else if (te !== tv) bad.push('feature-path bullet count differs: EN ' + te + ' vs VI ' + tv);
  if (!readmeEn.includes(README_EN)) bad.push('README.md lost the cast/TV-code row');
  if (!readmeVi.includes(README_VI)) bad.push('README.vi.md lost the cast/TV-code row');
  return bad;
}

let fail = 0;
const ck = (n, ok) => { if (!ok) { fail++; console.log('FAIL', n); } else console.log('ok', n); };

const bad = check(rd('docs/KNOWN_LIMITS.md'), rd('docs/KNOWN_LIMITS.vi.md'), rd('docs/GUIDE.md'), rd('docs/GUIDE.vi.md'));
bad.forEach(b => console.log('FAIL', b));
ck('all three feature lines present in EN and VI, tail counts equal, README rows present', bad.length === 0);

// mutation self-test: the checker must catch a missing EN line, a missing VI line and a tail drift
const en0 = rd('docs/KNOWN_LIMITS.md'), vi0 = rd('docs/KNOWN_LIMITS.vi.md'), re0 = rd('docs/GUIDE.md'), rv0 = rd('docs/GUIDE.vi.md');
ck('mutation: dropped EN nocookie line is caught', check(en0.replace(EN_LINES[0], 'x'), vi0, re0, rv0).length > 0);
ck('mutation: dropped VI cast line is caught', check(en0, vi0.replace(VI_LINES[1], 'x'), re0, rv0).length > 0);
ck('mutation: a VI-only extra tail line is caught', check(en0, vi0.replace(/(## Đường đi[^\n]*\n)/, '$1- extra\n'), re0, rv0).length > 0);
ck('mutation: dropped README cast row is caught', check(en0, vi0, re0.replace(README_EN, 'x'), rv0).length > 0);

console.log(fail ? fail + ' FAILED' : 'ALL GREEN');
process.exit(fail ? 1 : 0);
