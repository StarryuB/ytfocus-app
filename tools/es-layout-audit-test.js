// es-layout-audit: Spanish must not need more lines than English in any column the wrap model knows, on a 320 dp and a
// 360 dp screen at font scale 1.0/1.3/2.0. The model is tools/vi-largefont-measure.py (Pillow + raqm + the app's Inter),
// so this check SKIPs when Pillow with raqm is missing instead of passing on nothing.
const { spawnSync } = require('child_process');
const path = require('path');
const R = path.join(__dirname, '..');
const r = spawnSync('python3', [path.join(R, 'tools/es-layout-audit.py'), '0'], { cwd: R, encoding: 'utf8' });
const out = (r.stdout || '') + (r.stderr || '');
if (/^SKIP es-layout-audit/m.test(out)) { console.log(out.trim()); process.exit(0); }
const over = out.split('\n').filter(l => l.startsWith('OVER'));
// A row is a regression only when Spanish needs more lines than English in the same column: rows where English is
// already over its cap are the pre-existing policy question (setup_b4, t_ignored_reason, the two long Home notes at 2.0).
const worse = over.filter(l => { const m = l.match(/\| (\d+)\/(\d+) \| (\d+) \|/); return m && Number(m[1]) > Number(m[3]); });
if (worse.length) { console.log('FAIL Spanish needs more lines than English:\n' + worse.join('\n')); process.exit(1); }
// self-test: the filter must catch a row where Spanish takes one line more than English, and ignore one where both do
const rows = t => t.split('\n').filter(l => l.startsWith('OVER'));
const worseOf = ls => ls.filter(l => { const m = l.match(/\| (\d+)\/(\d+) \| (\d+) \|/); return m && Number(m[1]) > Number(m[3]); });
if (worseOf(rows('OVER | k | home_note | 320dp | x2.0 | 248dp | 4/3 | 3 | 132/101 |')).length !== 1) { console.log('FAIL self-test: a Spanish row one line over English is not caught'); process.exit(1); }
if (worseOf(rows('OVER | k | home_note | 320dp | x2.0 | 248dp | 6/5 | 6 | 112/110 |')).length !== 0) { console.log('FAIL self-test: a row at the English line count is flagged'); process.exit(1); }
console.log('PASS es-layout-audit: ' + over.length + ' Spanish rows over a policy cap, none over its English line count');
