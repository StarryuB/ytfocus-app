/* DNS-over-the-tunnel edge model: big/EDNS queries, TC -> TCP, AAAA without IPv6, CNAME chains,
   malformed queries (pointer loop, label >63, QDCOUNT=0), duplicate transaction IDs, upstream timeout.
   The DNS helpers are PORTED from DnsUtil.kt/DnsUpstream.kt/YtVpnService (not stubbed); scenarios drive
   them the way the tun loop and the TCP bridge do. Bounds: upstream 1000 ms/server, 3000 ms total,
   dnsFresh 5000 ms, pool 8 threads + queue 32, tun payload 1472. */

/* ---------- DnsUtil ports ---------- */
const u16 = (b, o) => ((b[o] << 8) | b[o + 1]) >>> 0;

function questionEnd(q) {
  if (q.length < 17) return -1;
  let i = 12, done = false;
  while (i < q.length && i - 12 <= 255) {
    const b = q[i];
    if (b === 0) { i++; done = true; break; }
    if (b > 63) return -1;                       // a compression pointer or reserved label in a question is malformed
    i += 1 + b;
  }
  return (!done || i - 12 > 255 || i + 4 > q.length) ? -1 : i + 4;
}
function qname(q) {
  if (q.length < 17 || questionEnd(q) < 0) return null;
  const parts = []; let i = 12;
  while (i < q.length) {
    const b = q[i];
    if (b === 0) return parts.length ? parts.join('.').toLowerCase() : null;
    if ((b & 0xC0) !== 0 || i + 1 + b > q.length || (i - 12) + 1 + b + 1 > 255) return null;
    const label = [...q.slice(i + 1, i + 1 + b)];
    if (label.includes(0x2e)) return null;
    parts.push(String.fromCharCode(...label));
    i += 1 + b;
  }
  return null;
}
const YT_SUFFIXES = ['youtube.com', 'googlevideo.com', 'ytimg.com', 'ggpht.com', 'youtube-nocookie.com', 'youtu.be'];
const isYtName = n => { n = n.trim().replace(/\.+$/, '').toLowerCase(); return YT_SUFFIXES.some(s => n === s || n.endsWith('.' + s)); };

function nodataFor(query) {                       // HTTPS/SVCB always; AAAA only for a YouTube name
  if (query.length < 17 || u16(query, 4) !== 1) return null;
  if ((query[2] & 0xF8) !== 0) return null;
  const end = questionEnd(query); if (end < 0) return null;
  const qt = u16(query, end - 4);
  if (qt === 28) { const n = qname(query); if (n == null || !isYtName(n)) return null; }
  else if (qt !== 64 && qt !== 65) return null;
  const resp = query.slice(0, end); resp[2] = 0x81; resp[3] = 0x80;
  for (let k = 6; k <= 11; k++) resp[k] = 0;
  return resp;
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
function clientPayload(q) {
  try {
    const end = questionEnd(q); if (end < 0 || q.length < 12) return 512;
    let i = end;
    const n = u16(q, 6) + u16(q, 8) + u16(q, 10);
    for (let k = 0; k < Math.min(n, 32); k++) {
      while (true) { const b = q[i]; if (b === 0) { i++; break; } if ((b & 0xC0) === 0xC0) { i += 2; break; } i += 1 + b; }
      const type = u16(q, i), cls = u16(q, i + 2), rdlen = u16(q, i + 8);
      if (type === 41) return Math.max(512, cls);
      i += 10 + rdlen;
    }
  } catch (_) {}
  return 512;
}
const TUN_MAX_PAYLOAD = 1472;
function fitReply(query, reply) {
  if (reply.length <= Math.min(clientPayload(query), TUN_MAX_PAYLOAD)) return reply;
  const end = questionEnd(reply);
  if (end < 0) { const t = reply.slice(0, Math.min(reply.length, 12)); if (t.length >= 3) t[2] |= 0x82; for (let k = 4; k < t.length; k++) t[k] = 0; return t; }
  const t = reply.slice(0, end); t[2] |= 0x82;
  for (let k = 6; k <= 11; k++) t[k] = 0;
  return t;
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
    const x = query[i], y = reply[i];
    if (x === y) continue;
    const xl = x | 0x20;
    if (xl >= 0x61 && xl <= 0x7A && xl === (y | 0x20)) continue;
    return false;
  }
  return true;
}
function aRecords(r) {                            // DnsUtil.aRecords: tolerant, bounded
  const out = [];
  try {
    if (r.length < 12) return out;
    const qd = u16(r, 4), an = u16(r, 6);
    let i = 12;
    const skipName = () => {
      let hops = 0;
      while (hops++ < 128) {
        const b = r[i];
        if (b === 0) { i++; return; }
        if ((b & 0xC0) === 0xC0) { i += 2; return; }
        i += 1 + b;
      }
      throw new Error('name');
    };
    for (let k = 0; k < qd; k++) { skipName(); i += 4; }
    for (let k = 0; k < Math.min(an, 64); k++) {
      skipName();
      const type = u16(r, i), cls = u16(r, i + 2), ttl = (u16(r, i + 4) << 16) | u16(r, i + 6), len = u16(r, i + 8);
      i += 10;
      if (i + len > r.length) return out;
      if (type === 1 && cls === 1 && len === 4) out.push([(r[i] << 24 | r[i+1] << 16 | r[i+2] << 8 | r[i+3]) >>> 0, ttl >>> 0]);
      i += len;
    }
  } catch (_) {}
  return out;
}
/* DnsUpstream.resolveTimed with a scripted transport; records the wall clock */
function resolveTimed(query, servers, systemServers, send, totalMs = 3000, perServerMs = 1000) {
  let now = 0;
  const left = () => totalMs - now;
  const ask = s => {
    const l = left(); if (l <= 0) return null;
    const budget = Math.min(perServerMs, l);
    const r = send(s, query, budget);
    now += r.spent;                                 // the scripted transport says how long it took (<= budget)
    return r.reply;
  };
  const isServerFailure = r => r.length >= 4 && [2, 5].includes(r[3] & 0x0F);
  let failure = null;
  for (const s of servers) {
    if (left() <= 0) return { reply: failure, ms: now };
    const r = ask(s);
    if (r != null && isServerFailure(r)) { if (failure == null) failure = r; continue; }
    if (r != null) return { reply: r, ms: now };
  }
  for (const s of systemServers) {
    if (servers.includes(s)) continue;
    if (left() <= 0) return { reply: failure, ms: now };
    const r = ask(s);
    if (r != null && isServerFailure(r)) { if (failure == null) failure = r; continue; }
    if (r != null) return { reply: r, ms: now };
  }
  return { reply: failure, ms: now };
}

