import { readFileSync, readdirSync } from 'node:fs';
const fs = readdirSync('/tmp/rd').filter(f => /^chunk\d+\.json$/.test(f));
const T = { A: 0, B: 0, C: 0, D: 0, E: 0 }, e = { A: [0, 0], B: [0, 0], C: [0, 0], D: [0, 0], E: [0, 0] }, cz = {}; let bad = [];
for (const f of fs) { const d = JSON.parse(readFileSync('/tmp/rd/' + f, 'utf8')); for (const c in T) { T[c] += d.stats[c]; e[c][0] += d.e2e[c][0]; e[c][1] += d.e2e[c][1]; }
  for (const c of ['B', 'D']) for (const r of d[c]) { const z = cz[r.cause] || (cz[r.cause] = { n: 0, ran: 0, inHead: 0, std: 0, min: r.html }); z.n++; if (r.ran) z.ran++; if (r.inHead) z.inHead++; if (r.std) z.std++; if (r.html.length < z.min.length) z.min = r.html; if (!r.ran) bad.push(r); } }
console.log('chunks', fs.length, 'pages', T.A + T.B + T.C + T.D + T.E, JSON.stringify(T));
for (const c of ['A', 'B', 'C', 'D', 'E']) console.log(c, 'e2e ok/bad', e[c].join(' / '));
for (const [k, z] of Object.entries(cz).sort()) console.log(`${z.n} rows (capped 400/chunk) ran ${z.ran} inHead ${z.inHead} std ${z.std} :: ${k}\n   min: ${JSON.stringify(z.min.slice(0, 160))}`);
/* THRESHOLDS (canonical run: 20 chunks x 250 pages, seeds i*7919, as splice-diff-run.sh does). Same numbers as splice-diff-results.md, so the .md is not the only place they live.
   A, C, E must never be wrong end to end. B (parse5 accepts '/' after </head, noscript/template/svg/math before the index) and D (head closed implicitly: payload lands in body, real pages do this) are the accepted classes: their counts are pinned, a change means the model or the port moved and the .md must be re-read. */
const EXPECT = { A: 927, B: 202, C: 2269, D: 613, E: 989 };
let thr = 0; const tf = m => { thr++; console.log('THRESHOLD FAIL', m); };
if (fs.length !== 20) { if (process.env.SPLICE_DIFF_RUNNER) tf(fs.length + ' chunks (the runner must produce 20 x 250, seeds i*7919)'); else console.log('threshold check skipped: ' + fs.length + ' chunks (canonical run is 20 x 250, seeds i*7919)'); }
else {
  for (const c of ['A', 'C', 'E']) if (e[c][1] !== 0) tf(c + ' e2e bad ' + e[c][1] + ' (must be 0)');
  for (const c of Object.keys(EXPECT)) if (T[c] !== EXPECT[c]) tf(c + ' count ' + T[c] + ' (documented ' + EXPECT[c] + ')');
  console.log('thresholds: A/C/E bad 0; A/B/C/D/E counts ' + JSON.stringify(EXPECT) + (thr ? ' FAILED ' + thr : ' ok'));
}
bad.sort((a, b) => a.html.length - b.html.length); console.log('--- script NOT run, smallest 10 (', bad.length, ')'); for (const r of bad.slice(0, 10)) console.log(r.cause.slice(0, 3), r.replica, r.parse5, JSON.stringify(r.html.slice(0, 230)));
if (thr) process.exit(1);
