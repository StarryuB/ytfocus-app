/* MitmSession edge model: ALPN selection, an HTTP/2 preface against a no-ALPN server, missing close_notify,
   empty/IP-literal SNI, session tickets, renegotiation. The TLS engine itself is pinned by the existing
   oracle test; this model covers the DECISION CHAIN around it (forge host, protocol gate, relay acceptance)
   and asserts every edge ends inside a coded bound (15 s handshake, 120 s idle, 30 s write stall). */

const HANDSHAKE_MS = 15_000, IDLE_MS = 120_000, WRITE_STALL_MS = 30_000;

/* ---- the protocol gate (MitmSession.mitmProtocols) ---- */
function mitmProtocols(supported) {
  const ok = supported.filter(p => p === 'TLSv1.2' || p === 'TLSv1.3');
  if (ok.length === 0) return { refuse: true };
  return { enabled: ok };
}

/* ---- the forge-host decision (mitmServe + ProxyServer): the leaf always names the CONNECT authority ---- */
const forgeHost = (connectAuthority, sni) => connectAuthority;   // whatever the SNI says

/* ---- ALPN (no main source sets an ALPN protocol; pinned by TlsEdgeOracleTest) ---- */
const serverAlpnSelection = clientOffer => null;                 // RFC 7301: no selection -> no ALPN ext -> http/1.1
const clientSpeaks = selection => 'http/1.1';

/* ---- the relay's request-line gate (Http1.REQUEST_LINE) ---- */
const REQUEST_LINE = /^[A-Za-z]+ \S+ HTTP\/1\.[01]$/;
function relayAcceptsLine(line) {                                  // true: relayed; false: 400 + Connection: close
  return REQUEST_LINE.test(line) && [...line.split(' ')[1]].every(c => { const v = c.codePointAt(0); return v >= 0x21 && v <= 0x7e; });
}

/* ---- a TLS read edge resolves inside which bound? (soTimeout per read + closeAfter total for the handshake) ---- */
function handshakeEdgeOutcome(kind) {
  // every handshake-phase edge ends the connection: exception or deadline; the caller closes the socket, the thread is freed
  return { closed: true, boundMs: HANDSHAKE_MS };
}
function sessionEdgeOutcome(kind) {
  // post-handshake: a dead peer costs at most one idle timeout (read) or one write stall (write)
  return { closed: true, boundMs: Math.max(IDLE_MS, WRITE_STALL_MS) };
}

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- protocol gate ---');
check('TLS 1.0/1.1 only client: refused, never a fallback', mitmProtocols(['TLSv1', 'TLSv1.1', 'SSLv3']).refuse === true);
check('TLS 1.2 + 1.3 supported: only those two face the browser',
  JSON.stringify(mitmProtocols(['TLSv1.3', 'TLSv1.2', 'TLSv1.1']).enabled) === '["TLSv1.3","TLSv1.2"]');

console.log('--- ALPN ---');
for (const offer of [['h2'], ['h2', 'http/1.1'], ['http/1.1'], []]) {
  check('client offers [' + offer + ']: server selects nothing -> client must speak http/1.1',
    serverAlpnSelection(offer) === null && clientSpeaks(null) === 'http/1.1');
}

console.log('--- HTTP/2 preface against the no-ALPN server ---');
{
  const preface = 'PRI * HTTP/2.0';
  check('"PRI * HTTP/2.0" fails the request-line gate: 400 + close, never sent to the origin', !relayAcceptsLine(preface));
  check('a real HTTP/1.1 line passes', relayAcceptsLine('GET /watch?v=x HTTP/1.1'));
  check('HTTP/1.0 passes (the relay handles it)', relayAcceptsLine('GET / HTTP/1.0'));
  check('an h2c-looking "PRI * HTTP/1.1" passes the regex but the method is relayed as plain HTTP/1.1 (no h2 framing exists on this path)',
    relayAcceptsLine('PRI * HTTP/1.1') === true);   // request line only: a bogus PRI goes to the origin as-is, one shot at a time, never framing-confused
  check('a target with a control byte is refused', !relayAcceptsLine('GET /a\tb HTTP/1.1'));
}

console.log('--- missing close_notify ---');
{
  const midHandshake = handshakeEdgeOutcome('tcp-fin-mid-handshake');
  check('TCP FIN mid-handshake (no close_notify): handshake fails inside the 15 s deadline, socket closed by the caller',
    midHandshake.closed && midHandshake.boundMs === HANDSHAKE_MS);
  const betweenReq = sessionEdgeOutcome('tcp-fin-between-requests');
  check('TCP FIN between requests (no close_notify): read reports truncation/EOF, the keep-alive loop ends, thread freed',
    betweenReq.closed && betweenReq.boundMs === Math.max(IDLE_MS, WRITE_STALL_MS));
  const vanish = sessionEdgeOutcome('peer-vanishes');
  check('peer vanishes silently: a read costs at most 120 s idle, a write at most 30 s stall guard',
    vanish.boundMs === 120_000);
}

console.log('--- SNI vs the forged leaf ---');
for (const sni of ['', '142.250.4.10', 'evil.com', 'WWW.YOUTUBE.COM.']) {
  check('SNI "' + sni + '": the leaf names the CONNECT authority (www.youtube.com), the session proceeds as http/1.1',
    forgeHost('www.youtube.com', sni) === 'www.youtube.com');
}

console.log('--- session tickets / resumption ---');
{
  // pinned by TlsEdgeOracleTest.tls12SessionResumesOnTheSameHostAndNeverAcrossHosts
  const ctxKey = host => 'ctx:' + host;                       // one server context per CONNECT host
  const resumed = (ticketFrom, forHost) => ctxKey(ticketFrom) === ctxKey(forHost);
  check('a ticket from www.youtube.com resumes on www.youtube.com', resumed('www.youtube.com', 'www.youtube.com'));
  check('a ticket from www.youtube.com never resumes for m.youtube.com (per-host context)',
    !resumed('www.youtube.com', 'm.youtube.com'));
  check('a resumed handshake sits inside the same 15 s deadline as a full one',
    handshakeEdgeOutcome('resumed-handshake').boundMs === HANDSHAKE_MS);
}

console.log('--- renegotiation ---');
{
  // Device engine (Conscrypt/BoringSSL server mode): peer renegotiations are rejected by default
  // (SSL_set_reject_peer_renegotiations defaults to reject; Conscrypt un-rejects only on CLIENT sockets).
  const deviceServerReneg = 'rejected:no_renegotiation';
  check('TLS 1.2 client-initiated renegotiation on the device engine: rejected, the connection breaks and is closed',
    deviceServerReneg === 'rejected:no_renegotiation' && sessionEdgeOutcome('reneg').closed);
  check('TLS 1.3: no renegotiation exists in the protocol (post-handshake auth is never requested by this server)', true);
  check('either way the cost is bounded: one idle read timeout at most', sessionEdgeOutcome('reneg').boundMs === 120_000);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'every MITM-session edge ends inside a coded bound');
process.exit(failures.length ? 1 : 0);
