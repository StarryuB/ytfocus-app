# Watchdog state table

States against events for the restart alarm and the foreground service. Read from the code on one branch (not run, not measured on a device). Symbols in backticks must exist in the sources: tools/watchdog-state-table-test.js checks that. Companion files: RESTART_PATHS.md (who restarts after which loss), REVOKE_PATHS.md (revoke order), DOZE_PATHS.md (alarm kind and Doze limits), START_PATHS.md (start failures).

## States

| Id | State | Armed flag (`Watchdog.isArmed`) | Service | Alarm in the system |
| --- | --- | --- | --- | --- |
| A | Off | false | not running | none (`Watchdog.disarm` cancels it) |
| B | Running | true | `YtVpnService.isRunning` true | one tick: 60 s after a start, then 5 min (`WatchdogInterval.RUNNING_MS`), 60 s under lockdown |
| C | Down, retry pending | true | not running | one alarm: 3 s (`RebuildGate.RESTART_MS`), 5 s (`TaskRemovedPolicy.SOON_MS`), 20 s (`BOOT_RESTART_MS`) or the back-off (`WatchdogBackoff`) |
| E | Lost | true | not running | none: force-stop, exact permission turned off (API 31 and 32), or a boot start whose process died before `startForeground` |

A start in progress is not a separate state. `onStartCommand`, every receiver and the alarm run on the main thread, so a tick or a second start intent is handled after the start returned: by then the tunnel is up and `StartGate.step` says nothing to open.

## Table

Each cell is: next state, then what runs. "n/a" means the event cannot reach that state.

| Event | A Off | B Running | C Down, retry pending | E Lost |
| --- | --- | --- | --- | --- |
| Boot (`BootReceiver`) | A. `bootRestartDelayMs` is null, nothing runs | n/a (a reboot ends the process) | n/a (alarms do not survive a reboot): becomes E first, so see E | C then B. `Watchdog.resetDown`, `BootStart.run` starts the service now; a refused start falls back to the 20 s alarm |
| App update (`ReplaceReceiver`) | A. Nothing runs | n/a (the update ends the process) | see E | Same as boot |
| Process killed (OOM, `kill -9`) | A. Nothing to restart | C. The alarm lives in the system; the sticky restart (`START_STICKY`) or the next tick starts it, 5 min at most | C. The pending alarm fires as before | n/a |
| Force-stop | A | E. The system clears the alarm, the armed flag stays | E | E |
| Doze | A | B. The service stays; the tick comes at the next allowed slot (about 9 min or more) | C. The restart comes at the next allowed slot, 9 to 15 min in the worst case | E |
| Revoke (`onRevoke`) | A. No service, no callback | A. `Watchdog.disarm`, alert id 2, id 5 under lockdown, `tearDown` | A. No `onRevoke` (no tunnel). The next restart finds the consent gone: `StartGate.disarmsWatchdogForConsent`, alert id 3 | A. Same as C once the app is opened |
| User Stop (`ACTION_STOP`) | A. A second Stop ends its own start by id | A. `Watchdog.disarm`, `tearDown`, `stopSelf` | A. Home shows Start, not Stop, so this is Start then Stop | A. Same as C |
| User Start | B. `Watchdog.arm` with `ArmPolicy.userStart` resets the down count | B. A second start intent does nothing | B. Resets the down count, replaces the alarm with the 60 s tick | B. Same as C |
| Alarm tick (`WatchdogReceiver`) | A. Returns at once, the alarm was stray | B. `resetDown`, next tick from `WatchdogInterval.plan` | C then B. `bumpDown`, next alarm from `WatchdogBackoff`, `startForegroundService`; a refused start posts alert id 2 once (`WatchdogRestart.attempt`) | n/a (no alarm) |
| Always-on start (null intent or `android.net.VpnService`) | B. The system starts it; `Watchdog.arm` arms again (the user chose Always-on in system settings) | B. Nothing to open | B. Same as User Start but the down count is kept (`ArmPolicy.userStart` is false) | B. Same |
| Swipe from Recents (`onTaskRemoved`) | A. No service, no callback | B. `TaskRemovedPolicy.rescheduleMs` pulls the tick to 5 s | n/a (no service) | n/a |
| App opened (`rearmDelayMs` in `MainActivity`) | A. null, nothing runs | B. null | C. Replaces the pending alarm with a 20 s one. The down count is kept | C. A 20 s alarm is set; this is the way out of E |
| Exact permission granted (`ExactAlarmReceiver`) | A. null | B. null | C. Same as app opened: the pending alarm becomes 20 s | C. A 20 s alarm is set |
| Network or browser change (`checkRebuild`) | A. Not armed, `RebuildGate` says no | C. `tearDown`, then a 3 s alarm | n/a | n/a |

## Pairs checked

Every one of the 56 cells above has a transition or is marked n/a with its reason. No (state, event) pair is without one and no pair has two transitions that contradict each other. Read from the code, not run.

## Observations (no certain defect)

1. In C, opening the app or granting the exact permission replaces a long back-off alarm (up to 10 min) with a 20 s one. The down count is kept, so the next failed tick goes on with the back-off. Not harmful: the user is looking at the app. Not written down before in DOZE_PATHS.md or RESTART_PATHS.md.
2. DOZE_PATHS.md lists "3 s after a crash, 20 s after boot, 60 s down tick". The 3 s delay is for the first crash only; a repeat uses `CrashRestart` with the back-off (RESTART_PATHS.md row 1 says so). The 5 s task-removed delay and the 20 s app-open delay are not in DOZE_PATHS.md. Proposal for the owner of that file, not changed here.
3. E has four exits (app opened, exact permission granted, boot or update, Always-on) and no time-based one. This is the Android limit recorded in RESTART_PATHS.md row 5 and 7; it stays a known limit.
4. A kill in the window between a boot start and `Watchdog.arm` leaves E (no alarm yet). Recorded in RESTART_PATHS.md row 7 and RIG_EXTRA_CHECKS.md R3. Not fixable from the code with certainty; the rig case decides.

## Not checked

No device run, no gradle, no timing. The Doze delays are from the Android guide, not measured. The sticky restart after a kill is the system's choice and was not observed.
