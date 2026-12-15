# Service lifecycle: states by events

Read from the source, not run on a device. `tools/service-lifecycle-test.js` checks the handler facts below against `YtVpnService.kt` and the exit counts against START_MATRIX.md. START_MATRIX.md is the table of every way a start can end; this file is the view across states and events.

## States

| State | Meaning | isRunning | Tun fd | Watchdog |
| --- | --- | --- | --- | --- |
| Idle | no run: the service is stopped or has just failed a start | false | closed | armed or not, as the last Stop, revoke or give-up left it |
| Starting | `onStartCommand` is between `startForeground` and the point where the run is up. Main thread only, so no other main-thread event can land inside it; only a thread teardown can (stale start) | false (set true only when the tun thread is about to start) | may be open | unchanged until `arm` at the end |
| Running | tun loop and proxy up | true | open | armed (a user start arms it) |
| Stopping | a tearDown has spent its gate and its steps are in flight (the recover thread, a rebuild thread, or the main thread) | true until the last step, then false | closed at the `tunfd` step | as set by the caller |

In Running the run also checks its own invariants once a minute (`HealthProbe`): a closed tun descriptor, a dead or stopped proxy thread, or a `tunUp` that stays false past `HealthProbe.MISMATCH_GRACE_MS` ends the run through `recoverAfterCrash`, and the watchdog's 3 s restart takes over. Traffic is not part of the check: an idle phone sends no packet and must not be restarted.

Lockdown (Always-on with "block connections without VPN") is not a state. It changes what the events post: a failed start or a revoke shows the lockdown notice (id 5), and the watchdog back-off is longer.

## Events by state

Notification ids: 1 running (startForeground), 2 stopped alert, 3 VPN permission reset, 5 lockdown stuck, 6 browser missing.

| Event | Idle | Starting | Running | Stopping |
| --- | --- | --- | --- | --- |
| Start (user, watchdog, boot, Always-on, sticky) | gate: watchdog and sticky starts are ignored while disarmed (ids and stopSelf by start id); else new run: `startGen` up, id 1, `isRunning` true, `Watchdog.arm` | cannot happen on main (serial). A thread tearDown that ran meanwhile makes the start stale: `abortStaleStart` sets `isRunning` false, then the retry policy | nothing to open, START_STICKY, `stopRequested` false | swallowed while the tun fd is open (documented tradeoff); after the fd step a new run opens and the old tearDown's late steps are skipped by `startGen` |
| Stop | `tearDown` gate closed, so only `stopForeground` and `stopSelf(startId)` | same as Running, from a thread tearDown it is a no-op for the spent gate | `stopRequested`, `Watchdog.disarm`, `tearDown(startId)`, `stopSelf(startId)`; id 1 removed, no alert | gate closed: `stopForeground` and `stopSelf(startId)` only |
| Revoke | `Watchdog.disarm`, stopped alert (id 2) when `StopPolicy` says so, id 5 when lockdown; `tearDown` is a no-op | same, and the start is made stale by the tearDown | the same, then `tearDown`: `isRunning` false | disarm and alert; `tearDown` is a no-op |
| Network change | ignored | ignored (`tunRunning` false) | armed and IPv4 differs: after the debounce `Watchdog.schedule(RESTART_MS)`, `tearDown(onlyRun)`; no alert; `lastRebuildAt` set | ignored (epoch moved) |
| Browser gone or added | ignored | ignored | same path as Network change | ignored |
| Crash (tun or proxy thread) | ignored (`recoverAfterCrash` needs the tunnel up) | ignored | recover thread: `CrashRestart` alarm only when armed, stopped alert (id 2), `tearDown(onlyRun)`; the armed watchdog restarts, a disarmed one does not; a Stop that raced the alarm disarms again | ignored (epoch moved or gate spent) |
| System destroy | `tearDown` no-op | stale start | `CrashRestart` alarm when armed and not stopped, stopped alert, `tearDown`; no disarm | `tearDown` no-op |
| Task removed | no effect | no effect | alarm pulled forward when armed and not stopping; no tearDown | no effect |

## Who writes what

| Effect | Writers |
| --- | --- |
| `isRunning` true | the start path, once |
| `isRunning` false | `abortStaleStart` (main thread), the last `tearDown` step (any thread, guarded by the shared `startGen`) |
| id 1 | `startForeground` and the language refresh |
| ids 2, 3 | `notifyStoppedIfUnexpected`, `notifyConsentMissing` (start path); cleared by a successful start |
| alarm | `Watchdog.arm` (start), `Watchdog.schedule` (failed start, crash, rebuild, task removed, destroy), `Watchdog.disarm` (Stop, revoke, consent missing, give-up) |

## Cross-check with START_MATRIX.md

START_MATRIX.md counts 3 exits with START_STICKY and 11 with START_NOT_STICKY in `onStartCommand`; the test compares those counts with the source. The Stop and gate-refused rows above are the first rows of that table; the Starting column is its failure rows.
