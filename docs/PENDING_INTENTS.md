# PendingIntents and alarms: collisions

Every PendingIntent and alarm call in the app, and whether two of them can replace or cancel each other. Read from the source, not run on a phone. The platform rule used: a PendingIntent is the same one when the kind (activity, service, broadcast), the request code and the Intent match under `filterEquals` (component, action, data, type, package, categories). Extras do not count. With `FLAG_UPDATE_CURRENT` a second call with the same identity replaces the extras of the first; with `FLAG_CANCEL_CURRENT` it would cancel it. The app uses only `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`.

## The PendingIntents

| Where | Kind | Request code | Intent | Used for |
| --- | --- | --- | --- | --- |
| `Watchdog.pi` | broadcast | 77 | `WatchdogReceiver`, no action | the only alarm: tick, crash restart, rebuild restart, boot fallback, task removed, exact permission change |
| `buildRunningNotification`, Stop button | service | 1 | `YtVpnService`, action `com.ytfocus.app.STOP` | Stop |
| `buildRunningNotification`, delete intent | service | 3 | `YtVpnService`, action `com.ytfocus.app.REFRESH_NOTIF` | post the running notice again after a swipe |
| `NotifTargets.pending`, Home or any other screen | activity | 0 | `MainActivity`, extra screen | content intent of the running notice and of the alerts |
| `NotifTargets.pending`, Certificate | activity | 5 | `MainActivity` | CA replaced alert |
| `NotifTargets.pending`, Status | activity | 6 | `MainActivity` | status screen |
| `NotifTargets.pending`, start | activity | 7 | `MainActivity`, extras screen and start action | alerts that offer Start |
| `WatchdogRestart.post` with a target | activity | the alert id (5 for lockdown) | the system VPN settings action | the lockdown alert |

## Collisions

- The service intents differ by action and request code, and are a different kind from the activities. They cannot collide with each other or with the activities.
- Every activity PendingIntent to `MainActivity` has the same Intent identity (extras do not count), so only the request code separates them. The codes 0, 5, 6 and 7 are distinct, so a Certificate tap cannot take the extras of a Home tap. Home and every other screen share 0 on purpose: `SETUP` is only read on the receiving side, nothing builds a PendingIntent for it.
- The lockdown alert uses the alert id 5 as its request code, the same number as the Certificate code. Its Intent is the VPN settings action with no component, so it is a different PendingIntent. Not a collision.
- No `FLAG_CANCEL_CURRENT`, no `FLAG_NO_CREATE`, no `FLAG_ONE_SHOT` is used.

## The alarm

There is one alarm. Every caller goes through `Watchdog.schedule`, which sets the same PendingIntent, so the latest call replaces the earlier one. That is the design, and it decides these cases:

| Case | Result |
| --- | --- |
| Stop | `Watchdog.disarm` cancels the alarm. That is the intended cancel. Nothing else cancels it |
| Stop while a rebuild or browser change thread is between its check and its `schedule` | The thread sets the alarm after the cancel. `WatchdogReceiver` returns when the watchdog is not armed, so the alarm fires and does nothing. The crash paths check `stopRequested` after `schedule` and disarm again |
| Crash restart (3 s) replaced by a running tick | A tick that was already dispatched when the crash restart was set sees the service running and sets the 5 minute tick. The filter then returns at that tick, up to 5 minutes later. Rare: the tick must be dispatched within the teardown (under a second, an estimate) of a 5 minute cycle. Already listed in RESTART_PATHS.md, not changed |
| Exact permission granted again while a shorter restart is pending (API 31 and 32) | `ExactAlarmReceiver` sets 20 s and replaces it. At most a delay of 20 s |
| Task removed (5 s) while a 5 minute tick is pending | The 5 s alarm replaces the tick, as intended |
| Exact alarm not allowed | `setAndAllowWhileIdle` instead, in the same PendingIntent. DOZE_PATHS.md and DOZE_MAX_WAIT.md give the delays |

## Limits

Not run. The identity rule is Android documentation, not read from this repository: medium confidence. High confidence that the app has the five PendingIntent call sites above and one alarm: `tools/pending-intents-test.js` pins them.
