# Battery and wake-ups model

Model: `battery-model.mjs` (run: `node battery-model.mjs`, exit 0).

Question: what does the background service cost in battery - how many
wake-ups per hour when idle (screen off, no traffic), does any timer hold the
CPU, is there a WakeLock?

## Timer | period | when it runs | stoppable when idle

| timer | period | when it runs | when idle |
|---|---|---|---|
| watchdog alarm (AlarmManager WAKEUP, exact) | 5 min | armed = filter on; 5 min tick healthy, 60 s under lockdown, backoff 1/2/4/8/10 min while the service is down; disarmed by Stop | IS the idle cost: 12 device wakes/h, by design (an inexact alarm may not be allowed to start the foreground service after a process kill) |
| UDP NAT sweeper | 5 s | while the service runs | a no-op pass over an empty table (in-process, freezes in Doze) |
| Watch stall-guard sweep | 1 s, only while a guard exists | while a tunnel, MITM session or TCP flow has a guarded write | no task at all: the sweep parks when the guard set is empty (before 2026-12-15 it was a fixed 1 s task for the life of the process, Stop included) |
| watchdog tick flag writes | per 5 min tick | armed = filter on | no write: the two episode flags are already false, and the setters write only on a change (before 2026-12-15: 2 synchronous commits, 576 a day) |
| origin idle sweep | 10 s | while the proxy runs | an empty pool: nothing to close |
| netpoll thread | 60 s | ONLY when registerDefaultNetworkCallback failed (fallback); normally an event-driven NetworkCallback | sleep(60 s), one link read per minute |
| tun read loop | event | while the service runs | ZERO polls: the blocking FileInputStream read parks the thread until a packet arrives; the 5 ms sleep of TunReader covers only a non-blocking fd (tests) |
| filter-list refresh | 24 h | event-triggered (app/service start), at most once per 24 h, one retry after 1 h offline; NOT a timer | nothing between starts |
| Home screen status poll | 5 s | only while the Home screen is in composition and the filter runs | nothing: the loops sit inside repeatOnLifecycle(STARTED), so they end when the screen leaves the foreground |
| WakeLock | none | NONE anywhere in the app (source grep: no WakeLock, no keepScreenOn) | n/a |

## Device wake-ups per idle hour (filter on, screen off, no traffic)

Only an AlarmManager WAKEUP alarm or a WakeLock can wake the device; the app
has no WakeLock, so the watchdog alarm is the only waker. JVM timer threads
freeze with the process in Doze and cost CPU only while the device is already
awake.

| scenario | device wakes/h |
|---|---|
| healthy, idle | 12 (5 min exact tick) |
| healthy + lockdown ("Block connections without VPN") | 60 (the documented lockdown price) |
| service down | 8 in the first hour (backoff 1/2/4/8/10 min), 6/h steady, never faster than 60 s |
| service down + lockdown | 60 (so the browser gets its network back) |
| filter off (disarmed) | 0 |

In-process thread wake-ups per idle hour (no device wake): UDP sweep 720,
stall sweep 0 when the set is empty, 3600 while a guard exists, origin sweep 360, netpoll 60 (fallback only), tun loop 0,
filter refresh 0, Home poll 720 only while Home is shown.

## Measured (2026-12-16, app 1.1 vc79, container 5562)

Three 20-minute windows, screen off, no browser, no traffic, same app process:
filter off 40 ms CPU (120 ms/h) and **0** alarm deliveries; filter on 60 ms and
80 ms (180 and 240 ms/h) with **4** alarm deliveries in the window = **12/h**,
no wakelock held, no kills. The rig has no battery (`present: false`,
`level: 0`), no energy accounting ("On-battery energy consumer stats: Not
supported on this device") and no per-uid CPU ("Total cpu time reads: 0"), so
the CPU numbers come from `/proc/<pid>/stat` at 10 ms resolution. Details and
the evidence paths: `docs/BATTERY_WAKEUPS.md`.

## Conclusion

No timer runs uselessly when idle in a way an event could replace: the one
device waker is the watchdog's 12/h, a deliberate design call (exact alarm
needed to restart the foreground service after a process kill); every
in-process sweep is an O(1) no-op over an empty structure when idle and
freezes in Doze; network change is event-driven by default (the 60 s netpoll
is a fallback); the tun loop blocks instead of polling. No WakeLock anywhere.

Two pieces of work nobody asked for were found on 2026-12-15 and fixed (lane
battery-wakeups, docs/BATTERY_WAKEUPS.md): the stall sweep ran a fixed 1 s task
for the life of the process even with no guard and after Stop (it parks now),
and the healthy watchdog tick committed two episode flags that were already
false, twice every 5 minutes (576 synchronous file writes a day; the setters
write only on a change now). The Home poll already ends with the screen
(repeatOnLifecycle), so the option noted here earlier no longer applies.
