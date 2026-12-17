# Rapid Start, Stop, Start

What happens when the user taps Start, Stop and Start again quickly, or when an Always-on start, a boot start, a Watchdog start and a revoke overlap. Order and guards read from `YtVpnService.kt`, `ProxyServer.kt`, `LifecycleSeams.kt`. Not run on a device.

All service callbacks run on Main one after the other, so the three taps are three calls that never overlap. A background `tearDown` (recover thread, rebuild thread) can overlap them; it is covered below.

## One start, in order

| Step | Effect | Sync | Worst result if it is cut short by a Stop or a teardown |
| --- | --- | --- | --- |
| 1 | `lastStartId`, Always-on flags recorded | `@Volatile` | none |
| 2 | Stop intent: `stopRequested = true`, `Watchdog.disarm`, `tearDown(stopStartId)`, then `stopForeground(REMOVE)` and `stopSelf(startId)` | Main | the removal is unconditional, but it runs inside the Stop call, before any later Start call can place its notification; `stopSelf(id)` is ignored when a newer start is queued |
| 3 | Refresh intent: only a notification rebuild, and only with a tun open | Main | none |
| 4 | Gate: a Watchdog start needs the armed flag, a sticky restart needs an intent or the armed flag | `Watchdog.isArmed` | a start after a Stop ends itself by start id |
| 5 | `stopRequested = false` | `@Volatile` | a flag cleared by a Start that finds a tun open (step 6) only affects the alert of a crash teardown that is already running; the teardown still ends the run and the armed Watchdog starts it again in 3 s |
| 6 | A tun already open: return, nothing to open | `StartGate.step` | a second Start (Always-on, boot, user) does nothing |
| 7 | `tearDownGate.rearm()`, `lastError` cleared, `startGen++`, `startEp = epoch.current()` | gate is `@Synchronized`, epoch and `startGen` are atomic | a teardown that began earlier cannot finish over this start: its last three steps check `startGen` |
| 8 | New `dnsPool`, the old one `shutdown()` | `@Volatile` field | an old tun loop keeps the pool it captured and never shuts the new one |
| 9 | `startForeground` (notification id 1) | Main | a refusal ends the start through `failStart` |
| 10 | `ensureProxy`: reuse a live, not stopped proxy, else a new one on a port the OS picks | `proxy`, `proxyThread` are `@Volatile`; the old proxy was stopped by a teardown step that ran before the tun fd was released (below) | a bind clash cannot happen from a finished teardown; a CA that cannot be read fails the start, and `CaFailPolicy` counts it only for a Watchdog start |
| 11 | `Builder`, `addAllowedApplication`, `establish()` | Main | an old tun cannot still be open: step 6 returned when `vpnInterface` was set, and a teardown nulls it only after closing it |
| 12 | `startStillCurrent(epoch, stopRequested)`, then `isRunning = true`, callbacks, the check again, `tunRunning = true`, tun thread | epoch | a teardown during steps 10 to 12 makes the start stale: `failStart(stale = true)` closes what this start opened, and an armed Watchdog starts it again |
| 13 | `Watchdog.arm` | `commit()` | armed only after a run exists |

## One teardown, in order

`ca`, `netcb`, `pkgwatch`, `proxy` (`ProxyServer.stop`: `stopped = true`, close the live sockets, close the listener, shut the pools), `proxyThread`, `tunfd` (close, then `vpnInterface = null`), `tunthread` (join 500 ms), `foreground`, `stopSelf`, `isRunning`. Each step runs on its own. The last three, and the `tunThread` reset, run only when `startGen` is still the value read at the start of the teardown.

What the order gives:

- A start opens a new tun only when `vpnInterface` is null, and the teardown sets it null after the proxy step. So the old loopback listener is closed before a new proxy binds a port of its own.
- The old run's sockets, pools and flows are held by the old run's objects (`RunScoped.clearIfSame`, captured `dnsPool`, the bridge's own output stream). A late old thread reaches its own objects only.
- The old tun thread may still be winding down when a new run sets `tunRunning = true`. Its read throws on the closed fd, and its recovery call carries the old epoch, which is no longer current, so it does nothing.
- Notification id 1 is removed by a background teardown only while `startGen` is unchanged, so a newer start keeps its notification. The Stop intent removes it unconditionally, but that runs on Main before a later start.
- The old service instance may be destroyed after a new instance started. Its teardown gate is already closed, and `CrashRestart.delayMs` returns nothing when `stopRequested` is set, so it neither tears the new run down nor posts the stopped alert.

## Rapid pairs

| Sequence | Result |
| --- | --- |
| Start, Stop, Start | the filter runs; the second start builds a new proxy, pool and tun |
| Start, Start | the second one returns at step 6 |
| Boot start and a user Start | one run; the other returns at step 6 or opens after a failed first start |
| Always-on start and a Stop | Stop wins: it disarms first, a later sticky start ends itself |
| Revoke in the middle of the three taps | `onRevoke` runs between calls: filter off, watchdog disarmed, one alert; a later Start opens again |
| Crash teardown (recover thread) and a user Start | before the tun fd is released: the Start returns at step 6 and the armed Watchdog restarts the filter in 3 s. After: the Start opens a new run and the teardown's last steps are skipped |

Limits: the proxy thread binds the port even when `stop()` already ran (it closes the socket right after, `publishUnlessStopped`). A Stop and a Start would have to arrive within that gap, which is shorter than the rest of a start; not changed.