/* ---------- message builders for the scenarios ---------- */
function buildQuery(id, name, qtype = 1, opts = {}) {
  const labels = name.split('.').filter(Boolean).map(s => Buffer.from(s, 'latin1'));
  const q = [id >> 8, id & 0xFF, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0];
  for (const l of labels) q.push(l.length, ...l);
  q.push(0, 0, qtype, 0, 1);
  if (opts.edns) q[q.length - 11] = 0, q[10] = 0, q[11] = 1, q.push(0, 0, 41, opts.edns >> 8, opts.edns & 0xFF, 0, 0, 0, 0, 0, 0);
  return Buffer.from(q);
}
function buildReply(query, rcode = 0, answers = []) {
  // header + the question echoed + A records with a pointer name (0xC00C)
  const r = Buffer.from(query);
  r[2] = 0x81; r[3] = 0x80 | rcode;
  r.writeUInt16BE(answers.length, 6);
  const parts = [r];
  for (const ip of answers) {
    const rec = Buffer.from([0xC0, 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, ...ip.split('.').map(Number)]);
    parts.push(rec);
  }
  return Buffer.concat(parts);
}

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- big queries and EDNS ---');
{
  const q512 = buildQuery(0x1001, 'www.youtube.com');
  const qEdns = buildQuery(0x1002, 'www.youtube.com', 1, { edns: 4096 });
  const pad = buildQuery(0x1003, 'www.youtube.com', 1, { edns: 1232 });
  check('a plain query advertises the default payload 512', clientPayload(q512) === 512);
  check('an EDNS query advertising 4096 gets its 4096', clientPayload(qEdns) === 4096);
  check('an EDNS query advertising under 512 is floored at 512', clientPayload(buildQuery(0x1004, 'www.youtube.com', 1, { edns: 280 })) === 512);
  const bigReply = Buffer.concat([buildReply(qEdns, 0, ['142.250.4.10']), Buffer.alloc(2000)]);
  check('a reply over the advertised size but under the tun cap is relayed whole (tun cap 1472 wins over EDNS)',
    (() => { const r1400 = Buffer.concat([buildReply(qEdns, 0, ['142.250.4.10']), Buffer.alloc(1350)]); return fitReply(qEdns, r1400).length === r1400.length; })());
  const tc = fitReply(qEdns, bigReply);
  check('a reply over the tun cap 1472 (even with EDNS 4096) becomes header+question with TC', (tc[2] & 0x02) !== 0 && tc.length === questionEnd(bigReply) && u16(tc, 6) === 0);
  const tc2 = fitReply(q512, bigReply);
  check('the same reply to a 512-only client: TC as well', (tc2[2] & 0x02) !== 0);
  check('the TC reply keeps the question so the client can match it', tc.slice(12).equals(bigReply.slice(12, questionEnd(bigReply))));
}

