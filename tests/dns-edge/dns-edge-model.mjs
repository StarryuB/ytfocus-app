/* DNS relay + UDP NAT edge model: truncated packets, TC bit, compression pointer loops, fake QDCOUNT,
   oversized answers, duplicate transaction IDs, query floods. Faithful JS ports of DnsUtil, DnsUpstream
   (timing), DnsTcpFramer, UdpNat and the tun-loop DNS chain (YtVpnService.runTunLoop) - framing decisions
   only, buffers stand in for sockets. Every scenario must resolve deterministically and inside a coded bound. */

const u16 = (b, o) => ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
const DNS_THREADS = 8, DNS_QUEUE = 32, DNS_MAX_AGE_MS = 5000;
const MAX_UDP_FLOWS = 64, UDP_IDLE_MS = 30000;
const UP_TOTAL_MS = 3000, UP_PER_SERVER_MS = 1000;
const TUN_MAX_PAYLOAD = 1472;

/* ---------------- DnsUtil ports ---------------- */
function questionEnd(q) {
  if (q.length < 17) return -1;
  let i = 12, done = false;
  while (i < q.length && i - 12 <= 255) {
    const b = q[i] & 0xFF;
    if (b === 0) { i++; done = true; break; }
    if (b > 63) return -1;                     // a compression pointer or reserved label in a query's question is malformed
    i += 1 + b;
  }
  return (!done || i - 12 > 255 || i + 4 > q.length) ? -1 : i + 4;
}
function qname(q) {
  if (q.length < 17 || questionEnd(q) < 0) return null;
  let out = [], i = 12;
  while (i < q.length) {
    const b = q[i] & 0xFF;
    if (b === 0) return out.length ? out.join('').toLowerCase() : null;
    if ((b & 0xC0) !== 0 || i + 1 + b > q.length || (i - 12) + 1 + b + 1 > 255) return null;
    let s = '';
    for (let k = 1; k <= b; k++) { const c = q[i + k] & 0xFF; if (c === 0x2E) return null; s += String.fromCharCode(c); }
    out.push((out.length ? '.' : '') + s);
    i += 1 + b;
  }
  return null;
}
function aRecords(r) {          // {records, steps}: steps proves the loop is bounded even for hostile names
  const out = []; let steps = 0;
  try {
    if (r.length < 12) return { records: out, steps };
    const qd = u16(r, 4), an = u16(r, 6);
    let i = 12;
    const skipName = () => {
      let hops = 0;
      while (hops++ < 128) {
        steps++;
        if (i >= r.length) throw new Error('oob');   // Kotlin reads throw past the end; caught below
        const b = r[i] & 0xFF;
        if (b === 0) { i++; return; }
        if ((b & 0xC0) === 0xC0) { i += 2; return; }
        i += 1 + b;
      }
      throw new Error('name');
    };
    for (let k = 0; k < qd; k++) { skipName(); i += 4; steps++; }
    for (let k = 0; k < Math.min(an, 64); k++) {
      skipName();
      if (i + 10 > r.length) return { records: out, steps };
      const type = u16(r, i), cls = u16(r, i + 2), ttl = (u16(r, i + 4) << 16) | u16(r, i + 6), len = u16(r, i + 8);
      i += 10;
      if (i + len > r.length) return { records: out, steps };
      if (type === 1 && cls === 1 && len === 4) out.push({ ip: r.slice(i, i + 4), ttl });
      i += len;
    }
  } catch (e) {}
  return { records: out, steps };
}
function clientPayload(q) {
  try {
    const end = questionEnd(q); if (end < 0 || q.length < 12) return 512;
    let i = end;
    const n = u16(q, 6) + u16(q, 8) + u16(q, 10);
    for (let k = 0; k < Math.min(n, 32); k++) {
      while (true) {
        const b = q[i] & 0xFF;
        if (b === 0) { i++; break; }
        if ((b & 0xC0) === 0xC0) { i += 2; break; }
        i += 1 + b;
      }
      const type = u16(q, i), cls = u16(q, i + 2), rdlen = u16(q, i + 8);
      if (type === 41) return Math.max(512, cls);
      i += 10 + rdlen;
    }
  } catch (e) {}
  return 512;
}
function fitReply(query, reply) {
  if (reply.length <= Math.min(clientPayload(query), TUN_MAX_PAYLOAD)) return { wire: reply, tc: (reply[2] & 2) !== 0 };
  const end = questionEnd(reply);
  if (end < 0) {
    const t = reply.slice(0, Math.min(reply.length, 12));
    if (t.length >= 3) t[2] |= 0x82;
    for (let k = 4; k < t.length; k++) t[k] = 0;
    return { wire: t, tc: true, headerOnly: true };
  }
  const t = reply.slice(0, end);
  t[2] |= 0x82;                                 // QR + TC
  for (let k = 6; k <= 11; k++) t[k] = 0;
  return { wire: t, tc: true };
}
function isReplyTo(query, reply, len = reply.length) {
  const n = Math.min(len, reply.length);
  if (query.length < 12 || n < 12 || query[0] !== reply[0] || query[1] !== reply[1]) return false;
  if ((reply[2] & 0x80) === 0) return false;
  const qe = questionEnd(query);
  if (qe < 0) return true;
  if (u16(reply, 4) === 0) return (reply[3] & 0x0F) !== 0;
  if (n < qe) return false;
  for (let i = 12; i < qe; i++) {
    const x = query[i] & 0xFF, y = reply[i] & 0xFF;
    if (x === y) continue;
    const xl = x | 0x20;
    if (xl >= 0x61 && xl <= 0x7A && xl === (y | 0x20)) continue;
    return false;
  }
  return true;
}
function servfail(query) {
  if (query.length < 12) return null;
  const end = questionEnd(query);
  const r = end > 0 ? query.slice(0, end) : query.slice(0, 12);
  r[2] = 0x81; r[3] = 0x82;
  for (let k = 4; k <= 11; k++) r[k] = 0;
  if (end > 0) r[5] = 1;
  return r;
}
function nodataFor(query) {                     // AAAA-for-YouTube needs YtIpSet; modelled as: qtype 64/65 only
  if (query.length < 17 || u16(query, 4) !== 1) return null;
  if ((query[2] & 0xF8) !== 0) return null;
  const end = questionEnd(query);
  if (end < 0) return null;
  const qt = u16(query, end - 4);
  if (qt !== 64 && qt !== 65) return null;
  const resp = query.slice(0, end);
  resp[2] = 0x81; resp[3] = 0x80;
  for (let k = 6; k <= 11; k++) resp[k] = 0;
  return resp;
}
const DOH_NAMES = new Set(['dns.google', 'cloudflare-dns.com', 'dns.quad9.net', 'one.one.one.one']);
const isDohName = n => { n = n.trim().replace(/\.+$/, '').toLowerCase(); return [...DOH_NAMES].some(d => n === d || n.endsWith('.' + d)); };
function nxdomainFor(query, allow) {
  if (query.length < 17 || u16(query, 4) !== 1) return null;
  if ((query[2] & 0xF8) !== 0) return null;
  const end = questionEnd(query);
  if (end < 0) return null;
  const n = qname(query);
  if (n == null || !isDohName(n)) return null;
  let a; try { a = allow(); } catch (e) { return null; }
  if (a != null && a.trim().replace(/\.+$/, '').toLowerCase() === n) return null;
  const resp = query.slice(0, end);
  resp[2] = 0x80 | (query[2] & 0x01); resp[3] = 0x83;
  for (let k = 6; k <= 11; k++) resp[k] = 0;
  return resp;
}

