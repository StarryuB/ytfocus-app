# Threads of the VPN service: who ends them, what they write

Read from the code, not run on a device. `tools/thread-lifetime-test.js` checks the table against the source: a new thread, or a thread write to shared state without a generation guard, fails it.

## Threads

| Thread | Ends when | Holds the service after onDestroy | Writes outside the instance |
| --- | --- | --- | --- |
| ytfocus-netpoll (daemon) | the epoch moved or the tun is down, checked after each 60 s sleep | at most one poll | none |
| ytfocus-proxy | tearDown stops the proxy and interrupts it | until stop returns | proxyDied, epoch gated |
| ytfocus-recover | after its one tearDown | until the steps end (tun join up to 500 ms) | isRunning, guarded by the shared generation |
| ytfocus-tun | tunRunning false or the fd closed; tearDown joins up to 500 ms | until the loop cleanup ran | crash report, epoch gated |
| ytfocus-netchange, ytfocus-browserchange | after the debounce sleep (at most MIN_GAP_MS, clamped, see below), acts only if the epoch still matches | at most one gap | lastRebuildAt, epoch gated; alarm, harmless (the receiver ignores a disarmed watchdog) |
| ytf-udp pool (daemon, cached) | readers end when the flow socket is closed by nat.closeAll; idle threads expire after 60 s | idle workers for 60 s | none (a reader writes only its own run's tun stream) |
| ytf-udp-sweep (daemon) | shutdownNow in the loop cleanup | until the cleanup | none |
| ytf-dns pool (daemon) | shutdown in the loop cleanup | until the cleanup | none |

The debounce wait is clamped and monotonic (`RebuildGate.waitMs`): it is `minOf(MIN_GAP_MS, maxOf(DEBOUNCE_MS, lastRebuildAt + MIN_GAP_MS - now))`, and `now` comes from `SystemClock.elapsedRealtime()`, not the wall clock. So the sleep cannot exceed MIN_GAP_MS even when the system clock is set back; a wall clock set back used to stretch the wait into hours, and the tun was then never rebuilt.

## Fields that outlive one instance

| Field | Written by | Guard |
| --- | --- | --- |
| isRunning, lastError (companion) | main thread (start, revoke, abort); recover and rebuild threads through tearDown | isRunning from a thread: the shared startGen (tearDownMayFinish). lastError: main thread only |
| startGen (companion) | main thread (each start) | read by every tearDown, so it must be shared like isRunning |
| lastRebuildAt (companion) | netchange and browserchange threads | epoch check just before the write; a late write only delays the next rebuild |
| CaTrustState.policy | ProxyServer constructor (main thread) and the first tearDown step | a start is swallowed while the tun fd is open, so no new proxy exists between the gate and that step |
| Watchdog preferences and alarm | main thread, recover and rebuild threads | armed check before the write; a stray alarm after a Stop is ignored by the receiver |
| Http1.lastFailure | proxy workers | a diagnostic string, last writer wins by design |

## Known limits

- tearDown joins the tun thread it captured when it began, not the field, so a new run's thread is never waited for. A run clears its published tcp bridge only while it is still its own.
- The netpoll, netchange and browserchange threads are not interrupted by tearDown. They keep the service object reachable for at most one sleep.
