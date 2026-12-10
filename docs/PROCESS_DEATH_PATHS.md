# Process death: what happens and what the user sees

Read from the code and the docs, not measured on a phone. Restart rules in detail: docs/RESTART_PATHS.md.

| Event | Code | What the user sees | Where it is written |
|---|---|---|---|
| The user presses Stop | `ACTION_STOP`: `Watchdog.disarm`, tear down, `START_NOT_STICKY` | The filter is off and stays off. Nothing restarts it | docs/RESTART_PATHS.md (top) |
| The system kills the process (low memory, OEM cleaner) | Sticky restart with a null intent (`START_STICKY`, a system start). If the OEM does not restart it, the watchdog alarm does | The filter is off until the restart: seconds if the system restarts it, up to 5 minutes (1 minute with "Block connections without VPN" on) if the alarm does. The "YTFocus filter stopped" alert is posted only if a restart then fails | docs/RESTART_PATHS.md row 3, README Battery item |
| The same kill, but the user had pressed Stop | The watchdog is disarmed, so a sticky or alarm start is refused | Nothing: the filter stays off, as the user chose | docs/KNOWN_LIMITS.md (first start), docs/RESTART_PATHS.md |
| Force-stop (Settings or a maker's cleaner) | Android clears the app's alarms and does not restart it. Only Always-on, opening the app, or a reboot brings it back | Nothing, until the app is opened once (it re-arms the watchdog) or a reboot. The filter stays off and silent. The app gets no callback | README "Force-stop", docs/RESTART_PATHS.md row 5 |
| The process is gone and "Block connections without VPN" is on | The system keeps blocking non-VPN traffic | No network until the filter is back or the block is turned off in Settings > Network > VPN > YTFocus. After 3 failed restarts a notification opens VPN settings | README "Block connections without VPN" |
| The process is gone and that setting is off | The tun is owned by the process, so it goes with it (Android rule, medium confidence) | The browser goes out directly, so YouTube loads unfiltered until the restart | This file only (no earlier doc) |
| A maker's autostart or app-launch manager blocks the restart | Same as a kill or a force-stop, depending on the maker | The filter keeps stopping. Allow YTFocus in the maker's autostart or app-launch setting | README Battery item (maker setting), not checked on Honor or Xiaomi |
| Reboot or app update | `BootReceiver`, `ReplaceReceiver`: start, then a fallback alarm after 20 s | The filter starts again if it was on | README Battery item, docs/RESTART_PATHS.md rows 6 and 7 |
