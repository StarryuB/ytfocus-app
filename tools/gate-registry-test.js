// Pin: no gate in tools/ can be invisible to CI. Every tools/*.js, *.py and *.sh is either started by
// tools/run-node-checks.sh (the one list --list prints and the shards walk) or listed in tools/gates-not-run.txt
// with the reason it is not a gate. A new file in tools/ therefore has to make that choice explicitly, which is
// how tools/settings-toggles-persist.js sat RED on main without any CI job noticing it.
// Run: node tools/gate-registry-test.js
const fs = require('fs'), path = require('path'), { execFileSync } = require('child_process');
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

let listed = [];
try {
  listed = execFileSync('sh', ['tools/run-node-checks.sh', '.', '--list'], { encoding: 'utf8' })
    .split('\n').map(l => l.trim()).filter(Boolean)
    .map(l => l.replace(/^node /, '').replace(/^python3 /, '').replace(/ \.$/, ''));
} catch (e) {
  ok(false, 'sh tools/run-node-checks.sh . --list runs: ' + (e.message || e));
}
ok(listed.length > 100, 'the runner lists the suite (' + listed.length + ' checks)');
const ran = new Set(listed);

const registry = new Map();
for (const line of fs.readFileSync('tools/gates-not-run.txt', 'utf8').split('\n')) {
  const t = line.trim();
  if (!t || t.startsWith('#')) continue;
  const [file, ...rest] = t.split('|');
  registry.set(file.trim(), rest.join('|').trim());
}

const files = fs.readdirSync('tools').filter(f => /\.(js|py|sh)$/.test(f)).map(f => 'tools/' + f).sort();
const unaccounted = files.filter(f => !ran.has(f) && !registry.has(f));
ok(unaccounted.length === 0, 'every file in tools/ is run by the suite or says why not' +
  (unaccounted.length ? ': ' + unaccounted.join(', ') : ' (' + files.length + ' files)'));

const gone = [...registry.keys()].filter(f => !fs.existsSync(f));
ok(gone.length === 0, 'no registry line for a file that is gone' + (gone.length ? ': ' + gone.join(', ') : ''));

const doubled = [...registry.keys()].filter(f => ran.has(f));
ok(doubled.length === 0, 'no registry line for a file the suite already runs' +
  (doubled.length ? ': ' + doubled.join(', ') : ''));

const noReason = [...registry.entries()].filter(([, r]) => !r).map(([f]) => f);
ok(noReason.length === 0, 'every registry line carries a reason' + (noReason.length ? ': ' + noReason.join(', ') : ''));

console.log(bad ? 'FAILED ' + bad : 'ALL GREEN');
process.exit(bad ? 1 : 0);
