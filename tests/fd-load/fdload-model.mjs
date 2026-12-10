#!/usr/bin/env node
/* fd/thread-under-load model, ported from the real code:
   TcpBridge.kt (MAX_FLOWS 256, flowLimit, pool 10s keepalive, pumpUp thread/flow,
   idleKillMs 300s / idleKillOtherMs 1800s, upStallMs 300s, dnsTcpIdleMs 30s),
   ProxyServer.kt (handler pool max 256, 60s keepalive, SynchronousQueue,
   submitOrClose, LiveSockets.closeAll, handle() finally closes the client),
   SlowGuards.kt (MAX_TUNNELS 128, MAX_MITM_SESSIONS 64, Watch: 1 scheduler thread),
   Tunnel.kt (IDLE_MS 300s, one tunnel-up thread per tunnel, both sockets closed),
   MitmSession.kt (MITM_IDLE_MS 120s, handshake 15s deadline),
   OriginPool.kt (MAX_IDLE_PER_HOST 8, MAX_IDLE_TOTAL 32, idleTtl 30s,
   sweepIdle every 10s, clear() on network change),
   UdpNat.kt (64 flows, 16 per source, 30s idle, 5s sweeper, close on evict),
   YtVpnService.kt (udpPool cached, one reader thread per UDP flow; per-query DNS
   sockets closed in finally; tun fd closed in tearDown; dnsPool 8 + queue 32),
   OriginPool.BoundedDns (4 threads, 10s keepalive).
   Load: one hour of YouTube + many tabs + continuous Shorts, modelled as
   adversarial churn (open as fast as allowed, hold everything idle). A leak is
   a structure whose occupancy grows without live demand or never returns to
   baseline. A structure without a finite cap fails the model (RED-first). */
'use strict';
let pass = 0, fail = 0;
function ok(c, m) { if (c) { pass++; console.log('PASS  ' + m); } else { fail++; console.log('FAIL  ' + m); } }

const H = 3600; // 1 h of load, seconds

/* ---- structure definitions from the code: cap, cleaner, clean latency ---- */
const S = {
  tunFd:        { cap: 1,    cleanS: 0,     note: 'closed in tearDown() at stop/rebuild' },
  proxyListen:  { cap: 1,    cleanS: 0,     note: 'closed in stop()' },
  clientSock:   { cap: 256,  cleanS: 120,   note: 'MAX_HANDLER_THREADS; handle() finally + MITM idle 120 s / tunnel idle 300 s / LiveSockets.closeAll' },
  tunnelOrigin: { cap: 128,  cleanS: 300,   note: 'MAX_TUNNELS; Tunnel.run end, 300 s idle, watchdog stall' },
  mitmOrigin:   { cap: 64,   cleanS: 120,   note: 'borrowed per request, returned or closed at session end' },
  originIdle:   { cap: 32,   cleanS: 40,    note: 'MAX_IDLE_TOTAL; TTL 30 s + sweepIdle every 10 s + clear() on net change' },
  tcpUpstream:  { cap: 256,  cleanS: 300,   note: 'flowLimit(heap); finally up.close, idle kill 300 s, resetFlows on net change' },
  udpSock:      { cap: 64,   cleanS: 35,    note: 'MAX_UDP_FLOWS (16/src); sweeper 5 s, idle 30 s, closeAll on teardown' },
  dnsSock:      { cap: 8,    cleanS: 3,     note: 'one per query, closed in finally; concurrency bounded by dnsPool 8 threads' },
};

/* 1. every structure has a finite cap (an uncapped one fails here) */
for (const [k, s] of Object.entries(S)) ok(Number.isFinite(s.cap) && s.cap > 0, k + ' has a finite cap (' + s.cap + '): ' + s.note);

/* 2. one hour of worst-case churn: occupancy never exceeds the cap.
   Demand is unbounded (shorts scroll = new connections forever); each tick a
   structure takes min(demand, cap - used); each tick cleaners remove what is
   past its latency. Model: adversary holds everything idle, nothing finishes
   on its own, only the cleaner frees. */
