# FD and thread ceilings, and what one session costs when the origin fails

Read from `app/src/main`. Every entry is an upper bound from a constant or a bounded structure, not a measurement.
Pins: ThreadFdCeilingTest. Threads are detailed in docs/THREADS.md; this file adds the FD side and the failure holds.

## Threads (worst at once)

| Resource | Ceiling | Where |
|---|---|---|
| ytf-tcp bridge worker | 256 (MAX_FLOWS) | vpn/TcpBridge.kt:66, pool :86 |
| ytf-tcp-up upload pump | 256 (1 per worker) | vpn/TcpBridge.kt |
| proxy handler pool | 256 (MAX_HANDLER_THREADS = 128+64+64) | proxy/SlowGuards.kt:21 |
| tunnel-up | 128 (MAX_TUNNELS) | proxy/SlowGuards.kt:19, proxy/Tunnel.kt |
| ytf-udp reader | 64 (MAX_UDP_FLOWS) | vpn/YtVpnService.kt:34, pool :91 |
| ytf-dns (VPN DNS) | 8 (DNS_THREADS) | vpn/YtVpnService.kt:35,87, vpn/DnsGate.kt |
| ytf-dns-N (BoundedDns) | 4 | proxy/OriginPool.kt (BoundedDns) |
| ytf-warm-HOST | 4 (MAX_WARMING) | proxy/OriginPool.kt |
| misc (tun, proxy, udp-sweep, watch, netpoll, prewarm, recover, netchange + 4 coroutine) | 12 | docs/THREADS.md |
| **Total** | **988** (< 1000) | ThreadFdCeilingTest |

## FDs (worst at once)

| Resource | Ceiling | Where |
|---|---|---|
| bridge flow: loopback pair (2) + origin (1) | 768 (256 x 3) | vpn/TcpBridge.kt, proxy/ProxyServer.kt |
| direct proxy conn (no bridge): socket + origin | 0 (256-256) x 2 | pool is shared |
| UDP flow socket | 64 | vpn/YtVpnService.kt:748 |
| DNS: running + queued query | 8 + 32 | vpn/YtVpnService.kt:35-36 |
| idle pooled origin sockets | 32 (MAX_IDLE_TOTAL) | proxy/OriginPool.kt |
| warm-up connects in flight | 4 (MAX_WARMING) | proxy/OriginPool.kt |
| misc (tun, listener, DataStore, logs, assets) | 100 (estimate) | ThreadFdCeilingTest |
| **Total** | **1008** (< 1024 old soft limit by 16; Android today is 32768) | ThreadFdCeilingTest |

## One session while the origin fails (SYN drop, connect timeout) or DNS is slow

| Path | Threads held | FDs held | Longest hold (from the constants) |
|---|---|---|---|
| MITM session, origin connect failing | 1 handler | 2 (client + connecting origin) | warm claim 16 s (warmWaitMs) + DNS 5 s (DNS_TIMEOUT_MS) + TCP 15 s (ORIGIN_CONNECT_TIMEOUT_MS) + TLS 15 s (ORIGIN_HANDSHAKE_MS) ~= 51 s, then a 502 |
| blind tunnel, origin connect failing | 1 handler (tunnel-up starts only after connect, Tunnel.kt) | 2 | DNS 5 s + TCP 15 s = 20 s, then the connection is closed |
| slow DNS (proxy side) | 1 BoundedDns thread per lookup, <= 4 | 0 extra (connect not started) | 5 s deadline, then interrupted; a 5th concurrent lookup is refused at once ("resolver busy") |
| slow DNS (VPN side) | 1 ytf-dns per query, <= 8 | 1 per running query | bounded queue 32; overflow rejected, the client retries (DnsGate.kt) |
| TLS handshake drip (either side) | the handler | the socket | 15 s total (ORIGIN_HANDSHAKE_MS / MITM_HANDSHAKE_MS, Watch.closeAfter) |

A failure never outlives these holds and never takes more than one slot of each limiter (MAX_MITM_SESSIONS 64,
MAX_TUNNELS 128, MAX_FLOWS 256), so the ceilings above are not exceeded under failure; the two misses found in
this audit (idle pooled origins and warm-up connects were uncounted, and warm-up threads had no constant cap)
are fixed: MAX_WARMING = 4 caps warm-ups (chosen to match BoundedDns parallelism - past 4 the resolver refuses
at once anyway) and both ceilings charge them.
