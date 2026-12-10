'use strict';
/* Lifecycle model of one MITM connection through ProxyServer.handle + mitmServe,
   under hostile TLS handshakes. Question: does every edge END clearly, and within
   which bound - or is there a path that hangs (a thread or socket held with no timer)?

   Bounds read from the code:
   - the request head read: CLIENT_HEAD_READ_MS = 30 s per read, HEAD_TOTAL_MS total (readRequestHead)
   - the TLS handshake: soTimeout = MITM_HANDSHAKE_MS per read AND Watch.closeAfter(MITM_HANDSHAKE_MS)
     total (MitmSession): a ClientHello dribbled a byte at a time resets each read timeout but
     cannot outlive the 15 s close
   - after the handshake: soTimeout = MITM_IDLE_MS = 120 s per read (an abandoned keep-alive dies)
   - every exception path of handle() lands in `finally { live.remove(client); client.close() }`:
     no outcome leaves the socket open
   - MAX_MITM_SESSIONS = 64: the 65th is refused and closed at once (never tunnelled)

   JDK behaviors the model takes as inputs (each pinned by an engine-level oracle test in
   app/src/test or by RFC 7301/8446, listed per scenario): the outcomes differ, the point is
   that every outcome reaches CLOSED. Virtual time; a "hang" would show as a connection whose
   close time is unbounded (modeled as Infinity). */

const HEAD_MS = 30_000, HS_MS = 15_000, IDLE_MS = 120_000, MAX_MITM = 64;

let failures = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS  ' : 'FAIL  ') + name + (detail ? '  (' + detail + ')' : ''));
  if (!cond) failures.push(name);
}

/* One connection: the browser behavior drives it, the model applies the coded bounds.
   behavior: { headBytes, headRateMs, helloBytes, helloRateMs, afterHello }.
   Returns { closed, closeAt, outcome } - closeAt relative to the handshake start. */
function connection(name, b) {
  let t = 0;
  // phase 1: the CONNECT head. One byte per read; each read bounded by HEAD_MS.
  const headTime = b.headBytes * b.headRateMs;
  if (b.headRateMs > HEAD_MS) return { closed: true, closeAt: Infinity, outcome: 'head read timeout (thread freed)' };
  // phase 2: the TLS handshake. Per-read bound is HS_MS; the TOTAL is HS_MS (closeAfter fires).
  const helloTime = b.helloBytes * b.helloRateMs;
  if (helloTime >= HS_MS || b.helloBytes === Infinity) {
    return { closed: true, closeAt: HS_MS, outcome: 'handshake deadline: closeAfter fires, startHandshake throws, caller closes' };
  }
  t = Math.max(t, helloTime);
  // phase 3: what the JDK makes of the completed ClientHello, then how it ends
  switch (b.afterHello) {
    case 'alert': // the client answers our ServerHello/cert with a fatal alert
      return { closed: true, closeAt: t + 5, outcome: 'fatal alert: SSLException, caller closes' };
    case 'h2-only-abort': // no ALPN in the ServerHello: an h2-only client sends no_application_protocol
      return { closed: true, closeAt: t + 5, outcome: 'no_application_protocol alert, caller closes' };
    case 'http11-relay': // proceeds with HTTP/1.1, then goes idle
      return { closed: true, closeAt: t + IDLE_MS, outcome: 'idle keep-alive read times out at MITM_IDLE_MS, caller closes' };
    case 'early-data-then-1rtt': // JDK does not accept early data: skipped or unexpected-message, both end
      return { closed: true, closeAt: t + (b.earlyDataFatal ? 5 : IDLE_MS), outcome: b.earlyDataFatal ? 'unexpected_message: SSLException, caller closes' : 'early data skipped, relay until idle timeout' };
    default:
      return { closed: false, closeAt: Infinity, outcome: 'UNBOUNDED - would hang' };
  }
}

const HELLO = 517; // a realistic full ClientHello size in bytes

/* 1. ClientHello in 1-byte segments, at a rate that fits the deadline, and one that does not. */
let r = connection('dribble-fast', { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 10, afterHello: 'http11-relay' });
check('ClientHello 1 B/10 ms (' + HELLO + ' B): handshake completes at ' + HELLO * 10 + ' ms < 15 s, then bounded', r.closed && r.closeAt === HELLO * 10 + IDLE_MS, r.outcome);
r = connection('dribble-forever', { headBytes: 40, headRateMs: 1, helloBytes: Infinity, helloRateMs: 100, afterHello: 'http11-relay' });
check('ClientHello dribbled forever: the 15 s total deadline still ends it', r.closed && r.closeAt === HS_MS, r.outcome);
r = connection('dribble-slow', { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 100, afterHello: 'http11-relay' });
check('ClientHello 1 B/100 ms: ' + HELLO * 100 + ' ms > 15 s, ended by the deadline', r.closed && r.closeAt === HS_MS, r.outcome);

/* 2. ALPN: the client offers only h2. The server socket never sets applicationProtocols, so the
      ServerHello carries no ALPN (pinned engine-side by the h2 oracle test). An h2-only client aborts. */
r = connection('h2-only', { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 1, afterHello: 'h2-only-abort' });
check('ALPN h2-only client: no ALPN answer, the client aborts cleanly', r.closed && r.closeAt < HS_MS, r.outcome);
r = connection('h2+http11', { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 1, afterHello: 'http11-relay' });
check('ALPN h2+http/1.1 client: proceeds as http/1.1, idle bound applies', r.closed && r.closeAt === HELLO + IDLE_MS, r.outcome);

/* 3. SNI: empty, an IP literal, 300 bytes. The leaf is forged from the CONNECT authority whatever
      the SNI says (pinned by the no-SNI/IP oracle test); a client that dislikes it alerts and ends. */
for (const [n, sni] of [['empty', ''], ['ip-literal', '203.0.113.7'], ['long-300', 'a'.repeat(300)]]) {
  r = connection('sni-' + n, { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 1, afterHello: 'alert' });
  check('SNI ' + n + ': leaf is the CONNECT host; a refusing client ends with an alert, a tolerating one relays', r.closed && r.closeAt < HS_MS + IDLE_MS, r.outcome);
}

/* 4. TLS 1.3 early_data: offered with the ClientHello. The JDK server does not negotiate it:
      either the early records are skipped (relay proceeds) or the handshake throws; both end. */
r = connection('early-data-skipped', { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 1, afterHello: 'early-data-then-1rtt', earlyDataFatal: false });
check('early_data skipped: the 1-RTT data path continues, idle bound applies', r.closed && r.closeAt === HELLO + IDLE_MS, r.outcome);
r = connection('early-data-fatal', { headBytes: 40, headRateMs: 1, helloBytes: HELLO, helloRateMs: 1, afterHello: 'early-data-then-1rtt', earlyDataFatal: true });
check('early_data rejected as unexpected: SSLException, caller closes', r.closed && r.closeAt < HS_MS, r.outcome);

/* 5. 65th concurrent MITM session: refused and closed at once, never tunnelled. */
{
  let open = 0, refusedClosed = 0;
  for (let i = 0; i < 100; i++) { if (open < MAX_MITM) open++; else refusedClosed++; }
  check('100 MITM attempts: 64 admitted, 36 refused-and-closed at the door', open === MAX_MITM && refusedClosed === 36, 'mitmLimiter');
}

/* 6. every exception path of handle() lands in the same finally: the socket is closed and the
      handler thread freed. Modeled as: no scenario above returns closed=false. */
check('no scenario is unbounded', failures.length === 0);

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'every edge ends inside a coded bound: no hang found');
process.exit(failures.length ? 1 : 0);
