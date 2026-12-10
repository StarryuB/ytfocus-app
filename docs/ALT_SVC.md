# Alt-Svc, HSTS and other route-advertising response headers

Could an origin's own headers lead the browser around the filter? An Alt-Svc that survives the MITM would teach Chrome an h3 route to open QUIC on its own. Two independent lines stop that: the decrypted answer never carries Alt-Svc, and QUIC to a filtered address fails on the tun even if a route were learned elsewhere.

## Line 1: the decrypted answer carries no Alt-Svc

`alt-svc` is in SKIP_RESP, so any Alt-Svc line is dropped from every answer the browser sees, and `Alt-Svc: clear` is added instead, so an h3 alternative cached before the filter was on is forgotten too (Http1.kt:23 (SKIP_RESP), Http1.kt:69 (clientResponseHeaders)). Every answer path (rewritten, streamed head-first, streamed unrewritten, no-body) builds its client headers through clientResponseHeaders. An origin's own `alt-svc: clear` is replaced by ours all the same. A whitespace-before-colon fake (`Alt-Svc : h3=...`) never reaches the browser: clientResponseHeaders drops every line whose name is not a token (Http1.kt:63 (clientResponseHeaders)).

Pinned by Http1Test (h3 line dropped, only our `Alt-Svc: clear` remains), Http1CspTest, ClientHeaderTokenTest, and the differential oracle WsSseStreamingOracleTest, whose hop-by-hop set includes alt-svc.

## Line 2: QUIC fails on the tun even with a route

Any QUIC attempt to a filtered address hits ICMP port-unreachable on tun0 and falls back to TCP, which is proxied (YtVpnService.kt:511-518, table in docs/TLS_EDGE.md). So even an Alt-Svc learned out of band (another network, a DoH HTTPS record hint, see docs/SECURE_DNS.md) leads nowhere.

## What is kept, and why it is safe

| Header | Kept? | Why safe |
| --- | --- | --- |
| Strict-Transport-Security (HSTS) | kept, forwarded verbatim | forces https for the same host on the same path; it names no alternative route, and all traffic to the host stays inside the VPN and the proxy either way |
| Alt-Svc on the blind CONNECT tunnel and the plain relay | untouched (the bytes are not ours to read or rewrite) | those hosts are not filtered, so a browser taking h3 to them loses nothing |
| ALPN to the browser | http/1.1 only | no h2 towards the browser, so no h2 coalescing of other origins onto one connection |

History: a forwarded Alt-Svc was real bug 18 in docs/BUGS_FIXED.md (61ee363); the drop-plus-clear is its fix and stays pinned.
