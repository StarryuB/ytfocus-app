/* memory-fd-budget: pins every resource constant that bounds the filter under many
   concurrent connections, then models worst-case fds, threads and heap from them.
   Pure node; reads the sources, so a constant that drifts fails here. */
const fs = require('fs'); const path = require('path');
const R = p => fs.readFileSync(path.join(__dirname, '..', p), 'utf8');
let f = 0; const ok = (n, c) => { if (!c) { f++; console.log('FAIL', n); } else console.log('PASS', n); };
const MiB = 1024 * 1024;

const tcp = R('app/src/main/java/com/ytfocus/app/vpn/TcpBridge.kt');
const svc = R('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const sg = R('app/src/main/java/com/ytfocus/app/proxy/SlowGuards.kt');
const ps = R('app/src/main/java/com/ytfocus/app/proxy/ProxyServer.kt');
const tl = R('app/src/main/java/com/ytfocus/app/proxy/TunnelLimiter.kt');
const tun = R('app/src/main/java/com/ytfocus/app/proxy/Tunnel.kt');
const h1 = R('app/src/main/java/com/ytfocus/app/proxy/Http1.kt');
const op = R('app/src/main/java/com/ytfocus/app/proxy/OriginPool.kt');
const pg = R('app/src/main/java/com/ytfocus/app/vpn/PacketGuard.kt');
const gradle = R('app/build.gradle.kts');

/* ---- constant pins ---- */
ok('TcpBridge: MAX_FLOWS 256, heap-scaled flowLimit, window formula, MSS 1400, dns-flow cap 64',
  tcp.includes('internal const val MAX_FLOWS = 256') &&
  tcp.includes('(MAX_FLOWS - 3 * (MAX_FLOWS - (heap shr 20)) / 2).coerceIn(32L, MAX_FLOWS.toLong())') &&
  tcp.includes('minOf(65535L, maxOf(16384L, heap / 4096))') &&
  tcp.includes('private const val MSS = 1400') &&
  tcp.includes('internal var maxDnsFlows = 64'));
ok('SlowGuards: 64 MITM, 128 tunnels, handler pool = 128 + 64 + 64',
  sg.includes('internal const val MAX_MITM_SESSIONS = 64') &&
  sg.includes('internal const val MAX_TUNNELS = 128') &&
  sg.includes('MAX_HANDLER_THREADS = MAX_TUNNELS + MAX_MITM_SESSIONS + 64'));
ok('Tunnel: 300 s idle, 32 KiB copy buffer, one extra thread per tunnel',
  tun.includes('const val IDLE_MS = 300_000') && tun.includes('ByteArray(32 * 1024)') && tun.includes('thread(name = "tunnel-up"'));
ok('Http1: BodyBudget 40 MiB / heap5 / 8 MiB floor; TailBudget 16 MiB / heap16 / 4 MiB floor',
  h1.includes('LIMIT = 40L * 1024 * 1024') && h1.includes('minOf(LIMIT, maxOf(8L * 1024 * 1024, HeapCap.maxMemory() / 5))') &&
  h1.includes('LIMIT = 16L * 1024 * 1024') && h1.includes('minOf(LIMIT, maxOf(4L * 1024 * 1024, HeapCap.maxMemory() / 16))'));
ok('Http1: HeapCap room is 40% of heap (a third below 128 MiB) minus the tail budget',
  h1.includes('(if (heap < 128L shl 20) heap / 3 else heap / 5 * 2) - TailBudget.LIMIT'));
ok('Http1: MAX_BODY 64 MiB (refused, never buffered), rewrite caps 6 MiB HTML / 4 MiB JSON, factors 8 and 12',
  h1.includes('internal const val MAX_BODY = 64L * 1024 * 1024') &&
  h1.includes('internal const val MAX_REWRITE = 6 * 1024 * 1024') &&
  h1.includes('internal const val MAX_REWRITE_JSON = 4 * 1024 * 1024') &&
  h1.includes('internal const val HTML_MEM_FACTOR = 8L') && h1.includes('internal const val JSON_MEM_FACTOR = 12L'));
ok('YtVpnService: 64 UDP flows, DNS pool 8 threads + queue 32, udp readers on a cached pool',
  svc.includes('internal const val MAX_UDP_FLOWS = 64') && svc.includes('internal const val DNS_THREADS = 8') &&
  svc.includes('internal const val DNS_QUEUE = 32') && svc.includes('newCachedThreadPool'));
ok('OriginPool: 8 idle per host, 32 idle total; BoundedDns: 4 resolver threads',
  op.includes('MAX_IDLE_PER_HOST = 8') && op.includes('MAX_IDLE_TOTAL = 32') && op.includes('ThreadPoolExecutor(0, 4,'));

/* ---- refusal-path pins: every limit above has a defined, non-fatal outcome ---- */
ok('flow table full -> RST (PacketGuard.admitFlow + F_RST branch)',
  pg.includes('fun admitFlow(current: Int, max: Int) = current < max') &&
  tcp.includes('PacketGuard.admitFlow(flows.size, flowLimit())') && tcp.includes('F_RST or F_ACK'));
ok('worker pool busy or thread OOM at admit -> flow refused with RST, tun loop kept',
  tcp.includes('catch (e: java.util.concurrent.RejectedExecutionException)') && sg.includes('isThreadStartFailure') && sg.includes('pthread_create'));
ok('proxy handler pool full -> connection closed and counted (submitOrClose + poolRefused)',
  ps.includes('submitOrClose(pool, c') && ps.includes('poolRefused.incrementAndGet()'));
ok('tunnel/MITM over cap -> client closed at once (guardedTunnel)', tl.includes('runCatching { client.close() }; return false'));
ok('body budget exhausted -> wait 3 x 50 ms then stream unrewritten and count a skip',
  h1.includes('Thread.sleep(50)') && h1.includes('BodyBudget.skips.incrementAndGet()'));
ok('heap OOM in a flow pump or udp reader ends that flow only',
  tcp.includes('sendFinAndRst(f, "out-of-memory")') && svc.includes('/* heap OOM in this reader: end this flow only */'));
ok('DNS queue full -> SERVFAIL to the client; BoundedDns busy -> UnknownHostException',
  svc.includes('DnsUtil.servfail(query)') && op.includes('UnknownHostException("resolver busy: $host")'));
ok('minSdk 30: the 32768-fd limit (AOSP init.rc, Android 8+) always applies', gradle.includes('minSdk = 30'));

/* ---- model ---- */
const flowLimit = h => Math.min(256, Math.max(32, 256 - 3 * (256 - h) / 2));
const upWindow = h => Math.min(65535, Math.max(16384, (h * MiB) / 4096));
const bodyLim = h => Math.min(40 * MiB, Math.max(8 * MiB, h * MiB / 5));
const tailLim = h => Math.min(16 * MiB, Math.max(4 * MiB, h * MiB / 16));
const room = h => (h < 128 ? h * MiB / 3 : h * MiB / 5 * 2) - 16 * MiB;
const capHtml = h => Math.min(6 * MiB, Math.max(0, room(h)) / 9);
const capJson = h => Math.min(4 * MiB, Math.max(0, room(h)) / 13);
function model(h, o = {}) {
  const fl = o.flowLimit || flowLimit(h);
  const proxyConns = Math.min(fl, 64 + 128);
  const threads = 10 + 2 * fl + proxyConns + Math.min(proxyConns, 128) + 64 + 8 + 4;
  const fds = 12 + 3 * proxyConns + 32 + 64 + 8;
  const heapBytes = (o.bodyLim || bodyLim(h)) + tailLim(h) + Math.min(fl, 128) * 64 * 1024 +
    fl * upWindow(h) + 64 * 2048 + 2 * MiB;
  return { fl, threads, fds, heapPct: heapBytes / (h * MiB) * 100, capHtml: capHtml(h) / MiB, capJson: capJson(h) / MiB };
}
for (const h of [256, 128, 96]) {
  const m = model(h);
  console.log('INFO heap=' + h + 'MiB flows=' + m.fl + ' threads<=' + m.threads + ' fds<=' + m.fds +
    ' heap=' + m.heapPct.toFixed(1) + '% capHtml=' + m.capHtml.toFixed(2) + 'MiB capJson=' + m.capJson.toFixed(2) + 'MiB');
  ok('heap ' + h + ' MiB: worst heap stays under 40%', m.heapPct < 40);
  ok('heap ' + h + ' MiB: worst fds under 32768 (and under the pre-Android-8 1024)', m.fds < 32768 && m.fds < 1024);
  ok('heap ' + h + ' MiB: worst threads stay three digits', m.threads < 1024);
}
ok('flowLimit spots: 256 at 256 MiB, 64 at 128 MiB, floored 32 at 96 MiB', flowLimit(256) === 256 && flowLimit(128) === 64 && flowLimit(96) === 32);
ok('rewrite caps shrink with the heap: 6/4 MiB at 256, (128*2/5-16)/9 and /13 at 128 (the 2/5 branch: 128 is not < 128), (96/3-16)/9 and /13 at 96',
  capHtml(256) === 6 * MiB && capJson(256) === 4 * MiB &&
  Math.abs(capHtml(128) / MiB - (128 * 2 / 5 - 16) / 9) < 1e-9 && Math.abs(capJson(128) / MiB - (128 * 2 / 5 - 16) / 13) < 1e-9 &&
  Math.abs(capHtml(96) / MiB - (96 / 3 - 16) / 9) < 1e-9 && Math.abs(capJson(96) / MiB - (96 / 3 - 16) / 13) < 1e-9);

/* ---- mutation self-tests: the pins and the model can both fail ---- */
ok('mutation: a doubled MAX_FLOWS breaks the pin',
  !tcp.replace('MAX_FLOWS = 256', 'MAX_FLOWS = 512').includes('internal const val MAX_FLOWS = 256'));
ok('mutation: a doubled body budget breaks the 40% invariant at 128 MiB', model(128, { bodyLim: bodyLim(128) * 2 }).heapPct >= 40);
ok('mutation: 512 flows would triple the thread worst case past 1000', model(256, { flowLimit: 512 }).threads >= 1024);
process.exit(f ? 1 : 0);