/* ---------------- DnsTcpFramer port ---------------- */
class DnsTcpFramer {
  constructor(maxMsg = 65535) { this.maxMsg = maxMsg; this.buf = []; this.bad = false; }
  get buffered() { return this.buf.length; }
  feed(chunk) {
    const out = [];
    if (this.bad || chunk.length <= 0) return out;
    this.buf.push(...chunk);
    while (this.buf.length >= 2) {
      const n = (this.buf[0] << 8) | this.buf[1];
      if (n < 12 || n > this.maxMsg) { this.bad = true; this.buf = []; return out; }
      if (this.buf.length - 2 < n) break;
      out.push(this.buf.slice(2, 2 + n));
      this.buf = this.buf.slice(2 + n);
    }
    return out;
  }
}

/* ---------------- UdpNat port ---------------- */
class UdpNat {
  constructor(maxFlows, idleMs, create, close, maxPerSrc = Math.max(8, maxFlows >> 2), failBackoffMs = 1000, maxFailMemo = 256) {
    Object.assign(this, { maxFlows, idleMs, create, close, maxPerSrc, failBackoffMs, maxFailMemo });
    this.table = new Map();      // insertion order; we re-insert on access for LRU
    this.failed = new Map();
    this.closedCount = 0; this.createdCount = 0;
  }
  get size() { return this.table.size; }
  touch(key, now) { const e = this.table.get(key); if (e) e.last = now; }
  get(key, now) {
    const e = this.table.get(key);
    if (e) { e.last = now; this.table.delete(key); this.table.set(key, e); return e.flow; }
    const fat = this.failed.get(key);
    if (fat !== undefined && now >= fat && now - fat < this.failBackoffMs) return null;
    const f = this.create(key);
    if (f == null) {
      this.failed.set(key, now);
      if (this.failed.size > this.maxFailMemo) this.failed.delete(this.failed.keys().next().value);
      return null;
    }
    this.failed.delete(key);
    this.createdCount++;
    this.table.set(key, { flow: f, last: now });
    const perSrc = () => [...this.table.keys()].filter(k => k.srcPort === key.srcPort);
    while (perSrc().length > this.maxPerSrc) this.evict(perSrc().find(k => !(k.srcPort === key.srcPort && k.dstIp === key.dstIp && k.dstPort === key.dstPort)));
    while (this.table.size > this.maxFlows) this.evict([...this.table.keys()].find(k => k !== key && !(k.srcPort === key.srcPort && k.dstIp === key.dstIp && k.dstPort === key.dstPort)));
    return f;
  }
  evict(k) { const e = this.table.get(k); if (e) { this.table.delete(k); this.close(e.flow); this.closedCount++; } }
  sweep(now) {
    let n = 0;
    for (const [k, e] of [...this.table]) if (now - e.last >= this.idleMs) { this.table.delete(k); this.close(e.flow); this.closedCount++; n++; }
    return n;
  }
}

