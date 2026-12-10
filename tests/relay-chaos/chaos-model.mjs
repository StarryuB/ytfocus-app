'use strict';
/* Discrete-event resource model of the TCP bridge (app/src/main/java/com/ytfocus/app/vpn/TcpBridge.kt)
   and the origin pool (app/src/main/java/com/ytfocus/app/proxy/OriginPool.kt).

   Question answered: when the origin misbehaves (RST mid-body, half FIN, byte drip,
   close while the client still writes, 10k parallel short connections), do the modelled
   file descriptors and threads return to baseline, and do the peaks stay inside the
   coded caps? Every transition below names the code branch it models; a transition that
   frees nothing is a leak the model would show as a nonzero final count.

   Virtual time: the priority queue jumps between events, so a 30 minute idle limit
   costs nothing to simulate. Run: node chaos-model.mjs (exit 1 on any failed check). */

const T = {
  FLOW_LIMIT: 256,          // TcpBridge.flowLimit() on a heap >= 256 MiB
  FIRST_FLIGHT_MS: 10_000,  // worker first-flight deadline
  READ_TICK_MS: 1_000,      // soTimeout on the upstream read
  IDLE_YT_MS: 300_000,      // idleKillMs, IdlePolicy for YouTube names
  IDLE_OTHER_MS: 1_800_000, // idleKillOtherMs, IdlePolicy for anything else (incl. no SNI)
  UP_STALL_MS: 300_000,     // StallGuardOut: a write with no progress this long closes the socket
  LINGER_MS: 2_000,         // post-FIN linger; pumpUp.join(2000) counts inside it
  CONNECT_MS: 10_000,       // bridge direct connect timeout
  ORIGIN_CONNECT_MS: 15_000,// ORIGIN_CONNECT_TIMEOUT_MS
  HANDSHAKE_MS: 15_000,     // ORIGIN_HANDSHAKE_MS (Watch.closeAfter)
  DNS_MS: 5_000,            // DNS_TIMEOUT_MS (BoundedDns)
  DNS_THREADS: 4,           // BoundedDns pool ceiling
  IDLE_TTL_MS: 30_000,      // OriginPool idleTtlMs
  SWEEP_MS: 10_000,         // ProxyServer: Watch.every(10s) { origins.sweepIdle() }
  MAX_IDLE_PER_HOST: 8,
  MAX_IDLE_TOTAL: 32,
  WARM_WAIT_MS: 16_000,     // warmWaitMs
  OS_DNS_CEILING_MS: 120_000, // a getAllByName that ignores interrupt still ends at the OS resolver timeout
};

/* ---------------- tiny event queue with resource counters ---------------- */

class Sim {
  constructor() {
    this.now = 0; this.q = []; this.seq = 0; this.horizon = Infinity;
    this.fds = 0; this.threads = 0; this.dnsBusy = 0;
    this.peakFds = 0; this.peakThreads = 0; this.peakDns = 0;
    this.failures = [];
  }
  after(ms, fn) { const t = this.now + ms; if (t > this.horizon) return; this.heapPush({ t, s: this.seq++, fn }); }
  heapPush(e) {
    const q = this.q; q.push(e); let i = q.length - 1;
    while (i > 0) { const p = (i - 1) >> 1; if (q[p].t < q[i].t || (q[p].t === q[i].t && q[p].s < q[i].s)) break; [q[p], q[i]] = [q[i], q[p]]; i = p; }
  }
  heapPop() {
    const q = this.q; const top = q[0]; const last = q.pop();
    if (q.length) { q[0] = last; let i = 0;
      for (;;) { const l = 2 * i + 1, r = l + 1; let m = i;
        if (l < q.length && (q[l].t < q[m].t || (q[l].t === q[m].t && q[l].s < q[m].s))) m = l;
        if (r < q.length && (q[r].t < q[m].t || (q[r].t === q[m].t && q[r].s < q[m].s))) m = r;
        if (m === i) break; [q[m], q[i]] = [q[i], q[m]]; i = m; } }
    return top;
  }
  run() {
    while (this.q.length) {
      const e = this.heapPop();
      this.now = e.t; e.fn();
      this.peakFds = Math.max(this.peakFds, this.fds);
      this.peakThreads = Math.max(this.peakThreads, this.threads);
      this.peakDns = Math.max(this.peakDns, this.dnsBusy);
    }
  }
  fd(d) { this.fds += d; if (this.fds < 0) this.failures.push('fd count went negative at t=' + this.now); }
  th(d) { this.threads += d; if (this.threads < 0) this.failures.push('thread count went negative at t=' + this.now); }
  check(cond, msg) { if (!cond) this.failures.push(msg + ' at t=' + this.now); }
}

