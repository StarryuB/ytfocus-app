# Device checks: services, receivers and permissions

Read from the code. None of this can be measured on the redroid rig or on the JVM, so each item is a check on a real phone. For each: what the code does, what could go wrong, how to check. Record the Android version and the result in TESTED-LOG.md.

## 1. Watchdog restart (WatchdogReceiver, Watchdog.schedule)
- Code: the alarm is exact when `canScheduleExactAlarms()` is true (or SDK < 31), otherwise inexact (`setAndAllowWhileIdle`). The receiver then calls `startForegroundService`.
- Risk: SCHEDULE_EXACT_ALARM is declared for SDK <= 32 only and is on by default on Android 12 and 12L, and the user can turn it off. There is no screen that asks for it. An inexact alarm does not give the exemption that allows starting a foreground service from the background, so on Android 12 and 12L the restart can throw ForegroundServiceStartNotAllowedException. The receiver catches it and shows the "YTFocus filter stopped" alert once per down episode (see section G).
- Check (Android 12 or 12L): turn the filter on, `adb shell am kill com.ytfocus.app` (not force-stop from Settings, which clears the watchdog alarm), wait 2 minutes, expect the VPN key icon and the notification to return. If not, `adb logcat -s YTFocus` shows "watchdog restart failed".
- Check (Android 13 to 15): same test; USE_EXACT_ALARM is granted at install.

## 2. Watchdog keeps retrying a start that cannot work
- Code: a start refused for a missing browser or for missing VPN consent (`establish()` returns null) disarms the watchdog. A start refused for an unreadable CA (ca_failed) or for a refused foreground start does not: the alarm fires again with the back-off below.
- Risk: a notification flicker every minute, and battery. For a temporary error this is wanted.
- Now: missing consent disarms the watchdog; other persistent failures back off 1, 2, 4, 8, then 10 minutes (counter resets on a successful start or when the service is found running).
- Chrome can look missing for a moment while it updates. A start from the watchdog, a boot or update start, or a system start (Always-on or the sticky restart) that finds no usable browser disarms only when this happens twice in a row (counted at least 5 minutes apart, so the disarm comes about 5 minutes after the first miss; the counter is cleared by a successful start); a start from the user disarms at once.
- Check: update Chrome from the store while the filter is on, kill the app during the update: the filter must come back after the update without a manual Start.
- Check: revoke VPN consent (Settings > VPN > forget), kill the app, watch for 5 minutes: the consent notification should appear and the retry should not flash a foreground notification each minute. If it does, decide whether to back off.

## 3. Boot and update (BootReceiver, ReplaceReceiver)
- Code: if the watchdog was armed, both start the service at once (BootReceiver, ReplaceReceiver: startForegroundService with EXTRA_FROM_BOOT). If that start is refused, a 20 s alarm is the fallback; if no alarm can be set either, the "Auto-restart is off" notice (id 4) appears.
- Check: filter on, reboot, unlock, wait 60 s: filter back. Then install a new APK over the old one (adb install -r) and wait 60 s. Repeat with the filter turned off by the Stop button: nothing may start.
- Check: reboot and do NOT unlock the phone for 2 minutes (credential-encrypted storage). BOOT_COMPLETED arrives after unlock; the filter returns after unlock, not before. Expected, but record it.

## 4. Always-on VPN and lockdown
- Code: the system restarts the service with a null intent. onStartCommand treats a null intent as a normal start. `AlwaysOn.record` stores the flags on each start.
- Risk with "Block connections without VPN" and no browser installed: the start is refused (StartGate), so with lockdown on the whole phone has no network. Home shows browser_missing, but the user may not see it.
- Check: turn on Always-on and Block connections; kill the app (expect the system to restart it); uninstall or disable Cromite and Chrome and start again (expect no network and a clear message). Check the same with the CA key unreadable: ca_failed.
- With lockdown on, a start that fails (unreadable CA, no browser, `establish()` refused) shows the lockdown alert (tap opens the VPN settings, where "Block connections without VPN" can be turned off). A watchdog start that is still going to retry leaves the alert to the watchdog, which shows it after 3 failures in a row. A start that disarmed the watchdog shows it at once.
- Check: with lockdown on, press Start with no browser installed: the lockdown alert appears; tap it: the VPN settings open.

## 5. Revoke (onRevoke)
- Code: disarms the watchdog, warns once, tears down.
- Check: start another VPN app while the filter is on. Expected: the "filter stopped" alert, VPN icon from the other app, no restart loop. Then start YTFocus from Home: it must work with DNS alive.

## 6. Notifications on Android 13+ (POST_NOTIFICATIONS)
- Code: MainActivity and SetupScreen ask for the permission. The foreground service still runs when it is denied. `notifyStoppedIfUnexpected` and `notifyConsentMissing` use `nm.notify`, which does nothing when notifications are off.
- Risk: with notifications denied (or the channel switched off) the user gets no "filter stopped" or "consent missing" alert, and no Stop button. Silent off.
- Check: deny notifications, then kill the VPN by revoking consent from another VPN app. Expect no alert. If so, Home must show the state on next open (it does through isRunning). Home now shows one line (home_notifications_off) while the filter runs with notifications off. Check it appears after switching notifications off in system settings and returning to the app.

