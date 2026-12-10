# MITM TLS handshake edges

Model: `mitm-edge-model.mjs` (run: `node mitm-edge-model.mjs`, exit 0).

Question: a hostile or unusual ClientHello against the MITM listener - does
each edge END clearly, and within which bound, or is there a path that hangs
(handler thread or client socket held with no timer)?

## Bounds taken from the code

- request head: `CLIENT_HEAD_READ_MS` 30 s per read, total cap in `readRequestHead`
- TLS handshake: `soTimeout = MITM_HANDSHAKE_MS` (15 s) per read AND
  `Watch.closeAfter(MITM_HANDSHAKE_MS)` total (`mitmServe`): dribbling resets
  each read timeout but cannot outlive the 15 s close
- after the handshake: `soTimeout = MITM_IDLE_MS` (120 s) per read
- every exception path of `handle()` lands in
  `finally { live.remove(client); client.close() }`: no outcome leaves the socket open
- `MAX_MITM_SESSIONS` = 64: the 65th is refused and closed at once, never tunnelled

## Results

| edge | outcome | bounded by |
|---|---|---|
| ClientHello 1 B/10 ms (517 B) | completes at ~5.2 s, relay proceeds | 15 s handshake deadline, then 120 s idle |
| ClientHello 1 B/100 ms (517 B) | ~51.7 s of dribble is cut at 15 s | `closeAfter` total deadline |
| ClientHello dribbled forever | ended at 15 s | `closeAfter` total deadline |
| ALPN: client offers only h2 | ServerHello carries no ALPN (engine-side pinned by the h2 oracle test); the client aborts with no_application_protocol | handshake deadline |
| ALPN: h2 + http/1.1 | proceeds as HTTP/1.1 | 120 s idle |
| SNI empty | leaf forged from the CONNECT authority whatever the SNI says; a refusing client ends with a fatal alert | handshake deadline |
| SNI IP literal | same (pinned by the no-SNI/IP oracle test) | handshake deadline |
| SNI 300 bytes | same; a malformed extension fails the parse and the handshake throws | handshake deadline |
| TLS 1.3 early_data | the JDK server does not negotiate it: skipped (relay proceeds) or unexpected_message (throws); both end | handshake deadline / 120 s idle |
| 100 concurrent sessions | 64 admitted, 36 refused and closed at the door | `mitmLimiter` |

## Conclusion

No hang: every edge reaches CLOSED inside a coded bound, and every refusal or
failure closes the socket in the same `finally`. No code change came out of
this model. The dribble case leans on the total handshake deadline added for
exactly this attack; the per-read `soTimeout` alone would never fire (each
1-byte read is a fresh, fast read).
