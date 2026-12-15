/* Perf gate: compare a harness result (host-bench.mjs or device-perf.py) against tools/perf/budgets.json.
 *
 *   node tools/perf/gate.mjs --results host.json [--results device.json] [--budgets tools/perf/budgets.json] [--summary FILE]
 *
 * Prints one line per metric (value, budget, baseline, verdict) and exits 1 on any breach. A metric whose budget
 * exists but whose result is missing is a breach too: a harness that silently stopped measuring must not read green.
 * A metric whose budget does not exist is reported as UNBUDGETED and does not fail (a new metric lands before its budget).
 */
import {readFileSync, appendFileSync} from 'node:fs';

const argv = process.argv.slice(2);
const arg = (n, d) => { const i = argv.indexOf('--' + n); return i > 0 ? argv[i + 1] : d; };
const results = [];
for (let i = 0; i < argv.length; i++) if (argv[i] === '--results') results.push(argv[i + 1]);
const BUDGETS = arg('budgets', 'tools/perf/budgets.json');
const SUMMARY = arg('summary', '');
if (!results.length) { console.error('gate: --results <file> is required'); process.exit(2); }

const budgets = JSON.parse(readFileSync(BUDGETS, 'utf8'));
const rows = [];
let bad = 0;

for (const file of results) {
  let r;
  try { r = JSON.parse(readFileSync(file, 'utf8')); } catch (e) { console.error(`gate: cannot read ${file}: ${e.message}`); process.exit(2); }
  const backend = r.backend;
  const b = budgets[backend];
  if (!b) { console.error(`gate: no budgets for backend "${backend}" in ${BUDGETS}`); process.exit(2); }
  const m = r.metrics || {};
  for (const [key, spec] of Object.entries(b)) {
    if (key.startsWith('_')) continue;
    const v = m[key];
    const skipZero = spec.baseline === 0 && (v === 0 || v === undefined);
    let verdict;
    if (v === undefined || v === null) verdict = 'MISSING';
    else if (skipZero) verdict = 'SKIP';
    else verdict = v <= spec.limit ? 'PASS' : 'FAIL';
    if (verdict === 'FAIL' || verdict === 'MISSING') bad++;
    rows.push({backend, metric: key, value: v === undefined ? '-' : v, limit: spec.limit, baseline: spec.baseline, verdict});
  }
  for (const key of Object.keys(m)) {
    if (!(key in b)) rows.push({backend, metric: key, value: m[key], limit: '-', baseline: '-', verdict: 'UNBUDGETED'});
  }
}

const pad = (s, n) => String(s).padEnd(n);
const lines = [pad('backend', 12) + pad('metric', 22) + pad('value', 10) + pad('limit', 8) + pad('baseline', 10) + 'verdict'];
for (const r of rows) lines.push(pad(r.backend, 12) + pad(r.metric, 22) + pad(r.value, 10) + pad(r.limit, 8) + pad(r.baseline, 10) + r.verdict);
const text = lines.join('\n');
console.log(text);
if (SUMMARY) {
  appendFileSync(SUMMARY, '\n```\n' + text + '\n```\n');
  appendFileSync(SUMMARY, bad ? `\n**perf gate: ${bad} metric(s) over budget**\n` : '\n**perf gate: every budgeted metric within budget**\n');
}
if (bad) { console.error(`gate: ${bad} metric(s) over budget`); process.exit(1); }
