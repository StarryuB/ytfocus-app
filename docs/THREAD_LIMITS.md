# Thread and worker limits (z19 code, audited by reading)

Nothing here was run. "Bounded" means a constant or timeout is visible in the code, not that a test or the rig measured it. UNVERIFIED rows are open.

| # | Site | Bound | Verdict |
|---|---|---|---|
| 1 | `ProxyServer.pool`: ThreadPoolExecutor 0..`MAX_HANDLER_THREADS` (256 = 128 tunnels + 64 MITM + 64 margin), SynchronousQueue; `submitOrClose` closes the socket on rejection | refuses, never queues | Bounded. Weak point (not fixed): the 64 margin is shared by CONNECT-head readers (30 s, `CLIENT_HEAD_READ_MS`) and plain HTTP relays. More than 64 slow local heads make new connections be refused for up to 30 s. Needs a local client that can reach the proxy |
| 2 | `TunnelLimiter` (tunnels 128, MITM 64), `guardedTunnel` | CAS tryAcquire, never blocks | Bounded. `isTarget` is only `*.youtube.com`, so browser preconnects to other hosts cannot take MITM slots |
| 3 | `BoundedDns` (`OriginPool.kt`): 4 threads, SynchronousQueue, 5 s wait, `cancel(true)` | others fail fast ("resolver busy") | Bounded. UNVERIFIED: a lookup stuck in the native resolver probably ignores the interrupt, so 4 stuck lookups block every lookup until the resolver returns. How long the platform holds a thread is not measured. Not fixed |
| 4 | `Watch`: one thread `ytf-watch` runs every stall callback, `closeAfter` and `sweepIdle` | callbacks close raw Sockets (Http1 closes the raw one first) | UNVERIFIED: `sweepIdle` closes SSLSockets on this thread. A close that blocks would stall every guard. No code path found that hangs (callbacks close raw Sockets; idle SSLSockets have an empty send buffer). Pinned as a known limit by `WatchHangKnownLimitTest` (a task that never returns holds back every guard). Candidate if it is ever seen: close on a separate thread, or raw close first. Not changed |
| 5 | `TcpBridge.pool`: 0..`MAX_FLOWS` 256, SynchronousQueue; rejection and thread-start OOM answer with RST | refuses | Bounded. First flight 10 s, `sendData` waits `lock.wait(200)` with a wall-clock zero-window kill (300 s), upstream read `soTimeout` 1 s plus idle kill. `toUp` is unbounded but `put` never blocks and the advertised window caps queued bytes |
| 6 | `TcpBridge` upload pump `ytf-tcp-up`: `write` to the origin | none before the premerge work; then `upStallMs` 300 s (same as `Tunnel.IDLE_MS`) | Fixed in the premerge work. The fix has no rig evidence: it follows the guard that Tunnel, MitmSession, Http1 and PlainRelay already use. Test: `PumpUpStallTest` |
| 6b | `TcpBridge` first write of `firstBytes` before the pump | at most about 32 KiB + one chunk (`firstFlight()` 32 KiB cap) | Not guarded, not changed. By reading, it cannot block: a socket whose handshake completed has a send buffer of tens of KiB or more (kernel behaviour recalled, NOT measured; the code sets no SO_SNDBUF), and a normal ClientHello is 1 to 2 KiB. A hang needs a first flight larger than the send buffer. A kill (client RST, `resetFlows`, `shutdown`) closes `f.up` and frees it anyway. No RED written: I found no way to make it block on loopback, where the send buffer is larger still |
| 7 | `YtVpnService` DNS pool 8 threads + queue 32 (ArrayBlockingQueue); full queue answers SERVFAIL; tasks older than 5 s are dropped | wall-clock deadline per upstream query | Bounded |
| 8 | `udpPool` (cached pool, `YtVpnService:91`) | `UdpNat` `MAX_UDP_FLOWS` 64, reader ends when the sweep closes its socket | Bounded in fact, unbounded in type. `UdpNatFloodTest` exists |
| 9 | `OriginPool.warm`: one raw thread per host at most; borrow waits `warmWaitMs` | connect 15 s, handshake 15 s | Bounded |
| 10 | Locks held across work: `Certs.serverContext` holds its lock while it forges a leaf; `caMaterial` holds `caLock` while it loads or makes the CA; `synchronized(output)` wraps only the tun write; `OriginPool` closes sockets outside its lock | | UNVERIFIED: time to forge a leaf on a slow phone (the `TTFB forge` log lines carry it) |
| 11 | `runBlocking`: `YtVpnService:108` (2 s `withTimeoutOrNull`), `Settings.releaseStoreScope` (2 s) | | Bounded |
| 12 | Raw threads: `ytfocus-netpoll`, `-recover`, `-netchange`, `-browserchange`, `tunnel-up` (`join(10 s)`), `ytf-prewarm` | | No unbounded wait seen |
| 13 | UI coroutines (`Dispatchers.IO/Default`), `LaunchedEffect` polls (`FILTERS_POLL_MAX`) | | Not audited line by line. ANR on Main not checked |
| 14 | `FilterList` (`inFlight`, `runIfValid` applies under a lock; fetch 10 s connect/read) | | UNVERIFIED that the apply under the lock is short; only grepped |