/* ---------------- TCP bridge model ----------------
   Modelled branches (TcpBridge.kt):
   - handle(): SYN admitted only under admitFlow(flows.size, flowLimit()), else RST at once;
     RST in window -> kill(); data after the client FIN -> sendRst + kill();
     client FIN -> EMPTY into toUp (the pump's EOF).
   - kill(): dead, flows.remove, up.close(), EMPTY into toUp, notifyAll.
   - worker(): first flight with a 10 s deadline; connect (10 s); pump thread started;
     read loop: data -> lastActive, EOF -> FIN to client + <=2 s linger + finally,
     RST -> catch -> sendFinAndRst + finally, idle past IdlePolicy -> sendFinAndRst + finally;
     finally: up.close(), flows.remove.
   - pump: EMPTY -> shutdownOutput -> end; write to a dead origin -> catch -> sendFinAndRst/kill, close;
     a blocked write -> StallGuardOut closes the socket after upStallMs. */

class BridgeFlow {
  constructor(sim, bridge, id, client) {
    this.sim = sim; this.bridge = bridge; this.id = id; this.client = client;
    this.dead = false; this.fdOpen = false; this.clientFin = false;
    this.lastActive = sim.now; this.pumpAlive = false; this.writeBlocked = false;
    this.stallTimer = null; this.idleMs = client.sni ? T.IDLE_YT_MS : T.IDLE_OTHER_MS;
  }
  openFd() { if (!this.fdOpen) { this.fdOpen = true; this.sim.fd(1); } }
  closeFd() { if (this.fdOpen) { this.fdOpen = false; this.sim.fd(-1); } }
  kill() { // TcpBridge.kill: dead, flows.remove, up.close(), EMPTY into toUp (the pump's break), notifyAll
    if (this.dead) return;
    this.dead = true;
    this.bridge.flows.delete(this.id);
    this.closeFd();               // kill() closes f.up, which fails a blocked read or write
    this.bridge.endPump(this);    // the EMPTY offered by kill() ends the pump loop
    this.sim.after(0, () => this.bridge.endWorker(this)); // the woken read/poll throws or sees dead: the worker's finally
  }
  finAndRst() { this.client.onBridgeReset?.(); this.kill(); } // sendFinAndRst
}

