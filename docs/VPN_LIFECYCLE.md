# VPN lifecycle: consent, health, boot fallback

What keeps the filter up without the user watching it, and what changed in this lane. Read from the source and
the Android documentation, not measured on a device: the numbers under "Measurement" are the ones the harness
`tools/rig-vpn-lifecycle.sh` produces on the emulator, and a cell that says "not measured" is a cell nobody has
run yet. Companion files: WATCHDOG_STATE_TABLE.md (states by events), RESTART_PATHS.md (who restarts after which
loss), DOZE_PATHS.md (alarm kinds), BOOT_UPDATE_PATHS.md (receivers by Android version).

## 1. A consent the system takes back

`VpnService.prepare()` returns an Intent when the app has no VPN consent, and a start that ignores it calls
`establish()` and fails. The consent is an app-op (`ACTIVATE_VPN`), and Android takes it back without telling the
app:

- a reboot resets the app-op for an app that is not the always-on VPN, so the first start after a reboot can
  fail on a phone where the filter worked for weeks;
- the unused-app revocation (API 30+) resets it for an app that has not been used for a few months.

Before this lane the app posted notification 3 and called `Watchdog.disarm`, and that was the end of it: the
armed flag (the only record of "the user left the filter on") went to false, so the next reboot did nothing, the
app opening did nothing, and only a manual Start brought it back. That is the reported case: after a reboot the
filter was off and the app only posted a notification.

Now the two facts are kept apart:

| Flag | Means | Written by |
| --- | --- | --- |
| `armed` (`Watchdog.isArmed`) | an alarm is pending and a start is worth retrying | `Watchdog.arm` / `Watchdog.disarm` |
| `wants_on` (`Watchdog.wantsOn`) | the user left the filter on | `Watchdog.arm` (true) and `Watchdog.disarm` (false unless the consent is what stopped it) |

So a consent that is gone disarms the retry (`Watchdog.disarm(this, keepWantsOn = true)`) and keeps the choice.
Every event that can hand the consent back now finds `wantsOn` true and tries again: a reboot (`BootReceiver`), an
app update (`ReplaceReceiver`), the app opening (`rearmDelayMs` in `MainActivity`), an Always-on start, or the
probe below. `Watchdog.wantsOn` reads `armed` when `wants_on` was never written, so an install that predates this
lane behaves exactly as before.

### The probe

A blocked app-op cannot be fixed by starting the service: no start can succeed without a screen. Starting one
anyway costs a foreground service, a failed start and a notification every tick. So the watchdog reads the app-op
itself, before a start:

- `VpnConsent.mode` reads `AppOpsManager` for `OPSTR_ACTIVATE_VPN` (one binder call, `unsafeCheckOpNoThrow` on
  API 29+);
- `ConsentGate.op` maps it: `MODE_ALLOWED` is granted, `MODE_IGNORED` and `MODE_ERRORED` are a reset, and
  `MODE_DEFAULT` or an unreadable mode is unknown;
- only a reset takes the short path (`ConsentGate.Verdict.WAIT`): the tick schedules the next probe
  (`ConsentGate.PROBE_MS`, 15 minutes, inexact) and starts nothing. Granted and unknown go through the normal
  restart, and the service still asks `VpnService.prepare()` itself, which stays the authoritative check;
- when the probe finds the op granted again it calls `Watchdog.arm` and the normal down path starts the filter,
  so the filter comes back without the user opening the app.

`MODE_DEFAULT` is deliberately not treated as a reset: the default for this op is allow, and a wrong "blocked"
reading would leave the filter off on a phone where it would have worked. A wrong "allowed" reading only costs one
start that fails through the path the app already had.

### What the user sees

Notification 3 (the existing text, info channel, tap opens Home and starts the filter) is posted by the service at
the start that found the consent missing. The probe posts nothing, so an alert the user dismissed stays dismissed.
Under "Block connections without VPN" the phone has no network while the filter is off, and the lockdown notice
(id 5) and `LockdownEscape` still fire, because the retry is disarmed and `armed` is false, exactly as before.

## 2. A run that is up and dead

`isRunning` says the service has a tunnel; the tun descriptor, the proxy thread and the loop behind them are what
make it true. Three failures were invisible:

- the system closes the tun descriptor (the fd is invalid, every packet is black-holed);
- the proxy thread ends without being stopped (rare: `recoverAfterCrash` covers a thread that throws or returns);
- `tunUp` stays false while `isRunning` is true (the loop never reached its read).

