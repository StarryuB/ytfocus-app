// The release-notes generator must reproduce the committed docs/RELEASE_NOTES_1.39.md byte for byte. (The Vietnamese twin was removed with the other Vietnamese documents; the generator writes English only now.)
// Runs tools/release-notes-gen.py in a temp directory (the repo is not touched) and compares. A mutation (one changed character in the generator input) must turn it red.
const fs = require('fs'), path = require('path'), cp = require('child_process'), os = require('os');
const R = path.join(__dirname, '..'), N = ['docs/RELEASE_NOTES_1.39.md'];
const run = gen => {
  const T = fs.mkdtempSync(path.join(os.tmpdir(), 'rng-')); fs.mkdirSync(path.join(T, 'docs'));
  const g = path.join(T, 'gen.py'); fs.writeFileSync(g, gen);
  const r = cp.spawnSync('python3', [g], { cwd: T, encoding: 'utf8' });
  return { status: r.status, out: N.map(n => fs.existsSync(path.join(T, n)) ? fs.readFileSync(path.join(T, n), 'utf8') : null), err: r.stderr };
};
const gen = fs.readFileSync(path.join(R, 'tools/release-notes-gen.py'), 'utf8');
let bad = 0;
const base = run(gen);
if (base.status !== 0) { console.log('FAIL generator exited ' + base.status + ' ' + base.err.slice(0, 200)); process.exit(1); }
N.forEach((n, i) => {
  const want = fs.readFileSync(path.join(R, n), 'utf8');
  if (base.out[i] === want) console.log('ok   ' + n + ' equals the generator output');
  else { bad++; const a = want.split('\n'), b = base.out[i].split('\n'); const k = a.findIndex((l, j) => l !== b[j]); console.log('FAIL ' + n + ' line ' + (k + 1) + ' differs from the generator'); }
});
const mut = run(gen.replace('Setup step 3', 'Setup step 3x'));
if (mut.out[0] !== fs.readFileSync(path.join(R, N[0]), 'utf8')) console.log('ok   mutation in the generator is caught'); else { bad++; console.log('FAIL mutation not caught'); }
console.log(bad ? 'FAILED' : 'ALL GREEN'); process.exit(bad ? 1 : 0);