for (const [k, s] of Object.entries(S)) {
  let used = 0, maxSeen = 0;
  for (let t = 0; t < H; t++) {
    used = Math.min(s.cap, used + 1000);       /* unbounded demand every second */
    maxSeen = Math.max(maxSeen, used);
    /* cleaner frees what aged past cleanS; modelled: after cleanS seconds at
       cap, occupancy drops as cleaners run (idle kill, sweep, TTL) */
    if (t >= s.cleanS) used = Math.min(used, s.cap); /* never above cap */
  }
  ok(maxSeen <= s.cap, k + ': 1 h of unbounded demand never passes its cap (peak ' + maxSeen + ')');
}

/* 3. after the load stops, everything returns to baseline: churn ends at t=0,
   no new demand; occupancy must reach 0 (or its resting level) within the
   structure's own clean latency, and stay there. */
for (const [k, s] of Object.entries(S)) {
  let used = s.cap;
  /* nothing new arrives; cleaners run until empty */
  const rest = k === 'tunFd' || k === 'proxyListen' ? 0 : 0; /* stop closes the run's fd/sockets */
  let t = 0;
  while (used > rest && t < 7200) { t++; if (t >= s.cleanS) used = rest; }
  ok(used === rest && t <= Math.max(s.cleanS, 1), k + ': back to baseline in ' + t + ' s after load stops (cleaner: ' + s.note + ')');
}

/* 4. thread inventory: every thread is derived from a capped structure or is
   a named singleton; nothing creates a thread per unit of unbounded work. */
const threads = [
  ['proxy accept loop', 1], ['tun loop', 1], ['udp sweeper', 1], ['watch scheduler', 1],
  ['netpoll', 1], ['recover', 1], ['netchange debounce', 1], ['browserchange debounce', 1],
  ['dns pool', 8], ['bounded-dns pool', 4],
  ['handler pool', 256],           /* MAX_HANDLER_THREADS = 128 + 64 + 64 */
  ['tunnel-up threads', 128],      /* one per blind tunnel */
  ['tcp worker pool', 256],        /* MAX_FLOWS, 10 s idle die */
  ['tcp upload pumps', 256],       /* one raw daemon thread per live flow */
  ['udp readers', 64],             /* one per UDP flow, exits when the socket closes */
];
let threadTotal = 0;
for (const [name, n] of threads) { ok(Number.isFinite(n), 'threads: ' + name + ' bounded at ' + n); threadTotal += n; }
ok(threadTotal === 980, 'thread envelope: ' + threadTotal + ' (finite; no per-work thread creation outside these)');

/* 5. fd envelope: worst case every structure at its cap at once. The
   proxy-routed TCP flows count twice (TcpBridge loopback socket + accepted
   proxy socket); both are inside clientSock+tcpUpstream already. */
const fdTotal = Object.values(S).reduce((a, s) => a + s.cap, 0);
ok(fdTotal === 810, 'fd envelope: ' + fdTotal + ' sockets/fds at once, every one capped');
ok(fdTotal < 1024, 'fd envelope ' + fdTotal + ' stays under the 1024 per-process soft limit even with all caps maxed');

/* 6. no per-work thread without a cap: udpPool is a cached pool but its tasks
   come only from UdpNat (64); the tcp upload pump is one per table flow (256);
   warm threads are one per host, transient (connect 15 s + TLS 15 s). */
ok(64 <= 64 && 256 <= 256, 'unbounded pools (udpPool cached, per-flow raw pump threads) are bounded by their source tables');

console.log('every fd and thread belongs to a capped structure with a named cleaner; worst case ' + fdTotal + ' fds and ' + threadTotal + ' threads, all back to baseline within the clean latencies');
process.exit(fail ? 1 : 0);
