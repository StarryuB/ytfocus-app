# Malformed HTTP and TLS input model

Model: `malformed-model.mjs` (run: `node malformed-model.mjs`, exit 0). The
validators (chunkSize, requestContentLength, responseContentLength) are ported
from Http1.kt and exercised against hostile values; the rest of each row cites
the code path. The mem-budget and fd-load lanes proved the caps exist; this
lane proves each hostile input class lands on one with a bounded consequence.

## Input | behavior from the code | cap | consequence

| input | behavior | cap | consequence |
|---|---|---|---|
| chunk size negative / not hex / > 15 digits / whitespace before digits | BadRequest | - | 400 (request) or IOException (response), thread freed, never a number |
| chunk size huge but valid hex | BodyTooLarge | MAX_CHUNKED 16 MiB (request) | 413, never allocated |
| chunk data not followed by CRLF, bare CR in a chunk line | endOfChunk / strictCr refuse | - | 400/close; "1<CR>0" cannot become 0x10 |
| Content-Length empty / signed / non-digit / two disagreeing | BadRequest (request), IOException (response, incl. negative and past-Long) | - | 400/502; the socket is never pooled after |
| body shorter than Content-Length | LimitedIn throws EOFException | - | clean 502 while nothing was sent; never a silently truncated page |
| body longer than Content-Length | leftover bytes | mayPool | origin socket closed, never replayed into the next answer |
| gzip/br/zstd cut short, unknown encoding | decodeForRewrite = null | - | original bytes pass through untouched with their Content-Encoding |
| gzip bomb (1000x) | MultiMemberGzipIn stops at the cap, growth charged to BodyBudget | MAX_BODY 64 MiB (page path) / rewriteCap (buffered); per-member CRC32+ISIZE verified | decode ends, compressed bytes pass through; no OOM |
| header line > 64 KiB | readAsciiLine BadRequest | 64 KiB/line | 400/502 inside the 15 s head deadline |
| thousands of headers | BadRequest / IOException | 100 req / 512 resp, 64 KiB / 256 KiB total | 400/502, thread freed |
| HTTP/1.0 close-delimited | read to EOF; originAlive=false | 30 s per-read; a stall is an error, not a fake-complete page | no pooling, client answered in 1.1 framing |
| 1xx flood / 101 Upgrade | at most 8 interims; 101 refused | 8 | IOException, never relayed; Upgrade request: 501 |
| CONNECT to an odd port | port must be 1-65535 digits; any port allowed (explicit proxy) | BoundedDns 5 s + connect 15 s | bounded attempt |
| TLS ClientHello broken / fragmented (tun sniff) | first byte not 0x16 or parse fails -> SNI null | firstFlight 32 KiB, 10 s sniff deadline | blind relay; the flow never crashes |
| ClientHello drip-fed to the MITM | per-read soTimeout + total deadline | 15 s (Watch.closeAfter) | handshake fails, thread freed; ForgeFailed falls back to a blind tunnel |
| SNI empty / overlong / non-ASCII | parseSni null (validHost); CONNECT host: validAuthorityHost <= 253 chars | 253 chars | empty host: connection closed; SNI to the origin normalized (trim, lower, no trailing dot) |
| ALPN h2 against an h1-only proxy | forged client-facing context sets no ALPN, so the browser never picks h2; origin side offers http/1.1 only | - | an h2 preface arriving anyway is refused at the request-line gate (400). Downgrade is by design and correct |

## The one duration without a total cap

A streamed subresource body (SSE, long-poll) is bound per-read only (30 s),
deliberately: a total deadline would cut legitimate streams. Memory stays flat
(32 KiB tmp) and the handler pool (256) is the hard ceiling - a dribbling
origin pins one thread, the 257th connection is closed at the door, the rest
of the app stays up. Recorded, not changed.

## Conclusion

Every hostile input class lands on a cap or a deadline with a bounded
consequence (33 checks green; RED-first: an input class with no bound would
fail the model). No thread-park without a deadline class, no allocation past a
cap, no OOM path. No defect, no code change.