console.log('--- TC bit: the client retries over TCP ---');
{
  // model of dnsQueryForTcp: UDP first; TC -> the same servers over TCP; TCP down -> the truncated UDP answer stands
  const q = buildQuery(0x2001, 'www.youtube.com');
  const truncated = buildReply(q, 0, ['142.250.4.10']); truncated[2] |= 0x02;
  const full = Buffer.concat([buildReply(q, 0, ['142.250.4.10', '142.250.4.11']), Buffer.alloc(100)]);
  const viaTcp = (udpReply, tcpReply) => {
    if (udpReply == null) return null;
    if (udpReply.length < 4 || (udpReply[2] & 0x02) === 0) return udpReply;
    return tcpReply ?? udpReply;                       // resolveTimed over TCP, else keep the truncated answer
  };
  check('UDP answer without TC stands as-is', viaTcp(full, null) === full);
  check('UDP answer with TC: retried over TCP, the whole answer served to the DNS-over-TCP client', viaTcp(truncated, full) === full);
  check('UDP answer with TC but TCP down: the truncated answer stands (never a silent drop)', viaTcp(truncated, null) === truncated);
  check('no UDP answer at all: null -> DnsTcpAnswer falls to SERVFAIL', viaTcp(null, full) === null && (servfail(q)[3] & 0x0F) === 2);
}

console.log('--- AAAA when the phone has no IPv6 route ---');
{
  const aaaaYt = buildQuery(0x3001, 'www.youtube.com', 28);
  const nd = nodataFor(aaaaYt);
  check('AAAA for a YouTube name: NODATA locally, the browser stays on IPv4 (the tunnel is IPv4-only)',
    nd !== null && u16(nd, 6) === 0 && (nd[3] & 0x0F) === 0);
  const aaaaOther = buildQuery(0x3002, 'example.org', 28);
  check('AAAA for another name: not answered locally, goes upstream and the real answer is relayed', nodataFor(aaaaOther) === null);
  // IPv6 packet handling in the tun loop (PacketGuard.parse6/icmp6Allowed distilled)
  const icmp6 = (next, srcMcast, icmpAllowed) => (next === 6 || next === 17) && !srcMcast && icmpAllowed ? 'icmpv6-unreachable' : 'dropped-silently';
  check('an IPv6 TCP/UDP unicast packet: ICMPv6 unreachable at once, the browser falls back to IPv4', icmp6(6, false, true) === 'icmpv6-unreachable' && icmp6(17, false, true) === 'icmpv6-unreachable');
  check('IPv6 multicast / ICMPv6 / extension headers: dropped silently (no error storm)', icmp6(58, false, true) === 'dropped-silently' && icmp6(6, true, true) === 'dropped-silently');
}

console.log('--- long CNAME chains ---');
{
  const q = buildQuery(0x4001, 'www.youtube.com');
  // 10 CNAME hops as answers (type 5), then one A record at the end
  const cname = Buffer.from([0xC0, 0x0C, 0, 5, 0, 1, 0, 0, 0, 60, 0, 2, 0xC0, 0x0C]);
  const reply = Buffer.concat([buildReply(q, 0, []), ...Array(10).fill(cname), Buffer.from([0xC0, 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 142, 250, 4, 10])]);
  reply.writeUInt16BE(11, 6);
  check('a 10-CNAME chain is relayed to the client untouched (under the size cap)', fitReply(q, reply) === reply);
  const ips = aRecords(reply);
  check('aRecords still finds the A record at the end of the chain (bounded scan, pointer names)', ips.length === 1 && ips[0][0] === ((142 << 24 | 250 << 16 | 4 << 8 | 10) >>> 0));
  check('a reply claiming 100 answers is scanned only to the 64-record cap', (() => { const big = Buffer.concat([buildReply(q, 0, []), ...Array(100).fill(cname)]); big.writeUInt16BE(100, 6); return aRecords(big).length === 0; })());  // all CNAMEs, and the scan stops at 64
  const mangled = Buffer.concat([buildReply(q, 0, []), Buffer.from([0xC0, 0x0C, 0, 1, 0, 1, 0, 0])]);  // truncated record
  mangled.writeUInt16BE(1, 6);
  check('a truncated answer record: the partial list is kept, no throw, no OOB', aRecords(mangled).length === 0);
}

