# Variables shared between threads in vpn/

Read from the code, not run on a device. Nothing was compiled. Confidence is stated per row.

Threads in the service: main (onCreate, onStartCommand, onRevoke, onDestroy, the receivers), the proxy thread, the tun thread, the recover thread, the netchange and browserchange threads, the netpoll thread, the NetworkCallback thread, and the UDP and DNS pool threads. Any of the recover, netchange and browserchange threads can run tearDown.

## Plain vars that were shared

| Variable | Written by | Read by | Protection before | Risk | Confidence |
| --- | --- | --- | --- | --- | --- |
| vpnInterface | main (start), any tearDown thread | main (start gate), recover thread (tunnel up check), tearDown | none | a start on main sees a closed tun as open and answers "second start intent, nothing to open"; the recover thread misjudges the tunnel | medium: needs the two threads to meet inside one short window |
| proxy | main (ensureProxy) | tearDown thread (stop), NetworkCallback thread (dropOrigins, resetLive), main (reuse check) | none | a stale null skips proxy.stop() and leaves the listener bound, or skips the reset after a network change | medium |
| proxyThread | main | tearDown thread (interrupt), main (reuse and usable checks) | none | a stale null skips the interrupt, a stale value reuses a dead proxy | medium |
| tunThread | main (start), tearDown thread (clear) | tearDown thread (join) | none | a stale null skips the join of the old tun thread | low |
| netCallback | main (register), tearDown thread (clear) | tearDown thread (unregister) | none | a stale null skips unregisterNetworkCallback: the callback keeps firing into a stopped service | medium |

All five are now @Volatile. Each is a reference read whole, so volatile is enough, with no lock. Behaviour is the same on a single thread.

## Already safe

| Variable | Protection |
| --- | --- |
| tunRunning, stopRequested, lastStartId, proxyDied, curNet, tcpBridgeRef, dnsPool, udpNat, startedBySystem, establishedDualStack, latestLinkV4, establishedBrowsers, pkgReceiver, lastSrcIp, lastRebuildAt | @Volatile |
| startGen, rebuildPending, TcpBridge flows | atomic or concurrent types |
| TearDownGate.done, TokenBucket, YtIpSet maps, UdpNat tables | @Synchronized on every access |
| IcmpLimiter map | not locked, but the limiter is a local of the tun loop and both calls are on the tun thread |
| TcpBridge test hooks (isYtIp, isMitmHost and the others) | set once in the tun loop before the first packet is read, then only read |
| configJob | main thread only (onCreate, onDestroy) |

## Counters

droppedPackets and dnsFailCount are volatile but incremented with ++ from several threads, so two increments can merge. They feed log lines only (every 100th line, the first five), so the effect is a missed or repeated log line. Not a behaviour risk, not changed.

## Result

One real class of risk: five plain fields touched by main and tearDown threads. Fixed by @Volatile. SharedFieldsPinTest keeps every instance var of YtVpnService volatile unless it is on a short main-only list.
