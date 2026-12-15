// EN README status list says "certificate expiring or expired"; VI must carry both (README.vi.md, Status paragraph).
const fs = require('fs'), path = require('path'); const rd = p => fs.readFileSync(path.join(__dirname, '..', p), 'utf8');
const en = rd('docs/GUIDE.md'), vi = rd('docs/GUIDE.vi.md'); let f = 0; const ok = (n, c) => { if (!c) f++; console.log((c ? 'ok   ' : 'FAIL ') + n); };
ok('EN lists "certificate expiring or expired"', en.includes('certificate expiring or expired, battery limit'));
ok('VI lists "chứng chỉ sắp hết hạn hoặc đã hết hạn, giới hạn pin"', vi.includes('chứng chỉ sắp hết hạn hoặc đã hết hạn, giới hạn pin'));
console.log(f ? 'RED ' + f : 'ALL GREEN'); process.exit(f ? 1 : 0);
