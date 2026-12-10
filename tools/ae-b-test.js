// AE-b: README.vi.md quotes the page notice exactly as injection.js shows it (vi), the way README.md quotes "Results hidden".
const fs = require('fs'), path = require('path'); const R = path.join(__dirname, '..'); const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
const vi = rd('README.vi.md'), en = rd('README.md'), js = rd('app/src/main/assets/injection.js'); let f = 0; const ok = (n, c) => { if (!c) f++; console.log((c ? 'ok   ' : 'FAIL ') + n); };
ok("injection.js has vi 'Kết quả đã bị ẩn' / en 'Results hidden'", js.includes("vi ? 'Kết quả đã bị ẩn' : 'Results hidden'"));
ok('README.md quotes "Results hidden"', en.includes('"Results hidden"'));
ok('README.vi.md quotes "Kết quả đã bị ẩn"', vi.includes('thông báo "Kết quả đã bị ẩn" thay vì trang trống'));
ok('README.vi.md no longer paraphrases it in lower case', !vi.includes('thông báo kết quả đã ẩn'));
console.log(f ? 'RED ' + f : 'ALL GREEN'); process.exit(f ? 1 : 0);