## 7. Foreground service type
- Code: Android 14+ starts as systemExempted and falls back to specialUse. Both are declared with their permissions and the specialUse property. Before this branch the fallback `startForeground` was not guarded: if both were refused the service crashed. Now `startForegroundCompat` returns false and onStartCommand shows vpn_failed and stops.
- Check (Android 14 and 15): start the filter, then `adb shell dumpsys activity services com.ytfocus.app` and read the foregroundServiceType of YtVpnService. Run 6 h or more (Android 15 timeouts apply to some types; systemExempted and specialUse should have none) and check the filter is still on.

## 8. Cold start by the system (START_STICKY)
- Code: onCreate does `runBlocking { FilterConfig.update(Settings.configFlow(...).first()) }` on the main thread before the first start.
- Risk: a slow DataStore read on a busy phone can block the main thread of the service (ANR is 20 s for foreground services starting). Not measured.
- Check: `adb shell am kill`, start, watch `adb logcat` for "ANR in com.ytfocus.app".

# Fault-paths: manual checks on a real phone

Five behaviours changed in the fault-path work. `ADB="adb -s SERIAL"` below; the rig script is `/tmp/ytf-fault-rig.sh SCENARIO` (env ADB, BR = browser package, VID, WAIT). Where a scenario exists, run it first, then do the manual part. Record Android version, phone model, browser and result in TESTED-LOG.md. Logs: `$ADB logcat -d | grep -i ytfocus`.

Start of every check: filter ON (Home says running), CA installed (Home certificate row shows a tick), Cromite or Chrome as the browser, Wi-Fi on, screen on.

## A. CA removed or not trusted (rig: `ca-removed`)
Change: 3 rejected TLS handshakes in 5 minutes pause the filter for that host for 5 minutes (MitmFailPolicy). Home shows home_cert_paused. Other TLS errors (a dropped connection) do not count.
Steps:
1. Settings > Security > More security settings > Encryption & credentials > User credentials > YTFocus CA > remove.
2. In the browser open https://m.youtube.com/ and reload 4 times, 10 s apart.
3. `ADB=... WAIT=60 /tmp/ytf-fault-rig.sh ca-removed`.
Pass:
- Within about 1 minute of the third failed load, the page loads (unfiltered), not an error page. The log has "rejected repeatedly".
- Home (reopen the app): certificate row shows "!" and a note ("Certificate missing..." because the CA is gone from the store; after step 4 the paused note).
- 5 minutes after the pause: a reload fails again and the pause restarts after 3 more failures (not before).
Fail: ERR_CERT_AUTHORITY_INVALID page stays after 3 reloads plus 1 minute; no Home note; the whole phone loses network.
4. Reinstall the CA from the app (Certificate screen). Pass: within 5 minutes the page is filtered again with no VPN restart (the pause ends by time, CaTrustState no longer needs a handshake). Check `$ADB logcat -d | grep "TTFB mitm"` gives a new line.

## B. VPN drops (rig: `vpn-drop`)
Change: onRevoke disarms the watchdog, shows "filter stopped" once, tears down so a later Start works with DNS alive.
Steps:
1. Install a second VPN app (any) and start it, so YTFocus is revoked. Or `$ADB shell appops set com.ytfocus.app ACTIVATE_VPN deny` (this is what the rig does).
2. Wait 10 s. Open Home.
Pass:
- A notification "filter stopped" appears (needs POST_NOTIFICATIONS on; with it off see device check 6 above, Home shows the one-line notification note).
- Home says stopped, not running. The browser loads pages (unfiltered, through the other VPN or directly).
- No restart loop: `$ADB logcat -d | grep -c "watchdog: service not running"` stays 0 over 3 minutes (watchdog disarmed).
- Turn the other VPN off, press Start in YTFocus: filter running, a YouTube page is filtered (`TTFB mitm`), and a non-YouTube site resolves (DNS alive).
Fail: Home says running while the VPN key icon is gone; notification repeats; Start gives a page that never loads.

## C. Doze (rig: `doze`)
Change: watchdog back-off (1, 2, 4, 8, 10 min) and the alarm path after a kill.
Steps:
1. `$ADB shell dumpsys battery unplug; $ADB shell dumpsys deviceidle force-idle`, screen off, wait 15 minutes (the rig waits 90 s only).
2. `$ADB shell dumpsys deviceidle unforce; $ADB shell dumpsys battery reset`. Wake the screen.
3. In Doze, kill the app: `$ADB shell am kill com.ytfocus.app` (not force-stop), wait 12 minutes.
Pass:
- After step 2: service still running (`dumpsys activity services com.ytfocus.app | grep YtVpnService`), page loads and is filtered.
- After step 3: service is running again within 10 minutes of the kill (the back-off cap). If the watchdog restart is refused you see "watchdog restart failed" in the log; that is a FAIL on Android 12 or 12L (see check 1 above).
- No notification flicker more often than the back-off allows: count "watchdog: service not running" lines: at most 1, 2, 4, 8, 10 minute gaps.
Fail: filter stays off for more than 10 minutes after the kill; Home says running while not.

