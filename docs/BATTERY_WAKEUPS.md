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
| 4 | origin idle sweep | 10 s | `ProxyServer.kt:147 (idleSweep)` | the proxy runs | yes: pooled origin sockets past their TTL must close even if the host is never borrowed again | in-process |
| 5 | CA pause recheck | 10 s | `ProxyServer.kt:153 (caWatch)` | the proxy runs, and only does work while `CaTrustState.paused` | yes: the pause has to end by itself once the user installs the CA | in-process |
| 6 | UDP NAT sweeper | 5 s | `YtVpnService.kt:583 (scheduleWithFixedDelay)` | the tun runs | yes: expired UDP flows are closed, sockets released | in-process |
| 7 | link poll (fallback) | 60 s | `YtVpnService.kt:141 (POLL_MS)`, `RebuildGate.kt:22 (NetPollPolicy)` | ONLY when `registerDefaultNetworkCallback` failed | yes as a fallback; normally the `NetworkCallback` is event-driven and this thread never starts | in-process |
| 8 | blind tunnel read timeout | 1 s per open tunnel (`min(1 s, max(100 ms, idle/4))`) | `Tunnel.kt:19 (poll)` | a blind tunnel is open | yes: it is how both-directions-silent for the idle limit is noticed and how a closed socket is seen | in-process |
| 9 | userspace TCP flow polls | 200 ms (first flight, DNS flow), 500 ms (upload pump), 1 s (origin read timeout) | `TcpBridge.kt:366 (poll)`, `TcpBridge.kt:414 (poll)`, `TcpBridge.kt:426 (soTimeout)`, `TcpBridge.kt:465 (poll)` | a flow the browser opened outside the proxy is alive | yes: it is the TCP stack; the periods are the poll of a blocking queue and a socket timeout | in-process |
| 10 | Home screen polls | 5 s (four loops: the evidence poll and the status poll, one pair on Home and one pair on the Status page), 30 s (the "N min ago" line) | `HomeScreen.kt:191 (kotlinx.coroutines.delay)`, `HomeScreen.kt:203 (HomeReads.LIGHT_POLL_MS)`, `HomeScreen.kt:497 (kotlinx.coroutines.delay)`, `HomeScreen.kt:570 (HomeReads.LIGHT_POLL_MS)`, `HomeScreen.kt:576 (kotlinx.coroutines.delay)` | Home or the Status page is started (screen on, app in front) | no, but it only runs while the user is looking at the screen: every loop sits inside `repeatOnLifecycle(STARTED)` | in-process |
| 11 | filter list refresh | 24 h gate, event-triggered | `FilterList.kt:555 (INTERVAL_MS)`, callers `MainActivity.kt:92 (Filters.refresh)`, `YtVpnService.kt:115 (Filters.refresh)`, `PageInjector.kt:50 (Filters.refresh)` | an app open, a service start or a page injection | yes; it is **not** a timer: nothing runs between those events | in-process |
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
  returns `START_STICKY` (`YtVpnService.kt:488 (START_STICKY)`), so when the
  system itself kills the process (low memory, a crash) it restarts the
  service with no intent within seconds, and a null-intent start is accepted
  while the watchdog is armed (`StartGate.kt:40 (stickyStartAllowed)`,
  `StartPolicy.kt:13 (isSystemStart)`). Swiping the app from recents re-arms
  the alarm in 5 s (`YtVpnService.kt:958 (onTaskRemoved)`,
  `Watchdog.kt:255 (TaskRemovedPolicy)`); opening the app starts the filter at
  once (`MainActivity.kt:127 (AutoStart.shouldStart)`, `AutoStart.kt:13 (shouldStart)`);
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

## Measured on the rig (2026-12-16, app 1.1 vc79)

Container `ytf-five-clean` (adb 127.0.0.1:5562) on ytfdroid, the 1.1 release
APK (2,820,326 bytes, sha256 `72956d2f...`; the installed `base.apk` has the
same sha256), user CA installed, screen off (`mWakefulness=Asleep`) for every
window, no browser process, no traffic, no other work on the machine. Three
windows of 20 minutes each, the app process the same one throughout:

| config | app CPU in the window | per hour | watchdog alarms delivered | wakelocks | kills |
|---|---|---|---|---|---|
| filter off | 40 ms | 120 ms/h | **0** | none (`Wake Locks: size=0`, batterystats "(nothing executed)") | 0 |
| filter on, run 1 | 60 ms | 180 ms/h | not pinned (no counter taken at its start) | only the `*alarm*` wakelock AlarmManager takes to deliver the alarm | 0 |
| filter on, run 2 | 80 ms | 240 ms/h | **4** = 12/h | only `*alarm*` | 0 |

So with the filter on and nothing else happening the app **wakes the CPU 12
times an hour, once every 5 minutes**, and costs 40 to 120 ms of CPU an hour
more than with the filter off, about 10 ms per wake. It holds no wakelock. The
alarm it wakes on is the exact one of item 1 (`ELAPSED_WAKEUP`,
`exactAllowReason=policy_permission`, `*walarm*:com.ytfocus.app/.vpn.WatchdogReceiver`).

What the rig cannot give, and this is why no "% battery" appears here:
`dumpsys battery` reports `present: false`, `level: 0`, `voltage: 0` (there is
no battery); batterystats reports "On-battery energy consumer stats
(microcoulombs): Not supported on this device" and "Total cpu time reads: 0";
there is no `/proc/timer_stats`, no `/sys/kernel/debug/wakeup_sources` and no
`/proc/uid_io/stats`, so thread-level wakeups cannot be counted either. The CPU
numbers come from `/proc/<pid>/stat` (utime+stime, USER_HZ 100), so "10 ms per
wake" sits at that 10 ms resolution and should be read as "a few milliseconds".
The effect of the two fixes above cannot be separated from this: with only 1.1
measured and 40 to 80 ms of CPU per 20 minutes, a parked sweep or a skipped
prefs commit is inside the noise.

Evidence on the machine: `/data/battery/{A,B,B2}/` (batterystats, power,
`procstat-before/after`, the `dumpsys alarm` counters at both ends, exit-info,
meminfo, logcat) and `/data/battery/analyze.py`, which prints the table.

## Keeping these refs on their lines

`python3 tools/doc-line-refs.py --check` checks every `File.kt:N (symbol)`
above, and `--fix` renumbers them after a merge moves lines. Two things to
know before trusting a green run:

- The check accepts a ref when the symbol appears within two lines of it, so a
  ref can sit on a comment that happens to contain the same word. After the
  2026-12-16 merge, `--fix` parked five refs in this table on the
  `/* ... delay ... */` comments above the loops instead of on the `delay()`
  calls themselves.
- When a symbol appears more than once, `--fix` keeps the ref on whichever
  occurrence is nearest the old number, which is not always the one the
  sentence is about: `StopAlert.showBrowserMissing` in `docs/RISKS.md` appears
  twice, and the ref had to be moved by hand from 182 to 184.

So after `--fix`, open every ref it changed and confirm the symbol is on that
exact line. Line numbers only: the sentences are not the tool's business.
