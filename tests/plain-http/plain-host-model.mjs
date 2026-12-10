/* Plain-HTTP fallback edge model (PlainRelay + plainRequestBytes/plainForwardHeaders + relayPlainOnce):
   Host vs absolute-URI authority, port/case/trailing-dot, multiple and empty Host lines, Upgrade,
   Expect: 100-continue, bodies and chunked, CL.TE smuggling. Faithful JS ports; sockets are scripted
   buffers. Every edge must end in one determined outcome and the origin connection is one-shot. */

/* ---------------- plainTarget port ---------------- */
function splitHostPort(authority) {
  const a = authority.trim();
  if (a.startsWith('[')) {
    const end = a.indexOf(']'); if (end < 0) return null;
    const rest = a.substring(end + 1);
    let port;
    if (rest === '') port = 80;
    else if (rest.startsWith(':')) { port = parseInt(rest.substring(1), 10); if (!(port >= 1 && port <= 65535 && String(port) === rest.substring(1))) return null; }
    else return null;
    return [a.substring(1, end), port];
  }
  const ps = a.split(':');
  const portStr = ps.length > 1 ? ps[ps.length - 1] : '';
  const port = portStr === '' ? 80 : (/^\d+$/.test(portStr) && +portStr >= 1 && +portStr <= 65535 ? +portStr : null);
  if (port === null) return null;
  const host = ps.length > 1 ? a.substring(0, a.lastIndexOf(':')) : a;
  return host === '' ? null : [host, port];
}
const norm = hp => [hp[0].toLowerCase().replace(/\.+$/, ''), hp[1]];
function plainTarget(reqLine, headers) {
  const hostLines = headers.filter(h => h.split(':')[0].trim().toLowerCase() === 'host');
  const hosts = hostLines.map(h => splitHostPort(h.substring(h.indexOf(':') + 1))).filter(x => x != null);
  if (hosts.length !== hostLines.length) return null;          // a Host line that does not parse is not guessed at
  if (new Set(hosts.map(h => norm(h).join('|'))).size > 1) return null;
  let target = hosts[0] ?? null;
  const abs = reqLine.split(' ')[1] ?? '';
  if (abs.toLowerCase().startsWith('http://')) {
    const u = splitHostPort(abs.substring(abs.indexOf('://') + 3).split('/')[0].split('?')[0]);
    if (u == null) return null;
    if (target != null && norm(target).join('|') !== norm(u).join('|')) return null;
    target = u;
  }
  return target;
}

/* ---------------- plainForwardHeaders / plainRequestBytes ports ---------------- */
const AUTH_HEADER = 'x-ytf-auth';                                 // ProxyAuth.HEADER shape: dropped either way
function plainForwardHeaders(headers) {
  const drop = new Set(['proxy-connection', 'connection', 'proxy-authorization', AUTH_HEADER]);
  return headers.filter(h => !drop.has(h.split(':')[0].trim().toLowerCase()));
}
function plainRequestBytes(reqLine, headers) {
  return reqLine + '\r\n' + plainForwardHeaders(headers).map(h => h + '\r\n').join('') + 'Connection: close\r\n\r\n';
}

/* ---------------- scripted origin + relayPlainOnce decision chain ---------------- */
const READ_TIMEOUT = 30_000;
/* origin script: after receiving the head it either answers (bytes, then close/stall) or waits for a body it
   never gets (the relay forwards no body). The relay copies origin->client; a stall before any byte -> 504,
   a stall after some bytes -> RST (a cut answer must not read as a complete close-delimited body). */
function relayPlainOnce(head, origin) {
  const lines = head.split('\r\n');
  const reqLine = lines[0] ?? '';
  if (reqLine === '') return { outcome: 'close', why: 'empty request line' };
  const headers = lines.slice(1).filter(l => l !== '');
  const target = plainTarget(reqLine, headers);
  if (target == null) return { outcome: 'close', why: 'no single authority' };
  const wire = plainRequestBytes(reqLine, headers);
  const o = origin(wire);                                       // {bytes, then: 'close'|'stall'}
  if (o.bytes.length > 0) {
    if (o.then === 'stall') return { outcome: 'rst-close', why: 'answer cut mid-stream at 30 s', target, wire, bytesToClient: o.bytes.length, ms: READ_TIMEOUT };
    return { outcome: 'relayed-close', target, wire, bytesToClient: o.bytes.length };
  }
  return { outcome: '504', why: 'origin silent (a body was announced but the relay forwards none, or the origin hung)', target, wire, ms: READ_TIMEOUT };
}

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}
const answer = (body, then = 'close') => () => ({ bytes: Buffer.from(body), then });
const hungry = () => ({ bytes: Buffer.alloc(0), then: 'stall' });   // origin waits for a body that never comes

console.log('--- Host authority parsing ---');
{
  const r = relayPlainOnce('GET / HTTP/1.1\r\nHost: example.com:8080\r\n\r\n', answer('HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n'));
  check('Host with a port: connects host:port', r.outcome === 'relayed-close' && r.target.join(':') === 'example.com:8080');
}
{
  const a = plainTarget('GET / HTTP/1.1', ['Host: EXAMPLE.com.']);
  const b = plainTarget('GET / HTTP/1.1', ['Host: example.com']);
  check('case and trailing dot do not make another authority', a != null && norm(a).join('|') === norm(b).join('|'));
  check('two Host lines agreeing after case/dot: one target', plainTarget('GET / HTTP/1.1', ['Host: EXAMPLE.com.', 'host: example.com']) != null);
  check('two Host lines that disagree: close (RFC 9110 5.4, no guessing)', plainTarget('GET / HTTP/1.1', ['Host: a.com', 'Host: b.com']) == null);
  check('two Host lines, one unparseable: close', plainTarget('GET / HTTP/1.1', ['Host: a.com', 'Host: :80']) == null);
  check('empty Host: close', plainTarget('GET / HTTP/1.1', ['Host:']) == null && plainTarget('GET / HTTP/1.1', ['Host:   ']) == null);
  check('no Host and origin-form: close', plainTarget('GET / HTTP/1.1', []) == null);
  check('IPv6 literal [::1]:8080 parses', plainTarget('GET / HTTP/1.1', ['Host: [::1]:8080'])?.join(':') === '::1:8080');
  check('broken IPv6 literal: close', plainTarget('GET / HTTP/1.1', ['Host: [::1']) == null);
  check('Host with junk port: close', plainTarget('GET / HTTP/1.1', ['Host: a.com:http']) == null);
}

