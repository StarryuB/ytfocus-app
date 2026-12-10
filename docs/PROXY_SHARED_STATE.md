# Shared state in the proxy and the tun bridge

Read from the code, not run, not compiled. Companion to docs/THREAD_SHARED_FIELDS.md (the service class). Confidence: high on the lock and type reads, medium on the effect of each gap.

| State | Type | Written by | Read by | Threads | Protection |
|---|---|---|---|---|---|
| `ProxyServer.serverSocket`, `idleSweep`, `stopped` | refs and flag | accept thread (bind), tearDown thread (`stop`) | same | accept, tearDown | `@Volatile`; `publishUnlessStopped` and `LiveSockets.addOrClose` re-check `stopped` after publishing |
| `ProxyServer.pool` | `ThreadPoolExecutor(0, MAX, SynchronousQueue)` | accept thread | `stop` | accept, tearDown | `shutdownNow` in `stop`; a rejected task closes its socket |
| `LiveSockets.set` | `ConcurrentHashMap` key set | handler threads, `stop` | `stop` | handlers, tearDown | concurrent set; `closeAll` removes each socket as it closes it |
| `OriginPool.idle`, `warming` | `ConcurrentHashMap` of `ArrayDeque`, `HashMap` | handler threads, warm threads, NetworkCallback thread (`clear`), sweep (`ytf-watch`) | same | many | every access is inside `synchronized(this)`; sockets are closed outside the lock |
| `OriginPool.generation` | int | `clear`, `shutdown` | handlers, warm threads | many | `@Volatile`, written inside the lock |
| `OriginPool.born`, `rawOf` | `synchronizedMap(WeakHashMap)` | connect | pool, stall guards | many | synchronized map |
| `Certs.contexts` | access-order `LinkedHashMap`, also the lock | handler threads | same | many | `synchronized(lock)` where `lock` is the map itself (also `syncCa`) |
| `Certs.caCert`, `caKey` | refs | `syncCa` | `build` under the map lock | many | `@Volatile` each. Two separate fields: a forge that overlaps a CA swap (only when the CA is replaced) could pair the new cert with the old key. The swap then clears the map, so the pair is not kept; at most one handshake fails. Medium confidence, very small window, left as is |
| `MitmFailPolicy` maps | three `LinkedHashMap` | handler threads, Home (`CaTrustState`) | same | many | every method is `@Synchronized`; `CaTrustState.policy` is `@Volatile` |
| `Watch.guards` | concurrent key set | handler threads | `ytf-watch` | handlers, watch | concurrent set; callbacks only close sockets |
| `StallGuardOut.busy`, `since`, `fired` | flags | the writing handler | `ytf-watch` | handler, watch | `@Volatile` |
| `Tunnel` idle clock | `AtomicLong` | two copy threads | both | tunnel pair | atomic |
| `TunnelLimiter` counters | `AtomicInteger` | handlers | handlers | many | atomic |
| `BodyBudget`, `TailBudget`, `RewriteGate` | `AtomicLong`, `AtomicInteger`, `@Volatile` limits | relays | relays | many | atomic; `tryEnter` is a compare-and-set loop |
| `BodyHold.n`, `gated` | plain `Long`, `Boolean` | one relay | the same relay | one handler thread | not shared: the hold is created in the relay and the guard callbacks only close sockets (no `hold.` call from `ytf-watch`) |
| Regex objects in `Http1` | `Regex` | none after init | handlers | many | immutable; a match makes its own matcher |
| `TcpBridge.flows` | `ConcurrentHashMap` | tun thread, workers | same | many | concurrent map; `Flow` fields are `@Volatile`; `sndNxt` writes and the output stream go through `synchronized(output)` |
| `TcpBridge` hooks (`isYtIp`, `isMitmHost`, ...) | plain `var` lambdas | the service, once, before the tun loop | tun thread | main, tun | set before the thread starts (the start publishes them); see docs/THREAD_SHARED_FIELDS.md |
| `UdpNat.table`, `failed` | `LinkedHashMap` | tun thread, readers, sweep | same | many | every public method is `@Synchronized` |
| `YtIpSet` maps | `LinkedHashMap` | DNS threads | tun thread | many | every method is `@Synchronized` |

## Gap found and fixed

`ProxyServer.stop()` cancelled the idle sweep, closed the client sockets and shut the handler pool, but did not touch `OriginPool`. Idle origin TLS sockets (up to `MAX_IDLE_TOTAL`) and a warm-up finishing later stayed open and unswept until the pool object was collected. `stop()` now calls `OriginPool.shutdown()`: it bumps the generation (so a socket connected before the stop is dropped when it comes back) and closes the idle sockets, raw socket first so the TLS close has no alert to wait on. That matters because `tearDown` runs `proxy.stop()` on the main thread when the user presses Stop. Not run: a pool thread count after 50 Start and Stop rounds was not measured.
