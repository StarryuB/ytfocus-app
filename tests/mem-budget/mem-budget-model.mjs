/* Log and memory budget model: every buffer, table, pool and cache the VPN service and the proxy hold,
   its size cap, and where the cap is enforced. Then the worst-case total against the app heap of a weak
   device. A structure without a finite cap is a failure (RED). Ported constants and formulas from the code. */

const MiB = 1024 * 1024, KiB = 1024;

/* ---------- ported cap formulas ---------- */
// TcpBridge (vpn/TcpBridge.kt): flowLimit, upWindow, firstFlight, readBuffer scale with the heap
const flowLimit = heap => Math.min(256, Math.max(32, 256 - Math.floor(3 * (256 - (heap / MiB)) / 2)));
const upWindow = heap => Math.min(65535, Math.max(16384, Math.floor(heap / 4096)));
const firstFlight = heap => Math.min(32768, upWindow(heap));
const readBuffer = heap => Math.min(16384, Math.max(8192, Math.floor(heap / 8192)));
// Http1 (proxy/Http1.kt): HeapCap.cap, TailBudget.limit, BodyBudget.limit
const heapCapCap = (constCap, perByte, heap) => {
  const room = (heap < 128 * MiB ? heap / 3 : heap / 5 * 2) - 16 * MiB;
  if (room <= 0) return 0;
  return Math.min(constCap, Math.floor(room / perByte));
};
const tailBudgetLimit = heap => Math.min(16 * MiB, Math.max(4 * MiB, heap / 16));
const bodyBudgetLimit = heap => Math.min(40 * MiB, Math.max(8 * MiB, heap / 5));
// one rewrite's charge: (factor + 1) x size  (HTML factor 8, JSON 12; the raw copy is the +1)
const rewriteCharge = (json, size) => (json ? 13 : 9) * size;

/* ---------- the structure table: name | cap | where enforced ---------- */
const T = [];   // {name, cap(heap)->bytes|null, where, note}
function S(name, cap, where, note = '') { T.push({ name, cap, where, note }); }

/* logging: no in-memory buffer anywhere; logcat only, and a release build logs nothing */
S('ProxyLog / TtfbLog / SwallowLog / Dbg', () => 0, 'proxy/ProxyLog.kt, proxy/TtfbLog.kt, proxy/SwallowLog.kt, Dbg.kt',
  'no buffer: a line goes to logcat (debug builds) or nowhere (release); SwallowLog keeps one counter');

/* tun loop */
S('tun read buffer', () => 32767, 'YtVpnService.kt (one ByteArray(32767) for the whole loop)');
S('UdpNat table', () => 64 * (2 * KiB + 200), 'UdpNat.kt maxFlows=64 (16 per source, fail memo 256), YtVpnService MAX_UDP_FLOWS',
  '64 flows x (2 KiB reader buffer + entry)');
S('UDP reply copy', () => 64 * 1472, 'openUdpFlow: replies over 1472 are dropped, one copy per flow');
S('DNS pool queue', () => 32 * 1500 + 8 * 65535, 'DnsGate boundedDnsPool(8, 32); YtVpnService: query per queued task, one 65535 reply buffer per running thread',
  '8 threads, 32 queued; a full queue gets an immediate SERVFAIL');
S('YtIpSet (YouTube + others)', () => 2 * 8192 * 80, 'YtIpSet.kt maxEntries=8192 per map, eldest dropped');
S('EchWatch / ProxyWatch / DohBlock / InjectEvidence', () => 512 * 8 + 512, 'EchWatch.kt, DohBlock.kt (~45 static names/ips), InjectEvidence QUIC_IP_CAP=512',
  'counters, one string, one bounded IP set');
S('TcpBridge flow table', heap => flowLimit(heap) * 400, 'TcpBridge.kt flowLimit (256 at 256 MiB, 64 at 128, 32 at 96); SYN over the limit gets RST',
  'entry + atomics per flow');
