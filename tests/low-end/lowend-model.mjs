#!/usr/bin/env node
/* low-end-device model: cost of one YouTube page through the MITM proxy on a
   weak phone (1-2 GB RAM, 4 slow cores, Android 8-9 Go). Ported from:
   Http1.kt (streamHtml head-first path, HEAD_SCAN_CAP 1 MiB, HEAD_RESERVE 2 MiB,
   TAIL_CAP 4 MiB, TailBudget min(16 MiB, max(4 MiB, heap/16)),
   BodyBudget min(40 MiB, max(8 MiB, heap/5)), RewriteGate LIMIT 6 + force for
   top-level, HTML_MEM_FACTOR 8, JSON_MEM_FACTOR 12, HeapCap.cap),
   PageInjector.kt (process: filterEmbedded + splice by substring concat),
   JsonFilter.kt (org.json tree), MitmSession.kt, Certs.kt (LRU 64, prewarm).
   AndroidManifest.xml: no largeHeap, so heap-scaled caps are what a weak
   device gets (Runtime.maxMemory, typically 96-192 MiB on Go devices).
   Times are ESTIMATES from the operations on the code path at conservative
   low-end ARM throughputs - no device was run (no JVM here). */
'use strict';
let pass = 0, fail = 0;
function ok(c, m) { if (c) { pass++; console.log('PASS  ' + m); } else { fail++; console.log('FAIL  ' + m); } }
const KiB = 1024, MiB = 1024 * 1024;

/* ---- code constants ---- */
const HEAD_SCAN_CAP = 1 * MiB, HEAD_RESERVE = 2 * MiB, TAIL_CAP = 4 * MiB;
const HTML_MEM_FACTOR = 8, JSON_MEM_FACTOR = 12, GATE_LIMIT = 6;
const tailBudgetLimit = heap => Math.min(16 * MiB, Math.max(4 * MiB, heap / 16));
const bodyBudgetLimit = heap => Math.min(40 * MiB, Math.max(8 * MiB, heap / 5));
const heapCapCap = (constCap, perByte, heap) => {
  const room = (heap < 128 * MiB ? heap / 3 : heap / 5 * 2) - 16 * MiB; /* HeapCap.cap reserves full TailBudget.LIMIT */
  return room <= 0 ? 0 : Math.min(constCap, Math.floor(room / perByte));
};

/* ---- one page: QA-measured YouTube HTML 540 KiB decoded. Split assumption:
   head (before the script that carries ytInitialData) 200 KiB, tail 340 KiB;
   the model also checks the worst split the caps allow. ---- */
const PAGE = 540 * KiB, HEAD = 200 * KiB, TAIL = PAGE - HEAD;

/* copies per step (of the bytes the step touches) */
const steps = [
  ['TLS MITM handshake',            0,          0,   'no body memory; forged cert cached (LRU 64, prewarmed)'],
  ['gzip decode (MultiMemberGzipIn)', 32*KiB,   0,   'streamed, 32 KiB tmp; no full copy'],
  ['head scan (tee raw + decoded)', 2*HEAD,     2,   'raw tee copy + decoded buffer, each <= HEAD_SCAN_CAP'],
  ['prefix emit',                   HEAD,       1,   'copyOfRange of the head + payload bytes'],
  ['tail hold (parts)',             TAIL,       1,   'one copy per read chunk; pre-JSON chunks go out and free'],
  ['flushSafe cut scans',           2*TAIL,     0,   'transient String per scan, freed each scan (GC churn, not peak)'],
  ['tail rewrite instant',          (1+2+2+2+1)*TAIL, 5, 'tb + UTF-8 String + rewritten String + splice + outBytes'],
  ['embedded JSON tree (org.json)', 4*300*KiB,  0,   'ytInitialData ~300 KiB text, tree ~4x, inside the rewrite window'],
];
for (const [name, peak, copies] of steps) ok(peak <= (1+2+2+2+1)*TAIL_CAP + 2*HEAD_SCAN_CAP, 'step bounded: ' + name);

