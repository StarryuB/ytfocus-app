// entry-value-slack.py must run green against the current HexAtoms.kt Label signature (Label(shown, ...)) and print
// a sane slack table: header with the parsed cap, one row per case, EN and VI columns with 4 width steps each.
const cp = require('child_process');
const r = cp.spawnSync('python3', ['tools/entry-value-slack.py'], { encoding: 'utf8' });
let fail = 0;
const ok = (cond, name, extra) => { if (!cond) { fail++; console.log('FAIL ' + name + (extra ? ' (' + extra + ')' : '')); } else console.log('PASS ' + name); };
ok(r.status === 0, 'tool exits 0', r.status !== 0 ? 'exit ' + r.status + ': ' + (r.stderr || '').trim().split('\n').pop() : '');
const out = r.stdout || '';
ok(/cap 2 lines/.test(out), 'header parses cap from HexAtoms.kt', (out.split('\n')[0] || '').slice(0, 120));
const rows = out.split('\n').filter(l => / \| /.test(l) && !/^row \|/.test(l));
ok(rows.length >= 8, 'prints all case rows', rows.length + ' rows');
ok(rows.every(l => /'.*': [\d/ ]+ \| /.test(l)), 'every row has EN and VI measurements');
const over = rows.filter(l => { const m = l.match(/: (\d+) \//); return m && +m[1] > 2; });
ok(over.length === 0, 'no row needs a 3rd line at model width', over.map(l => l.split(' | ')[0]).join(', '));
process.exit(fail ? 1 : 0);
