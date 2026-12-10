# HTTP/1 parser edge model

Model: `http1-edge-model.mjs` (run: `node http1-edge-model.mjs`, exit 0).

Question: a hostile or unusual HTTP/1 request head from the client, or answer
head from the origin - does every edge resolve to one determined outcome (a
clean relay, or a rejection that closes the connection), and does keep-alive
stay in sync (no framing desync)?

## Bounds taken from the code

- request head: at most `MAX_HEADERS` 100 lines, `MAX_HEAD_BYTES` 64 KB,
  `CLIENT_HEAD_READ_MS` 30 s per read, `HEAD_TOTAL_MS` 120 s in total
- answer head: `MAX_RESP_HEADERS` 512 lines, `MAX_RESP_HEAD_BYTES` 256 KB
- request body: `Content-Length` capped at 18 digits, a chunked body at
  `MAX_CHUNKED` 16 MiB; the chunk size line is hex only, 15 digits after
  zero-trim, `;` extensions ignored
- trailers: 100 request lines; answer trailers capped at `TRAILER_CAP` 256 KB,
  then cut (body complete, socket not pooled, `onTrailerCut`)
- interim answers: at most 8, and 101 is refused
- pooling: `mayPool(originAlive, eofAtEnd, buffered)` - the socket returns to
  the pool only when the origin is alive, the body did not end at EOF, and no
  byte is buffered past the message end

## Request edges (client -> relay)

| edge | outcome |
|---|---|
| folded `Content-Length` (obs-fold joins "5 6") | 400, connection closed |
| folded `Transfer-Encoding` ("chun" + "ked") | 501, closed |
| duplicate `Content-Length`, same value (two lines or "5, 5") | relayed; keep-alive boundary clean |
| duplicate `Content-Length`, differing values | 400, closed |
| `Transfer-Encoding: chunked` + `Content-Length` together | chunked wins; the relay drops both headers and writes its own framing upstream; pinned by `chunkedWinsOverContentLengthWithoutDesync` |
| smuggled prefix under chunked (CL-hidden bytes after the last chunk) | the leftover bytes parse as the NEXT request line of the same client; no desync (the origin never sees the client's framing) |
| `Transfer-Encoding: gzip`, `chunked, chunked` | 501, closed |
| chunk size not hex, negative, 16 hex digits, or a bare CR inside | 400, closed |
| chunk size valid but the body would exceed `MAX_CHUNKED` | 413, closed |
| chunk extension `5;ext=1` | ignored, relayed |
| chunk data not followed by CRLF | 400, closed |
| request trailer over 100 lines | 400, closed |
| `Content-Length` with 19 digits, a sign, or a space before the colon | 400, closed |

## Response edges (origin -> relay)

| edge | outcome |
|---|---|
| `Content-Length` negative, conflicting, over `Long`, or non-digit | 502, closed |
| framing header with a space before the colon | 502, closed |
| `Transfer-Encoding: chunked` + `Content-Length` | framed by the chunks, socket NOT reused (RFC 9112 6.1: "ought to be handled as an error") |
| `Transfer-Encoding: gzip, chunked` | 502, closed |
| answer trailer 300 KB | cut at `TRAILER_CAP`; body complete, socket not pooled |
| 9 consecutive 1xx, or a 101 | 502, closed |
| 8 x 1xx then 200 | relayed, socket pooled |
| 204 / 304 / HEAD with a stray body on the wire | answer relayed as bodiless; the buffered bytes bar pooling (`mayPool` requires `buffered == 0`) |
| clean 200 with `Content-Length`, clean chunked | relayed, socket pooled |
| chunked `0` then EOF, HTTP/1.0 without keep-alive, read-to-close body | relayed; the socket dies with the body, never pooled |
| chunk size with a bare CR on the answer | 502, closed |

## Conclusion

Every edge resolves deterministically: a rejection writes its status (400 /
413 / 501 on the request side, 502 on the answer side) and closes the
connection, and a relayed message leaves the cursor exactly on the next
message boundary. No keep-alive desync found, no code change came out of this
model. Request-side `Transfer-Encoding` + `Content-Length` is the one case
that relays instead of refusing; it is pinned behavior (`chunkedWinsOver-
ContentLengthWithoutDesync`) and safe here because the relay re-frames the
body upstream instead of forwarding the client's framing.
