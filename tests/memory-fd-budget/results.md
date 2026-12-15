# Memory and fd budget under many concurrent connections: results

Scenario (from the request): a browser keeps 6 connections per host over 6-10 hosts
(HTTP/1.1 + keepalive), so tens of connections at once, some of them long-lived.
Question: what do sockets/fds, threads and heap peak at, and what happens past every limit.

Method: every constant below is read from the base commit and pinned in
tools/memory-fd-budget-test.js; the worst cases are computed from those constants
(the INFO lines of the test). No device run, no build: model only.

## fd budget (worst case, 256 MiB heap)

Per proxied TCP flow: 3 fds - bridge socket to the proxy, the accepted client socket,
the origin socket. Non-proxied flows hold no socket (refused with RST or ICMP).

| Item | Count | Source |
|---|---|---|
| tun fd + proxy listen socket + misc (pipes, logs) | about 12 | YtVpnService.kt:363, ProxyServer.kt:147 |
| proxied flows: 3 x min(flowLimit, 192) | 576 | SlowGuards.kt:15,20 (64 MITM + 128 tunnels) |
| idle pooled origin sockets | 32 | OriginPool.kt:219 (MAX_IDLE_TOTAL) |
| UDP NAT upstream sockets | 64 | YtVpnService.kt:35 (MAX_UDP_FLOWS) |
| DNS-over-TCP upstream, in flight | 8 | YtVpnService.kt:36 (DNS_THREADS) |
| **worst total** | **692** | |

The Android limit: since AOSP init.rc `setrlimit nofile 32768 32768`
(android.googlesource.com commit cb5fccc83c6c757f25436884e96c318f72743ffd, Android 8.0,
2017) every process gets 32768 fds; the 1024 figure is the pre-2017 Linux default.
minSdk is 30 (app/build.gradle.kts:17), so 32768 always applies. The worst case 692 is
2.1% of it, and still under even the old 1024.

EMFILE: no dedicated branch exists anywhere (searched "Too many open files"/EMFILE: no
hits). A socket that cannot be opened fails as an ordinary IOException: the FlowOpen
seam closes the half-open socket (Tunnel.kt, last comment) and that flow or tunnel ends;
the filter stays up.

## thread budget (worst case)

| Pool | Max | Source |
|---|---|---|
| ytf-tcp workers | flowLimit (256 at 256 MiB heap) | TcpBridge.kt:66,68,86 |
| ytf-tcp-up upload pumps, 1 per flow | 256 | TcpBridge.kt:417 |
| proxy handlers | 256 (128 + 64 + 64) | SlowGuards.kt:21, ProxyServer.kt:123 |
| tunnel-up, 1 per blind tunnel | 128 | Tunnel.kt:27 |
| ytf-udp readers, 1 per NAT flow | 64 | YtVpnService.kt:89,743 |
| DNS pool + BoundedDns | 8 + 4 | YtVpnService.kt:36, OriginPool.kt:230 |
| fixed threads (tun, accept, polls, sweep, watch) | about 10 | YtVpnService.kt:125,189,213,433,545,780,804 |
| **worst total** | **918** | |

At 128 MiB heap flowLimit drops to 64 and the worst total is 342; at 96 MiB (flowLimit
floored at 32) it is 214. Thread stacks are virtual reservation; the committed cost per
idle thread is small. Not measured on a device.

## heap budget (worst case, shared across ALL connections)

Body and tail budgets are GLOBAL, not per connection: N connections at the cap together
still hold at most the budget, so the worst case does not grow with N.

| Component | 256 MiB heap | 128 MiB | 96 MiB | Source |
|---|---|---|---|---|
| BodyBudget (all bodies being rewritten) | 40 MiB | 25.6 | 19.2 | Http1.kt:1339-1353 |
| TailBudget (streamed tails) | 16 MiB | 8 | 6 | Http1.kt:1326-1337 |
| tunnel copy buffers, 64 KiB per tunnel | 8 MiB | 4 | 2 | Tunnel.kt:36 |
| flow receive queues, upWindow x flows | 16.0 MiB | 2.0 | 0.75 | TcpBridge.kt:69,70 |
| UDP reader buffers + DNS/misc | about 2 MiB | 2 | 2 | YtVpnService.kt:744 |
| **worst total** | **82 MiB (32%)** | **42 (33%)** | **30 (31%)** | |

Rewrite caps also shrink with the heap (Http1.kt:1315-1323, room = 40% of heap minus the
tail budget, a third below 128 MiB): 6 MiB HTML / 4 MiB JSON at 256 MiB, 3.91 / 2.71 at
128 (the 2/5 branch: 128 is not < 128), 1.78 / 1.23 at 96. A page over the cap is
streamed untouched and counted as skipped, never buffered (Http1.kt:238,239).

## what happens past every limit (all pinned in the test)

| Limit | Behavior | Source |
|---|---|---|
| flow table full (flowLimit) | RST to the app, no thread grows | TcpBridge.kt:189-194, PacketGuard.kt:68 |
| DNS-over-TCP flows >= 64 | RST | TcpBridge.kt:58,184-188 |
| ytf-tcp pool busy (rejected) or no thread (pthread_create OOM) | RST, tun loop kept | TcpBridge.kt:202-210, SlowGuards.kt:24 |
| proxy handler pool full | client socket closed, counted | ProxyServer.kt:152-156, SlowGuards.kt:58-60 |
| tunnels > 128 or MITM > 64 | client closed at once | TunnelLimiter.kt (guardedTunnel) |
| BodyBudget exhausted | 3 x 50 ms wait, then body streams unrewritten, skips++ | Http1.kt:1372-1382 |
| TailBudget exhausted | tail streams unrewritten | Http1.kt:1326+ |
| body > 64 MiB (MAX_BODY) | IOException, refused: never an OOM by design | Http1.kt:221,333 |
| DNS queue full (32 waiting, 8 running) | SERVFAIL to the client | YtVpnService.kt:605-608 |
| UDP NAT full (64) or non-YouTube UDP443 | rate-limited ICMP unreachable | YtVpnService.kt:582-584 |
| BoundedDns busy (4 resolvers) | UnknownHostException, that connect fails | OriginPool.kt:235 |
| heap OOM inside any pump/reader | that ONE flow/connection is reset; filter stays up | TcpBridge.kt:414,445-448; YtVpnService.kt:594-603,755; Tunnel.kt:56-58 |

In every case the Filter keeps running; what drops is the single connection (RST or
close), and only the body-rewrite limits degrade to "unrewritten" instead of dropping.

## not checked

- No device run: thread stacks, real fd counts and heap peaks are computed, not measured.
- Chrome's exact per-host connection count on Android (6 is the premise of the request).
- The 918-thread worst case needs 256 flows + 192 proxy connections at once; the realistic
  browser case (tens of connections) sits far below every bound.
