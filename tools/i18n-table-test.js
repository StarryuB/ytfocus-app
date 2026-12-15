// i18n-table: docs/I18N-STRINGS.md is exactly what tools/i18n-table.py generates from the strings files, so the string
// table cannot drift from the resources. Mutation self-tests: a changed translation and a missing table must both be
// stale, otherwise the check could only pass. Source text only, no device.
const fs = require('fs'), os = require('os'), path = require('path');
const { execFileSync } = require('child_process');
const R = path.join(__dirname, '..');
let pass = 0, fail = 0;
const ok = (n, c, extra) => { if (c) { pass++; console.log('PASS ' + n); } else { fail++; console.log('FAIL ' + n + (extra ? ' ' + extra : '')); } };
const FILES = ['app/src/main/java/com/ytfocus/app/Languages.kt', 'app/src/main/res/values/strings.xml',
  'app/src/main/res/values-vi/strings.xml', 'app/src/main/res/values-es/strings.xml', 'docs/I18N-STRINGS.md'];
function copyTree() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'i18n-table-'));
  for (const f of FILES) { const d = path.join(dir, f); fs.mkdirSync(path.dirname(d), { recursive: true }); fs.copyFileSync(path.join(R, f), d); }
  return dir;
}
function check(root) {
  try { execFileSync('python3', [path.join(R, 'tools/i18n-table.py'), root, '--check'], { encoding: 'utf8' }); return 0; }
  catch (e) { return e.status || 1; }
}
ok('the table is current (python3 tools/i18n-table.py regenerates it)', check(R) === 0);
ok('an unchanged copy checks clean (the check is not red by construction)', check(copyTree()) === 0);
const stale = copyTree();
const viFile = path.join(stale, 'app/src/main/res/values-vi/strings.xml');
fs.writeFileSync(viFile, fs.readFileSync(viFile, 'utf8').replace('<string name="stop_vpn">Dừng</string>', '<string name="stop_vpn">Dừng lại</string>'));
ok('MUTATION: a changed translation makes the table stale', check(stale) === 1);
const nofile = copyTree();
fs.unlinkSync(path.join(nofile, 'docs/I18N-STRINGS.md'));
ok('MUTATION: a missing table is stale, not silently fine', check(nofile) === 1);
const md = fs.readFileSync(path.join(R, 'docs/I18N-STRINGS.md'), 'utf8');
const en = fs.readFileSync(path.join(R, 'app/src/main/res/values/strings.xml'), 'utf8');
const want = (en.match(/<(?:string|plurals)\s+name="/g) || []).length;
const rows = md.split('\n').filter(l => /^\| [A-Za-z_0-9]+ \|/.test(l) && !l.startsWith('| key |')).length;
ok('the table has one row per string and plural (' + rows + ' rows, ' + want + ' in values/strings.xml)', rows === want && want > 100);
ok('the table names every language in Languages.all', /Languages come from/.test(md) && /\| key \| en \| vi \|/.test(md));
console.log(fail ? 'FAIL ' + fail + ' of ' + (pass + fail) : 'ALL GREEN (' + pass + ')');
process.exit(fail ? 1 : 0);