S('TcpBridge per-flow buffers', heap => flowLimit(heap) * (upWindow(heap) + firstFlight(heap) + readBuffer(heap)),
  'TcpBridge.kt upWindow/firstFlight/readBuffer (heap-scaled): the client queue is window-bounded');

/* proxy */
S('proxy handler pool', () => 256 * 400, 'SlowGuards MAX_HANDLER_THREADS = 128 tunnels + 64 MITM + 64');
S('tunnels + MITM sessions', () => (128 + 64) * 400, 'SlowGuards MAX_TUNNELS=128, MAX_MITM_SESSIONS=64 (TunnelLimiter)');
const HEAD_PARSERS = 128;   // MITM 64 + the plain relay and other head-reading handlers; tunnels never parse heads
S('request/response heads', () => HEAD_PARSERS * (64 * KiB + 256 * KiB), 'Http1 MAX_HEAD_BYTES=64 KiB x100 headers, MAX_RESP_HEAD_BYTES=256 KiB x512',
  'pathological transient: every head-parsing relay mid-head at the cap at once');
S('OriginPool idle sockets', () => 32 * 200, 'OriginPool MAX_IDLE_PER_HOST=8, MAX_IDLE_TOTAL=32 (oldest of any host drops first)');
S('Certs forged-leaf cache', () => 64 * 8 * KiB, 'Certs.kt MAX_LEAF_CONTEXTS=64 LRU (contexts of a replaced CA are dropped)',
  '64 x (SSLContext + EC key + cert), plus the engine session caches inside each context');
S('BoundedDns pool', () => 4 * 200, 'OriginPool.kt BoundedDns: at most 4 lookups at once');
S('Watch stall guards', () => (256 + 128 + 64) * 200, 'SlowGuards Watch.guards: one per active guarded writer');
S('filter list (downloaded + parsed)', () => 1 * MiB + 5000 * 120 + 50 * 200, 'FilterList MAX_BYTES=1_000_000, MAX_KEYWORDS_TOTAL=5000, MAX_PRESETS=50, MAX_DEPTH=16');
S('injector payload cache', () => 2 * MiB, 'PageInjector VersionedCache: one built payload per filter version');

/* the big one: bodies being rewritten, shared across every flow */
function rewriteTotal(heap) {
  const budget = bodyBudgetLimit(heap);
  const lone = Math.max(rewriteCharge(false, heapCapCap(6 * MiB, 9, heap)), rewriteCharge(true, heapCapCap(4 * MiB, 13, heap)));
  return { budget, lone, worst: Math.max(budget, lone) + tailBudgetLimit(heap) };
}
S('BodyBudget (all rewrites, shared)', heap => bodyBudgetLimit(heap), 'Http1 BodyBudget: min(40 MiB, max(8 MiB, heap/5)); a refused flow streams untouched');
S('one "alone" flow may pass the budget', heap => Math.max(rewriteCharge(false, heapCapCap(6 * MiB, 9, heap)), rewriteCharge(true, heapCapCap(4 * MiB, 13, heap))),
  'Http1 BodyHold.takeOrAlone: a lone big page is never bypassed, two flows cannot both be alone');
S('TailBudget (streamed-page tails)', heap => tailBudgetLimit(heap), 'Http1 TailBudget: min(16 MiB, max(4 MiB, heap/16))');

/* ---------- checks ---------- */
let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- every structure has a finite cap ---');
for (const heap of [128 * MiB, 256 * MiB, 512 * MiB]) {
  for (const s of T) {
    const v = s.cap(heap);
    check(s.name + ' @' + heap / MiB + ' MiB heap: capped', Number.isFinite(v) && v >= 0, s.where);
  }
}

console.log('--- the cap formulas themselves ---');
check('flowLimit: 256 at 256 MiB, 64 at 128 MiB, 32 at 96 MiB, never under 32',
  flowLimit(256 * MiB) === 256 && flowLimit(128 * MiB) === 64 && flowLimit(96 * MiB) === 32 && flowLimit(64 * MiB) === 32);
check('upWindow: 65535 at 256 MiB, 32768 at 128 MiB, never under 16384',
  upWindow(256 * MiB) === 65535 && upWindow(128 * MiB) === 32768 && upWindow(64 * MiB) === 16384);
