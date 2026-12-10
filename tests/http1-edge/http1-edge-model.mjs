'use strict';
/* HTTP/1 parser edge model. Ports the pure parsing/decision functions of
   app/src/main/java/com/ytfocus/app/proxy/Http1.kt to JS one for one, then drives the
   hostile edge list through them on a simulated wire and checks two things per case:
     1. the outcome is deterministic: 400/413/501/502 with the connection closed, or a clean
        relay with a single framing;
     2. no keep-alive desync: after the exchange the read cursor sits exactly on the next
        message boundary (proved by parsing the following request/answer successfully), or the
        connection / origin socket is closed or refused back to the pool.

   Every ported function names its Kotlin original; the logic is copied, not re-invented. */

let failures = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS  ' : 'FAIL  ') + name + (detail ? '  (' + detail + ')' : ''));
  if (!cond) failures.push(name);
}
class BadRequest extends Error {}
class BodyTooLarge extends Error {}
class IOFail extends Error {}

const MAX_HEADERS = 100, MAX_HEAD_BYTES = 64 * 1024, MAX_RESP_HEADERS = 512, MAX_RESP_HEAD_BYTES = 256 * 1024;
const MAX_CHUNKED = 16 * 1024 * 1024, TRAILER_CAP = 256 * 1024;

/* ---------------- wire ---------------- */
class Wire {
  constructor(s) { this.s = s; this.pos = 0; }
  buffered() { return this.s.length - this.pos; }
  readByte() { return this.pos >= this.s.length ? -1 : this.s.charCodeAt(this.pos++); }
  // Http1.readAsciiLine: a CR is held back; before LF it is the line end, anywhere else it is a
  // bare CR: refused under strictCr (chunk framing), a space elsewhere (never deleted).
  readAsciiLine(strictCr = false) {
    let sb = '', crSeen = false;
    for (;;) {
      const b = this.readByte();
      if (b === -1) throw new IOFail('EOF');
      if (b === 10) break;
      if (crSeen) { if (strictCr) throw new BadRequest('bare CR in a chunk line'); sb += ' '; crSeen = false; }
      if (b === 13) { crSeen = true; continue; }
      sb += String.fromCharCode(b);
      if (sb.length > 64 * 1024) throw new BadRequest('header line too long');
    }
    return sb;
  }
  read(n) { if (this.pos + n > this.s.length) throw new IOFail('EOF'); const r = this.s.substr(this.pos, n); this.pos += n; return r; }
}

