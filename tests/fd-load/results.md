# Memory and fd under load model

Model: `fdload-model.mjs` (run: `node fdload-model.mjs`, exit 0). The caps,
cleaners and latencies are ported from the code (file names in the model
header). This lane covers only fds, sockets and threads; heap buffers, log
stores, evidence maps and the injector cache were covered by the memory-budget
model already and are not repeated.

Question: under one hour of real load (YouTube + many tabs + continuous
Shorts), which resource grows without limit - tun/TcpBridge/OriginPool/UDP NAT
fds, threads, per-flow buffers?

## Structure | cap | cleaned by

| structure | cap | cleaned by |
|---|---|---|
| tun ParcelFileDescriptor | 1 per run | tearDown() closes it on stop/rebuild; establish failure sets null |
| proxy ServerSocket | 1 per run | stop() closes it |
| accepted client sockets | 256 (MAX_HANDLER_THREADS, SynchronousQueue; a refused connection is closed at the door) | handle() finally closes; session idle 120 s (MITM) / 300 s (tunnel); LiveSockets.closeAll on stop/net-change |
| blind-tunnel origin sockets | 128 (MAX_TUNNELS; the next is closed, not queued) | Tunnel.run end closes both sides; 300 s idle; watchdog stall close |
| MITM origin sockets (live) | 64 (MAX_MITM_SESSIONS) | returned to OriginPool or closed at session end; 15 s handshake deadline, 120 s idle, 120 s write-stall guard |
| OriginPool idle sockets | 32 total, 8 per host | sweepIdle every 10 s (30 s TTL), giveBack sweeps too, clear() on network change; generation stamp bars old-network sockets |
| TcpBridge upstream sockets | flowLimit(heap): 256 at 256 MiB, 64 at 128 MiB, 32 at 96 MiB; the next SYN gets RST | finally up.close on every path; idle kill 300 s (30 min non-YouTube); resetFlows on network change; 300 s write-stall guard |
| UDP NAT sockets | 64 flows, 16 per source | sweeper every 5 s closes idle >= 30 s; evict closes; closeAll on teardown/net-change; FlowOpen closes a half-opened flow |
| DNS upstream sockets | 1 per query, at most 8 in flight (dnsPool 8 threads, queue 32, overflow gets SERVFAIL) | closed in finally on every path; 1 s per server, 3 s total |

## Threads

| pool | cap | idle die |
|---|---|---|
| handler pool | 256 | 60 s |
| TcpBridge worker pool | 256 | 10 s |
| TcpBridge upload pumps (raw thread per flow) | 256 (one per live flow) | joined <= 2 s at flow end |
| udpPool readers (cached pool, tasks only from UdpNat) | 64 | 60 s |
| dnsPool | 8 fixed | - |
| BoundedDns | 4 | 10 s |
| singletons (accept, tun, udp sweeper, watch, netpoll, recover, netchange, browserchange) | 8 | - |
| warm/prewarm (transient) | 1 per host, ends after connect (<= 30 s) | self |

Thread envelope: 980, finite. No site creates a thread per unit of unbounded
work: the two unbounded pools (udpPool, per-flow pump) are fed only by capped
tables.

## Envelope

Worst case, every cap maxed at the same moment: 810 fds (proxy-routed TCP
flows count twice - the TcpBridge loopback socket and the accepted proxy
socket - and both are inside the 256 + 256 above). 810 stays under the 1024
per-process soft limit. After the load stops, every structure returns to
baseline within its own clean latency (the slowest: 300 s flow/tunnel idle).

## Conclusion

No structure without a cap and no structure that fails to return to baseline
(46 checks green; RED-first: an uncapped or never-cleaned structure would fail
the model). No defect, no code change.