Not checked: Http1 body spill timing, `ByteBudget` (only tryAcquire seen), WatchdogRestart and alarm paths, DataStore write queue.

"continuation" in `the premerge work` means YouTube feed continuation loading (spacer, scroll nudges), a page-level matter covered by `RealContinuationTest`, `tools/fill-test.js` and `tools/fill-cap-test.js`. It is not a thread model.

## Blocking writes and reads in proxy/ (the premerge work)

Lines are z19 + the pump guard (16ddbf46 (z20: b995d798)), by reading `grep` of every write/flush/read/accept/connect/handshake in ProxyServer, Tunnel, PlainRelay, MitmSession, OriginPool and Http1. Not run. "per-read" = `soTimeout` only (one read, not the whole phase). A write has no timeout in `java.net.Socket`, so every write needs a `StallGuardOut` or a size small enough to fit the send buffer.

| file:line | op | guard / limit | gap? |
|---|---|---|---|
| ProxyServer:50 | `accept` | none needed (loop thread, ends with `stop()`) | no |
| ProxyServer:104-106 (`readRequestHead`) | read CONNECT head byte by byte | per-read 30 s (`CLIENT_HEAD_READ_MS`) + total `HEAD_TOTAL_MS`, 16 KiB cap | no |
| ProxyServer:193-194, 201-202 | write 407 / "200 Connection Established" to the client | none. Tens of bytes on a new local connection | small, cannot fill a buffer by reading; UNVERIFIED only if the local peer sets a tiny receive buffer |
| ProxyServer:260, 265 | `connect` to origin | `ORIGIN_CONNECT_TIMEOUT_MS` 15 s, name via `BoundedDns` 5 s | no |
| Tunnel:39 | read both ways | per-read poll (<= 1 s) + idle check `IDLE_MS` 300 s | no |
| Tunnel:45-46 | write both ways | `StallGuardOut` 300 s on both sockets | no |
| PlainRelay:21-22 | write request head to origin | none (head only) | same class as Http1:993-1021 |
| PlainRelay:29 | write response to client | `StallGuardOut` 30 s | no |
| PlainRelay:19, 29 | read origin | per-read 30 s; no total (streaming is allowed) | by design |
| PlainRelay:33 | write 504 to client | none (about 60 bytes) | no |
| MitmSession:32-35, 73 | client TLS handshake | per-read 15 s + `Watch.closeAfter` 15 s on the raw socket | no |
| MitmSession:38, 47 | client reads between requests | `soTimeout` `MITM_IDLE_MS` 120 s | no |
| MitmSession:44 | every write to the browser in `Http1.relay` (`clientOut`) | `StallGuardOut` 120 s | no |
| OriginPool:190-191 | origin `connect` | 15 s + DNS 5 s | no |
| OriginPool:205 | origin TLS handshake | `Watch.closeAfter` 15 s on the raw socket | no |
| OriginPool:75 | `usable` probe read | `soTimeout` 1 ms | no |
| Http1:114, 259-353, 516, 632 | request and buffered response reads | `Deadline` / `DeadlineIn` (`HEAD_TOTAL_MS`, `BODY_TOTAL_MS` 120 s) plus per-read `soTimeout` | no |
| Http1:1163 | streamed response read from origin | per-read 30 s, no total | by design (long responses) |
| Http1:1151-1165, 1227-1234 | response writes to the browser | `clientOut` is the MITM guard | no |
| Http1:993-1021, 1062 (`srvOut`) | request head, small body (`SMALL_BODY` 32 KiB) and flush to the origin | `StallGuardOut` `uploadIdleMs` 60 s since the premerge work (callback closes `pool.raw(sock)` then `sock`; removed from Watch in the attempt's `finally`) | Closed. Label: uniformity, evidence: code read. No rig capture. Test `SrvOutStallTest` |
| Http1:1037-1058 | streamed request body to the origin | `StallGuardOut` `uploadIdleMs` 60 s, callback closes `pool.raw(sock)` then `sock` | no |
| Http1:1242 | `sock.close()` in the error path | on the handler thread, not on `ytf-watch` | UNVERIFIED that an SSL close with a stuck peer returns |
| vpn/TcpBridge pump | upload write to the origin | `StallGuardOut` 300 s (16ddbf46 (z20: b995d798)) | no |
| vpn/TcpBridge first-flight write | `firstBytes` | none | row 6b |

`OriginPool.raw()` can it be null? Read: no real path. `rawOf[s] = plain` is set in `connect()` right after `createSocket` and before the handshake, for every socket made by `connectStamped` (borrow, warm). The map is a `WeakHashMap` keyed by the SSLSocket, and the value (`plain`) does not refer back to the key, so the entry lives as long as Http1 holds `sock`. `raw()` is null only for a socket not made by `OriginPool.connect` (a test subclass that overrides `connect`). No change, no RED. UNVERIFIED: tests that override `connect` and then use `raw()`.