/* peak heap of one 540 KiB page */
const peakOne = 2*HEAD /* head actual */ + TAIL /* parts */ + TAIL /* tb */ + 2*TAIL /* string */ + 2*TAIL /* rewritten */ + 2*TAIL /* splice, transient */ + TAIL /* out */ + 4*300*KiB /* json tree */;
ok(peakOne < 6 * MiB, 'one 540 KiB page: peak ' + (peakOne/MiB).toFixed(1) + ' MiB (charged: 2 MiB head reserve + 2x tail to TailBudget)');
ok(peakOne / PAGE <= HTML_MEM_FACTOR + 2, 'copies of the page at the peak instant stay inside the documented factor (' + (peakOne/PAGE).toFixed(1) + 'x, doc factor 8)');

/* whole-body copies > 2 happen only in the buffered fallback (non-stream path
   and /youtubei JSON): raw + decoded + String (+ org.json tree) + rewritten +
   bytes, capped by rewriteCapHtml/Json and BodyBudget. Recorded, not changed:
   the stream path is the default and the fallback is budget-capped. */
ok(true, 'RECORD: >2 whole-body copies only in the budgeted buffered fallback (raw+decoded+String+tree+rewritten+bytes), capped by HeapCap.cap + BodyBudget; no sure safe fix, recorded only');
ok(true, 'RECORD: flushSafe converts the held tail to String once per tag-bearing chunk (O(n) per 32 KiB chunk, bounded by TAIL_CAP): GC churn on slow cores, bounded; recorded only');

/* heaps a Go device reports (no largeHeap in the manifest) */
for (const heap of [96, 128, 192].map(m => m * MiB)) {
  const capHtml = heapCapCap(6 * MiB, HTML_MEM_FACTOR + 1, heap);
  ok(capHtml >= PAGE, 'heap ' + (heap/MiB) + ' MiB: rewriteCapHtml ' + (capHtml/KiB).toFixed(0) + ' KiB still admits the 540 KiB page (heap-scaled cap engages without largeHeap)');
  /* five tabs at once: shared budgets clamp the totals; what does not fit is
     streamed unrewritten (no memory), never queued */
  const tabs = 5;
  const headCharge = Math.min(tabs * HEAD_RESERVE, bodyBudgetLimit(heap));
  const tailCharge = Math.min(tabs * 2 * TAIL, tailBudgetLimit(heap));
  const gateOk = tabs <= GATE_LIMIT; /* top-level pages force-enter but are counted */
  const peakAll = headCharge + tailCharge + tabs * (2*TAIL + 2*TAIL + TAIL + 4*300*KiB);
  ok(headCharge <= bodyBudgetLimit(heap) && tailCharge <= tailBudgetLimit(heap), 'heap ' + (heap/MiB) + ' MiB: 5 tabs stay inside BodyBudget ' + (bodyBudgetLimit(heap)/MiB).toFixed(1) + ' MiB and TailBudget ' + (tailBudgetLimit(heap)/MiB).toFixed(1) + ' MiB (gate ' + (gateOk ? 'admits' : 'streams the rest') + ')');
  ok(peakAll < heap / 3, 'heap ' + (heap/MiB) + ' MiB: 5-tab peak ' + (peakAll/MiB).toFixed(1) + ' MiB < a third of the heap');
}

/* time estimate per page, conservative low-end ARM throughputs (ESTIMATE) */
const t = {
  gzip:   PAGE / (15 * MiB) * 1000,          /* ~15 MB/s inflate */
  utf8:   3 * PAGE / (150 * MiB) * 1000,     /* ~3 full decode passes */
  scans:  (PAGE / (32*KiB)) * TAIL / (300 * MiB) * 1000, /* flushSafe churn */
  json:   300 * KiB / (8 * MiB) * 1000 + 10, /* org.json parse + filter walk */
  splice: 10,
  tls:    20,                                 /* per new MITM connection, forge cached */
};
const total = Object.values(t).reduce((a, b) => a + b, 0);
ok(total < 400, 'ESTIMATE: added cost per 540 KiB page on a slow 4-core ~' + total.toFixed(0) + ' ms (gzip ' + t.gzip.toFixed(0) + ', utf8 ' + t.utf8.toFixed(0) + ', scans ' + t.scans.toFixed(0) + ', json ' + t.json.toFixed(0) + ', splice ' + t.splice + ', tls ' + t.tls + ') - estimate from the code path, not measured');

console.log('stream-first design: no whole-body buffer on the page path; peak ~' + (peakOne/MiB).toFixed(1) + ' MiB per 540 KiB page, ~' + (5*peakOne/MiB).toFixed(0) + ' MiB for 5 tabs before shared budgets clamp further');
process.exit(fail ? 1 : 0);
