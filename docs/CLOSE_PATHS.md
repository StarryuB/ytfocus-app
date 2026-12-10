# Close paths: what frees every blocking read and join

Every place a relay, tunnel or bridge thread waits on a socket or on another thread, what ends that wait once the other side is done, and the test that pins it. The timeout values live in docs/TIMEOUTS.md and the thread inventory in docs/THREADS.md; this file records the *signal* that frees each wait, so a close on one side can never leave the other side parked past its bound. A join is always a backstop: the close is the signal, the join only bounds the cleanup.

## Tunnel (blind CONNECT copy, Tunnel.kt)

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| origin-to-browser read in `Tunnel.run` | origin EOF, either socket closed, or both directions silent for the idle limit | 1 s poll, 5 min idle | TunnelTest |
| browser-to-origin read (the upload thread) | when the origin direction ends, `run` closes the upstream socket before joining; the upload read sees a closed socket on its next poll | 1 s poll | TunnelClientClosedTest.tunnelStillEndsOnOriginClose |
| `run` joining the upload thread | the upstream close above; the join only bounds the cleanup | 10 s backstop | TunnelClientClosedTest |
| write to a peer that stopped reading | `StallGuardOut` closes both sockets | 5 min stall | StallCloseOrderTest |
| browser half-close | `shutdownOutput` towards the origin; the answer keeps flowing, a long one-way download is not cut | 5 min idle | TunnelTest.halfCloseFromTheBrowserStillLetsTheResponseFinish |

## TcpBridge (VPN TCP flows)

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| worker read of the origin | origin EOF, `kill` closing the upstream socket, or silence past `IdlePolicy.limitMs` | 1 s poll, 5 min idle | TcpBridgeCoreTest |
| upload pump queue poll | the empty segment marks the client FIN; the worker's finally sets `f.dead` and closes the socket | 500 ms poll | TcpBridgeCoreTest |
| upload write to an origin that stopped reading | `StallGuardOut` closes the origin socket, the pump resets the flow | 5 min stall | TcpBridgeAckOrderTest |
| `pumpUp.join` after the origin EOF | backstop only; the finally closes the upstream socket right after | 2 s | TcpBridgeCoreTest |
| linger for the client's FIN ack after our FIN | gives up on its own | 2 s | TcpBridgeAckOrderTest |
| origin connect | connect timeout | 10 s | TcpBridgeCoreTest |

## MITM session (MitmSession.kt)

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| browser TLS handshake | per-read timeout plus a `Watch.closeAfter` total deadline | 15 s | MitmDeadlinePinTest |
| keep-alive read between requests | the idle timeout throws and the caller closes; never 0, an abandoned keep-alive must not pin a thread | 2 min | MitmIdleTest |
| answer write to a browser that stopped reading | `StallGuardOut` closes the raw socket under the TLS socket | stall value in docs/TIMEOUTS.md | StallCloseOrderTest |

## HTTP/1 relay (Http1.kt)

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| request line and headers | total deadline from the first byte | 15 s | TimeoutConsistencyTest |
| buffered request body | total deadline | 2 min | ProxySlowTest |
| streamed or spilled upload | per-read timeout, no total by design (docs/UPLOADS.md) | 1 min per read | Http1UploadModelTest |
| origin response head | total deadline from the first byte | 15 s | OriginErrorsTest |
| buffered page or JSON answer | total deadline through `DeadlineIn` | 2 min | ProxySlowTest |
| streamed subresource answer | total deadline through `DeadlineIn` | 2 min | ProxySlowTest |
| origin TLS handshake from the pool | total deadline, a dripped ServerHello cannot sit inside the per-read timeout | value in docs/TIMEOUTS.md | OriginHandshakeDeadlineTest |

## Plain HTTP fallback (PlainRelay.kt)

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| origin answer read | per-read timeout; a silent origin gets a 504, a cut answer gets a reset so it cannot read as complete | 30 s per read | ProxySlowTest |
| answer write to a browser that stopped reading | `StallGuardOut` closes the client | 30 s stall | PlainRequestBytesTest |

## ProxyServer and OriginPool

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| accept loop | the listener close on stop; a failed accept retries after 100 ms | immediate | LiveSocketsStopTest |
| request head read at the door | per-read cap plus a total cap, a dribbled head cannot hold the thread | 30 s read, 15 s total | TimeoutConsistencyTest |
| any serving connection at stop | `LiveSockets.closeAll` closes every client socket, blocked reads throw | immediate | LiveSocketsStopTest |
| handler thread pool | a flood is refused at the door instead of growing threads | pool cap in docs/THREADS.md | ProxyBackpressureTest |
| idle pooled origin socket | closed past its TTL, probed with a 1 ms read before reuse, dropped with its siblings after a stale retry | 30 s TTL | OriginPoolIdleTest, OriginPoolHiddenByteTest, OriginPoolFreshTest |
| pooled origin read | per-read timeout | 30 s | OriginErrorsTest |

## Watch (SlowGuards.kt)

| Wait | Freed by | Bound | Pinned by |
| --- | --- | --- | --- |
| stalled write on any guarded stream | the watchdog scan runs the guard's close | the guard's own stall value | StallCloseOrderTest, WatchHangKnownLimitTest |
| handshake total deadline | `Watch.closeAfter` closes the socket unless the done flag is set | 15 s | MitmDeadlinePinTest |

## Audit result

Each wait above ends at or under its bound once the peer signals done: the done side closes (or half-closes with a documented reader still bounded), and the waiting side either sees the close on its next poll or is freed by the same close. No spot needs a thread to outlive a 5 s join after its peer is gone; the two joins (`Tunnel.run`, `TcpBridge` pump) are backstops behind a close that is the real signal. Streamed uploads keep their no-total shape on purpose: a legitimate upload may be long, each wait is bounded per read, and the session count is capped so drips cannot starve new sessions without the per-read bound firing first.
