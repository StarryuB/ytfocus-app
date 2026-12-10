# Plain-HTTP fallback edge model

Model: `plain-host-model.mjs` (run: `node plain-host-model.mjs`, exit 0).

Question: the plain-HTTP path (`PlainRelay`, a one-shot fallback - YouTube is
HTTPS) picks its origin by the Host header / absolute-URI. Does every
authority edge resolve deterministically, and can request framing (CL.TE,
chunked, Expect, Upgrade) desync anything?

## Rules taken from the code

- one target or none: every Host line must parse; multiple Host lines must
  agree after lowercasing and dropping a trailing dot; an absolute-URI whose
  host differs from the Host header closes the connection (RFC 9110 5.4 /
  3.2.2: connecting by one authority and forwarding both would let the origin
  serve the other's content over this connection)
- with no Host line the absolute-URI's host is used (this is a proxy)
- forwarded head: proxy token, proxy credentials and the hop-by-hop
  connection headers are stripped; `Connection: close` is appended; the
  request line goes verbatim (absolute-URI included)
- the relay forwards NO request body; the answer is copied back until origin
  EOF; a stall before any byte answers 504, a stall after some bytes resets
  the client (a cut answer must not read as a complete close-delimited body);
  `PLAIN_READ_TIMEOUT_MS` / `PLAIN_WRITE_STALL_MS` are 30 s
- the origin connection is created fresh and closed after this one request

## Results

| edge | outcome |
|---|---|
| Host with port, IPv6 `[::1]:8080` | parsed, connected host:port |
| case / trailing-dot differences | normalised for comparison, not another authority |
| two Host lines agreeing | one target |
| two Host lines disagreeing, one unparseable, empty, or missing (origin-form) | connection closed |
| absolute-URI without Host | the URI host rules |
| absolute-URI + different Host | closed (never connected by one authority for the other) |
| `HTTP://` uppercase scheme | accepted |
| `https://` absolute-URI | not treated as absolute; Host rules |
| broken IPv6, junk port, unparseable absolute-URI | closed |
| POST with Content-Length | body never forwarded; origin waits; 504 at 30 s; one-shot close |
| CL + TE together (smuggling attempt) | both headers forwarded, no body sent; the socket is one-shot: nothing reusable to desync; 504 |
| chunked request with trailers | same: 504, bounded |
| Expect: 100-continue | origin silent -> 504; origin sends 100 then waits -> 100 reaches the client, RST at 30 s |
| Upgrade/WebSocket | 101 relayed, then the origin waits for frames nobody pumps: RST at 30 s |
| answer cut mid-body | RST: the browser shows an error, never a fake-complete body |
| header hygiene | Proxy-Authorization / Proxy-Connection / Connection / the proxy token never leave; `Connection: close` always appended |

## Conclusion

Every edge is deterministic - relayed-and-closed, 504, RST, or closed at
once - and nothing outlives the one request, so there is no keep-alive
boundary a framing trick could desync. No defect found, no code change.

Known limitation (by design of a fallback, reported for the record): a
request carrying a body (POST/PUT, chunked, Expect) always ends in 504 after
up to 30 s because the relay does not pump the client body to the origin.
GET/HEAD work normally.
