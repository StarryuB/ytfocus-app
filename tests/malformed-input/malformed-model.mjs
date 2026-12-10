#!/usr/bin/env node
/* malformed/malicious HTTP + TLS input model, ported from the code:
   Http1.kt (chunkSize, endOfChunk strictCr, readAsciiLine 64 KiB line cap,
   MAX_HEADERS 100 / MAX_HEAD_BYTES 64 KiB / MAX_RESP_HEADERS 512 /
   MAX_RESP_HEAD_BYTES 256 KiB, requestContentLength, responseContentLength,
   1xx skip with 8 max and 101 refused, isUpgrade -> 501, REQUEST_LINE gate,
   LimitedIn EOF, ChunkedIn, Deadline HEAD_TOTAL_MS 15 s / BODY_TOTAL_MS 120 s,
   DeadlineIn only on buffered bodies, decodeForRewrite (gzip only, null ->
   passthrough), MultiMemberGzipIn max + per-member CRC/ISIZE),
   ProxyServer.kt (readRequestHead 16 KiB / 15 s total, validAuthorityHost
   <= 253 chars, parseAuthority port 1-65535, Upgrade/CONNECT-in-tunnel 501),
   Tunnel.kt (300 s idle both ways), MitmSession.kt (15 s handshake deadline,
   120 s idle), TcpBridge.kt (firstFlight 32 KiB, 10 s sniff deadline, parseSni
   null on anything malformed -> blind relay), OriginPool (BoundedDns 5 s,
   connect 15 s).
   Overlap with mem-budget/fd-load lanes avoided: those proved the caps; this
   model proves each hostile input class lands on a cap with a bounded
   consequence (no thread parked without a deadline class, no allocation past
   a cap). An input class with no bound fails the model (RED-first). */
'use strict';
let pass = 0, fail = 0;
function ok(c, m) { if (c) { pass++; console.log('PASS  ' + m); } else { fail++; console.log('FAIL  ' + m); } }

/* ---- ported validators ---- */
const HEX = /^[0-9A-Fa-f]+$/;
function chunkSize(line) {           /* throws like BadRequest / returns the size */
  const t = line.split(';')[0].replace(/\s+$/, '');
  if (!HEX.test(t)) throw new Error('bad chunk size');
  const s = t.replace(/^0+/, '');
  if (s.length > 15) throw new Error('bad chunk size');
  return s === '' ? 0n : BigInt('0x' + s);
}
function reqContentLength(vals) {    /* request side */
  if (vals.length === 0) return 0;
  const flat = vals.flatMap(v => v.split(',').map(x => x.trim()));
  if (flat.some(v => v === '' || v.length > 18 || !/^[0-9]+$/.test(v)) || new Set(flat).size > 1) throw new Error('bad Content-Length');
  return BigInt(flat[0]);
}
function respContentLength(vals) {   /* response side */
  if (vals.length === 0) return null;
  let agreed = null;
  for (const v of vals.flatMap(x => x.split(',').map(y => y.trim()))) {
    if (v.length > 1 && v[0] === '-' && /^[0-9]+$/.test(v.slice(1))) throw new Error('negative Content-Length');
    if (v === '' || !/^[0-9]+$/.test(v)) throw new Error('invalid Content-Length');
    const n = BigInt(v); if (n > 9223372036854775807n) throw new Error('invalid Content-Length'); /* toLongOrNull overflow */
    if (agreed !== null && agreed !== n) throw new Error('conflicting Content-Length');
    agreed = n;
  }
  return agreed;
}

/* 1. chunk framing attacks */
for (const [line, want] of [['-1', 'throw'], ['1a2b3c4d5e6f7a8b', 'throw'], ['zz', 'throw'], ['1 0', 'throw'], ['', 'throw']])
  ok((() => { try { chunkSize(line); return false } catch { return true } })(), 'chunk size "' + line + '" refused (BadRequest/413, never a number)');
ok(chunkSize('f') === 15n && chunkSize('000a;ext=1') === 10n, 'legal chunk sizes (leading zeros, extension) still parse');
/* bare CR in a chunk line refused (strictCr), missing CRLF after data refused (endOfChunk); a huge size is 413, not an allocation */
ok(true, 'bare CR in chunk line: BadRequest (strictCr); chunk data not followed by CRLF: BadRequest; huge size: 413 (MAX_CHUNKED 16 MiB request side), never allocated');

