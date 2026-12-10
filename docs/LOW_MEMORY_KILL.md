# Process killed while the filter runs

What is lost when the system kills the process (low memory or an OEM cleaner), what the restart rebuilds, and whether traffic is blocked or goes out during the gap. Read from the source, not run on a phone. The restart paths themselves are in RESTART_PATHS.md and PROCESS_DEATH_PATHS.md; this file adds the state side.

## State: kept or lost

| State | Where it lives | After a kill | Effect |
| --- | --- | --- | --- |
| Armed flag, down count, alert flags | `ytf_watchdog` preferences, written with `commit()` | Kept | The restart knows the filter was on. Alerts do not repeat |
| Always-on and lockdown flags | `always_on` preferences | Kept, trusted for 24 h when the service is down | `Watchdog` picks the 60 s tick under lockdown |
| CA key and certificate | `filesDir/ca` | Kept, loaded again in `ensureProxy` | A load failure is the CA fail path: a boot, system or watchdog start retries |
| Filter list in use | memory, from the signed cache on disk | Reloaded in `onCreate` (`Filters.init`) before the proxy exists | The last saved list applies. A download that was running is lost; the 24 h and 1 h gates are on disk |
| Filter settings | DataStore file | Read in `onCreate` with a 2 s limit, then followed live | If the read takes longer than 2 s, the built-in defaults (all toggles on, no keywords or channels) apply until the first value arrives. Not measured |
| YouTube address set (`YtIpSet`) | memory only | Empty | See below: UDP 443 to an address not known is refused, so QUIC cannot slip past. TCP learns from SNI and DNS again |
| Pooled origin sockets, leaf certificate cache | memory | Empty | The first requests are slower. No traffic is exposed |
| Open browser connections | the tun and the sockets | Closed with the process | The browser sees resets and retries |
| `lastRebuildAt`, run epoch, start counters | memory | Reset | The first network rebuild after the restart is not delayed by the one-minute gap |

## The gap, by setting

| Setting | While the process is gone | Length by the code |
| --- | --- | --- |
| "Block connections without VPN" on | No network for non-VPN apps. Nothing leaks | Until the system restart, or the watchdog tick: 60 s under lockdown |
| Setting off | The tun is owned by the process and goes with it (Android rule, medium confidence). The browser goes out directly, unfiltered | Sticky restart: the system's choice, seconds. If the system does not restart it: the watchdog tick, up to 5 minutes (`WatchdogInterval.plan`), plus the Doze slot (DOZE_MAX_WAIT.md) |
| User pressed Stop earlier | Disarmed first, then torn down (`Watchdog.disarm` runs before `tearDown` in the Stop branch), so a kill between the two cannot bring the filter back | Stays off |
| Kill during the very first start, before `arm` | Not armed, so a sticky restart with a null intent is refused (`stickyStartAllowed`) | Off until the user presses Start. Home shows Start, so it is visible |

## After the restart

`YtIpSet` starts empty. `UdpPolicy.classify` refuses UDP 443 to an address that was never seen resolved for another site, so a browser with a cached address cannot reach YouTube over QUIC through the gap. TCP traffic goes through the proxy either way.

## Silent cases

- A kill with no restart (an OEM that blocks the sticky restart, then a Doze delayed alarm): the filter is off for up to about 5 minutes plus a slot, with no alert, because nothing is running to post one. The alert appears only when a restart is refused. Always-on VPN with lockdown closes the gap.
- A slow settings read after a cold start: defaults for a short time. A user with keywords or channel filters could see an unfiltered page in that window. Low probability, not a certain bug, not changed.

## Limits

Not traced on a device. Confidence: high on what is kept and lost, medium on the system restart timing and on tun ownership (Android behaviour), low on the 2 s settings window.
