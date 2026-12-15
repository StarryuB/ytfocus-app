/* CI entry: selector-group coverage. Collects a deterministic sample of the real corpus
 * and compares it with the pinned matrix: a group that used to match cards on a page
 * type and now matches none of them is red, with the sample page named.
 * Full corpus: sh tests/dom-corpus/run-group-check.sh */
const { spawnSync } = require('child_process');
const path = require('path');
const os = require('os');
const script = path.join(__dirname, '..', 'tests', 'dom-corpus', 'group-coverage.js');
const out = path.join(os.tmpdir(), 'ytf-group-sample-' + process.pid + '.json');
const per = process.env.YTF_CORPUS_PER_TYPE || '12';
const a = spawnSync(process.execPath, ['--expose-gc', script, '--collect', '--per-type', per, '--out', out], { stdio: 'inherit' });
if (a.error || a.status !== 0) { console.log('FAIL dom-corpus-groups: collect failed'); process.exit(1); }
const b = spawnSync(process.execPath, [script, '--check', '--merge-shards', out], { stdio: 'inherit' });
if (b.error) { console.log('FAIL dom-corpus-groups: ' + b.error.message); process.exit(1); }
if (b.status !== 0) { console.log('FAIL dom-corpus-groups (exit ' + b.status + ')'); process.exit(1); }
