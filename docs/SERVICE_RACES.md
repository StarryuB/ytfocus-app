# Service lifecycle races

Which service callbacks and threads can run at the same time, and what the filter ends up doing. Read from `YtVpnService.kt`, `LifecycleSeams.kt`, `RunEpoch.kt`, `TearDownGate.kt` and `Watchdog.kt`. Not run on a device.

## Who runs where

| Entry | Thread | Touches |
| --- | --- | --- |
| `onStartCommand` (Start, Stop, refresh, watchdog start, boot start, sticky restart) | Main | everything below, in one call without a wait |
| `onRevoke`, `onDestroy`, `onTaskRemoved` | Main | `Watchdog`, `tearDown`, `stopRequested` |
| Watchdog alarm and receiver | Main (receiver), then a service start on Main | `isArmed`, `resetDown`, service start |
| Recover thread (`recoverAfterCrash`) | its own thread, started by the tun or proxy thread | `notifyStoppedIfUnexpected`, `Watchdog.schedule`, `tearDown(onlyRun)` |
| Link and browser rebuild threads | their own threads | `Watchdog.schedule`, `tearDown(onlyRun)` |
| `ConnectivityManager` callback | binder thread | `curNet`, `applyNet` (only guarded resets), `latestLinkV4`, `checkRebuild` |
| Tun thread, proxy thread | their own threads | `recoverAfterCrash` only on an unplanned end |

The Main callbacks never overlap each other: a Stop intent, a Revoke, a second Start or a task removal waits until the running callback returns. Only the other threads interleave with them.

## The guards

- Run epoch (`RunEpoch`): `tearDown` bumps it after its gate opens. A start reads it before it opens anything, and checks it again before the tun runs and before the thread starts (`StartRace.startStillCurrent`). A late thread names the run it was started for (`tearDown(onlyRun = ep)`, `recoverAfterCrash(what, ep)`) and does nothing when the run has moved on.
- Teardown gate (`TearDownGate`): one `tearDown` per run; a new start re-arms it.
- `startGen`: a `tearDown` that began before a newer start does not finish over it (`tearDownMayFinish`: stopForeground, stopSelf, isRunning).
- Armed flag: every restart path (`WatchdogReceiver`, `watchdogStartAllowed`, `stickyStartAllowed`) checks `Watchdog.isArmed`. A Stop disarms first. An alarm set by a late thread after the Stop is a stray alarm that does nothing.
- `Watchdog.schedule` is a replace: the same request code and `FLAG_UPDATE_CURRENT`, so two schedules leave one alarm.

## Pairs