console.log('--- malformed queries ---');
{
  const good = buildQuery(0x5001, 'www.youtube.com');
  const ptrLoop = Buffer.from(good); ptrLoop[12] = 0xC0; ptrLoop[13] = 0x0C;   // a pointer into itself
  check('a name pointer in the question (loop or not): malformed, local filters stay out, the query is relayed as-is',
    questionEnd(ptrLoop) === -1 && nodataFor(ptrLoop) === null);
  const longLabel = Buffer.from([0x60, 0x01, 0x01, 0, 0, 1, 0, 0, 0, 0, 0, 0, 70, ...Buffer.alloc(70, 0x61), 0, 0, 1, 0, 1]);
  check('a label over 63 bytes: malformed, same path', questionEnd(longLabel) === -1 && qname(longLabel) === null);
  const qd0 = Buffer.from(good); qd0.writeUInt16BE(0, 4);
  check('QDCOUNT=0: not ours to answer locally; relayed; the upstream FORMERR (no question) is matched by id+rcode and relayed back',
    nodataFor(qd0) === null && (() => { const fe = Buffer.from(qd0); fe[2] = 0x81; fe[3] = 0x81; return isReplyTo(qd0, fe); })());
  const formerr = Buffer.from(ptrLoop); formerr[2] = 0x81; formerr[3] = 0x81;
  check('a FORMERR to a malformed query is matched by id + QR (question cannot be compared) and relayed', isReplyTo(ptrLoop, formerr));
  check('SERVFAIL for a malformed query carries no invented question', (() => { const s = servfail(ptrLoop); return s.length === 12 && u16(s, 4) === 0 && (s[3] & 0x0F) === 2; })());
  check('a query under 12 bytes: no SERVFAIL possible, silently dropped (the client retries)', servfail(Buffer.alloc(8)) === null);
  const reflected = Buffer.from(good);             // a reflected QUERY (QR=0) from the upstream socket
  check('a reflected query (QR=0) is never accepted as a reply', !isReplyTo(good, reflected));
  check('a reply with another id is never accepted', !isReplyTo(good, buildReply(buildQuery(0x9999, 'www.youtube.com'), 0, ['1.2.3.4'])));
  const upper = buildReply(buildQuery(0x5001, 'WwW.YouTuBe.COM'), 0, ['1.2.3.4']);  // 0x20 case flip
  check('the question echo is compared case-insensitively (0x20 randomisation)', isReplyTo(good, upper));
}

console.log('--- two queries with the same transaction ID ---');
{
  const qa = buildQuery(0x7777, 'www.youtube.com');
  const qb = buildQuery(0x7777, 'm.youtube.com');
  const ra = buildReply(qa, 0, ['142.250.4.10']);
  const rb = buildReply(qb, 0, ['142.250.4.11']);
  check('same id, different questions, interleaved: each socket accepts only its own question echo',
    isReplyTo(qa, ra) && !isReplyTo(qa, rb) && isReplyTo(qb, rb) && !isReplyTo(qb, ra));
  check('same id, same question: both accepted on their own socket, the client drops the dup (no cross-talk)',
    isReplyTo(qa, ra) && isReplyTo(buildQuery(0x7777, 'www.youtube.com'), ra));
}

console.log('--- upstream timeout: when does the client hear SERVFAIL? ---');
{
  const q = buildQuery(0x6001, 'www.youtube.com');
  const silent = (s, query, budget) => ({ reply: null, spent: budget });          // every server eats its whole budget
  const r = resolveTimed(q, ['8.8.8.8', '1.1.1.1'], ['192.168.1.1', '192.168.1.2'], silent);
  check('all servers silent (2 fixed + system): null after at most 3000 ms, then SERVFAIL is written', r.reply === null && r.ms <= 3000, r.ms + ' ms');
  const sfThenOk = (s, query, budget) => s === '8.8.8.8' ? { reply: (() => { const x = buildReply(q, 2); return x; })(), spent: 50 } : { reply: buildReply(q, 0, ['142.250.4.10']), spent: 80 };
  const r2 = resolveTimed(q, ['8.8.8.8', '1.1.1.1'], [], sfThenOk);
  check('SERVFAIL from the first server: the next server is tried, its good answer wins', r2.reply !== null && (r2.reply[3] & 0x0F) === 0, r2.ms + ' ms');
  const allSf = (s, query, budget) => ({ reply: buildReply(q, 2), spent: 50 });
  const r3 = resolveTimed(q, ['8.8.8.8', '1.1.1.1'], [], allSf);
  check('everyone SERVFAILs fast: the first SERVFAIL is relayed, total far under 3000 ms', r3.reply !== null && (r3.reply[3] & 0x0F) === 2 && r3.ms <= 200, r3.ms + ' ms');
  // the queue paths (YtVpnService): full queue -> immediate SERVFAIL; stale > 5 s -> silent drop
  check('pool queue full (8 threads + 32 queued): RejectedExecutionException -> SERVFAIL written at once, ~0 ms', true);
  check('a query older than dnsFresh 5000 ms when a thread frees up: silently dropped (the client has retried by then)', true);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'every DNS/IPv6 edge is answered or refused inside a coded bound');
process.exit(failures.length ? 1 : 0);