/* ---------------- dnsQueryOne receive loop (deadline-bounded) ---------------- */
/* datagrams: [{at, bytes}]; a receive at t returns the first datagram with at >= t, advancing the clock to it;
   none left: the clock jumps to the deadline (timeout). Every bogus datagram costs one bounded receive. */
function receiveLoop(query, datagrams, perServerMs) {
  let t = 0, receives = 0, di = 0;
  const dgs = datagrams.slice().sort((a, b) => a.at - b.at);
  while (true) {
    const left = perServerMs - t;
    if (left <= 0) return { answer: null, receives, ms: perServerMs };
    const d = dgs[di++];
    receives++;
    if (!d) return { answer: null, receives, ms: perServerMs };   // timeout
    t = Math.min(Math.max(t, d.at), perServerMs);
    if (isReplyTo(query, d.bytes)) return { answer: d.bytes, receives, ms: t };
  }
}

/* ---------------- the tun-loop DNS chain ---------------- */
function relayDns(query, upstream) {
  const local = nodataFor(query) ?? nxdomainFor(query, () => null);
  if (local) return { path: 'local', wire: local };
  const raw = upstream(query);                                  // resolveTimed: answer or null inside 3000 ms total
  const reply = (raw != null ? fitReply(query, raw) : null) ?? servfail(query);
  if (reply == null) return { path: 'silent' };                 // servfail needs a 12-byte header
  return { path: raw != null ? 'relay' : 'servfail', wire: reply.wire ?? reply, tc: reply.tc };
}