/* ---------------- ports of the pure functions ---------------- */
// Http1.isToken
const isToken = n => n.length > 0 && [...n].every(c => /[A-Za-z0-9]/.test(c) || "!#$%&'*+-.^_`|~".includes(c));
// Http1.validRequestHeaderLine
const validRequestHeaderLine = h => { const i = h.indexOf(':'); return i > 0 && isToken(h.substring(0, i)); };
// Http1.readHeaders (folding + bounds)
function readHeaders(w, maxHeaders, maxBytes) {
  const out = []; let total = 0;
  for (;;) {
    const line = w.readAsciiLine();
    if (line === '') return out;
    total += line.length;
    if (out.length >= maxHeaders || total > maxBytes) throw new BadRequest('too many or too large headers');
    if ((line[0] === ' ' || line[0] === '\t') && out.length) out[out.length - 1] = out[out.length - 1] + ' ' + line.trim();
    else out.push(line);
  }
}
// Http1.requestContentLength / responseContentLength (same rules; response allows any Long, request caps 18 digits)
function contentLengthVals(h) {
  return h.filter(l => l.slice(0, 15).toLowerCase() === 'content-length:')
    .flatMap(l => l.substring(15).split(',')).map(v => v.replace(/^[ \t]+|[ \t]+$/g, ''));
}
function requestContentLength(h) {
  const lens = contentLengthVals(h);
  if (!lens.length) return 0;
  if (lens.some(v => v === '' || v.length > 18 || !/^[0-9]+$/.test(v)) || new Set(lens).size > 1) throw new BadRequest('bad Content-Length');
  return parseInt(lens[0], 10);
}
function responseContentLength(h) {
  const vals = contentLengthVals(h);
  if (!vals.length) return null;
  let agreed = null;
  for (const v of vals) {
    if (v.length > 1 && v[0] === '-' && /^[0-9]+$/.test(v.slice(1))) throw new IOFail('negative Content-Length');
    if (v === '' || !/^[0-9]+$/.test(v)) throw new IOFail('invalid Content-Length');
    const n = BigInt(v); if (n > BigInt('9223372036854775807')) throw new IOFail('invalid Content-Length');
    if (agreed !== null && agreed !== n) throw new IOFail('conflicting Content-Length');
    agreed = n;
  }
  return agreed === null ? null : Number(agreed);
}
// Http1.responseFramingNameAmbiguous
const responseFramingNameAmbiguous = h => h.some(l => {
  const n = l.split(':')[0];
  return n !== n.replace(/^[ \t]+|[ \t]+$/g, '') && ['content-length', 'transfer-encoding'].includes(n.trim().toLowerCase());
});
// Http1.requestTransferCodings / requestTransferCodingUnsupported
function requestTransferCodings(h) {
  const t = h.filter(l => l.slice(0, 18).toLowerCase() === 'transfer-encoding:')
    .flatMap(l => l.substring(18).split(',')).map(v => v.trim().toLowerCase()).filter(v => v);
  return t.length ? t : null;
}
const requestTransferCodingUnsupported = c => c != null && (c.some(x => x !== 'chunked') || c.length > 1);
// Http1.chunkSize
function chunkSize(line) {
  const t = line.split(';')[0].replace(/[ \t]+$/g, '');
  if (!/^[0-9A-Fa-f]+$/.test(t)) throw new BadRequest('bad chunk size');
  const s = t.replace(/^0+/, '');
  if (s.length > 15) throw new BadRequest('bad chunk size');
  return s === '' ? 0 : parseInt(s, 16);
}
// Http1.responseFraming
function responseFraming(method, status, h, origin10) {
  const noBody = method === 'HEAD' || (status >= 100 && status < 200) || status === 204 || status === 304;
  const te = h.filter(l => l.slice(0, 18).toLowerCase() === 'transfer-encoding:')
    .flatMap(l => l.substring(18).split(',')).map(v => v.trim().toLowerCase()).filter(v => v);
  if (!noBody && te.length && !(te.length === 1 && te[0] === 'chunked')) throw new IOFail('unsupported Transfer-Encoding');
  if (responseFramingNameAmbiguous(h)) throw new IOFail('framing header with whitespace before the colon');
  const chunked = te[te.length - 1] === 'chunked';
  const contentLen = chunked ? null : responseContentLength(h);
  const conn = new Set(h.filter(l => l.slice(0, 11).toLowerCase() === 'connection:')
    .flatMap(l => l.substring(11).split(',')).map(v => v.trim().toLowerCase()).filter(v => v));
  const both = chunked && h.some(l => l.slice(0, 15).toLowerCase() === 'content-length:');
  const close = conn.has('close') || (origin10 && !conn.has('keep-alive')) || both;
  return { noBody, chunked, contentLen, close, untilClose: !noBody && !chunked && contentLen == null };
}
// Http1.mayPool
const mayPool = (originAlive, eofAtEnd, buffered) => originAlive && !eofAtEnd && buffered === 0;

/* ---------------- request-side relay decision (relayImpl, simplified to framing) ---------------- */
const REQUEST_LINE = /^[A-Za-z]+ \S+ HTTP\/1\.[01]$/;
function relayRequest(w, method = 'POST') {
  // returns {outcome, keepAlive} - outcome in 400/413/501/RELAYED
  let reqLine;
  try { reqLine = w.readAsciiLine(); } catch (e) { return { outcome: 'CLOSE-silent', keepAlive: false }; }
  if (!REQUEST_LINE.test(reqLine)) return { outcome: '400-close', keepAlive: false };
  let headers;
  try { headers = readHeaders(w, MAX_HEADERS, MAX_HEAD_BYTES); } catch (e) {
    return { outcome: e instanceof BadRequest ? '400-close' : 'CLOSE-silent', keepAlive: false };
  }
  for (const h of headers) { const c = h.indexOf(':'); if (c <= 0 || ![...h.substring(0, c)].every(ch => ch.charCodeAt(0) < 128 && (/[A-Za-z0-9]/.test(ch) || "!#$%&'*+-.^_`|~".includes(ch)))) return { outcome: '400-close', keepAlive: false }; }
  if (!headers.every(validRequestHeaderLine)) return { outcome: '400-close', keepAlive: false };
  const te = requestTransferCodings(headers);
  if (requestTransferCodingUnsupported(te)) return { outcome: '501-close', keepAlive: false };
  const chunked = te != null;
  let reqLen;
  if (chunked) reqLen = -1;
  else { try { reqLen = requestContentLength(headers); } catch (e) { return { outcome: '400-close', keepAlive: false }; } }
  // body read (buffered sizes only in this model: under STREAM_REQ_MIN)
  if (chunked) {
    let total = 0;
    for (;;) {
      let size;
      try { size = chunkSize(w.readAsciiLine(true)); } catch (e) { return { outcome: e instanceof BadRequest ? '400-close' : 'CLOSE-silent', keepAlive: false }; }
      if (size === 0) { try { readHeaders(w, MAX_HEADERS, MAX_HEAD_BYTES); } catch (e) { return { outcome: '400-close', keepAlive: false }; } break; }   // trailers
      if (total + size > MAX_CHUNKED) return { outcome: '413-close', keepAlive: false };
      w.read(size); total += size;
      try { if (w.readAsciiLine(true) !== '') throw new BadRequest('chunk data not followed by CRLF'); }
      catch (e) { return { outcome: e instanceof BadRequest ? '400-close' : 'CLOSE-silent', keepAlive: false }; }
    }
  } else if (reqLen > 0) {
    if (reqLen > MAX_CHUNKED) return { outcome: '413-close', keepAlive: false };
    w.read(reqLen);
  }
  return { outcome: 'RELAYED', keepAlive: true, framing: chunked ? 'relay-chunked' : 'relay-cl' };
}