## D. Network change (rig: `net-change`)
Change: pooled TLS connections are dropped on a network change; idle direct flows end after 300 s; the bridge answers a stalled client with RST.
Default-network callback: if the system refuses `registerDefaultNetworkCallback`, the service logs the error and a thread reads the link of the active network every 60 s; it runs the same check as the callback (IPv4 gained or lost: debounce, at most one rebuild a minute, tear down and restart through the watchdog). The thread ends when the run ends. Not verified on a device: no way to make the system refuse the callback on a real phone.
Steps (video playing in the browser first, `VID=jNQXAC9IVRw`):
1. Wi-Fi off for 5 s, on. Wait 12 s.
2. Mobile data off for 4 s, on (with Wi-Fi off). Wait 10 s.
3. Walk from Wi-Fi to mobile data with the video playing (or switch Wi-Fi off while playing).
Pass:
- `net-change` prints PASS for service alive and both page loads.
- The video stalls at most about 15 s and resumes without reloading the page (buffer permitting), or reloads when you tap it. The log shows the flows re-established; no "tunnel cap reached".
- 6 minutes after leaving the browser idle: no growth in the number of open sockets: `$ADB shell cat /proc/$(adb shell pidof com.ytfocus.app)/net/tcp | wc -l` is within 20 of the value at the start.
Fail: pages hang for more than 30 s after the toggle; service dies; socket count keeps growing.

## E. IPv6 (rig: `ipv6`)
Change: AAAA answers for YouTube names are NODATA, so the browser uses IPv4 and the filter sees the traffic. The tun and the bridge carry IPv4 only.
Needs a network that gives the phone a global IPv6 address (check: `$ADB shell ip -6 addr show scope global` prints at least one inet6). The rig prints SKIP otherwise.
Steps:
1. `ADB=... VID=jNQXAC9IVRw WAIT=40 /tmp/ytf-fault-rig.sh ipv6`.
2. In the browser open https://ipv6-test.com/ or any IPv6 site (not YouTube), then YouTube.
Pass:
- Rig: video bytes through the tunnel above 1.5 MB, IPv6 rx delta below 500 KB, "TTFB mitm" in the log (page filtered).
- Manual: the non-YouTube IPv6 site loads (we did not break IPv6 in general; IPv6 is handled by the tun routes, not by a bypass) and YouTube still loads, filtered.
- `$ADB shell nslookup -type=AAAA www.youtube.com` through the VPN DNS (`$ADB shell "dig AAAA www.youtube.com @8.8.8.8"` is not it, that goes outside) returns no AAAA while the filter runs; after Stop it returns AAAA.
Fail: IPv6 rx delta above 5 MB during the video (the filter is bypassed); YouTube shows unfiltered cards; YouTube does not load at all.

## F. Lifecycle: fast Stop then Start, revoke while starting (no rig script yet, manual)
Changes: Stop uses stopSelf(startId), so a Start that arrives right after is not killed by the earlier stop; a thread that crashes in an old run (RunEpoch) cannot tear down the new run; a proxy stopped before it bound releases its loopback socket; a proxy thread still alive after tearDown is not reused.
Start of the service: `Filters.init`, `Filters.refresh` and the read of the saved settings in `onCreate` each run inside their own guard. If one throws (damaged settings file, list cache), the error goes to the log, the bundled list or the default settings apply and the service still reaches `startForeground`. The settings read still blocks the main thread until it returns (not changed).
Steps (all with the filter on and Chrome or Cromite open on YouTube):
1. Press Stop in the notification and Start in the app within 1 s, 5 times. Pass: the filter ends up running (Home shows running, `$ADB shell dumpsys connectivity | grep -c VPN` shows our VPN), YouTube loads filtered, no "stopped" alert notification. Fail: filter off after the last Start, or the alert shows.
2. Toggle Start/Stop 20 times as fast as the buttons allow. The proxy binds a port the OS picks, so it changes on every start: take `$ADB shell ss -ltn | grep "127.0.0.1:"` before a Start and after the Stop. After the last Stop the app's line is gone; after the last Start there is exactly one new one.
3. Start, then within 1 s open Settings > VPN and remove the VPN (onRevoke) or start another VPN app. Pass: Home shows stopped, one alert, and Start works again with DNS (a page loads). Fail: Home shows running while nothing is routed, or Start gives a blackhole.
4. `kill -9` the app process while running (`$ADB shell am force-stop` clears the watchdog alarm: use `run-as`/`kill` instead). Pass: the watchdog restarts the filter within 5 min (within 1 min with lockdown on) and YouTube loads filtered; no second copy of the alert.
Logcat to keep: `tearDown`, `onRevoke`, "died unexpectedly", "proxy stopped before it bound".