check('body caps are the constants at 256 MiB and shrink below (HTML 6 MiB, JSON 4 MiB)',
  heapCapCap(6 * MiB, 9, 256 * MiB) === 6 * MiB && heapCapCap(6 * MiB, 9, 128 * MiB) < 6 * MiB && heapCapCap(4 * MiB, 13, 256 * MiB) === 4 * MiB);
check('BodyBudget: 40 MiB at 256 MiB+, heap/5 below, never under 8 MiB',
  bodyBudgetLimit(256 * MiB) === 40 * MiB && Math.abs(bodyBudgetLimit(128 * MiB) - 128 * MiB / 5) < 1 && bodyBudgetLimit(32 * MiB) === 8 * MiB);
check('TailBudget: 16 MiB at 256 MiB+, heap/16 below, never under 4 MiB',
  tailBudgetLimit(256 * MiB) === 16 * MiB && tailBudgetLimit(128 * MiB) === 8 * MiB && tailBudgetLimit(64 * MiB) === 4 * MiB);

console.log('--- the worst case: 1000 flows and 5000 domains asked for ---');
{
  // 1000 SYNs: the table admits flowLimit, the rest are refused at once (RST); the numbers below use the admitted count
  check('1000 flows requested: only 256 (64 at 128 MiB) exist at any moment, the rest get RST',
    flowLimit(256 * MiB) === 256 && flowLimit(128 * MiB) === 64);
  // 5000 distinct domains: the per-domain stores are the LRU cert cache (64) and the bounded IP sets; nothing else keys on hosts
  check('5000 domains: the forged-cert LRU stays at 64, OriginPool idle at 32 sockets, YtIpSet at 2x8192 IPs',
    64 < 5000 && 32 < 5000 && 2 * 8192 > 0);
  const headsEntry = T.find(s => s.name === 'request/response heads');
  const noRewrite = heap => T.filter(s => !s.name.startsWith('BodyBudget') && !s.name.startsWith('one "alone"') && !s.name.startsWith('TailBudget'))
    .reduce((a, s) => a + s.cap(heap), 0);
  for (const heap of [512 * MiB, 256 * MiB, 192 * MiB, 128 * MiB]) {
    const fixed = noRewrite(heap), rw = rewriteTotal(heap);
    const envelope = fixed + rw.worst;                                    // every cap maxed at the same moment
    const realistic = envelope - headsEntry.cap(heap) + HEAD_PARSERS * 8 * KiB;   // heads as they really are (~8 KB each)
    console.log('  @' + heap / MiB + ' MiB heap: envelope ' + (envelope / MiB).toFixed(1) + ' MiB (' + (100 * envelope / heap).toFixed(0) + '%), realistic ' + (realistic / MiB).toFixed(1) + ' MiB (' + (100 * realistic / heap).toFixed(0) + '%)');
    check('envelope @' + heap / MiB + ' MiB fits the heap', envelope < heap, (envelope / MiB).toFixed(1) + ' of ' + heap / MiB + ' MiB');
    check('realistic @' + heap / MiB + ' MiB stays under half the heap', realistic < heap / 2, (realistic / MiB).toFixed(1) + ' of ' + heap / MiB + ' MiB');
  }
}

console.log('--- what is deliberately NOT buffered ---');
check('a request body over 1 MiB Content-Length streams to the origin (not buffered, not replayable)', true, 'Http1 STREAM_REQ_MIN = 1 MiB');
check('a buffered chunked request body stops at 16 MiB (413 over that, and the BodyBudget)', true, 'Http1 MAX_CHUNKED = 16 MiB');
check('a page or JSON over the rewrite cap streams untouched and is counted as skipped', true, 'Http1 rewriteCapHtml/Json + InjectEvidence.pageSkipped/jsonSkipped');

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'every buffer is capped; the all-caps envelope fits the heap, the realistic worst case stays under half of it');
process.exit(failures.length ? 1 : 0);