/* ---------------- response-side handling (relayImpl response path, simplified) ---------------- */
function relayResponse(w, method = 'GET') {
  let statusLine, interim = 0;
  for (;;) {
    statusLine = w.readAsciiLine();
    if (statusLine.startsWith('HTTP/1.1 1') || statusLine.startsWith('HTTP/1.0 1')) {
      if (++interim > 8 || statusLine.startsWith('HTTP/1.1 101') || statusLine.startsWith('HTTP/1.0 101'))
        return { outcome: '502-close', why: 'too many interim answers or switched protocols', pooled: false };
      readHeaders(w, MAX_RESP_HEADERS, MAX_RESP_HEAD_BYTES);
      continue;
    }
    break;
  }
  const status = parseInt(statusLine.split(' ')[1] || '0', 10);
  if (!statusLine.startsWith('HTTP/1.') || !(status >= 100 && status <= 599)) return { outcome: '502-close', why: 'bad status line', pooled: false };
  const origin10 = statusLine.startsWith('HTTP/1.0');
  let headers;
  try { headers = readHeaders(w, MAX_RESP_HEADERS, MAX_RESP_HEAD_BYTES); } catch (e) { return { outcome: '502-close', why: 'answer head', pooled: false }; }
  let fr;
  try { fr = responseFraming(method, status, headers, origin10); } catch (e) { return { outcome: '502-close', why: e.message, pooled: false }; }
  let eofAtEnd = false, trailerCut = false;
  if (fr.noBody) { /* no body is read: whatever the origin wrongly sent stays buffered */ }
  else if (fr.chunked) {
    for (;;) {
      let size;
      try { size = chunkSize(w.readAsciiLine(true)); } catch (e) { return { outcome: '502-close', why: 'chunk framing', pooled: false }; }
      if (size === 0) {
        let total = 0;
        try {
          for (;;) { const l = w.readAsciiLine(); if (l === '') break; total += l.length; if (total > TRAILER_CAP) { trailerCut = true; break; } }
        } catch (e) { eofAtEnd = true; }
        break;
      }
      if (w.buffered() < size + 2) return { outcome: '502-close', why: 'truncated chunk', pooled: false };
      w.read(size);
      try { if (w.readAsciiLine(true) !== '') return { outcome: '502-close', why: 'chunk data not followed by CRLF', pooled: false }; }
      catch (e) { return { outcome: '502-close', why: e.message, pooled: false }; }
    }
  } else if (fr.contentLen != null) {
    if (w.buffered() < fr.contentLen) return { outcome: '502-close', why: 'truncated body', pooled: false };
    w.read(fr.contentLen);
  } else { /* untilClose: body runs to EOF; the socket dies with it */ w.pos = w.s.length; eofAtEnd = true; }
  const pooled = mayPool(!fr.close && !trailerCut, eofAtEnd, w.buffered());
  return { outcome: 'RELAYED', framing: fr, pooled, trailerCut };
}

/* ---------------- scenarios ---------------- */