## G. Doze, exact alarms and the watchdog (manual; rig `doze` covers the Doze part of C)
Findings from reading Watchdog.kt, StartGate.kt and the manifest:
- Manifest: USE_EXACT_ALARM (Android 13+, granted at install, the user cannot revoke it; Google Play restricts it to alarm and calendar apps, YTFocus is sideloaded) and SCHEDULE_EXACT_ALARM with maxSdkVersion 32 (Android 12 and 12L, on by default, the user can turn it off). minSdk 30: on Android 11 no permission is needed.
- Watchdog.schedule uses setExactAndAllowWhileIdle when allowed, else setAndAllowWhileIdle. Both are rate limited in Doze: about one alarm per 9 minutes per app, so the 60 s interval is not kept while the phone is idle. This is the system limit, not a bug. The VPN foreground service keeps the process alive, so the watchdog only matters after a process kill.
- Fixed: if the system refused the exact alarm (permission turned off between canScheduleExactAlarms and the call, SecurityException) the old code only logged and NO alarm was set, so the watchdog was dead until the next manual Start. scheduleAlarm now falls back to the inexact alarm (AlarmKind).
- Known limit, not fixed: an INEXACT alarm does not have the exact-alarm exemption that lets a receiver start a foreground service from the background (Android 12+). On Android 12/12L with the permission turned off, the watchdog fires but `startForegroundService` can be refused (log "watchdog restart failed"); the filter then stays off with no visible sign (fail-open). Follow-up done: when the restart is refused the receiver shows the "YTFocus filter stopped" alert (StopAlert, same channel and id as the service's alert, once, no repeat sound); the alert is shown once per down episode (a swiped alert does not come back at every retry; the flag is cleared by resetDown and arm), and a successful start removes it only when the watchdog posted it (the service's own "stopped unexpectedly" alert stays until swiped).
- Exact-alarm permission turned back on: Android 12 and 12L clear the app's alarms when the user turns the permission off, and tell the app when it is turned on again. `ExactAlarmReceiver` listens for `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` and `SCHEDULE_EXACT_ALARM_PERMISSION_GRANTED`; if the watchdog is armed and the service is not running it schedules the 20 s restart (same path as after a reboot or an update). Before this the filter stayed off until the user opened the app.
- The watchdog tick that finds the service running resets the down counter. It writes the preferences (a synchronous commit) only when the stored value is not already 0; the alarm stays exact and fires every 5 min while the filter runs (60 s when it is down or with lockdown on).
- Check (Android 12 or 12L): filter on, turn Alarms and reminders off for YTFocus (the system stops the app), turn it on again, wait 60 s: the filter is back without opening the app. Not done.
Steps (Android 12 or 12L phone, otherwise skip step 2):
1. Filter on. `$ADB shell dumpsys alarm | grep -A3 ytfocus`: one ELAPSED_REALTIME_WAKEUP alarm for WatchdogReceiver, type exact ("EXACT" or `exactAllowWhileIdle`). Pass.
2. Settings > Apps > Special access > Alarms and reminders: turn YTFocus off. Stop and Start the filter. Same grep: the alarm is still there but inexact. Logcat has "watchdog alarm is INEXACT". Fail: no alarm at all.
3. If the restart is refused (step 2 on Android 12/12L), the notification "YTFocus filter stopped" appears, and goes away when the filter is started again. On Android 13+ no refusal is expected: record "no alert" as the pass.
4. `$ADB shell dumpsys deviceidle force-idle`, `kill -9` the app, wait. Pass: the filter comes back within about 10 minutes (system limit) on Android 13+; on 12 with the permission off, record whether the restart was refused. `$ADB shell dumpsys deviceidle unforce` afterwards.

## H. Reboot and app update (BootReceiver, ReplaceReceiver, consent, Always-on VPN)
What the code does (read, not run):
- The filter is "on" for the watchdog when `Watchdog.isArmed` (set by a successful start, cleared by Stop, revoke, missing browser or missing consent). That flag is in SharedPreferences and survives reboot and update. The alarm does not (reboot and update clear it).
- Reboot: BOOT_COMPLETED (after the first unlock, not LOCKED_BOOT_COMPLETED) schedules one alarm 20 s later if armed. The alarm runs WatchdogReceiver, which starts the service and re-arms itself with back-off. Update: MY_PACKAGE_REPLACED does the same. Both now go through bootRestartDelayMs(armed) and reset the down counter (a back-off counted before the reboot used to slow the first retry).
- VPN consent: it survives reboot and update. The service calls VpnService.prepare(); if it is not null the consent is gone: alert "consent missing" and the watchdog is disarmed (nobody but the user can fix it).
- Always-on VPN: if the user turned it on for YTFocus, the system starts the service itself at boot and after an update (intent action android.net.VpnService, no watchdog needed); onStartCommand treats it as a normal start and arms the watchdog. Both can fire within seconds: the second start finds vpnInterface set and returns START_STICKY, no second tunnel. With Lockdown on, the system blocks traffic while the service is down, so a refused restart is visible to the user as "no internet", not as an unfiltered browser.
- Without Always-on, a user who pressed Stop gets no restart after reboot (armed is false).
Steps (ADB, filter on first; Always-on is set in Settings > Network > VPN > YTFocus gear):
1. Always-on OFF. Start the filter. `$ADB reboot`, unlock the phone once. Within 60 s: `$ADB shell dumpsys connectivity | grep -ci "ytfocus"` is above 0, Home shows running, YouTube loads filtered. Fail: filter off after 2 minutes.
2. Same with Stop pressed before the reboot. Pass: after reboot the filter stays OFF and there is no alert.
3. `$ADB install -r app-debug.apk` with the filter on (same signature). Pass: filter running again within 60 s, no consent screen.
4. Always-on ON, filter on, reboot. Pass: the filter is running at once after unlock (before the 20 s watchdog), and `$ADB shell dumpsys alarm | grep -c ytfocus` shows our alarm armed.
5. Revoke consent (Settings > VPN > remove YTFocus, or start another VPN app) and reboot. Pass: alert "consent missing" and no retry loop (`$ADB logcat -d | grep -c "watchdog: service not running"` stays at 1 or 0 after 3 minutes).
Record per step: pass/fail and the seconds from unlock to "vpn established, tun loop started" in logcat.