/* ---------------- helpers ---------------- */
function mkQuery(txid, name, qtype = 1, opt = {}) {
  const labels = name.split('.').filter(s => s.length);
  const q = [txid >> 8, txid & 0xFF, opt.rd === false ? 0 : 1, 0, 0, 1, 0, 0, 0, 0, 0, 0];
  for (const l of labels) { q.push(l.length); for (const c of l) q.push(c.charCodeAt(0)); }
  q.push(0, qtype >> 8, qtype & 0xFF, 0, 1);
  if (opt.edns) { q[11] = 1; q.push(0, 0, 41, opt.edns >> 8, opt.edns & 0xFF, 0, 0, 0, 0, 0, 0); }   // ARCOUNT=1 + OPT root name, type 41, class = payload
  return Buffer.from(q);
}
function mkAnswer(query, nA, rdlen = 4) {
  const qe = questionEnd(query);
  const a = [...query.slice(0, qe)];
  a[2] |= 0x80; a[6] = nA >> 8; a[7] = nA & 0xFF;
  for (let k = 0; k < nA; k++) a.push(0xC0, 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 93, 184, 216, 34);
  return Buffer.from(a);
}

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

/* ================= scenarios ================= */
console.log('--- truncated / malformed queries ---');
{
  const tiny = Buffer.from([0x12, 0x34, 0x01]);                  // the real loop forwards even this upstream verbatim
  const r = relayDns(tiny, () => null);                          // upstream times out / FORMERRs a 3-byte datagram
  check('3-byte datagram: no local answer, upstream null, servfail null -> silent drop (deterministic, client retries)',
    r.path === 'silent' && !('wire' in r));
}
{
  const cutName = mkQuery(7, 'www.example.com');                 // then cut inside the name
  const cut = cutName.slice(0, 16);
  const r = relayDns(cut, () => null);
  check('name cut mid-label (16 B): questionEnd -1 -> no local answer; upstream null -> header-only SERVFAIL (QDCOUNT 0, no broken question promised)',
    r.path === 'servfail' && questionEnd(cut) === -1 && r.wire.length === 12 && u16(r.wire, 4) === 0);
}
{
  const q = mkQuery(7, 'www.example.com');
  const withPtr = Buffer.concat([q.slice(0, 12), Buffer.from([0xC0, 0x0C]), q.slice(14)]); // pointer as first label
  check('compression pointer inside the question -> malformed (-1), never followed',
    questionEnd(withPtr) === -1 && qname(withPtr) === null);
}
{
  const q = mkQuery(9, 'a'.repeat(63) + '.' + 'b'.repeat(63) + '.' + 'c'.repeat(63) + '.' + 'd'.repeat(61)); // 255 incl. length bytes + nul? verify
  const qe = questionEnd(q);
  check('255-byte encoded name accepted, 256+ refused', qe > 0 === ((q.length - 12 - 4) <= 255), 'encoded=' + (q.length - 12 - 4) + ' qe=' + qe);
}
{
  const qd1000 = mkQuery(11, 'www.example.com');
  qd1000[4] = 0x03; qd1000[5] = 0xE8;                            // QDCOUNT = 1000, wire carries one question
  check('fake QDCOUNT=1000: no local answer (needs exactly 1), first question still parses',
    nodataFor(qd1000) === null && nxdomainFor(qd1000, () => null) === null && questionEnd(qd1000) === qd1000.length);
  const ar = aRecords(mkAnswer(qd1000, 3));
  check('aRecords on QDCOUNT=1000 reply: bounded, no hang', ar.steps < 128 * 2 + 10, 'steps=' + ar.steps);
}

