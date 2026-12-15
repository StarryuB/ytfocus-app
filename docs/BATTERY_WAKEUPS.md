# Periodic wake-ups: what the app does when nobody is using it

Battery audit, 2026-12-15 (tree `fe669fd`).
Question: which wakes happen on a timer, which of them are needed for the
feature, and which are work nobody asked for.

Two kinds are counted separately, because they cost very different things:

- **device wake**: an `AlarmManager` wakeup alarm or a `WakeLock`. It brings the
  CPU out of suspend, so it costs battery with the screen off and the phone in a
  pocket.
- **in-process wake**: a timer thread or a socket read timeout. It costs CPU
  only while something else already woke the device (traffic, a screen touch);
  in Doze the whole process freezes and the timer fires late.

## The list

| # | wake | period | where | runs while | needed for the feature | kind |
|---|---|---|---|---|---|---|
| 1 | watchdog restart alarm | 5 min (60 s under lockdown; backoff 1/2/4/8/10 min while down) | `Watchdog.kt:129 (schedule)`, `Watchdog.kt:281 (RUNNING_MS)` | the filter is on (armed) | **yes**: after a process kill nothing else brings the filter back; an inexact alarm may not start the foreground service, so the healthy tick is exact | **device** |
| 2 | watchdog tick body: two episode-flag writes | per tick of #1 | `Watchdog.kt:150 (lockdownFlag)` | the service is running | no: both flags are already false on a healthy tick, so the write is a synchronous file write for nothing | in-process |
| 3 | stall-guard sweep | 1 s, only while a guard exists | `SlowGuards.kt:40 (ensureSweep)`, `SlowGuards.kt:44 (sweepOnce)` | a tunnel, MITM session or TCP flow has a guarded write | yes while a guard exists (a blocked socket write is closed after the stall limit); no when the set is empty | in-process |
| 4 | origin idle sweep | 10 s | `ProxyServer.kt:141 (idleSweep)` | the proxy runs | yes: pooled origin sockets past their TTL must close even if the host is never borrowed again | in-process |
| 5 | CA pause recheck | 10 s | `ProxyServer.kt:147 (caWatch)` | the proxy runs, and only does work while `CaTrustState.paused` | yes: the pause has to end by itself once the user installs the CA | in-process |
| 6 | UDP NAT sweeper | 5 s | `YtVpnService.kt:579 (scheduleWithFixedDelay)` | the tun runs | yes: expired UDP flows are closed, sockets released | in-process |
| 7 | link poll (fallback) | 60 s | `YtVpnService.kt:142 (POLL_MS)`, `RebuildGate.kt:22 (NetPollPolicy)` | ONLY when `registerDefaultNetworkCallback` failed | yes as a fallback; normally the `NetworkCallback` is event-driven and this thread never starts | in-process |
| 8 | blind tunnel read timeout | 1 s per open tunnel (`min(1 s, max(100 ms, idle/4))`) | `Tunnel.kt:19 (poll)` | a blind tunnel is open | yes: it is how both-directions-silent for the idle limit is noticed and how a closed socket is seen | in-process |
| 9 | userspace TCP flow polls | 200 ms (first flight, DNS flow), 500 ms (upload pump), 1 s (origin read timeout) | `TcpBridge.kt:361 (poll)`, `TcpBridge.kt:409 (poll)`, `TcpBridge.kt:421 (soTimeout)`, `TcpBridge.kt:460 (poll)` | a flow the browser opened outside the proxy is alive | yes: it is the TCP stack; the periods are the poll of a blocking queue and a socket timeout | in-process |
| 10 | Home screen polls | 5 s (two loops), 30 s (the "N min ago" line) | `HomeScreen.kt:185 (delay)`, `HomeScreen.kt:197 (LIGHT_POLL_MS)`, `HomeScreen.kt:489 (delay)`, `HomeScreen.kt:561 (LIGHT_POLL_MS)`, `HomeScreen.kt:567 (delay)` | the Home screen is started (screen on, app in front) | no, but it only runs while the user is looking at the screen: every loop sits inside `repeatOnLifecycle(STARTED)` | in-process |
| 11 | filter list refresh | 24 h gate, event-triggered | `FilterList.kt:499 (INTERVAL_MS)`, callers `MainActivity.kt:91 (Filters.refresh)`, `YtVpnService.kt:116 (Filters.refresh)`, `PageInjector.kt:48 (Filters.refresh)` | an app open, a service start or a page injection | yes; it is **not** a timer: nothing runs between those events | in-process |
| 12 | settings follower retry | 250 ms doubling to 30 s | `Settings.kt:135 (delay)` | only after a failed read of the settings flow | yes: it is the recovery path of a read error, not a poll | in-process |
| 13 | `WakeLock` | none | — | never | — | — |