| Pair | State involved | Thread | Final state | Test |
| --- | --- | --- | --- | --- |
| Start, Stop right after | `stopRequested`, `vpnInterface`, gate | Main, serialized | Stop runs after the whole start: filter off, watchdog disarmed, `stopSelf(startId)` | `ytf-LifecycleRacesTest`, `StartMatrixTest` |
| Stop, Start right after | gate, `dnsPool`, proxy | Main, serialized | Start re-arms the gate, builds a new DNS pool, and a new proxy when the old one is stopped: filter on | `ytf-LifecycleRaceTest`, `StaleStartTest` |
| Start twice | `StartGate.step(vpnInterface != null)` | Main | the second one returns `START_STICKY` with nothing to open | `StartGateTest` |
| Revoke while a start is opening | `isRunning`, `vpnInterface`, epoch | Main: it cannot interleave; a Revoke after a start returns sees the tun | filter off, watchdog disarmed, one alert | `RevokeRaceModelTest`, `RevokePathsPinTest` |
| Revoke and the tun thread seeing a closed fd | `stopRequested`, `isRunning` | Main and tun/recover | one alert; the recover thread sets the stop flag first, the revoke adds none | `RevokeRaceModelTest` |
| Recover thread and a Start | epoch, gate | recover and Main | the start took the epoch before the bump: it ends stale (`failStart(stale = true)`), closes what it opened, and the armed watchdog starts again; the start took it after: the new run is left alone | `StaleStartTest`, `ytf-LifecycleRacesTest` |
| Recover thread and a Stop | `stopRequested`, armed flag, alarm | recover and Main | filter off. A schedule made after the Stop is a stray alarm that the disarmed receiver ignores | `CrashEdgePinTest`, `CrashRestartPinTest` |
| Rebuild thread and a Stop | epoch, armed flag | rebuild and Main | same: the epoch check or the armed check ends it; a late `schedule` is a stray alarm | `RebuildGateTest`, `RebuildFlapTest` |
| Rebuild thread and a user Start | epoch | rebuild and Main | the rebuild names its run: a new run is not torn down | `RebuildFlapTest` |
| Task removed and a Watchdog alarm together | alarm | Main, serialized | one alarm (replace); the tick sees a running service or restarts it | `TaskRemovedTest`, `ytf-WatchdogGateTest` |
| `onDestroy` while a start is retrying after a CA failure | gate, `startGen` | Main: the retry is an alarm, not a thread | `onDestroy` tears down once; the retry is a later start with a new gate | `ytf-CaStartTest`, `BootFailTest` |
| Stop before the start gate finished | `StartGate`, `stopRequested` | Main, serialized | a Stop cannot run inside a start; a Stop after it finds the tun and closes it | `StopWhenGateClosedTest` |
| Connectivity callback and `tearDown` | `netCallback`, `proxy`, `udpNat` | binder and Main or recover | the callback is unregistered in `tearDown`; an event already in flight runs guarded resets on objects that are being closed and does no harm | `ytf-SvcPathsTest` |
| Always-on system start and a Stop | `startedBySystem`, armed | Main | Stop wins: the next sticky start finds the watchdog disarmed and ends itself by start id | `IgnoredWatchdogStartTest` |

## Result

No pair ends with the VPN held and nothing filtering, or with the filter running after the user pressed Stop. The two places that could, a late thread that schedules an alarm after a Stop and a start that was overtaken by a teardown, are covered by the armed check and by the epoch check.

Limits of this table: the rows are read from the code, not observed; the `ConnectivityManager` row relies on the guards in `applyNet` and was not traced into each reset.

## `applyNet` against a Stop

`applyNet` runs on the `ConnectivityManager` thread. `tearDown` unregisters the callback, but an event already in flight can still finish while the teardown runs. Each step reads its target field once (`?.`), is wrapped in `Uncaught.guard`, and uses the lock named below.

| Step | Where | Guarded by | Against a concurrent `tearDown` | Worst result |
| --- | --- | --- | --- | --- |
| Drop idle origin sockets | `ProxyServer.dropOrigins`, `OriginPool.clear` | the pool lock for removal, close outside it | `OriginPool.shutdown` takes the same lock, so a socket is removed by exactly one of them and closed once; a warm-up that returns later sees the bumped generation and closes its socket | none |
| Forget the preferred DNS server | `DnsUpstream.reset` | `@Volatile` int | a plain write | the next lookup starts at the first server |
| Close UDP flows | `UdpNat.closeAll` | `@Synchronized`, the same lock as `sweep`, `touch` and `remove` | the tun loop's `finally` calls `closeAll` too: the second call finds an empty table. A flow opened between the two is closed by the `finally` | none |
| Reset TCP flows | `TcpBridge.resetFlows` | snapshot of a `ConcurrentHashMap`, each flow in `runCatching` | a segment written to a tun that is already closed throws and is caught. The bridge holds its own run's output stream, so it cannot write into a newer run's tun | none |
| Close live proxy sockets | `ProxyServer.resetLive`, `LiveSockets.closeAll` | a concurrent set; each socket is removed, then closed | `ProxyServer.stop` calls the same method: a second close is harmless. The proxy object is not set to null after a stop, so no null pointer | the handler thread of a silent tunnel stays up to the tunnel idle limit (300 s) after its client was closed |

A stopped proxy or bridge is never reached through a null field: `proxy` stays set, `udpNat` and `tcpBridgeRef` are cleared only by `RunScoped.clearIfSame`, so a late event reads either its own run's object or none.
