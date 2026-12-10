# MITM session edge model

Model: `mitm-session-model.mjs` (run: `node mitm-session-model.mjs`, exit 0).

Question: the MITM session (forged-leaf TLS server facing the browser, then
the HTTP/1.1 relay) against unusual clients - does every edge end inside a
coded bound, and can any of them confuse the relay into speaking HTTP/2 or
serving the wrong name?

## Bounds and rules taken from the code

- handshake: `soTimeout = MITM_HANDSHAKE_MS` (15 s) per read plus one
  `Watch.closeAfter` deadline for the whole handshake; after it,
  `MITM_IDLE_MS` (120 s) per read; writes sit behind a 30 s stall guard
- protocol gate: only TLS 1.2 and 1.3 are enabled; none available -> refuse,
  never fall back
- the forged leaf always names the CONNECT authority, whatever the SNI says
  (pinned by the oracle test: no-SNI/IP-literal and SNI-differs cases)
- ALPN: no main source sets an application protocol (source pin), so the
  ServerHello carries no ALPN extension and the client must speak HTTP/1.1
  (RFC 7301; pinned by the h2-offer oracle test)
- the relay's request-line gate: `[A-Za-z]+ \S+ HTTP/1\.[01]` with a
  printable-only target; anything else gets 400 + Connection: close and is
  never sent to the origin

## Results

| edge | outcome |
|---|---|
| client offers h2 / h2+http/1.1 / http/1.1 / nothing | no ALPN selection; http/1.1 |
| client sends the HTTP/2 preface anyway ("PRI * HTTP/2.0") | 400 + close, never proxied |
| "PRI * HTTP/1.1" | passes the request-line regex and is relayed as plain HTTP/1.1 (no h2 framing exists on this path) |
| target with a control byte | 400 + close |
| TCP FIN mid-handshake, no close_notify | handshake fails inside the 15 s deadline, caller closes |
| TCP FIN between requests, no close_notify | read reports truncation/EOF, loop ends, thread freed |
| peer vanishes silently | idle read 120 s, write stall 30 s |
| SNI empty / IP-literal / different host / case+dot | leaf still names the CONNECT authority |
| session ticket, same host | resumes inside the same 15 s deadline |
| session ticket, different host | never resumes across per-host contexts (pinned) |
| TLS 1.2 client-initiated renegotiation (device engine) | rejected (Conscrypt/BoringSSL server mode rejects peer renegotiations by default); connection closes |
| TLS 1.3 | no renegotiation in the protocol |

## Conclusion

Every edge closes inside a coded bound; nothing can steer the session into
HTTP/2 framing or a leaf for another name. No defect found, no code change.
The renegotiation row is grounded in the Conscrypt sources (BoringSSL rejects
peer renegotiations; Conscrypt un-rejects only on client sockets), not run on
a device.
