/* CI entry: the selector gate. Fails when a selector the app ships stops matching the
 * real pages pinned in tests/dom-corpus/selector-baseline.json, when a toggle that hid
 * something now hides nothing, or when filters.json ships a selector nobody pinned. */
const { spawnSync } = require('child_process');
const path = require('path');
const script = path.join(__dirname, '..', 'tests', 'dom-corpus', 'selector-gate.js');
const r = spawnSync(process.execPath, [script, '--check'], { stdio: 'inherit' });
if (r.error) { console.log('FAIL dom-corpus-gate: ' + r.error.message); process.exit(1); }
if (r.status !== 0) { console.log('FAIL dom-corpus-gate (exit ' + r.status + ')'); process.exit(1); }