## I. Network change, airplane mode, another VPN (rig: `net-change`, plus manual)
What the code does (read, not run):
- YtVpnService registers a default-network callback: onLost and onAvailable both drop the pooled origin sockets (OriginPool.clear) and reset the DNS server preference.
- Gap fixed: a socket that was in use during the change used to go back into the pool afterwards (the idle probe cannot see a black-holed connection) and was reused for up to 30 s. OriginPool now counts changes (generation); a socket whose connect began before a change is closed on giveBack. Also covers a warm-up connect that finishes after the change.
- In-flight flows are not killed by the service: the browser notices the change itself and closes its side, and the flow worker then closes the origin socket. A flow whose browser side stays open but whose origin socket is dead ends at the origin read timeout (30 s) or the idle limit (5 min YouTube, 30 min other).
- Airplane mode: onLost, the tun stays up, DNS and connects fail fast, onAvailable on return drops the pool again. The filter stays "running" (no alert): it was not stopped.
- Another VPN takes over: onRevoke, tearDown, alert, watchdog disarmed (the user chose the other VPN). Not retried.
Steps (filter on, YouTube video playing in Chrome or Cromite):
1. Wi-Fi off (phone falls to 4G). Pass: the video continues or recovers within 15 s and the page stays filtered. `$ADB logcat -d | grep -c "TTFB connect"` increases (new origin connections). Fail: stuck over 60 s.
2. Wi-Fi on again, same check.
3. Airplane mode on for 20 s, off. Pass: Home still says running, YouTube loads within 20 s of coming back, filtered.
4. Start another VPN app. Pass: the "filter stopped" alert, Home shows stopped, no restart loop. Stop that VPN, press Start: the filter runs.
5. Send 10 requests (scroll a feed) during a Wi-Fi switch. Pass: no request fails twice in a row after the switch.

## J. The certificate cannot be read (CaFailPolicy, rig: none, manual)
Decision (Main, 21:46): a CA that cannot be loaded is retried by the watchdog at most 6 times (back-off 1, 2, 4, 8, 10, 10 min), then the watchdog is disarmed and ONE alert is shown with the existing text ca_failed ("The certificate could not be read. The filter did not start."). Home keeps showing the same text. The counter is `cafail` in the watchdog prefs; a successful start (Watchdog.arm) resets it and the next alert may show again. A start the user presses by hand also counts: the 7th failure in a row, however it was started, disarms.
Setup: filter was started once (watchdog armed). Make the key file unreadable (an IOException, which keeps the files instead of regenerating them): `$ADB shell run-as com.ytfocus.app chmod 000 files/ca/key.der`. Restore with `chmod 600 files/ca/key.der`.
Steps:
1. Kill the app: `$ADB shell am force-stop` clears the alarm, so use `$ADB shell run-as com.ytfocus.app kill -9 <pid>` (pid from `pidof com.ytfocus.app`). The watchdog restarts the service; it fails to load the CA.
2. Failures 1 to 6: Home shows "The certificate could not be read", no notification, and `$ADB logcat -d | grep "CA could not be loaded"` grows by one line per retry (spacing 1, 2, 4, 8, 10 min: for a faster check, press Start by hand six times: each press counts).
3. Failure 7: the notification "YTFocus filter stopped" with the ca_failed text appears once, `dumpsys alarm | grep -c ytfocus` shows no watchdog alarm, and no further "CA could not be loaded" lines appear on their own.
4. Swipe the notification away and wait 15 min: it does not come back.
5. `chmod 600` the key file, press Start in the app. Pass: the filter runs, the counter is reset (a new failure series starts again at 1), the notification is gone (the watchdog posted it, so a successful start removes it).
Fail: the alert repeats at every retry; the watchdog keeps retrying after the 7th failure; the filter starts with a broken CA; no alert at all after the 7th failure.