class Bridge {
  constructor(sim, originScript) {
    this.sim = sim; this.originScript = originScript; this.flows = new Map(); this.nextId = 1;
    this.peakFlows = 0;
  }
  syn(client) { // handle() SYN branch
    if (this.flows.size >= T.FLOW_LIMIT) { client.refused++; return null; } // RST at the door
    const f = new BridgeFlow(this.sim, this, this.nextId++, client);
    this.flows.set(f.id, f);
    this.peakFlows = Math.max(this.peakFlows, this.flows.size);
    this.sim.th(1); // worker (pool thread, ceiling = FLOW_LIMIT, so this never exceeds it)
    this.worker(f);
    return f;
  }
  worker(f) {
    const sim = this.sim;
    // first flight: client's first bytes, or the 10 s deadline, or kill()
    let collected = false;
    const onFirstBytes = () => {
      if (f.dead || collected) return;
      collected = true;
      this.connect(f);
    };
    f.onFirstBytes = onFirstBytes;
    sim.after(T.FIRST_FLIGHT_MS, () => { if (!f.dead && !collected) { collected = true; this.connect(f); } });
  }
  connect(f) {
    const sim = this.sim;
    if (f.dead) { this.endWorker(f); return; } // finally path of a killed-before-connect flow
    if (f.clientFin && f.client.firstBytes === 0) { this.endWorker(f); return; } // clientClosed && firstBytes.isEmpty()
    const o = this.originScript(f);
    if (o.kind === 'refuse') { f.finAndRst(); this.endWorker(f); return; }
    if (o.kind === 'blackhole') { // connect() times out at 10 s
      sim.after(T.CONNECT_MS, () => { if (!f.dead) { f.finAndRst(); this.endWorker(f); } });
      return;
    }
    sim.after(o.connectDelay, () => {
      if (f.dead) { this.endWorker(f); return; } // kill() raced the connect: socket closed, worker returns
      f.openFd();
      this.startPump(f);
      this.readLoop(f, o);
    });
  }
  startPump(f) {
    this.sim.th(1); f.pumpAlive = true; // the ytf-tcp-up thread
    f.onClientData = () => { // a write to the origin
      if (f.dead || !f.pumpAlive) return;
      if (f.writeBlocked) return;
      if (f.originRecvClosed) { if (!f.dead) f.finAndRst(); this.endPump(f); return; } // write to a reset origin: catch -> finAndRst/kill, close, thread ends
      f.lastActive = this.sim.now;
      if (f.originNotReading) { // write blocks: StallGuardOut closes the socket after upStallMs, the write then fails
        f.writeBlocked = true;
        this.sim.after(T.UP_STALL_MS, () => { if (f.writeBlocked && !f.dead) { f.closeFd(); f.finAndRst(); this.endPump(f); } });
      }
    };
    f.onClientFin = () => { if (!f.dead && f.pumpAlive) this.endPump(f); }; // EMPTY -> shutdownOutput -> break
  }
  endPump(f) { if (f.pumpAlive) { f.pumpAlive = false; this.sim.th(-1); } }
  readLoop(f, o) {
    const sim = this.sim;
    // schedule the origin's own script
    o.run(f, {
      data: (n) => { f.lastActive = sim.now; },                 // read returned bytes: sendData to the client
      eof: () => { if (!f.dead) this.eofPath(f); },             // read returned -1
      rst: () => { if (!f.dead) { f.finAndRst(); this.endWorker(f); } }, // read threw: catch -> sendFinAndRst
      recvClosed: () => { f.originRecvClosed = true; },
      stopReading: () => { f.originNotReading = true; },
    });
    // idle check: one tick per soTimeout
    const tick = () => {
      if (f.dead) { this.endWorker(f); return; } // kill() closed the socket: the blocked read throws, the finally runs
      if (sim.now - f.lastActive >= f.idleMs) { f.finAndRst(); this.endWorker(f); return; }
      sim.after(T.READ_TICK_MS, tick);
    };
    sim.after(T.READ_TICK_MS, tick);
  }
  eofPath(f) { // upstream EOF: FIN to the client, then the <=2 s linger, then finally
    const sim = this.sim;
    f.client.onBridgeFin?.();
    const until = sim.now + T.LINGER_MS;
    const linger = () => {
      if (f.dead) { this.endWorker(f); return; }
      if (sim.now >= until || (f.clientFin && f.clientAckedFin)) { this.endWorker(f); return; }
      sim.after(10, linger);
    };
    linger();
  }
  endWorker(f) { // worker finally: up.close(), dead = true, flows.remove; the pump sees dead within one poll
    if (f.workerEnded) return;
    f.workerEnded = true;
    f.closeFd();
    f.dead = true;
    this.flows.delete(f.id);
    this.endPump(f);
    this.sim.th(-1);
  }
}

