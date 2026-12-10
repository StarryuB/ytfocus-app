# Uncaught throwable paths

An uncaught throwable on any thread of the app ends the process, and the VPN service lives in that process: the filter drops and the browser is blackholed until the watchdog restarts it. This table lists every thread, executor, coroutine and receiver body outside the UI and how each one handles a throwable. `Uncaught.guard` logs through `SwallowLog` and runs an optional recovery; it never hides a lost state without one.

## Guarded since this change

| Site | File | Before | Now |
| --- | --- | --- | --- |
| `ytfocus-netchange` thread | YtVpnService.kt | caught InterruptedException only | also catches Throwable; `rebuildPending` is still reset in `finally`, so the next link change retries |
| `ytfocus-browserchange` thread | YtVpnService.kt | same | same |
| `ytfocus-recover` thread | YtVpnService.kt | no catch | catches Throwable, then schedules the watchdog (`RebuildGate.RESTART_MS`) so the filter still comes back |
| `applyNet` (network callback thread) | YtVpnService.kt | five resets in a row, one throw skipped the rest and escaped | each reset is guarded on its own |
| `onLinkPropertiesChanged` | YtVpnService.kt | unguarded | guarded |
| package watch receiver | YtVpnService.kt | unguarded | guarded |
| `onTaskRemoved` | YtVpnService.kt | unguarded | guarded |
| `WatchdogReceiver` | Watchdog.kt | unguarded after the armed gate | guarded; on a throw the next tick (`Watchdog.INTERVAL_MS`) is scheduled so the watchdog does not end |
| `ReplaceReceiver`, `BootReceiver`, `ExactAlarmReceiver` | Watchdog.kt | unguarded (the start itself was already safe in `BootStart.run`) | guarded |
| `ytf-prewarm` thread | ProxyServer.kt | caught OutOfMemoryError only | catches Throwable (a certificate or key error in `prewarm` ended the process) |
| `SettingsStore.guarded` (UI coroutines) | Settings.kt | caught IOException only | also Exception, except cancellation, which still propagates |

## Already safe

| Site | Handling |
| --- | --- |
| netpoll, tun and proxy threads | catch Throwable and call `recoverAfterCrash` |
| `TearDownSteps.step` | catches Throwable per step |
| `Watch` sweep and `Watch.every` | catch Throwable per task |
| `Tunnel.transfer` (both directions) | catches Exception and OutOfMemoryError |
| `TcpBridge.worker`, upload pump | catch Exception and OutOfMemoryError |
| UDP reader tasks | catch Exception and OutOfMemoryError |
| UDP sweeper | `runCatching` |
| `OriginPool.warm` thread | `runCatching` around the connect |
| DNS pool tasks | Callable run through `submit`: the Future holds the exception |
| `SettingsStore.followConfig` | catches Exception, collects again after a pause |
| `isCaInstalled` | catches Exception |

## Not guarded, and why

- Errors other than OutOfMemoryError (for example StackOverflowError, NoClassDefFoundError) inside `Tunnel.transfer`, `TcpBridge.worker` and the UDP readers. They need a broken runtime or unbounded recursion that no path here has; a catch would hide a real fault.
- A heap OutOfMemoryError in `Uncaught.guard` is logged, not rethrown. Each guarded site either resets its own gate (`rebuildPending`) or falls back to the watchdog, so no state is lost.