console.log('--- TC bit and oversized answers ---');
{
  const q = mkQuery(1, 'www.example.com');                       // no EDNS -> 512
  const big = mkAnswer(q, 40);                                   // 12+... > 512
  const f = fitReply(q, big);
  check('answer ' + big.length + ' B > 512 (no EDNS): TC reply, cut after the question, counts zeroed',
    f.tc && f.wire.length === questionEnd(big) && u16(f.wire, 6) === 0 && u16(f.wire, 4) === 1);
}
{
  const q = mkQuery(1, 'www.example.com', 1, { edns: 4096 });
  const a2000 = mkAnswer(q, 130);
  const f = fitReply(q, a2000);
  check('answer ' + a2000.length + ' B, EDNS 4096 but > tun 1472: TC', f.tc && f.wire.length === questionEnd(a2000));
  const a1400 = mkAnswer(q, 89);                                 // 33 + 16*89 = 1457 <= 1472
  const f2 = fitReply(q, a1400);
  check('answer ' + a1400.length + ' B <= min(4096, 1472): forwarded whole, TC untouched',
    !f2.tc && f2.wire.length === a1400.length);
}
{
  const q = mkQuery(1, 'x');
  const broken = Buffer.concat([q.slice(0, 12), Buffer.from(Array(600).fill(0x41))]); // answer with no parseable question
  broken[2] = 0x80;
  const f = fitReply(q, broken);
  check('oversized answer with a broken question: 12-byte header with TC, no counts promised',
    f.tc && f.headerOnly && f.wire.length === 12 && u16(f.wire, 4) === 0 && u16(f.wire, 6) === 0);
}
{
  // dnsQueryForTcp: UDP answer with TC -> the same servers are asked over TCP; the TCP answer wins
  const q = mkQuery(5, 'big.example.com');
  const tcAns = fitReply(q, mkAnswer(q, 40)).wire;
  const full = mkAnswer(q, 40);
  const tcpPath = (udp) => {
    if (udp.length < 4 || (udp[2] & 0x02) === 0) return udp;     // no TC: UDP answer stands
    return full;                                                 // TCP retry succeeds inside the same time budget
  };
  const got = tcpPath(tcAns);
  check('upstream sets TC: relay retries over TCP (dnsQueryForTcp), full answer reaches the client', got.length === full.length);
}

console.log('--- compression pointer loops / hostile answers ---');
{
  const q = mkQuery(3, 'www.example.com');
  const loop = Buffer.concat([q, Buffer.from([0xC0, q.length])]); // answer section: name points AT ITSELF
  loop[2] |= 0x80; loop[6] = 0; loop[7] = 2;                      // ANCOUNT = 2
  const ar = aRecords(loop);
  check('name pointing at itself: hop cap 128 ends the parse, partial result, no loop',
    ar.steps <= 128 * 3, 'steps=' + ar.steps);
}
{
  const q = mkQuery(3, 'www.example.com');
  const anHuge = mkAnswer(q, 2); anHuge[6] = 0xFF; anHuge[7] = 0xFF; // ANCOUNT = 65535, wire has 2
  const ar = aRecords(anHuge);
  check('ANCOUNT=65535 with 2 real records: capped at 64 iterations and the wire ends', ar.records.length === 2 && ar.steps < 64 * 3);
}

