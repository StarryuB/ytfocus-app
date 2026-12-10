# Threads the app creates

Read from `app/src/main` (every `Thread(`, `thread(`, `Executors.`, `ThreadPoolExecutor`, `ScheduledThreadPoolExecutor`, coroutine dispatcher). Counts are upper bounds read from the code, not measured on a device.

| Name | Max | Condition |
|---|---|---|
| ytf-tcp (bridge worker) | MAX_FLOWS (256) | one per live bridge flow; a worker of a killed flow can outlive its map entry |
| ytf-tcp-up (upload pump) | 1 per worker (256) | started after the origin connect; ends in milliseconds after the flow is killed |
| proxy handler pool | MAX_HANDLER_THREADS (256) | one per proxy connection, tunnels and MITM included |
| tunnel-up | MAX_TUNNELS (128) | blind tunnels only |
| ytf-udp | MAX_UDP_FLOWS (64) | one reader per UDP flow |
| ytf-dns | DNS_THREADS (8) | fixed pool, bounded queue |
| ytf-dns-N (name lookup with a deadline, `BoundedDns`) | 4 | daemon pool, 10 s idle; the proxy's origin connects use it |
| ytf-warm-HOST (origin warm-up) | MAX_WARMING (4) | one per host at proxy start (`m.youtube.com`, `www.youtube.com`) plus one per MITM'd host (MitmSession warms its origin); capped at MAX_WARMING concurrent, past it the borrower connects on its own; each ends when its connect ends |
| ytfocus-tun | 1 | while the tun runs |
| ytfocus-proxy | 1 | proxy accept loop |
| ytf-udp-sweep | 1 | while the tun runs |
| ytf-watch | 1 | lazy, started on first use, shared by all timers |
| ytfocus-netpoll | 1 | only when the default-network callback could not be registered |
| ytf-prewarm | 1 | short, at proxy start |
| ytfocus-recover | 1 | short, only after a crash of the tun or proxy thread |
| ytfocus-netchange, ytfocus-browserchange | 1 together | short; both rebuild threads share one compare-and-set guard (`rebuildPending`), so at most one runs |
| coroutine Default / IO | Default: CPU count; IO: up to 64 | DataStore and config follower; in practice 1 to 2 are active, the dispatcher limits are not an app-side bound |

Counted as "misc" in the ceiling: tun, proxy, udp sweep, watch, netpoll, prewarm, recover, netchange = 8 at most at once, plus 4 for coroutine workers = 12.

Not created by the app and not in the ceiling: main thread, binder threads, runtime GC and JIT threads.

Ceiling: 256 x 2 + 256 + 128 + 64 + 8 + 12 + 4 + 4 = 988 (the last two terms are the name-lookup and warm-up threads in the table), under 1000. ThreadFdCeilingTest pins 988.