/* A client on the tun side: a list of timed actions. */
class Client {
  constructor(sim, bridge, script, sni = null) {
    this.sim = sim; this.bridge = bridge; this.script = script; this.sni = sni;
    this.refused = 0; this.firstBytes = 0;
  }
  start(at) {
    this.sim.after(at, () => {
      this.f = this.bridge.syn(this);
      if (!this.f) return;
      let t = 0;
      for (const step of this.script) {
        t += step.wait ?? 0;
        this.sim.after(t, () => this.act(step));
      }
    });
  }
  act(step) {
    const f = this.f;
    if (!f || f.dead) return;
    if (step.data) {
      if (f.clientFin) { f.finAndRst(); return; } // data after the client FIN: sendRst + kill
      if (f.onFirstBytes && f.firstBytes === 0) { this.firstBytes = step.data; const cb = f.onFirstBytes; f.onFirstBytes = null; cb(); }
      else if (this.firstBytes === 0) { this.firstBytes = step.data; }
      f.onClientData?.();
      f.lastActive = this.sim.now;
    }
    if (step.fin) { f.clientFin = true; f.onClientFin?.(); }
    if (step.rst) { f.kill(); } // client RST in window
    if (step.ackBridgeFin) { f.clientAckedFin = true; }
  }
  onBridgeFin() { // the client answers our FIN: ACK, and its own FIN if it has nothing more
    const f = this.f;
    this.sim.after(5, () => { if (f && !f.dead) { f.clientAckedFin = true; if (!this.keepOpen) { f.clientFin = true; f.onClientFin?.(); } } });
  }
  onBridgeReset() {}
}

/* Origin scripts: each returns {kind, connectDelay, run(f, cb)}. */

function originShortOk(responseBytes) { // accept, answer, FIN
  return (f) => ({
    kind: 'ok', connectDelay: 2,
    run(f, cb) {
      f.sim.after(5, () => cb.data(responseBytes));
      f.sim.after(5, () => cb.eof());
    },
  });
}
function originRstMidBody() { // answer part, then RST
  return (f) => ({
    kind: 'ok', connectDelay: 2,
    run(f, cb) {
      f.sim.after(5, () => cb.data(1024));
      f.sim.after(50, () => { cb.recvClosed(); cb.rst(); });
    },
  });
}
function originHalfFin() { // FIN its send side, keep receiving, never closes fully
  return (f) => ({
    kind: 'ok', connectDelay: 2,
    run(f, cb) {
      f.sim.after(5, () => cb.data(1024));
      f.sim.after(10, () => cb.eof()); // origin FIN: the bridge reads -1
    },
  });
}
function originDrip(intervalMs, count) { // one byte every intervalMs, count times, then close
  return (f) => ({
    kind: 'ok', connectDelay: 2,
    run(f, cb) {
      for (let i = 0; i < count; i++) f.sim.after(5 + i * intervalMs, () => cb.data(1));
      f.sim.after(5 + count * intervalMs, () => { cb.recvClosed(); cb.eof(); });
    },
  });
}
function originCloseWhileClientWrites(atMs) { // takes the request, then closes (FIN + RST) mid-upload
  return (f) => ({
    kind: 'ok', connectDelay: 2,
    run(f, cb) {
      f.sim.after(atMs, () => { cb.recvClosed(); cb.rst(); });
    },
  });
}
function originSilentStall() { // accepts, never reads, never closes: the upload write blocks until the stall guard fires
  return (f) => ({
    kind: 'ok', connectDelay: 2,
    run(f, cb) { f.sim.after(5, () => cb.stopReading()); },
  });
}

/* ---------------- origin pool model ----------------
   Modelled branches (OriginPool.kt): borrow (idle reuse with usable() probe, fresh=true drop,
   warm claim with warmWaitMs and the late-socket whenComplete close), giveBack (per-host cap 8,
   total cap 32, TTL sweep inside, drops closed outside the lock), warm (handoff outside the
   lock), clear (generation++, all idle closed), sweepIdle (TTL), connect (openOrClose on the
   plain socket, Watch.closeAfter(handshakeMs) on the TLS handshake, catch closes plain). */