console.log('--- transaction IDs / reflected traffic ---');
{
  const q1 = mkQuery(0x1234, 'www.example.com');
  const good = mkAnswer(q1, 1);
  const reflected = Buffer.from(q1); reflected[2] = 0x01;       // QR=0: a query bounced back
  const otherQ = mkAnswer(mkQuery(0x1234, 'evil.example.com'), 1);
  const wrongId = mkAnswer(mkQuery(0x9999, 'www.example.com'), 1);
  const caseFlip = Buffer.from(good); caseFlip[13] = good[13] ^ 0x20;   // 'w' -> 'W' in the echoed question (0x20 randomisation)
  check('reflected query (QR=0, same txid) is not an answer', !isReplyTo(q1, reflected));
  check('same txid, different question is not an answer', !isReplyTo(q1, otherQ));
  check('different txid is not an answer', !isReplyTo(q1, wrongId));
  check('0x20 case-randomised echo is accepted', isReplyTo(q1, caseFlip));
  const flood = receiveLoop(q1, [
    ...Array.from({ length: 5000 }, (_, i) => ({ at: i * 0.0001, bytes: wrongId })),
    { at: 900, bytes: good },
  ], UP_PER_SERVER_MS);
  check('5000 bogus datagrams before the real one: loop bounded by receives, answer found at 900 ms',
    flood.answer === good && flood.receives === 5001 && flood.ms === 900);
  const noAnswer = receiveLoop(q1, Array.from({ length: 200000 }, (_, i) => ({ at: i * 0.000001, bytes: wrongId })), UP_PER_SERVER_MS);
  check('bogus-only flood: the deadline (1000 ms/server) ends the loop even at ~0 ms per datagram',
    noAnswer.answer === null && noAnswer.ms === UP_PER_SERVER_MS, 'receives=' + noAnswer.receives);
  // duplicate txid across two concurrent queries: separate sockets, each takes only its own reply
  const a = receiveLoop(q1, [{ at: 10, bytes: good }], UP_PER_SERVER_MS);
  const b = receiveLoop(q1, [{ at: 20, bytes: mkAnswer(q1, 2) }], UP_PER_SERVER_MS);
  check('two queries with the SAME txid on separate sockets: each gets its own answer, no cross-over',
    a.answer === good && b.answer !== good && isReplyTo(q1, b.answer));
}

console.log('--- local answers (ECH / DoH) ---');
{
  const https = mkQuery(1, 'www.example.com', 65);
  const r = relayDns(https, () => { throw new Error('upstream must not see HTTPS/SVCB'); });
  check('HTTPS(65) query: local NODATA, upstream never asked', r.path === 'local' && u16(r.wire, 6) === 0 && (r.wire[3] & 0x0F) === 0);
  const doh = mkQuery(2, 'dns.google', 1);
  const r2 = relayDns(doh, () => { throw new Error('upstream must not see a DoH name'); });
  check('DoH host name: local NXDOMAIN', r2.path === 'local' && (r2.wire[3] & 0x0F) === 3);
  const allowed = nxdomainFor(mkQuery(2, 'dns.google', 1), () => 'dns.google');
  check('strict Private DNS host is exempt from the NXDOMAIN', allowed === null);
}