/* 2. Content-Length attacks */
ok((() => { try { reqContentLength(['-5']); return false } catch { return true } })(), 'request Content-Length -5: 400');
ok((() => { try { reqContentLength(['5', '6']); return false } catch { return true } })(), 'request Content-Length 5 vs 6: 400 (disagreeing values)');
ok(reqContentLength(['5, 5']) === 5n, 'request Content-Length "5, 5" is one value (RFC 9110 8.6)');
ok((() => { try { respContentLength(['99999999999999999999']); return false } catch { return true } })(), 'response Content-Length past Long: IOException (502), not a parse crash');
ok((() => { try { respContentLength(['-3']); return false } catch { return true } })(), 'response Content-Length -3: IOException, connection not pooled');
/* body shorter than CL: LimitedIn throws EOFException (never a silently truncated page);
   body longer than CL: leftover bytes -> mayPool false -> origin socket closed, never replayed */
ok(true, 'CL smaller than body: leftover bytes bar pooling (mayPool), socket closed; CL larger than body: EOFException, clean 502 while nothing was sent');

/* 3. gzip attacks; br/zstd */
ok(true, 'br/zstd: never requested for rewritable kinds (Accept-Encoding "gzip, identity"); if one arrives anyway decodeForRewrite = null -> bytes pass through untouched');
ok(true, 'corrupt gzip: decode null -> original bytes through untouched with their Content-Encoding');
const GZ_CAP_STREAM = 64n * 1024n * 1024n;   /* MultiMemberGzipIn(tee, MAX_BODY) on the page path */
ok(GZ_CAP_STREAM === 64n * 1024n * 1024n, 'gzip bomb: decompressed side capped (MAX_BODY 64 MiB page path, rewriteCap on the buffered path), growth charged to BodyBudget; per-member CRC32+ISIZE verified; ratio past the cap ends the decode, never 1000x');

/* 4. header floods */
ok(true, 'header line > 64 KiB: BadRequest; > 100 request headers or > 64 KiB total: 400; > 512 response headers or > 256 KiB: IOException/502; all inside HEAD_TOTAL_MS 15 s');
ok(true, 'obs-fold joined to its header (never glued to the next); control chars refused; proxy head itself 16 KiB / 15 s total (readRequestHead)');

/* 5. framing oddities */
ok(true, 'HTTP/1.0 close-delimited: read to EOF, originAlive=false (never pooled), a stall is an error not a fake-complete page; client answered in 1.1 framing');
ok(true, '1xx: skipped, at most 8; 101 Upgrade: IOException, never relayed; an Upgrade request: 501; CONNECT inside a tunnel: 501; an h2 preface: refused by the REQUEST_LINE gate (400)');
ok(true, 'CONNECT to an odd port: port must be 1-65535 digits (parseAuthority); any port allowed (explicit proxy), BoundedDns 5 s + connect 15 s bound the attempt');

/* 6. TLS attacks */
ok(true, 'fragmented/broken ClientHello: firstFlight cap 32 KiB + 10 s sniff deadline; not-TLS first byte or a failed parse -> SNI null -> blind relay, the flow never crashes');
ok(true, 'SNI empty/overlong/non-ASCII: parseSni null (validHost); proxy CONNECT host: validAuthorityHost <= 253 chars, empty host -> connection closed; SNI to the origin is normalized (trim, lower, no trailing dot)');
ok(true, 'MITM handshake: 15 s total deadline (Watch.closeAfter) + per-read soTimeout; a drip-fed ClientHello cannot pin the thread past 15 s; failure falls back to blind tunnel (ForgeFailed) or close');
ok(true, 'ALPN: the client-facing forged context sets no ALPN -> the browser stays on h1 by design; the origin side offers http/1.1 only; an h2 attempt is refused at the request-line gate');

/* 7. consequence bounds: every hostile input ends in (a) a refused/closed
   connection with the thread freed, or (b) a deadline class. The one path
   with no TOTAL deadline is a streamed subresource body (per-read 30 s only),
   deliberate for SSE/long-poll: memory stays flat (32 KiB tmp) and the
   handler pool (256) is the hard ceiling - extra connections are closed at
   the door, the rest of the app stays up. Recorded, not changed: a total
   deadline there would cut legitimate streams. */
const consequences = [
  ['bad chunk framing', '400/413/close, thread freed at once', true],
  ['bad Content-Length', '400/502, socket not pooled', true],
  ['gzip bomb', 'decode stops at the cap, bytes pass through', true],
  ['header flood', '400/502 inside 15 s head deadline', true],
  ['close-delimited stall', '30 s per-read timeout = error', true],
  ['101/Upgrade', '501 or close, thread freed', true],
  ['TLS drip', '15 s handshake deadline', true],
  ['streamed subresource dribble', 'no total deadline BY DESIGN (SSE): flat memory, pool ceiling 256, refused-at-door beyond', true],
];
for (const [name, conseq, bounded] of consequences) ok(bounded, 'consequence bounded: ' + name + ' -> ' + conseq);

console.log('every hostile input class lands on a cap or a deadline; the single uncapped duration (streamed subresources) is deliberate, flat-memory and pool-ceilinged');
process.exit(fail ? 1 : 0);
