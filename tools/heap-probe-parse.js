#!/usr/bin/env node
/* Heap probe helpers (lane/ytf-heap-probe). NOT RUN on a device.
   node heap-probe-parse.js meminfo  < dumpsys-meminfo.txt   -> one JSON object on stdout
   node heap-probe-parse.js report FILE.jsonl [heapLimitMiB] -> markdown table + verdict lines
   The meminfo layout is the one `dumpsys meminfo <pkg>` prints on Android 11-15 as I remember it; it has NOT been checked against a real device here. */
const fs = require('fs');

function parseMeminfo(txt) {
  const o = {};
  const kb = (re) => { const m = txt.match(re); return m ? parseInt(m[1], 10) : null; };
  /* App Summary block */
  o.javaHeapKb = kb(/^\s*Java Heap:\s+(\d+)/m);
  o.nativeHeapKb = kb(/^\s*Native Heap:\s+(\d+)/m);
  o.codeKb = kb(/^\s*Code:\s+(\d+)/m);
  o.stackKb = kb(/^\s*Stack:\s+(\d+)/m);
  o.graphicsKb = kb(/^\s*Graphics:\s+(\d+)/m);
  o.totalPssKb = kb(/TOTAL PSS:\s+(\d+)/);
  o.totalRssKb = kb(/TOTAL RSS:\s+(\d+)/);
  /* table rows: the last three numbers are Heap Size, Heap Alloc, Heap Free (7 or 8 numeric columns depending on the Android version) */
  const row = (name) => {
    const m = txt.match(new RegExp('^\\s*' + name + '\\s+((?:-?\\d+\\s*)+)$', 'm'));
    if (!m) return null;
    const n = m[1].trim().split(/\s+/).map(Number);
    if (n.length < 3) return null;
    return { sizeKb: n[n.length - 3], allocKb: n[n.length - 2], freeKb: n[n.length - 1] };
  };
  const d = row('Dalvik Heap'); if (d) { o.dalvikSizeKb = d.sizeKb; o.dalvikAllocKb = d.allocKb; o.dalvikFreeKb = d.freeKb; }
  const n = row('Native Heap'); if (n) { o.nativeSizeKb = n.sizeKb; o.nativeAllocKb = n.allocKb; o.nativeFreeKb = n.freeKb; }
  o.openSslSockets = kb(/OpenSSL Sockets:\s+(\d+)/);
  o.localBinders = kb(/Local Binders:\s+(\d+)/);
  return o;
}

const MiB = 1024;           /* KiB per MiB */
function report(lines, limitMiB) {
  const rows = lines.filter(Boolean).map((l) => JSON.parse(l));
  const T = { heapPct: 40, threads: 1000, fds: 1008 };   /* docs/MEMORY.md: 40% of heap, thread target about 1000, FD ceiling 1008 (target 900) */
  const out = [];
  out.push('| phase | tabs | java alloc MiB | java size MiB | native alloc MiB | PSS MiB | threads | fds |');
  out.push('|---|---|---|---|---|---|---|---|');
  const f = (v) => (v == null ? 'n/a' : (v / MiB).toFixed(1));
  for (const r of rows) out.push(`| ${r.phase} | ${r.tabs} | ${f(r.dalvikAllocKb)} | ${f(r.dalvikSizeKb)} | ${f(r.nativeAllocKb)} | ${f(r.totalPssKb)} | ${r.threads == null ? 'n/a' : r.threads} | ${r.fds == null ? 'n/a' : r.fds} |`);
  const verdict = [];
  const loaded = rows.filter((r) => r.phase !== 'baseline' && r.phase !== 'after');
  const peak = (k) => loaded.reduce((m, r) => (r[k] != null && r[k] > m ? r[k] : m), -1);
  const pj = peak('dalvikAllocKb'), pt = peak('threads'), pf = peak('fds');
  if (limitMiB && pj >= 0) verdict.push(`${pj / MiB <= limitMiB * T.heapPct / 100 ? 'PASS' : 'FAIL'} java alloc peak ${(pj / MiB).toFixed(1)} MiB vs ${(limitMiB * T.heapPct / 100).toFixed(1)} MiB (40% of ${limitMiB} MiB)`);
  else if (pj >= 0) verdict.push(`UNKNOWN java alloc peak ${(pj / MiB).toFixed(1)} MiB: heap limit not given`);
  if (pt >= 0) verdict.push(`${pt <= T.threads ? 'PASS' : 'FAIL'} threads peak ${pt} vs ${T.threads}`); else verdict.push('UNKNOWN threads: not readable on this device');
  if (pf >= 0) verdict.push(`${pf <= T.fds ? 'PASS' : 'FAIL'} fds peak ${pf} vs ${T.fds}`); else verdict.push('UNKNOWN fds: not readable on this device');
  const b = rows.find((r) => r.phase === 'baseline'), a = rows.filter((r) => r.phase === 'after').pop();
  if (b && a) {
    const dj = ((a.dalvikAllocKb || 0) - (b.dalvikAllocKb || 0)) / MiB;
    verdict.push(`${dj <= 10 ? 'PASS' : 'CHECK'} java alloc after closing the tabs minus baseline: ${dj.toFixed(1)} MiB (leak check; limit 10 MiB is my choice, not a spec)`);
    if (a.threads != null && b.threads != null) verdict.push(`${a.threads - b.threads <= 20 ? 'PASS' : 'CHECK'} threads after minus baseline: ${a.threads - b.threads} (limit 20 is my choice)`);
    if (a.fds != null && b.fds != null) verdict.push(`${a.fds - b.fds <= 20 ? 'PASS' : 'CHECK'} fds after minus baseline: ${a.fds - b.fds} (limit 20 is my choice)`);
  }
  return out.concat('', verdict).join('\n');
}

if (require.main === module) {
  const mode = process.argv[2];
  if (mode === 'meminfo') { process.stdout.write(JSON.stringify(parseMeminfo(fs.readFileSync(0, 'utf8'))) + '\n'); }
  else if (mode === 'report') { console.log(report(fs.readFileSync(process.argv[3], 'utf8').split('\n'), process.argv[4] ? Number(process.argv[4]) : null)); }
  else { console.error('usage: heap-probe-parse.js meminfo < file | report samples.jsonl [heapLimitMiB]'); process.exit(2); }
}
module.exports = { parseMeminfo, report };
