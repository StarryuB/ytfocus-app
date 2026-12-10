# Start matrix

Every way `YtVpnService.onStartCommand` can end, from the intent and the state it finds. Read from the source, not run on a device. The paths in prose are in START_PATHS.md; this file is the table, and StartMatrixTest rebuilds the second table from the policy objects and compares it line by line.

Terms. A "start family" intent is any intent that is not the Stop or the Refresh action. The origins are: the user's Start (action `com.ytfocus.app.START`), the watchdog tick (extra only), the boot or app update receiver (extra only, the update case is the same path), Always-on VPN (the system's own `android.net.VpnService` intent) and a sticky restart (a null intent). Every start intent runs on the main thread.

## What each branch does

| Case | Return | startForeground | Stop call | Notification | Source |
| --- | --- | --- | --- | --- | --- |
| Stop action, any state | START_NOT_STICKY | no (Stop is sent with startService) | `tearDown(stopStartId)`, `stopForeground`, `stopSelf(startId)` | none posted, the running one (id 1) is removed | YtVpnService.kt:238 (Kind.STOP) |
| Refresh action, tunnel up | START_STICKY | no | none | the running notification (id 1) is rebuilt in the new language | YtVpnService.kt:249 (Kind.REFRESH) |
| Refresh action, no tunnel | START_NOT_STICKY | no | `stopSelf(startId)` | none | YtVpnService.kt:260 (stopSelf(startId)) |
| Start family, no tunnel, gate refuses (watchdog tick while disarmed, sticky restart while disarmed) | START_NOT_STICKY | yes, in `runCatching`, to satisfy the system | `tearDown(stopStartId)`, `stopForeground`, `stopSelf(startId)` | none, id 1 appears and is removed | YtVpnService.kt:266 (StartGate.stickyStartAllowed) |
| Start family, tunnel already up | START_STICKY | no | none | none | YtVpnService.kt:278 (StartGate.step) |
| Start family, accepted, startForeground refused | START_NOT_STICKY | tried, refused | `failStart`, which tears down (stopSelf by the last start id) | the stopped alert when the matrix below says so | YtVpnService.kt:290 (startForegroundCompat) |
| Accepted, CA unreadable | START_NOT_STICKY | yes | `failStart` | CA failed alert for a system start or after the retry limit, plus the failure columns below | YtVpnService.kt:313 (notifyCaFailed) |
| Accepted, no supported browser | START_NOT_STICKY | yes | `failStart` | browser missing (id 6) only when nothing will retry and the watchdog is disarmed, plus the failure columns | YtVpnService.kt:352 (noBrowser = true) |
| Accepted, VPN consent missing | START_NOT_STICKY | yes | `failStart`, after `Watchdog.disarm` | consent missing (id 3), plus the lockdown column | YtVpnService.kt:363 (notifyConsentMissing) |
| Accepted, establish returned null | START_NOT_STICKY | yes | `failStart` | the failure columns | YtVpnService.kt:379 (failStart) |
| Accepted, proxy not usable after establish | START_NOT_STICKY | yes | `failStart` | the failure columns | YtVpnService.kt:386 (failStart) |
| Accepted, a tearDown on another thread ended the run (checked twice) | START_NOT_STICKY | yes | `failStart(stale)`: `abortStaleStart` closes what this start opened; the tearDown that made it stale already ended the service | the stale retry (same delay as the failed start column) | YtVpnService.kt:390 (startStillCurrent) |
| Accepted, running | START_STICKY | yes | none | stale alerts cleared by the clear column; the watchdog is armed | YtVpnService.kt:458 (Watchdog.arm) |

Exits: 3 exits return START_STICKY and 11 return START_NOT_STICKY. Every START_NOT_STICKY exit ends in `failStart` or in `stopSelf(startId)`, so none leaves a run half open.

## What the policies decide per origin

The service gate is `StartGate.watchdogStartAllowed` and `StartGate.stickyStartAllowed`. The failure columns assume the lockdown is on for the alert column and use `StartFailPolicy`; the stale retry has the same delay as the failed start column, and is none when a Stop or a revoke came in.

| Origin | Watchdog | Service gate | FGS refused alert | Retry after a failed start (ms) | Retry after no browser (ms) | Lockdown alert on failure | Clears stale alerts on accept | Resets the down count on success |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| user Start | armed | accepted | yes | none | none | yes | yes | yes |
| user Start | disarmed | accepted | no | none | none | yes | yes | yes |
| watchdog tick | armed | accepted | yes | none | none | no | no | no |
| watchdog tick | disarmed | refused, ignored start | - | - | - | - | - | - |
| boot or app update | armed | accepted | yes | 20000 | 60000 | no | no | yes |
| boot or app update | disarmed | accepted | yes | none | none | yes | no | yes |
| Always-on VPN | armed | accepted | yes | 20000 | 60000 | no | yes | no |
| Always-on VPN | disarmed | accepted | yes | none | none | yes | yes | no |
| sticky restart (null intent) | armed | accepted | yes | 20000 | 60000 | no | yes | no |
| sticky restart (null intent) | disarmed | refused, ignored start | - | - | - | - | - | - |

## Notes

- A boot or update start that reaches a disarmed service is accepted by the service; the receiver is the gate (`BootStart.run` returns when the watchdog is disarmed).
- A start that finds the tunnel up sets `stopRequested` to false and returns; it opens nothing, bumps no generation and does not re-arm the teardown gate.
- The lockdown alert is posted once per down episode by the watchdog tick; a user Start and a revoke post it every time (see NOTIFICATIONS.md).

## Gaps

None found that needs a change. The stale exit has no stopSelf of its own: it relies on the tearDown that made the start stale, which stops the service (its late steps run unless a newer start moved the generation, and then that newer start owns the service).
