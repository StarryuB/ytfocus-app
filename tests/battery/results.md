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
| Watch stall-guard sweep | 1 s | while the proxy runs | one iteration over an empty set |
| origin idle sweep | 10 s | while the proxy runs | an empty pool: nothing to close |
| netpoll thread | 60 s | ONLY when registerDefaultNetworkCallback failed (fallback); normally an event-driven NetworkCallback | sleep(60 s), one link read per minute |
| tun read loop | event | while the service runs | ZERO polls: the blocking FileInputStream read parks the thread until a packet arrives; the 5 ms sleep of TunReader covers only a non-blocking fd (tests) |
| filter-list refresh | 24 h | event-triggered (app/service start), at most once per 24 h, one retry after 1 h offline; NOT a timer | nothing between starts |
| Home screen status poll | 5 s | only while the Home screen is in composition and the filter runs | a stopped-but-not-destroyed Home can tick every 5 s until the process freezes in Doze (a few variable reads; repeatOnLifecycle would end even that) |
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
stall sweep 3600, origin sweep 360, netpoll 60 (fallback only), tun loop 0,
filter refresh 0, Home poll 720 only while Home is shown.

## Conclusion

No timer runs uselessly when idle in a way an event could replace: the one
device waker is the watchdog's 12/h, a deliberate design call (exact alarm
needed to restart the foreground service after a process kill); every
in-process sweep is an O(1) no-op over an empty structure when idle and
freezes in Doze; network change is event-driven by default (the 60 s netpoll
is a fallback); the tun loop blocks instead of polling. No WakeLock anywhere.
No defect, no code change. Options noted, not defects: the three sweeps could
run only while their structure is non-empty, and the Home poll could use
repeatOnLifecycle.
