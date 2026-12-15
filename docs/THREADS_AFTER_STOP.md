# Threads and executors, and what ends them on Stop

Every thread, executor, timer and coroutine scope the service and the proxy create, and what ends it when the user presses Stop (`tearDown`). Read from the source. Not run on a device.

| Name | Created in | Ends on Stop by | Can outlive the Stop | Holds |
| --- | --- | --- | --- | --- |
| `ytfocus-tun` | `YtVpnService.onStartCommand` | `tunRunning = false`, the tun fd is closed (a blocked read throws), `tearDown` joins it for 500 ms; its `finally` closes UDP flows, TCP bridge and the DNS pool | no: it ends when the read throws | tun fd |
| `ytfocus-proxy` | `ensureProxy` | `serverSocket.close()` and `interrupt()` | no | listening socket |
| Proxy handler pool | `ProxyServer` | `pool.shutdownNow()` and `live.closeAll()` close each client socket; MITM and plain relays end within their read timeout (30 s) | a blind tunnel to a silent origin: up to the 300 s idle limit before the fix; with it, within one 1 s poll | handler thread, origin socket |
| `tunnel-up` | `Tunnel.run` | its client socket is closed | no: the handler joins it for 10 s | none |
| `ytf-prewarm` | `ProxyServer.startBlocking` | ends after the warm-up | a few seconds (connect timeout) | one origin socket, handed to the pool or closed by `OriginPool.shutdown` |
| `ytf-warm-<host>` | `OriginPool.warm` | the generation bump in `shutdown` sends a late socket away | until its connect returns | one origin socket |
| `ytf-watch` | `Watch` (a shared lazy singleton) | the idle sweep future is cancelled in `ProxyServer.stop`; each tunnel removes its guards | yes, by design: one idle daemon thread for the process | none |
| `ytf-dns-<n>` | `BoundedDns` (at most 4) | not stopped by `tearDown` | until a stalled system lookup returns; an idle one ends after 10 s | none |
| `ytf-dns` | `newDnsPool`, one per run | `shutdownNow` in the tun loop `finally`; a new start also shuts the old one | no | none |
| `ytf-tcp` pool | `TcpBridge` | `TcpBridge.shutdown`: every flow is killed (its upstream socket closed), then `shutdownNow` | no | upstream sockets |
| `ytf-tcp-up` | `TcpBridge` | the flow is dead after `kill`; it polls every 500 ms | up to 500 ms | none |
| `ytf-udp` pool | `YtVpnService` field, one per service instance | each reader ends when `UdpNat.closeAll` closes its socket; the pool itself is not shut down, its idle threads end after 60 s | up to 60 s of an idle thread | none |
| `ytf-udp-sweep` | `runTunLoop` | `shutdownNow` in the `finally` | no | none |
| `ytf-health` | `startHealthCheck`, one per run | `stopHealthCheck` in `tearDown` (its first step) and at the next start | no | none |
| `ytfocus-recover` | `recoverAfterCrash` | one shot | no | none |
| `ytfocus-netchange`, `ytfocus-browserchange` | `checkLinkChange`, `checkBrowserChange` | one shot after a sleep of at most one minute (`RebuildGate.waitMs`); the sleep is not interrupted by a Stop, the epoch check ends it | up to one minute; until then `rebuildPending` stays set, so a change in the next run waits for the next event or poll | none |
| `ytfocus-netpoll` | `startNetPoll` | the epoch and `tunRunning` checks, once per poll step | up to one poll step | none |
| Settings follower scope | `onCreate` (`configJob`) | cancelled in `onDestroy` | no | none |
| Filter refresh thread | `Filters.refresh` | one shot, bounded by its network deadlines; not tied to Stop | until the download ends | one HTTPS connection |
| Download deadline thread | `HttpFilterFetcher` | interrupted when the fetch ends | until the deadline | none |

## Finding

The blind tunnel (`Tunnel.run`) was the one place where a Stop or a network change did not end the work. `LiveSockets.closeAll` closes the client side, the upload direction ends, and the download direction only reads the origin and checks the idle clock. With an origin that stays silent and ignores our half-close it kept the handler thread and the origin socket for up to 300 s. The read timeout branch now ends the tunnel when either socket is closed.

## Limits

- `ytf-udp`: the pool is never shut down. Its idle threads end after 60 s and hold nothing. Left as it is.
- The rebuild flag stays set while a stopped run's rebuild thread sleeps (at most one minute). A start in that window skips a rebuild for one link event. Documented, not changed.