class PoolModel {
  constructor(sim) {
    this.sim = sim; this.idle = new Map(); this.warming = new Map(); this.generation = 0;
    this.peakIdle = 0; this.peakWarmThreads = 0; this.warmThreads = 0;
    sim.after(T.SWEEP_MS, function sweep() {} ); // replaced below (needs recursion)
  }
  startSweeper() {
    const step = () => { this.sweepIdle(); this.sim.after(T.SWEEP_MS, step); };
    this.sim.after(T.SWEEP_MS, step);
  }
  idleList(host) { return this.idle.get(host) ?? []; }
  idleCount() { let n = 0; for (const q of this.idle.values()) n += q.length; return n; }
  dropSock(s) { if (!s.closed) { s.closed = true; this.sim.fd(-1); } }
  sweepIdle() { // sweepIdle(): TTL + dead, closed outside the lock
    const now = this.sim.now;
    for (const [host, q] of [...this.idle]) {
      const keep = q.filter(e => now - e.since <= T.IDLE_TTL_MS && !e.sock.closed && !e.sock.rstWhileIdle);
      for (const e of q) if (!keep.includes(e)) this.dropSock(e.sock);
      if (keep.length) this.idle.set(host, keep); else this.idle.delete(host);
    }
  }
  clear() { // clear(): generation++, every idle socket closed outside the lock
    this.generation++;
    for (const q of this.idle.values()) for (const e of q) this.dropSock(e.sock);
    this.idle.clear();
  }
  connect(host, behavior, done) { // connect(): dns deadline, tcp deadline, handshake deadline
    const sim = this.sim;
    const sock = { closed: false, born: this.generation, rstWhileIdle: false };
    if (behavior.dns === 'stuck') { // BoundedDns: one of 4 slots held until the OS resolver ceiling
      if (sim.dnsBusy >= T.DNS_THREADS) { done('resolver-busy'); return; }
      sim.dnsBusy++;
      sim.after(T.DNS_MS, () => { /* cancel(true): getAllByName ignores it; slot held to the OS ceiling */ });
      sim.after(T.OS_DNS_CEILING_MS, () => { sim.dnsBusy--; });
      done('dns-timeout');
      return;
    }
    const dnsDelay = behavior.dnsDelay ?? 1;
    sim.after(dnsDelay, () => {
      if (behavior.tcp === 'blackhole') { sim.after(T.ORIGIN_CONNECT_MS, () => done('connect-timeout')); return; }
      sim.after(behavior.tcpDelay ?? 2, () => {
        if (behavior.handshake === 'rst') { done('handshake-rst'); return; } // catch closes plain
        if (behavior.handshake === 'drip') { // Watch.closeAfter fires at HANDSHAKE_MS, catch closes plain
          sim.after(T.HANDSHAKE_MS, () => done('handshake-timeout'));
          return;
        }
        sim.after(behavior.handshakeDelay ?? 2, () => {
          if (sock.closed) return;
          sim.fd(1); // a live TLS socket: one fd (the plain socket underneath)
          done(null, sock);
        });
      });
    });
  }
  warm(host, behavior) { // warm(): one background connect unless idle or warming already
    if (this.idleList(host).length > 0 || this.warming.has(host)) return;
    const w = { claimed: false };
    this.warming.set(host, w);
    this.warmThreads++; this.sim.th(1);
    this.peakWarmThreads = Math.max(this.peakWarmThreads, this.warmThreads);
    this.connect(host, behavior, (err, sock) => {
      if (this.warming.get(host) === w) this.warming.delete(host);
      const finish = () => { this.warmThreads--; this.sim.th(-1); };
      if (err) { w.failed = true; finish(); return; }
      if (w.claimed) { w.result = sock; finish(); return; } // borrower takes it via the future
      this.giveBack(host, sock); // unclaimed: idle it (handoff outside the lock)
      finish();
    });
  }
  borrow(host, behavior, fresh = false) { // borrow(): idle reuse with the usable() probe, warm claim, fresh connect
    const sim = this.sim;
    if (fresh) { for (const e of this.idleList(host)) this.dropSock(e.sock); this.idle.delete(host); }
    else {
      const q = this.idleList(host);
      while (q.length) {
        const e = q.shift();
        const age = sim.now - e.since;
        const usable = !e.sock.closed && !e.sock.rstWhileIdle && age <= T.IDLE_TTL_MS; // usable(): closed/TTL/probe read
        if (usable) { if (!q.length) this.idle.delete(host); this.borrowResult(host, e.sock); return { sock: e.sock, reused: true }; }
        this.dropSock(e.sock);
      }
      if (!q.length) this.idle.delete(host);
    }
    const w = this.warming.get(host);
    if (w) { w.claimed = true; this.warming.delete(host); }
    if (w && !w.failed && !w.result) {
      // claim in flight: wait up to warmWaitMs; a late socket is closed by the whenComplete
      let settled = false;
      const poll = () => {
        if (settled) return;
        if (w.result) { settled = true; if (w.result.born === this.generation) this.borrowResult(host, w.result); else this.dropSock(w.result); return; }
        if (w.failed) { settled = true; this.freshConnect(host, behavior); return; }
        sim.after(50, poll);
      };
      poll();
      sim.after(T.WARM_WAIT_MS, () => {
        if (settled) return;
        settled = true;
        if (w.result) this.dropSock(w.result); // whenComplete: the late socket has no taker
        this.freshConnect(host, behavior);
      });
      return 'pending';
    }
    if (w && w.result) { if (w.result.born === this.generation) { this.borrowResult(host, w.result); return 'warm'; } this.dropSock(w.result); }
    this.freshConnect(host, behavior);
    return 'fresh';
  }
  freshConnect(host, behavior) {
    this.connect(host, behavior, (err, sock) => { if (!err) this.borrowResult(host, sock); });
  }
  borrowResult(host, sock) { (this.onBorrow ?? (() => {}))(host, sock); }
  giveBack(host, sock) { // giveBack(): TTL sweep of every host, caps 8 per host / 32 total, drops closed outside the lock
    const now = this.sim.now;
    this.sweepIdle();
    if (sock.closed || sock.rstWhileIdle || sock.born !== this.generation || sock.dirty) { this.dropSock(sock); return; }
    const q = this.idleList(host);
    if (q.length >= T.MAX_IDLE_PER_HOST) { this.dropSock(sock); return; }
    q.push({ sock, since: now });
    this.idle.set(host, q);
    while (this.idleCount() > T.MAX_IDLE_TOTAL) {
      let oldestHost = null, oldestSince = Infinity;
      for (const [h, qq] of this.idle) if (qq.length && qq[0].since < oldestSince) { oldestSince = qq[0].since; oldestHost = h; }
      if (oldestHost == null) break;
      this.dropSock(this.idle.get(oldestHost).shift().sock);
      if (!this.idle.get(oldestHost).length) this.idle.delete(oldestHost);
    }
    this.sim.check(this.idleCount() <= T.MAX_IDLE_TOTAL, 'idle total above cap');
    this.sim.check(q.length <= T.MAX_IDLE_PER_HOST, 'idle per host above cap');
    this.peakIdle = Math.max(this.peakIdle, this.idleCount());
  }
}