## K. Reset filter list and its Undo (Filters.resetKeepingCopy, undoReset; manual, no rig script)
Base for the code facts: bc27861d (SettingsScreen.kt, FilterList.kt, MainActivity.kt). Read from the code, not yet run on a phone. Needs a debuggable build for `run-as`; the cache folder is `files/filters` and the Undo copy is `cache/filters-undo`. Use `ls` on both with `$ADB shell run-as com.ytfocus.app ls files/filters cache/filters-undo`.
Setup for 1 and 2: the phone must hold a saved filter list (`files/filters` has `filters.json` and `filters.sig`). A phone gets one only when the published list has a version above the bundled one and the signature verifies: with the published list at version 3 and the bundled list at 13 the app saves nothing but the check stamp. Without a saved list, run only 3 and 4.
1. Home > Language > Reset filter list. Pass: a row "Filter list was reset" with "Undo" at the top (TalkBack reads it), `files/filters` is gone, `cache/filters-undo` holds the copy. Tap "Undo" within 5 seconds (longer if the system "Time to take action" is set): the row goes, `files/filters` has `filters.json` and `filters.sig` again, focus is on the Reset row, `cache/filters-undo` is gone.
2. Reset again and do not tap Undo. Pass: after 5 seconds the row goes and `cache/filters-undo` is gone; Undo is no longer possible. Rotate the phone in the first 5 seconds: the row stays and still ends after the window.
3. Right after a Reset, before the app checks the list (do not open the browser, do not reopen the app), tap Reset again. Pass: no "Filter list was reset" row appears, and the Undo row of the first Reset (if still shown) goes: the second Reset deletes that copy first and finds nothing to copy. `files/filters` does not exist. If a list check ran in between, the folder holds the check stamp, and then a row does appear: that is not a failure.
4. After a Reset the bundled list is the one in use until the next list check. Reset, then swipe the app away from the recent apps and open it again (do not use `am force-stop`: it turns the filter off). The app checks at once (MainActivity.onCreate, `refresh(force = true)`). Pass: `files/filters` exists again with the check stamp; it also holds `filters.json` and `filters.sig` only when the published list has a version above the bundled one.
Fail: the Reset deletes the list but no Undo is possible although `files/filters` had a list; Undo brings back an older or empty folder; the row stays after the window; Reset with nothing saved shows "Filter list was reset" and an Undo that restores nothing; a download that was already running brings the deleted list back after Reset (ResetGuard).

## Known behaviour: Home notices
- Home shows one line under the button (homeLineNotice). A certificate note (MISSING, PAUSED, EXPIRING) is drawn on the certificate row and does not use that line, so evidence lines (no pages, canary, QUIC, pages filtered) still show under the button, but a CA problem is only visible on the certificate row, not under the button. This is left as is on purpose: the certificate row shows "!" and the note.
- The PAUSED note depends on `CaTrustState.paused`, which reads the clock. HomeScreen keeps a state copy (`pausedNow`) refreshed on resume and every 5 s while the filter runs, so the note appears and disappears within 5 s. Check on a phone: remove the CA, load YouTube 3 times, open Home, expect the note within 5 s without leaving the screen.

---

# Device checks: accessibility (manual, real phone)

Package `com.ytfocus.app`. The JVM tests (A11ySemanticsTest, A11yNightContrastTest, StatusA11yTest, ScreensFs2Test) cover the semantics tree, colours and sizes. They cannot tell what TalkBack actually says, how focus moves, or how the screens look at the phone's own font size. These steps do.
Record each result as PASS/FAIL plus the phone model and Android version. No check below has been run yet.

## 0. Setup (once)
```
adb devices                                  # one device, state "device"
adb shell settings get secure enabled_accessibility_services
adb shell settings put secure enabled_accessibility_services com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService
adb shell settings put secure accessibility_enabled 1
```
(Or Settings > Accessibility > TalkBack.) To turn it off: `adb shell settings put secure enabled_accessibility_services ""` and `accessibility_enabled 0`.
Gestures: swipe right = next item, swipe left = previous, double-tap = activate, two-finger swipe = scroll. Turn on TalkBack's "Display speech output" (developer settings) to read the spoken text on screen, or watch `adb logcat -s TalkBack`.
Open the app: `adb shell am start -n com.ytfocus.app/.MainActivity`.
Screenshots: `adb exec-out screencap -p > shot.png`.

## 1. TalkBack, English then Vietnamese
Switch language in the app (Home > Language). For each screen swipe right through every item from the top and write down what is spoken. Each line is a pass condition.

Home
- The first stop is the title or main button, not a bare symbol.
- "Hide page elements, 29" style rows (29 when every toggle is on): name AND count are spoken, then "button". The symbol "›" is never spoken.
- "Always-on VPN, Off" and "Language, English": the value is spoken.
- The certificate row speaks its note (missing / paused / expiring) when there is one.
- When notices exist, the row "Status" speaks "N notices" (Vietnamese: "N ghi chú"), not just "N".
- Focus order is top to bottom, with no item skipped and none read twice.

Settings (Language)
- Both language rows are buttons. The active one is spoken as "selected" (no "✓" read aloud).
- Back is spoken as the back label, "button", and double-tap goes back.

Topics and topic editor
- List: each topic row speaks name, keyword and channel counts, "button".
- Presets: rows speak name and "selected"/not, not "plus".
- Editor: the caption above each box (Name, Keywords, Channels) is a heading and is read first. The box itself says "edit box" and its content, with no name of its own. Write down what is heard; a box that says nothing is a FAIL.
- The on/off row speaks "switch", "on"/"off". Toggle it by double-tap: the state changes in speech.
- The "+ / −" syntax row speaks its title and button, and the state when expanded.
- Delete is reachable and spoken as a button.

Setup (first-run, uninstall data first: `adb shell pm clear com.ytfocus.app`)
- Each step title is a heading (TalkBack heading navigation: swipe up then right with "Headings" selected in the local context menu).
- The main action button is announced as "button"; after granting the VPN dialog focus returns to the page.
- The certificate steps read in order.

Status (needs a notice: start the VPN with no YouTube page opened, or set Private DNS to strict: `adb shell settings put global private_dns_mode hostname`, `adb shell settings put global private_dns_specifier dns.google`; undo with `private_dns_mode opportunistic`)
- The page title is a heading, Back is a button.
- Each notice is read as one block. When a notice appears while the page is open it is announced by itself (polite live region) without moving focus.

