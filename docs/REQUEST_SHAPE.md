# Request shape: CRLF, control bytes, duplicate and giant headers (audit 2026-12-08, no defect)

Client -> relay side of the MITM. What the parser accepts, refuses and rewrites when the request
carries nested CR/LF, control bytes, repeated names or huge values, and why none of it can split
or smuggle a second request. Response-side framing lives in RESOURCES/RESOURCES.md-era docs; this
file is the request side.

## The gate order (Http1.kt:948-986, relayImpl request head)

Every check runs before a single byte reaches the origin; a refusal is `Http1.kt:964 (badRequest)`
(400, connection closes, `toOrigin` stays empty - asserted by the `refused` helper,
Http1RequestShapeTest.kt:76).

1. Request line: `Http1.kt:232 (REQUEST_LINE)` must full-match `METHOD \S+ HTTP/1.[01]`
   (`Http1.kt:951`). A space inside the target breaks the match -> 400
   (Http1RequestShapeTest.kt:112). An HTTP/2 preface is not a 1.x request line either
   (MitmTlsTest.kt:206).
2. Target bytes: 0x21-0x7e only (`Http1.kt:955-956`) - NUL, controls, DEL and 8-bit bytes in the
   target are 400 (Http1RequestShapeTest.kt:94). So a "CRLF in the URL" can only ever be real CR
   or LF bytes, both outside the range.
3. Header names: RFC 7230 token only, no byte >= 0x80 (`Http1.kt:960`), plus
   `Http1.kt:31 (validRequestHeaderLine)`: a colon must exist and the name must be non-empty
   (Http1RequestShapeTest.kt:89, Http1RequestShapeTest.kt:90). Names are the strict side because a
   name the origin frames by differently is a desync: "Content-Length : 5" or
   "Transfer-Encoding : chunked" (space before colon) is 400 even though it is a valid token
   (`Http1.kt:49`, Http1RequestShapeTest.kt:84, differential fuzz in ReqHeaderNameTest.kt:11).
4. Framing: disagreeing or malformed Content-Length values are 400
   (`Http1.kt:514 (requestContentLength)` -> `Http1.kt:980`); agreement is accepted
   (Http1HeaderModelTest.kt:86, HttpStreamFuzz2Test.kt:148). Transfer-Encoding wins over
   Content-Length when both are present (`Http1.kt:980` branches on `reqChunked`).

## What happens to each trick

- Nested CRLF in a header value: impossible to express. A CRLF *is* the line end
  (`Http1.kt:165 (readHeaders)`); what follows is parsed as its own line and must itself pass the
  token-name gate or the request is 400. A smuggled "header" the client could express that way is
  one it could have sent directly - it grants nothing.
- Bare CR (no LF) inside a line: kept as data, mapped to a space, never deleted
  (readAsciiLine, `Http1.kt:112`-era comment; chunk-size variant pinned in
  Http1ChunkModelTest.kt:99). The line stays one line.
- obs-fold: a continuation line (starts with SP/TAB) is joined onto the previous header with a
  space (`Http1.kt:174`, Http1RequestShapeTest.kt:103). A fold as the *first* header line is 400
  (Http1RequestShapeTest.kt:93) because there is nothing to continue - and because a lenient
  origin could read it as a folded framing header.
- Control byte inside a header VALUE: forwarded verbatim on its own line; it can never become a
  line break, so it cannot split into a new header (Http1RequestShapeTest.kt:129).
- Duplicate Host: both lines pass verbatim, in order (Http1RequestShapeTest.kt:119). MITM routing
  uses the CONNECT authority, never this header; the origin decides.
- Duplicate Content-Length: agreement is fine, disagreement is 400 (see gate 4).
- Giant headers: one header line may reach 64 KiB (`Http1.kt:158 (MAX_HEAD_BYTES)`), the whole
  head is capped at MAX_HEADERS = 100 lines / MAX_HEAD_BYTES total (`Http1.kt:157-158`), and the
  head has its own deadline from the first byte (`Http1.kt:1002 (headDl)`; a head that never
  terminates times out, ProxySlowTest.kt:43).

## Why there is no smuggle path

Desync needs the relay and the origin to disagree about where a request ends. The relay only ever
frames by a CL it has validated (single numeric value, possibly repeated identically) or by
chunked when TE is present, and it refuses every ambiguous combination up front. Everything it
forwards is re-serialized from the parsed structure, so the origin sees exactly the framing the
relay acted on.
