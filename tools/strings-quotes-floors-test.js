// strings-quotes.py must REFUSE broken inputs: an empty or truncated strings.xml, an empty injection.js or an empty doc must exit 1,
// not pass vacuously (an empty reference set makes every quote "not an app string" = green). Found by tools/broken-input-sweep.sh.
const fs = require('fs'), path = require('path'), os = require('os'), cp = require('child_process');
const R = path.join(__dirname, '..'), T = fs.mkdtempSync(path.join(os.tmpdir(), 'sqf-'));
const FILES = ['tools/strings-quotes.py', 'app/src/main/res/values/strings.xml', 'app/src/main/res/values-vi/strings.xml',
  'app/src/main/assets/injection.js', 'docs/GUIDE.md', 'docs/GUIDE.vi.md',
  'docs/RELEASE_NOTES_1.0.md', 'docs/RELEASE_NOTES_1.0.vi.md', 'docs/RELEASE_NOTES_1.39.md', 'docs/RELEASE_NOTES_1.39.vi.md',
  'docs/KNOWN_LIMITS.md', 'docs/KNOWN_LIMITS.vi.md', 'docs/RC_CHECKLIST.md', 'docs/RC_CHECKLIST.vi.md'];
for (const f of FILES) { fs.mkdirSync(path.dirname(path.join(T, f)), { recursive: true }); fs.copyFileSync(path.join(R, f), path.join(T, f)); }
const run = () => cp.spawnSync('python3', ['tools/strings-quotes.py'], { cwd: T, encoding: 'utf8' });
let fails = 0, ran = 0;
function check(n, fn) { ran++; let r; try { r = fn(); } catch (e) { r = e.message; } if (r !== true) { fails++; console.log('FAIL ' + n + ': ' + r); } else console.log('PASS ' + n); }
function brk(p, mode, fn) { const f = path.join(T, p), orig = fs.readFileSync(f);
  if (mode === 'empty') fs.writeFileSync(f, ''); else fs.writeFileSync(f, orig.subarray(0, orig.length >> 1));
  const r = fn(); fs.writeFileSync(f, orig); return r; }
check('intact tree exits 0', () => { const r = run(); return r.status === 0 || 'rc=' + r.status + ' ' + (r.stdout + r.stderr).slice(-200); });
for (const p of ['app/src/main/res/values/strings.xml', 'app/src/main/res/values-vi/strings.xml', 'app/src/main/assets/injection.js',
                 'docs/KNOWN_LIMITS.md', 'docs/RC_CHECKLIST.vi.md', 'docs/GUIDE.md']) {
  check('empty ' + p + ' exits 1', () => brk(p, 'empty', () => { const r = run(); return r.status === 1 || 'rc=' + r.status + ' (vacuous green)'; }));
}
check('half-truncated values/strings.xml exits 1 (string-count floor)', () => brk('app/src/main/res/values/strings.xml', 'half', () => { const r = run(); return r.status === 1 || 'rc=' + r.status + ' (vacuous green)'; }));
console.log((fails ? 'FAIL' : 'PASS') + ' strings-quotes-floors ' + (ran - fails) + '/' + ran);
process.exit(fails ? 1 : 0);
