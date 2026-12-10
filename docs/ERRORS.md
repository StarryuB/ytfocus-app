# Error branches: what the proxy answers and what Chrome shows

Every error branch of MitmSession / Tunnel / Http1 / PlainRelay, the bytes the browser gets, and the page Chrome
shows. Read from `app/src/main` at the branch tip. "Close (clean)" = FIN after a TLS close_notify; "reset" =
setSoLinger(0) + close, a TCP RST. Pins: ProxyFailureInjectionTest, RelayLimitsTest, OriginErrorsTest,
PlainRelayStallTest, WsUpgradeTimeoutTest.

## Before the tunnel exists (ProxyServer.handle)

| Branch | Answer | Chrome shows |
|---|---|---|
| proxy auth fails | 407, close (ProxyServer.kt:~188) | its proxy-auth error page |
| CONNECT, MITM or tunnel limiter full | 200 Connection Established was already sent, then close (ProxyServer.kt:202-205, TunnelLimiter.kt:24-28) | ERR_TUNNEL_CONNECTION_FAILED; a retry is refused the same way |
| leaf forging failed (ForgeFailed) | passed through blind (tunnel) | the page loads, unfiltered (counted: blindFallback) |
| browser rejects the CA (MitmHandshakeFailed) | close after the 200 | ERR_TUNNEL_CONNECTION_FAILED; repeated rejections tunnel the host for 5 min |
| client TLS handshake stalls | closed by Watch.closeAfter at MITM_HANDSHAKE_MS | ERR_CONNECTION_CLOSED |
| plain HTTP, conflicting Host lines | close, no answer (plainTarget null, PlainRelay.kt) | ERR_EMPTY_RESPONSE |

## Inside a MITM session (Http1.relay; answers read as the origin's)

| Branch | Answer | Chrome shows |
|---|---|---|
| keep-alive read times out / EOF before a request | silent close, nothing sent | nothing: normal reuse race, Chrome re-requests on a new connection |
| malformed request line/headers, h2 preface, bad framing | 400 + close (badRequest) | generic error page (non-browser traffic in practice) |
| Upgrade or CONNECT inside the tunnel | 501 + close | page fallback (youtubei long-poll) |
| unframeable/oversized request body | 413 + close | error page |
| origin unreachable (DNS 5 s / TCP 15 s / TLS 15 s), nothing written | 502 page + Connection: close (badGateway) | the proxy's "YouTube unreachable, reload" page |
| stale pooled origin socket | one free retry, then 502 | 502 page only if the retry fails too |
| timeout on a non-read-only API | never replayed: 502 | 502 page (no wrong double-POST) |
| client left mid-upload | silent close | nothing (no reader) |
| streamed upload failed after bytes left | 502 if nothing written yet, else close | 502 page, or a truncation error |
| buffered page/JSON body cut, stalled, lying length, bad chunking | 502 (body buffered precisely for this) | 502 page |
| streamed subresource cut, Content-Length/chunked framing | clean close after the head | ERR_CONNECTION_CLOSED / ERR_INCOMPLETE_CHUNKED_ENCODING: the truncation IS an error |
| streamed subresource cut, close-delimited framing | RST (Http1.CutCloseDelimited -> MitmSession resets the raw client) | ERR_CONNECTION_RESET |

The last two rows are the model's rule: after bytes went out, a cut must always reach Chrome as an error. With
Content-Length or chunked framing a clean close does that (the framing says more was coming). With read-to-close
framing only a RST does; a clean close would read as a COMPLETE body - the cut half of a script would run.
HEAD answers the 502 as headers only (its Content-Length describes the GET).

## Blind tunnel (non-target hosts, googlevideo)

| Branch | Answer | Chrome shows |
|---|---|---|
| origin connect fails (DNS 5 s / TCP 15 s) | close after the 200 (ProxyServer.tunnelInner) | ERR_TUNNEL_CONNECTION_FAILED |
| idle IDLE_MS (300 s) | clean close both ways | whatever the tunnelled protocol does on close |

## Plain-HTTP fallback (relayPlainOnce)

| Branch | Answer | Chrome shows |
|---|---|---|
| origin silent before any byte (30 s) | 504 + close | error page |
| origin stalls or RESETS after bytes went out | RST (any IOException, PlainRelay.kt:63) | ERR_CONNECTION_RESET - never a "complete" half body |
| browser stops reading | StallGuardOut closes the client at PLAIN_WRITE_STALL_MS | (browser gone) |

## Fixed here

Two branches dressed a cut body up as a complete one:
1. PlainRelay reset the browser only on a read timeout; an origin RESET mid-body (a plain IOException) fell
   through to a clean FIN - the partial close-delimited body read as complete. Now any IOException after bytes
   went out resets the browser side.
2. A stalled close-delimited streamed subresource ended in a clean close after the head went out. Now the relay
   throws Http1.CutCloseDelimited and MitmSession resets the raw client (no TLS close_notify first).