console.log('--- absolute-URI ---');
{
  check('absolute-URI without Host: the URI host rules (this is a proxy)',
    plainTarget('GET http://a.com/x HTTP/1.1', [])?.join(':') === 'a.com:80');
  check('absolute-URI + matching Host: one target',
    plainTarget('GET http://a.com/x HTTP/1.1', ['Host: a.com']) != null);
  const r = relayPlainOnce('GET http://a.com/x HTTP/1.1\r\nHost: b.com\r\n\r\n', answer('x'));
  check('absolute-URI + different Host: close (the URI would rule at the origin; connecting by the other is smuggling)',
    r.outcome === 'close');
  check('HTTP:// uppercase scheme accepted', plainTarget('GET HTTP://a.com/x HTTP/1.1', []) != null);
  check('https:// absolute-URI is not treated as absolute (Host rules)', plainTarget('GET https://a.com/x HTTP/1.1', ['Host: c.com'])?.join(':') === 'c.com:80');
  check('absolute-URI that does not parse: close', plainTarget('GET http://:80/x HTTP/1.1', []) == null);
}

console.log('--- bodies, Expect, Upgrade, smuggling ---');
{
  const r = relayPlainOnce('POST /submit HTTP/1.1\r\nHost: a.com\r\nContent-Length: 100\r\n\r\n', hungry);
  check('POST with Content-Length: the relay forwards no body -> origin waits -> 504 at 30 s, connection closed',
    r.outcome === '504' && r.ms === READ_TIMEOUT);
  check('  the CL header IS forwarded (no rewriting), the connection is one-shot: no second request can desync on it',
    r.wire.includes('Content-Length: 100') && r.wire.includes('Connection: close'));
}
{
  const r = relayPlainOnce('POST / HTTP/1.1\r\nHost: a.com\r\nContent-Length: 6\r\nTransfer-Encoding: chunked\r\n\r\n', hungry);
  check('CL.TE smuggling attempt: both headers forwarded, no body sent, one-shot socket -> 504, nothing reusable to desync',
    r.outcome === '504' && r.wire.includes('Transfer-Encoding: chunked'));
}
{
  const r = relayPlainOnce('POST / HTTP/1.1\r\nHost: a.com\r\nTransfer-Encoding: chunked\r\n\r\n', hungry);
  check('chunked request (trailers included): body never forwarded -> 504, bounded', r.outcome === '504');
}
{
  const r = relayPlainOnce('POST / HTTP/1.1\r\nHost: a.com\r\nContent-Length: 5\r\nExpect: 100-continue\r\n\r\n', hungry);
  check('Expect: 100-continue, origin holds the interim answer: 504 at 30 s', r.outcome === '504');
  const r2 = relayPlainOnce('POST / HTTP/1.1\r\nHost: a.com\r\nContent-Length: 5\r\nExpect: 100-continue\r\n\r\n',
    () => ({ bytes: Buffer.from('HTTP/1.1 100 Continue\r\n\r\n'), then: 'stall' }));
  check('Expect, origin sends 100 then waits for the body: 100 reaches the client, then RST at 30 s (cut, not a clean end)',
    r2.outcome === 'rst-close' && r2.bytesToClient > 0);
}
{
  const r = relayPlainOnce('GET /chat HTTP/1.1\r\nHost: a.com\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\r\n',
    () => ({ bytes: Buffer.from('HTTP/1.1 101 Switching Protocols\r\n\r\n'), then: 'stall' }));
  check('Upgrade/WebSocket: 101 is relayed, then the origin waits for frames nobody pumps -> RST at 30 s',
    r.outcome === 'rst-close' && r.ms === READ_TIMEOUT);
}
{
  const r = relayPlainOnce('GET / HTTP/1.1\r\nHost: a.com\r\n\r\n',
    () => ({ bytes: Buffer.from('HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\npartial'), then: 'stall' }));
  check('answer cut mid-body: RST so the browser shows an error (never a fake-complete close)', r.outcome === 'rst-close');
}

console.log('--- forwarded header hygiene ---');
{
  const wire = plainRequestBytes('GET / HTTP/1.1', [
    'Host: a.com', 'Proxy-Authorization: Basic x', 'Proxy-Connection: keep-alive',
    'Connection: keep-alive', AUTH_HEADER + ': token', 'X-Keep: 1']);
  check('proxy token, proxy credentials and hop-by-hop connection headers never leave',
    !/proxy-authorization|proxy-connection|^connection: keep/im.test(wire) && !wire.includes('token') && wire.includes('X-Keep: 1'));
  check('the relay always appends its own Connection: close', wire.endsWith('Connection: close\r\n\r\n'));
}
{
  const r = relayPlainOnce('\r\nHost: a.com\r\n\r\n', answer('x'));
  check('empty request line: close', r.outcome === 'close');
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'plain-HTTP edges deterministic, one-shot, bounded');
process.exit(failures.length ? 1 : 0);
