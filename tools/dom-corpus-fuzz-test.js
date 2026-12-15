/* CI entry: seeded DOM fuzz over real pages. Each round mutates a captured page the
 * way YouTube's own re-renders do and re-runs the property checks. More rounds:
 * node tests/dom-corpus/fuzz.js --rounds 500 */
const { spawnSync } = require('child_process');
const path = require('path');
const script = path.join(__dirname, '..', 'tests', 'dom-corpus', 'fuzz.js');
const r = spawnSync(process.execPath, [script, '--rounds', process.env.YTF_FUZZ_ROUNDS || '24', '--settle', '200'], { stdio: 'inherit' });
if (r.error) { console.log('FAIL dom-corpus-fuzz: ' + r.error.message); process.exit(1); }
if (r.status !== 0) { console.log('FAIL dom-corpus-fuzz (exit ' + r.status + ')'); process.exit(1); }