The watchdog only sees a dead process (its alarm lives in the system) and a thread's own recovery only fires when
the thread ends, so a run in this state stayed broken until the process died or the user pressed Stop and Start.
`HealthProbe` checks the invariants once a minute from inside the run (`HEALTH_CHECK_MS`): an invalid descriptor,
a dead or stopped proxy thread, or a `tunUp` that stays false past `HealthProbe.MISMATCH_GRACE_MS` (30 s, the
window between `isRunning` and the tun thread flipping its own flag) ends the run through `recoverAfterCrash`, and
the watchdog's 3 s restart takes over. The check never looks at traffic: an idle phone sends no packet for
minutes, and treating that as a fault would restart a healthy filter all day.

The thread is `ytf-health`, one per run, stopped as the first step of `tearDown` so a check that fires during a
teardown cannot ask for another rebuild.

## 3. The boot fallback alarm

`BootReceiver` and `ReplaceReceiver` start the service at once (BOOT_COMPLETED is exempt from the background
start limits). The fallback alarm used to be set only when that start threw, but a start whose process dies
before `startForeground` never throws in our process: the system kills it with
`ForegroundServiceDidNotStartInTimeException` and the app had no alarm, so the filter stayed off until the app was
opened (RESTART_PATHS.md row 7). `BootStart.preArm` now sets the 20 s alarm before the start; a start that works
replaces it with the running tick, and a pre-arm that throws does not stop the start (the filter is still better
on than off, and `Watchdog.schedule` already posts alert id 4 when no alarm can be set).

## 4. Measurement

`tools/rig-vpn-lifecycle.sh` runs the four cases on the emulator or the rig and prints one markdown row per case.
It needs a device with the filter running, `adb`, and (for the kill case) `adb root`.

| Case | Trigger | What is timed | Before this lane (code read, not measured) | After this lane (to measure) |
| --- | --- | --- | --- | --- |
| Network loss and return | `svc wifi disable` + `svc data disable`, then back | last network down to `tun0` up again with the app process alive | flows of the old network hang until an idle limit (5 to 30 min) before the reset plan; the tun itself stays up | not measured |
| Reboot | `adb reboot` | `sys.boot_completed` to `tun0` up | consent reset: notification 3 and the filter stays off until the user presses Start (unbounded) | not measured; the probe cannot help before the boot start runs, so this case is about the boot start itself |
| Process kill | `kill -9` on the app pid | kill to `tun0` up again | sticky restart or the 5 min tick; a run killed before `startForeground` after a boot had no alarm | not measured |
| Doze | `dumpsys deviceidle force-idle`, then kill the process | kill to `tun0` up again while idle | the next allow-while-idle slot (the guide says 9 to 15 min) | not measured; unchanged by design, the probe is inexact and does not spend the exact slot |
| Consent reset (the reported case) | `cmd appops set com.ytfocus.app ACTIVATE_VPN ignore`, then `allow` again | app-op blocked to the filter back up, with no app open and no tap | never: the armed flag is cleared, so nothing retries and the filter stays off until a manual Start | at most `ConsentGate.PROBE_MS` (15 min) plus the start, and the next reboot or app open is immediate |
| Battery | `dumpsys batterystats --reset`, then a 30 min idle soak | the app's uid mAh and wake locks over the soak | not measured | not measured; the probe adds one inexact alarm per 15 min while a consent is blocked, and the health check one wakeup per minute only while the filter runs |

Fill the table from the rig, one run per row, and put the raw numbers in `tests/lifecycle/results.md`.

### Running it

```
sh tools/rig-vpn-lifecycle.sh --scenario consent --label after
sh tools/rig-vpn-lifecycle.sh --scenario reboot --label after
sh tools/rig-vpn-lifecycle.sh --scenario kill --label after
sh tools/rig-vpn-lifecycle.sh --scenario net --label after
sh tools/rig-vpn-lifecycle.sh --scenario doze --label after
sh tools/rig-vpn-lifecycle.sh --scenario battery --label after --minutes 30
```

Each run prints a row `| case | label | seconds | note |` and appends it to `tests/lifecycle/results.md` unless
`--out` names another file. A `before` run needs the previous build installed (`--apk` installs a given apk
first), which is how the "before" column is produced.

## 5. Known limits

- A force-stop with no Always-on VPN and the app never opened stays off and silent: Android gives the app no
  callback (RESTART_PATHS.md row 5). Always-on VPN with "Block connections without VPN" is the only setup that
  closes it, and the app can only detect and link to it, never set it.
- A consent needs a screen. The probe finds a consent that came back, it cannot grant one.
- Doze delays the restart alarm to the next allow-while-idle slot; the numbers are the Android guide's, not
  measured here.
- The health check runs inside the run: a process that is hung as a whole (not just its threads) still needs the
  watchdog, and a hung process cannot run the check either.