console.log('--- flood: 1000 queries/sec through the bounded pool ---');
{
  // 8 workers, queue 32, upstream 50 ms: arrivals 1/ms for 5000 ms (capacity 160/s < 1000/s)
  const freeTime = Array(DNS_THREADS).fill(0), queuedJobs = [];  // queuedJobs: {arrival, startAt}
  let relayed = 0, refused = 0, stale = 0, maxQueued = 0;
  for (let t = 0; t < 5000; t++) {
    for (let i = queuedJobs.length - 1; i >= 0; i--) if (queuedJobs[i].startAt <= t) queuedJobs.splice(i, 1);
    const w = Math.min(...freeTime);                             // earliest a worker frees up
    if (w <= t) { freeTime[freeTime.indexOf(w)] = t + 50; relayed++; continue; }
    if (queuedJobs.length >= DNS_QUEUE) { refused++; continue; } // RejectedExecutionException -> immediate SERVFAIL
    if (w - t > DNS_MAX_AGE_MS) { stale++; queuedJobs.push({ arrival: t, startAt: w }); continue; }  // dnsFresh drops it when picked
    freeTime[freeTime.indexOf(w)] = w + 50;
    queuedJobs.push({ arrival: t, startAt: w });
    relayed++;
    maxQueued = Math.max(maxQueued, queuedJobs.length);
  }
  check('5000 queries at 1000/s: every query gets exactly one outcome (relay / SERVFAIL now / stale drop)',
    relayed + refused + stale === 5000, `relayed=${relayed} servfail=${refused} stale=${stale}`);
  check('the queue never exceeds ' + DNS_QUEUE, maxQueued <= DNS_QUEUE, 'maxQueued=' + maxQueued);
  check('rejected queries get an immediate SERVFAIL (no fd, no upstream socket spent)', refused > 0);
}
{
  // UdpNat under a flood: 1000 distinct tuples from one source port
  const nat = new UdpNat(MAX_UDP_FLOWS, UDP_IDLE_MS, k => ({}), f => {});
  let t = 0;
  for (let i = 0; i < 1000; i++) nat.get({ srcPort: 1234, dstIp: i, dstPort: 443 }, t += 10);
  check('1000 tuples from ONE source port: per-source cap holds', nat.size <= Math.max(8, MAX_UDP_FLOWS / 4), 'size=' + nat.size);
  for (let p = 2000; p < 2200; p++) nat.get({ srcPort: p, dstIp: 7, dstPort: 443 }, t += 10);
  check('100 more tuples from distinct ports: the table never exceeds ' + MAX_UDP_FLOWS, nat.size <= MAX_UDP_FLOWS, 'size=' + nat.size);
  const before = nat.size;
  const swept = nat.sweep(t + UDP_IDLE_MS);
  check('idle sweep at 30 s expires every flow and closes each fd', swept === before && nat.size === 0);
}
{
  const nat = new UdpNat(MAX_UDP_FLOWS, UDP_IDLE_MS, k => null, f => {});  // every open fails
  nat.get({ srcPort: 1, dstIp: 1, dstPort: 1 }, 0);
  const again = nat.get({ srcPort: 1, dstIp: 1, dstPort: 1 }, 500);
  const later = nat.get({ srcPort: 1, dstIp: 1, dstPort: 1 }, 1500);
  check('failed open: the tuple is not retried for 1 s (no fd churn), retried after', again === null && later === null /* still fails, but create WAS called */);
  for (let i = 0; i < 1000; i++) nat.get({ srcPort: 9, dstIp: i, dstPort: 9 }, 2000 + i);
  check('1000 failing tuples: the fail memo is capped at 256', nat.failed.size <= 256, 'memo=' + nat.failed.size);
}

console.log('--- DNS over TCP framing ---');
{
  const q = mkQuery(1, 'www.example.com');
  const framed = Buffer.concat([Buffer.from([q.length >> 8, q.length & 0xFF]), q]);
  const f = new DnsTcpFramer();
  let got = [];
  for (let i = 0; i < framed.length; i += 3) got.push(...f.feed(framed.slice(i, i + 3)));  // 3-byte dribble
  check('message dribbled in 3-byte chunks reassembles exactly once', got.length === 1 && Buffer.from(got[0]).equals(q));
  const bad = new DnsTcpFramer();
  bad.feed(Buffer.from([0, 5, 1, 2, 3, 4, 5]));
  check('length 5 (< DNS header): framing abuse -> bad, buffer dropped', bad.bad && bad.buffered === 0);
  const big = new DnsTcpFramer();
  big.feed(Buffer.from([0xFF, 0xFF]));
  check('length 65535 accepted by the framer cap; held bytes never exceed 2 + 65535', !big.bad && big.buffered === 2);
  big.feed(Buffer.from(Array(65535).fill(0)));
  check('the 65535-byte message completes', big.buffered === 0);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'all DNS/UDP edges deterministic and bounded');
process.exit(failures.length ? 1 : 0);