/* ---------------- scenarios ---------------- */

const results = [];
function scenario(name, build, expected) {
  const sim = new Sim();
  const ctx = build(sim);
  sim.run();
  const checks = [];
  const ok = expected(sim, ctx, checks);
  for (const f of sim.failures) checks.push('FAIL(counter): ' + f);
  const pass = ok && sim.failures.length === 0;
  results.push({ name, pass, checks });
  return pass;
}

let allPass = true;

/* 1. RST mid-body */
allPass &= scenario('rst-mid-body', (sim) => {
  const bridge = new Bridge(sim, originRstMidBody());
  for (let i = 0; i < 50; i++) new Client(sim, bridge, [{ wait: 0, data: 300 }], 'www.youtube.com').start(i * 10);
  return { bridge };
}, (sim, { bridge }, out) => {
  out.push('end flows=' + bridge.flows.size + ' fds=' + sim.fds + ' threads=' + sim.threads + ' peak flows=' + bridge.peakFlows);
  return sim.fds === 0 && sim.threads === 0 && bridge.flows.size === 0;
});

/* 2. half FIN: origin closes its send side, the client keeps writing for a while */
allPass &= scenario('half-fin-client-still-open', (sim) => {
  const bridge = new Bridge(sim, originHalfFin());
  for (let i = 0; i < 30; i++) {
    const c = new Client(sim, bridge, [
      { wait: 0, data: 300 },
      { wait: 30, data: 200 },   // still writing after the origin FIN
      { wait: 3_000, data: 200 },// after the linger the flow is gone: a no-op
      { wait: 10, fin: true },
    ], 'www.youtube.com');
    c.keepOpen = true; // the client does not answer the bridge FIN with its own FIN right away
    c.start(i * 20);
  }
  return { bridge };
}, (sim, { bridge }, out) => {
  out.push('end flows=' + bridge.flows.size + ' fds=' + sim.fds + ' threads=' + sim.threads + ' peak flows=' + bridge.peakFlows);
  return sim.fds === 0 && sim.threads === 0 && bridge.flows.size === 0;
});