Nothing else in the tree schedules work: `AlarmManager` and the alarm service
appear only in `Watchdog.kt`, and there is no `JobScheduler`, `WorkManager`,
`JobInfo` or work library (`tools/no-background-fetch-test.js` pins both).

## What the list says

- The only thing that costs battery with the screen off is #1: **12 device
  wakes an hour** (60 under lockdown). That is the price of the filter coming
  back by itself after a kill. It is a design call, not a defect, and the
  numbers are in `tests/battery/results.md`.
- Everything else is a thread wake inside the process. #4, #5, #6, #8, #9 are
  work the feature needs. #7 only starts when the network callback cannot be
  registered. #10 runs only while Home is on screen. #11 and #12 are not timers.
- Two items were work nobody asked for, and are fixed:
  - **#2**: the healthy tick set two episode flags to the value they already
    held, and each set was a synchronous `SharedPreferences` commit. 2 commits
    per 5 min tick is **576 file writes a day** (with an fsync each) for nothing.
    The flag setters now write only when the value changes
    (`Watchdog.kt:298 (flagWriteNeeded)`, `Watchdog.kt:299 (flagWrite)`).
  - **#3**: the stall sweep was a fixed 1 s task for the life of the process,
    empty guard set and the time after Stop included: 3,600 thread wakes an
    hour to iterate nothing. It now parks when the set is empty and `add()`
    starts it again; while a guard exists the period is still 1 s, so the stall
    limit is enforced exactly as before.

## Considered and left alone

- The tick also cancels the lockdown notice (`Watchdog.kt:150 (lockdownFlag)`,
  `StopAlert.clearLockdownStuck`) on every healthy tick. That is one binder
  call per 5 min. Removing it means changing a pinned behaviour
  (`LockdownEscapeTest`) for a rounding error of energy; not worth it.
- #6 could sweep every 15 s instead of 5 s (expiry accuracy would drop from
  5 s to 15 s). It is in-process only; left as it is.
- #1 stays at 5 min, and the reason is in the code rather than in taste. The
  window after a process kill is not always those 5 minutes: the service
  returns `START_STICKY` (`YtVpnService.kt:484 (START_STICKY)`), so when the
  system itself kills the process (low memory, a crash) it restarts the
  service with no intent within seconds, and a null-intent start is accepted
  while the watchdog is armed (`StartGate.kt:36 (stickyStartAllowed)`,
  `StartPolicy.kt:12 (isSystemStart)`). Swiping the app from recents re-arms
  the alarm in 5 s (`YtVpnService.kt:953 (onTaskRemoved)`,
  `Watchdog.kt:256 (TaskRemovedPolicy)`); opening the app starts the filter at
  once (`MainActivity.kt:126 (AutoStart.shouldStart)`, `AutoStart.kt:13 (shouldStart)`);
  with always-on VPN the system starts the service itself.

  What the alarm is left for is the case none of those cover: an OEM cleaner
  that kills the app and refuses the sticky restart. There nobody is at the
  phone to open the app, which is the whole point of a filter for a child, so
  5 minutes is the real worst case there and 15 would be three times it. The
  saving would be 8 device wakes an hour out of 12, and the whole alarm is
  already a rounding error next to the per-packet work while browsing. See
  `docs/RESTART_PATHS.md` row 3 and `docs/LOW_MEMORY_KILL.md`.
  Changing it is one constant (`Watchdog.kt:281 (RUNNING_MS)`) plus the doc
  row; not done here because the trade is a product call, not a cleanup.

## What is not measured

Nothing in this document is a measurement. The rig (ytfdroid) is a redroid
container in a VM with no battery, so "% battery used" cannot be measured
there at all; `dumpsys battery` does not move and there is no power profile.
What the rig can measure is alarm wake-ups, wakelock holds, CPU time per uid
and kills (`dumpsys batterystats`). That run did not happen: the machine
belonged to the 1.1 release work the whole night and the measurement was cut,
so every number here comes from reading the source, not from the device.