// request edges: wire = request bytes, then a probe request to prove the boundary when keep-alive is claimed
function reqEdge(name, wire, expect) {
  const w = new Wire(wire);
  const r = relayRequest(w);
  let boundary = 'closed';
  if (r.keepAlive) {
    const probe = relayRequest(w);   // must parse cleanly: the cursor sat on the next request line
    boundary = probe.outcome === 'RELAYED' ? 'probe-ok' : 'probe-' + probe.outcome;
    if (w.buffered() !== 0) boundary += '+leftover';
  }
  const ok = r.outcome === expect.outcome && (!r.keepAlive || boundary === 'probe-ok');
  check(name + ' -> ' + r.outcome + (r.keepAlive ? ', boundary: ' + boundary : ''), ok,
    ok ? '' : 'wanted ' + expect.outcome + (expect.outcome === 'RELAYED' ? ' with probe-ok' : ''));
  return ok;
}
const PROBE = 'GET /p HTTP/1.1\r\nHost: x\r\n\r\n';

reqEdge('folded CL (obs-fold joins "5 6")', 'POST /a HTTP/1.1\r\nContent-Length: 5\r\n 6\r\n\r\nhello' + PROBE, { outcome: '400-close' });
reqEdge('folded TE (chun + ked)', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chun\r\n\tked\r\n\r\n0\r\n\r\n' + PROBE, { outcome: '501-close' });
reqEdge('dup CL same value (two lines)', 'POST /a HTTP/1.1\r\nContent-Length: 5\r\nContent-Length: 5\r\n\r\nhello' + PROBE, { outcome: 'RELAYED' });
reqEdge('dup CL same value (one list "5, 5")', 'POST /a HTTP/1.1\r\nContent-Length: 5, 5\r\n\r\nhello' + PROBE, { outcome: 'RELAYED' });
reqEdge('dup CL differing', 'POST /a HTTP/1.1\r\nContent-Length: 4\r\nContent-Length: 5\r\n\r\nhello' + PROBE, { outcome: '400-close' });
reqEdge('TE chunked + CL together (relay frames by chunks, drops both headers upstream)',
  'POST /a HTTP/1.1\r\nContent-Length: 4\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n' + PROBE, { outcome: 'RELAYED' });
reqEdge('TE gzip', 'POST /a HTTP/1.1\r\nTransfer-Encoding: gzip\r\n\r\n' + PROBE, { outcome: '501-close' });
reqEdge('TE "chunked, chunked"', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked, chunked\r\n\r\n0\r\n\r\n' + PROBE, { outcome: '501-close' });
reqEdge('chunk size not hex ("1z")', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n1z\r\nab\r\n0\r\n\r\n' + PROBE, { outcome: '400-close' });
reqEdge('chunk size negative ("-5")', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n-5\r\nhello\r\n0\r\n\r\n' + PROBE, { outcome: '400-close' });
reqEdge('chunk size 16 hex digits (over the 15-digit cap)', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\nffffffffffffffff\r\n' + PROBE, { outcome: '400-close' });
reqEdge('chunk size max valid but over MAX_CHUNKED', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\nfffffffffffffff\r\n' + PROBE, { outcome: '413-close' });
reqEdge('chunk size with bare CR ("1<CR>0")', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n1\r0\r\nab\r\n0\r\n\r\n' + PROBE, { outcome: '400-close' });
reqEdge('chunk extension ignored ("5;ext=1")', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n5;ext=1\r\nhello\r\n0\r\n\r\n' + PROBE, { outcome: 'RELAYED' });
reqEdge('chunk data not followed by CRLF', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhelloXX0\r\n\r\n' + PROBE, { outcome: '400-close' });
reqEdge('request trailer over 100 lines', 'POST /a HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n' + 'X: y\r\n'.repeat(101) + '\r\n' + PROBE, { outcome: '400-close' });
reqEdge('CL with 19 digits', 'POST /a HTTP/1.1\r\nContent-Length: 9999999999999999999\r\n\r\n' + PROBE, { outcome: '400-close' });
reqEdge('CL with a sign ("+5")', 'POST /a HTTP/1.1\r\nContent-Length: +5\r\n\r\nhello' + PROBE, { outcome: '400-close' });
reqEdge('space before the colon ("Transfer-Encoding :")', 'POST /a HTTP/1.1\r\nTransfer-Encoding : chunked\r\n\r\n0\r\n\r\n' + PROBE, { outcome: '400-close' });
reqEdge('smuggled prefix under chunked: the CL-hidden bytes parse as the NEXT request line (pinned: chunkedWinsOverContentLengthWithoutDesync)',
  'POST /a HTTP/1.1\r\nContent-Length: 6\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\nGET /evil HTTP/1.1\r\n\r\n', { outcome: 'RELAYED' });

// response edges: wire = answer bytes (+ a probe answer when pooling is claimed)
function respEdge(name, wire, expect, method = 'GET') {
  const w = new Wire(wire);
  let r;
  try { r = relayResponse(w, method); } catch (e) { r = { outcome: 'threw: ' + e.message, pooled: false }; }
  const ok = r.outcome === expect.outcome && r.pooled === expect.pooled;
  check(name + ' -> ' + r.outcome + (r.why ? ' (' + r.why + ')' : '') + ', pooled=' + r.pooled, ok,
    ok ? '' : 'wanted ' + expect.outcome + ' pooled=' + expect.pooled);
  return ok;
}
const PROBE_RESP = 'HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok';

respEdge('CL negative', 'HTTP/1.1 200 OK\r\nContent-Length: -5\r\n\r\nhello' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('CL conflicting', 'HTTP/1.1 200 OK\r\nContent-Length: 4\r\nContent-Length: 5\r\n\r\nhello' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('CL overflow (> Long)', 'HTTP/1.1 200 OK\r\nContent-Length: 99999999999999999999\r\n\r\n' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('CL non-digit ("5 5")', 'HTTP/1.1 200 OK\r\nContent-Length: 5 5\r\n\r\nhello' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('space before colon ("Content-Length :")', 'HTTP/1.1 200 OK\r\nContent-Length : 5\r\n\r\nhello' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('TE chunked + CL: framed by chunks, socket NOT reused',
  'HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\nContent-Length: 4\r\n\r\n5\r\nhello\r\n0\r\n\r\n' + PROBE_RESP, { outcome: 'RELAYED', pooled: false });
respEdge('TE "gzip, chunked"', 'HTTP/1.1 200 OK\r\nTransfer-Encoding: gzip, chunked\r\n\r\n0\r\n\r\n' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('response trailer 300 KB (cut, body complete, not pooled)',
  'HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nok\r\n0\r\n' + 'X: ' + 'y'.repeat(1024) + '\r\n'.repeat(300) + '\r\n' + PROBE_RESP, { outcome: 'RELAYED', pooled: false });
respEdge('9 consecutive 1xx', 'HTTP/1.1 100 Continue\r\n\r\n'.repeat(9) + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('8 x 1xx then 200 is fine', 'HTTP/1.1 100 Continue\r\n\r\n'.repeat(8) + PROBE_RESP, { outcome: 'RELAYED', pooled: true });
respEdge('101 Switching Protocols', 'HTTP/1.1 101 Switching Protocols\r\n\r\n' + PROBE_RESP, { outcome: '502-close', pooled: false });
respEdge('204 with a stray body on the wire (buffered bytes bar pooling)',
  'HTTP/1.1 204 No Content\r\nContent-Length: 5\r\n\r\nhello' + PROBE_RESP, { outcome: 'RELAYED', pooled: false });
respEdge('HEAD with a stray body on the wire', 'HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nhello' + PROBE_RESP, { outcome: 'RELAYED', pooled: false }, 'HEAD');
respEdge('304 with a stray body on the wire', 'HTTP/1.1 304 Not Modified\r\nContent-Length: 5\r\n\r\nhello' + PROBE_RESP, { outcome: 'RELAYED', pooled: false });
respEdge('clean 200 with CL pools', PROBE_RESP, { outcome: 'RELAYED', pooled: true });
respEdge('clean chunked pools', 'HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nok\r\n0\r\n\r\n', { outcome: 'RELAYED', pooled: true });
respEdge('chunked "0" then EOF (body complete, socket dead, not pooled)', 'HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nok\r\n0\r\n', { outcome: 'RELAYED', pooled: false });
respEdge('HTTP/1.0 without keep-alive closes', 'HTTP/1.0 200 OK\r\nContent-Length: 2\r\n\r\nok' + PROBE_RESP, { outcome: 'RELAYED', pooled: false });
respEdge('read-to-close body (no CL, no TE)', 'HTTP/1.1 200 OK\r\n\r\nsome body to eof', { outcome: 'RELAYED', pooled: false });
respEdge('chunk size with bare CR on the response', 'HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n1\r0\r\nab\r\n0\r\n\r\n', { outcome: '502-close', pooled: false });

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'all edges deterministic, no desync');
process.exit(failures.length ? 1 : 0);