/* 3. byte drip: 1 B/s for 60 s, then close. Flow held by design (drip is activity), then freed. */
allPass &= scenario('byte-drip-then-close', (sim) => {
  const bridge = new Bridge(sim, originDrip(1_000, 60));
  const peaks = { during: null };
  for (let i = 0; i < 10; i++) new Client(sim, bridge, [{ wait: 0, data: 300 }], 'www.youtube.com').start(i * 5);
  sim.after(30_000, () => { peaks.during = { flows: bridge.flows.size, fds: sim.fds, threads: sim.threads }; });
  return { bridge, peaks };
}, (sim, { bridge, peaks }, out) => {
  out.push('mid-drip flows=' + peaks.during.flows + ' fds=' + peaks.during.fds + ' threads=' + peaks.during.threads + ' (held while active, by design)');
  out.push('end flows=' + bridge.flows.size + ' fds=' + sim.fds + ' threads=' + sim.threads);
  return peaks.during.flows === 10 && peaks.during.fds === 10 && peaks.during.threads === 20
    && sim.fds === 0 && sim.threads === 0 && bridge.flows.size === 0;
});

/* 4. origin closes while the client still writes */
allPass &= scenario('origin-close-while-client-writes', (sim) => {
  const bridge = new Bridge(sim, originCloseWhileClientWrites(100));
  for (let i = 0; i < 40; i++) {
    new Client(sim, bridge, [
      { wait: 0, data: 300 },
      { wait: 50, data: 300 },
      { wait: 80, data: 300 },   // arrives after the origin RST: the pump write fails, finAndRst
      { wait: 100, data: 300 },
    ], 'www.youtube.com').start(i * 10);
  }
  return { bridge };
}, (sim, { bridge }, out) => {
  out.push('end flows=' + bridge.flows.size + ' fds=' + sim.fds + ' threads=' + sim.threads + ' peak flows=' + bridge.peakFlows);
  return sim.fds === 0 && sim.threads === 0 && bridge.flows.size === 0;
});

/* 4b. silent origin: accepts, never reads, never closes. The upload write blocks; the stall guard closes the socket at 300 s. */
allPass &= scenario('silent-origin-stall-guard', (sim) => {
  sim.horizon = T.UP_STALL_MS + 20_000;
  const bridge = new Bridge(sim, originSilentStall());
  const mid = {};
  for (let i = 0; i < 10; i++) new Client(sim, bridge, [{ wait: 0, data: 300 }, { wait: 10, data: 300 }], 'www.youtube.com').start(i * 5);
  sim.after(T.UP_STALL_MS - 1_000, () => { mid.before = { flows: bridge.flows.size, fds: sim.fds, threads: sim.threads }; });
  return { bridge, mid };
}, (sim, { bridge, mid }, out) => {
  out.push('just before the guard: flows=' + mid.before.flows + ' fds=' + mid.before.fds + ' threads=' + mid.before.threads + ' (writes blocked, by design)');
  out.push('end flows=' + bridge.flows.size + ' fds=' + sim.fds + ' threads=' + sim.threads);
  return mid.before.flows === 10 && sim.fds === 0 && sim.threads === 0 && bridge.flows.size === 0;
});