## 2. Font scale 2.0 (and 1.3)
```
adb shell settings put system font_scale 2.0
adb shell settings put system font_scale 1.3
adb shell settings put system font_scale 1.0     # restore
```
For Home, Settings, Topics, topic editor, Setup, Status, Cert, Blocks, Keywords, in both languages:
- No text is cut off with "…" in titles (notes may wrap, never clip).
- No row is under 48dp tall: with Developer options > "Show layout bounds" on, every tappable row is at least about 2 cm tall at 2.0.
- Nothing is hidden behind the status or navigation bar; the main action is reachable by scrolling.
- Also try display size "Largest": `adb shell wm density 480` (restore: `adb shell wm density reset`).

## 3. Contrast, dark theme and bright light
```
adb shell cmd uimode night yes     # dark
adb shell cmd uimode night no      # light
adb shell cmd uimode night auto
```
- In both themes, read the quiet (grey) notes on Home, Topics and Status at arm's length outdoors or at maximum screen brightness: readable without squinting. (Computed ratios are 6.0 to 8.4:1 against the page, so a FAIL here means a rendering or panel problem.)
- Switch OFF state: the outline and the knob are clearly visible against the card in dark and light (computed >= 3:1). The ON state differs from OFF by more than colour (knob position).
- Turn on Settings > Accessibility > Colour correction and "Colour inversion" and confirm nothing relies on colour alone (selected = tick and speech, warnings = text).
- Take one screenshot per screen per theme (`screencap` above) and keep them with the result.

## 4. Other quick checks
- Switch Access or an external keyboard: Tab moves through the same order as TalkBack, the focus ring is visible, Enter activates.
- Rotate to landscape on Home and the topic editor: nothing clipped, the keyboard does not cover the field being typed in.
- Display size and font scale changes while the app is open do not crash it.


## 5. Live regions (announcements without moving focus)
Turn TalkBack on. Each line: do it, then listen for the spoken text. FAIL if TalkBack stays silent.
- Home: tap the main button to start the filter. "Running" is spoken. Stop it: "Stopped" is spoken.
- Home, a note that appears while the page is open: start the filter with Private DNS strict (`adb shell settings put global private_dns_mode hostname`, `adb shell settings put global private_dns_specifier dns.google`). The Private DNS note is spoken when it appears (this checks that a NEW node with a live region is announced, not only a text change). Undo: `private_dns_mode opportunistic`.
- Home, refuse the VPN dialog: "VPN permission denied" style note is spoken.
- Home, certificate row: open the app with the CA installed (no note, nothing spoken on opening). Remove the CA in Settings > Security > More security settings > Encryption & credentials > User credentials, return to the app: the new note is spoken once. Reinstall: the change is spoken once.
- Home, Always-on: turn on "Block connections without VPN" in VPN settings, stop the filter in the app: the lockdown note is spoken.
- Setup (`adb shell pm clear com.ytfocus.app`): finish a step, the text of the next step is spoken (the step body is a live region). The progress bar (3 steps) speaks "Step N of 3" (for example "Step 2 of 3"). Refuse the VPN dialog at step 3: the refusal note is spoken.
- Certificate screen: make the install fail (tap Install on a phone with no screen lock, or cancel the system dialog), the failure note is spoken.
- Topic editor: tap Delete topic once: the topic is deleted at once and "Deleted <name>" is spoken with an "Undo" button. Wait 5 seconds: the button goes away. Tap Undo before that: the topic is back.
- Keywords: paste 2,100 lines: the note "Only the first 2000 lines or 256 KiB are kept, 200 characters each. The rest is cut when saved." is spoken once.


## 6. Vietnamese Telex typing (real keyboard)
Install Gboard (or Unikey for Android) and set Vietnamese (Telex). The unit tests cannot fake an IME composition, so this is the only check of it.
1. Keywords page (Home > Block by keyword): type `tieesng` and do NOT press space. The word is still underlined (composing). Press Back at once. Reopen the page: the line is `tiếng`. FAIL if it is missing, `tie`, or `tieesng`.
2. Same on a topic: Topics > a topic > Keywords box, type `tieesng`, press Back at once, reopen: `tiếng` is there. Repeat in the Name and Channels boxes.
3. Type `tieesng`, wait 1 second without pressing anything, and watch YouTube in Chrome (filter running, keyword page open in the app): the half-typed word must NOT be blocking videos yet (nothing is saved until the word is committed by a space or by leaving).
4. Commit with a space: after about half a second a video titled with `tiếng` is hidden. Autocorrect is off: the keyboard does not capitalise or change `skibidi` or `=game`.
5. Hardware keyboard or a different IME (Samsung keyboard): repeat 1 and 2.
Record: keyboard app and version, Android version, and what the box held after Back.