/* 5. 10k parallel short connections */
allPass &= scenario('10k-parallel-short', (sim) => {
  const bridge = new Bridge(sim, originShortOk(2048));
  const refused = { n: 0 };
  for (let i = 0; i < 10_000; i++) {
    const c = new Client(sim, bridge, [{ wait: 1, data: 200 }, { wait: 5, fin: true }], 'www.youtube.com');
    const origRefused = c.refused;
    Object.defineProperty(c, 'refused', { get() { return origRefused; }, set(v) { if (v) refused.n++; } });
    c.start(i % 600); // 10k SYNs inside 600 ms
  }
  return { bridge, refused };
}, (sim, { bridge, refused }, out) => {
  out.push('peak flows=' + bridge.peakFlows + ' (cap ' + T.FLOW_LIMIT + ') peak fds=' + sim.peakFds + ' peak threads=' + sim.peakThreads + ' refused-at-door=' + refused.n);
  out.push('end flows=' + bridge.flows.size + ' fds=' + sim.fds + ' threads=' + sim.threads);
  return bridge.peakFlows <= T.FLOW_LIMIT && sim.peakFds <= T.FLOW_LIMIT && sim.peakThreads <= 2 * T.FLOW_LIMIT
    && sim.fds === 0 && sim.threads === 0 && bridge.flows.size === 0 && refused.n > 0;
});

/* 6. origin pool: chaos borrows (RST while idle, drip handshake, stuck DNS, warm claims, clear mid-run) */
allPass &= scenario('origin-pool-chaos', (sim) => {
  const pool = new PoolModel(sim);
  sim.horizon = 400_000; // traffic ends at 200 s; the sweeper chain is cut past the horizon
  pool.startSweeper();
  const hosts = {
    good: { dnsDelay: 1, tcpDelay: 2, handshakeDelay: 3 },
    rstHs: { handshake: 'rst' },
    dripHs: { handshake: 'drip' },
    stuckDns: { dns: 'stuck' },
  };
  let borrowed = 0, idleAfterUse = 0;
  pool.onBorrow = (host, sock) => {
    borrowed++;
    // use it; 30% of good sockets are RST by the origin while sitting idle afterwards
    sim.after(5, () => { if (host === 'good' && borrowed % 3 === 0) sock.rstWhileIdle = true; pool.giveBack(host, sock); });
  };
  // steady traffic on the good host for 200 s
  for (let t = 0; t < 200_000; t += 100) sim.after(t, () => pool.borrow('good', hosts.good));
  // warm-up races on two more hosts
  sim.after(1_000, () => { pool.warm('warmA', hosts.good); pool.borrow('warmA', hosts.good); });
  sim.after(2_000, () => { pool.warm('warmB', hosts.good); pool.warm('warmB', hosts.good); pool.borrow('warmB', hosts.good); });
  // failing origins never produce a socket
  for (let i = 0; i < 5; i++) sim.after(3_000 + i * 500, () => pool.borrow('rstHs', hosts.rstHs));
  for (let i = 0; i < 5; i++) sim.after(4_000 + i * 500, () => pool.borrow('dripHs', hosts.dripHs));
  // stuck DNS: 6 at once, the 5th and 6th fail at the door (4 slots)
  for (let i = 0; i < 6; i++) sim.after(5_000, () => pool.borrow('stuckDns', hosts.stuckDns));
  // a network change mid-run drops every idle socket
  sim.after(100_000, () => pool.clear());
  // after the traffic ends, the sweeper must drain every idle socket past its TTL
  return { pool, stats: () => ({ borrowed, idleAfterUse }) };
}, (sim, { pool }, out) => {
  out.push('peak idle=' + pool.peakIdle + ' (cap ' + T.MAX_IDLE_TOTAL + ') peak warm threads=' + pool.peakWarmThreads + ' peak dns slots=' + sim.peakDns + ' (cap ' + T.DNS_THREADS + ')');
  out.push('end idle=' + pool.idleCount() + ' warming=' + pool.warming.size + ' fds=' + sim.fds + ' threads=' + sim.threads);
  return pool.peakIdle <= T.MAX_IDLE_TOTAL && sim.peakDns <= T.DNS_THREADS
    && pool.idleCount() === 0 && pool.warming.size === 0 && sim.fds === 0 && sim.threads === 0;
});

/* ---------------- report ---------------- */

console.log('relay chaos model (virtual time, resource counts)');
for (const r of results) {
  console.log((r.pass ? 'PASS' : 'FAIL') + '  ' + r.name);
  for (const c of r.checks) console.log('      ' + c);
}
process.exit(allPass ? 0 : 1);