## 7. Rotation, font size and language change while typing or mid-setup
Each of these recreates the screen. Nothing the user typed or chose may be lost, and the app must stay on the same page.
Rotate with `adb shell settings put system accelerometer_rotation 0` then `adb shell settings put system user_rotation 1` (landscape) and `user_rotation 0` (portrait). Font: `adb shell settings put system font_scale 1.3` then `1.0`. Language: Home > Language, switch en/vi.
- Keywords page: type `abc` (do not leave), rotate: still on Keywords, text `abc` there, cursor in the box.
- Topic editor: change the Name and type in Keywords and Channels, rotate: same page, same text, no jump to the topic list. Tap "Delete topic" once (the topic is deleted at once), rotate within 5 s: "Deleted <name>" and "Undo" are still there (check; gone after 5 s).
- Topic editor syntax row: open it, rotate: still open.
- Setup: at step 1 tap "Not now", rotate: still step 2 (not step 1 again). At step 3 refuse the VPN dialog, rotate: the refusal note is still there.
- Certificate screen after a failed install: rotate, the failure note stays.
- Any page, change font scale 1.0 to 2.0 and back: same page each time, no return to Home.
- Language switch on Settings: the app returns to the right page, texts change language.
- Setup unfinished, press Home, reopen the app: it resumes the wizard on the current step.
Record the page and the text found after each rotation.

## I. TcpBridge: window and ACK order (JVM tests only, not run on a device)
What the code does (read, not run):
- The window we advertise is 65535 (on a heap of 256 MiB or more; heap / 4096 with a floor of 16384 on a smaller heap) minus the client bytes the origin socket has not taken yet. When the origin takes data and the window goes from under 2 x MSS to at least 2 x MSS, the writer thread sends one ACK so the client does not wait for its persist timer.
- Every packet is built and written under one lock (`sendSeg`, `sendAck` and the data segments of `sendData`): the window, the sequence number and the ACK number are read inside it. Before, they were read first and written later, so the handler thread and the writer thread could put an older window or an older ACK number on the wire after a newer one. A client ignores an ACK older than its snd.una together with its window update, so the window could stay shut until the next probe.
- A shut client window resets the flow after `zeroWindowKillMs` (300 s). `sendFinAndRst`, the SYN-ACK and the RSTs for refused or unknown flows still read seq and ack outside the lock: they are sent once per flow, next to `f.dead`, and carry no window update that matters.
Check on a device: upload a large file from the browser to a slow site (or throttle the origin) and watch `adb shell dumpsys connectivity` and the transfer rate: it must keep moving, with no pause of several seconds that ends only after the client's probe. Not done.

Known limits of the UDP rules (decided, not bugs):
- An address that is both a YouTube address and the address of another site (shared front ends) can lose its YouTube entry when the set is full while its other-site entry is alive. UDP 443 to it is then forwarded. A YouTube address renewed by blocked packets goes to the newest end of the set, so a live address is the last to go. A YouTube entry lives at least 24 h whatever the DNS TTL says.
- UDP 443 to a well-known DNS-over-HTTPS address is forwarded when an answer for another site carried that address (only TCP 443 to those addresses is refused). Whether Chrome uses DNS over HTTP/3 here has not been measured.

## J. Always-on or lockdown turned off while the filter runs (not verified, needs a real device)
What the code does (read, not run):
- The app cannot read the Always-on and Block connections settings. The service records both flags (`AlwaysOn.record`) on every `onStartCommand` (a start, a Stop, a refresh) and in `onRevoke`.
- The code comment assumes Android restarts the service whenever the user changes either setting, so the record stays current. That holds when Always-on or lockdown is turned on (Android starts the service with its own intent). It is not known whether it also holds when either is turned off while the service runs.
- If the service is not restarted, the recorded flags stay true while the filter runs. Two effects follow: the healthy watchdog tick stays at 60 s instead of 5 min (the lockdown interval), and the off button on Home opens the VPN settings instead of stopping the filter (`AlwaysOn.stopAction`), until the next start, Stop or revoke refreshes the flags.
Status: not verified, needs a real device. No code change was made.
Check on a device: with the filter running, turn Always-on off (and separately Block connections without VPN) in the system VPN settings. Return to Home without restarting the app. Record whether the off button stops the filter or opens the VPN settings, and run `adb shell dumpsys alarm | grep -i ytfocus` to see whether the next watchdog alarm is about 60 s or about 5 min away. Then press Start once and repeat the observation.

## K. The proxy cannot be reached from another host (manual, on a device)
What the code does (read, not run):
- The proxy binds one socket, on `127.0.0.1` with a port the OS picks. `ProxyBindTest` asserts the address object is a loopback address and not the any-local address, and a control case runs the same assertions on a wildcard bind and requires the opposite answer, so the pair cannot pass by accident.
- A loopback bind is not reachable from another host: the socket is not on the Wi-Fi interface at all, so there is nothing for a host on the same network to connect to.

Check on a device, with the filter running:
1. `adb shell su -c 'ss -ltnp | grep -i ytfocus'` prints one listener, its address `127.0.0.1:<port>`. Nothing on `0.0.0.0` or on `[::]`.
2. From another machine on the same Wi-Fi: `nc -vz <phone-lan-ip> <port>` must be refused, and so must `nc -6 -vz <phone-link-local> <port>`.
3. From the phone itself, as another app's uid: `adb shell su -c 'toybox nc -w 2 127.0.0.1 <port>'` connects, and the request comes back `407` because it carries no token.

Status: the runtime facts are pinned by `ProxyBindTest` in CI. This section covers the one thing a JVM test cannot show: that the phone's own interfaces really carry no listener on that port.
