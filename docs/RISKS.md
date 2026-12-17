# User risk register

The ways YTFocus can hurt a real user, ranked. Read from the code and from docs/KNOWN_LIMITS.md, docs/RESTART_PATHS.md and docs/TIMEOUTS.md. Nothing here was measured on a physical phone.

How to read the numbers:
- Likelihood (L) and impact (I) are 1 to 5 and are ESTIMATES. The app has no telemetry, so no frequency is counted. Each "Frequency" line is a guess from how Android and phone makers behave, not data.
- Score = L x I. Ties are ordered by impact.
- Every `File.kt:N (symbol)` points at the line where the symbol is defined or used. tools/doc_consistency.py checks that the symbol is within 2 lines of N, so a moved line fails the check. Fix the number, not the rule.
- "Fail open" means the browser goes straight to the internet, unfiltered. "Fail closed" means the browser has no network.

| Rank | Risk | L | I | Score | Fails |
|---|---|---|---|---|---|
| 1 | The app's certificate expires | 3 | 4 | 12 | open, after 3 broken loads per host |
| 2 | The phone maker kills the app and nothing restarts it | 4 | 3 | 12 | open, silent |
| 3 | "Block connections without VPN" is on and the app is dead | 2 | 5 | 10 | closed |
| 4 | The browser does not trust the certificate (removed, new browser, silent close) | 3 | 3 | 9 | open, after 3 broken loads per host |
| 5 | Doze delays the restart | 4 | 2 | 8 | open, silent |
| 6 | Another VPN takes over | 3 | 2 | 6 | open, with an alert |
| 7 | The Wi-Fi network sets an HTTP proxy | 3 | 2 | 6 | open, Home says so |
| 8 | No supported browser (Chrome mid-update, removed) | 2 | 3 | 6 | filter off, watchdog disarms |
| 9 | Android refuses to start the foreground service (Android 14, 15) | 2 | 3 | 6 | open, with an alert |
| 10 | IPv6-only network without 464XLAT | 2 | 3 | 6 | closed for YouTube only |
| 11 | Low-heap phone | 2 | 2 | 4 | some connections reset |
| 12 | No exact-alarm permission (Android 12) | 2 | 2 | 4 | slower restart |
| 13 | The filter-list signing key cannot be rotated | 1 | 4 | 4 | list updates stop |
| 14 | Private DNS or an unlisted DoH server hides names | 3 | 1 | 3 | filtering is weaker |

## 1. The app's certificate expires (score 12)

Scenario: the per-install CA is valid for 730 days from the day it is generated (`Certs.kt:53 (CA_VALIDITY_MS)`). After that date the browser rejects every forged YouTube certificate.

Frequency (estimate): certain for any install that lives 2 years; zero for a build that is replaced sooner. Nobody has reached it yet, since 1.0 is not released. The risk grows after the first release anniversary.

What the app does:
- 30 days before the end Home shows a note (`CaHealth.kt:16 (CA_WARN_DAYS)`, threshold `CaHealth.kt:3 (CA_WARN_DAYS)`). Once the date has passed the same note moves to the top tier, because the filter no longer works (`HomeAttention.kt:17 (attnTier)`).
- The next time the CA is loaded after the end date, the old one is thrown away and a new one is generated (`Certs.kt:131 (checkValidity)` makes the parse fail, `Certs.kt:145 (loadOrGenerateCaReport)` replaces it). A long-running process re-reads it too (`Certs.kt:92 (caMaterial)`).
- A replaced CA reopens the setup wizard at the certificate step on the next app open (`Certs.kt:108 (reopenSetup)`).
- Until the user installs the new CA, the browser rejects each handshake. After 3 failures in 5 minutes a host is let through unfiltered for 5 minutes, then 10, 20, 40 and 60 minutes while the failures continue (`MitmFailPolicy.kt:38 (until)`).

How the user recovers: open the app, follow the Certificate screen and install the new certificate (the step is the same as the first install). Pages load unfiltered in the meantime.

Gap: the first 3 page loads per host after the expiry fail with a browser error before the pause starts. If the user never opens the app they only see the paused, unfiltered state.

## 2. The phone maker kills the app and nothing restarts it (score 12)

Scenario: an aggressive battery manager (some phone makers add one on top of Android) kills the process in the background, or the system kills it for memory.

Frequency (estimate): a few times a week on a phone with a strict battery manager and the app not set to Unrestricted; rare on a stock phone. Likely the most common real failure.

What the app does:
- The system's sticky restart brings the service back with a null intent (`YtVpnService.kt:270 (START_STICKY)`).
- If the maker does not restart it, the watchdog alarm does: every 5 minutes while the filter runs (`Watchdog.kt:281 (RUNNING_MS)`, chosen in `Watchdog.kt:286 (plan)`), then 1, 2, 4, 8 and 10 minutes while it stays down (`Watchdog.kt:238 (MAX_MS)`).
- A failed system or boot start is retried after 20 s (`Watchdog.kt:198 (BOOT_RESTART_MS)`).
- A swipe from the recent apps list pulls the alarm forward to 5 s (`Watchdog.kt:255 (TaskRemovedPolicy)`).
- If the service dies from a crash of its own threads, it is restarted after 3 s the first time, then with the watchdog back-off while it keeps crashing, 10 restarts an hour at most in a model of a 10 s crash cycle (`YtVpnService.kt:211 (recoverAfterCrash)`, `RebuildGate.kt:25 (CrashRestart)`) and the "filter stopped" alert is posted (`YtVpnService.kt:970 (notifyStoppedIfUnexpected)`, text `strings.xml:74 (alert_stopped_title)`).

Fail mode: open. While the process is dead the browser goes direct and nothing is filtered. No alert is posted while it is down, because nothing is running to post one (docs/RESTART_PATHS.md, row 3).

How the user recovers: open the app (it re-arms the restart, `MainActivity.kt:115 (rearmDelayMs)`, `Watchdog.kt:234 (rearmDelayMs)`), or wait up to 5 minutes. To make it rare: set the app's battery use to Unrestricted (docs/GUIDE.md, "Battery").

Gap: force-stop from Settings, with Always-on off and the app never opened again, stays off and silent. Android gives the app no callback. Not fixable in the app (docs/RESTART_PATHS.md, row 5).

## 3. "Block connections without VPN" is on and the app is dead (score 10)

Scenario: the user turned on Always-on VPN and "Block connections without VPN" in Android settings, then the app died (rank 2, a crash, an update that failed, a refused start).

Frequency (estimate): low. It needs an opt-in the app only suggests, so maybe a few percent of users. It rides on rank 2, so a user with it on sees a dead app as a dead network.

What the app does:
- The tick stays at 60 s while lockdown is on, even when the service is running (`Watchdog.kt:17 (INTERVAL_MS)`, `Watchdog.kt:286 (plan)`). Down time is therefore usually about a minute, longer in Doze (rank 5).
- After 3 failed ticks a "Network is blocked" alert is posted: tap it to open the VPN settings and turn the block off (`AlwaysOn.kt:55 (LockdownEscape)`, text `strings.xml:224 (alert_lockdown_title)`).
- Home shows the same line when the filter is off and lockdown is on (`AlwaysOn.kt:49 (LockdownNote)`).
- A user start that fails with lockdown on alerts at once, since no retry follows it (`StartGate.kt:63 (lockdownAlert)`).
- The Stop button, with Always-on on, opens the system VPN settings instead of stopping, because the system owns the service (`AlwaysOn.kt:20 (stopAction)`).

Fail mode: closed. The browser has no network until the filter is back or the user turns the block off.

How the user recovers: wait about a minute, open the app and press Start, or tap the alert and turn off "Block connections without VPN".

Gap: the alert and the Home line appear only after 3 failed ticks (about 3 minutes) or when the user stopped it. In between the user sees a browser with no network and no explanation.

## 4. The browser does not trust the certificate (score 9)

Scenario: the user removed the certificate, restored the phone from a backup without it, switched browser, or the browser does not send a certificate alert when it rejects ours.

Frequency (estimate): about one in ten installs meets it once, mostly at first setup (the install step is manual and differs by maker). Repeats are rare.

What the app does:
- Missing certificate: a Home note (`HomeAttention.kt:26 (CaNote.MISSING)`).
- Rejected handshakes pause the host as in rank 1 (`MitmFailPolicy.kt:7 (threshold)`). Only certificate alerts count, so a closed tab or a dropped network does not trip it (docs/KNOWN_LIMITS.md, "Untrusted certificate, silent close").
- A CA that cannot be read at start is retried up to 6 times with a back-off, then given up with one alert (`StartGate.kt:44 (CaFailPolicy)`, `StartGate.kt:45 (MAX_RETRIES)`, `YtVpnService.kt:1041 (notifyCaFailed)`).

How the user recovers: reinstall the certificate from the app's Certificate screen. The pauses end as soon as the app sees it installed.

Gap: a browser that rejects the certificate by dropping the connection with no alert is not counted. For that host the pages keep failing and the filter never pauses. Which alert Chrome and Cromite send has not been checked on a real phone (docs/KNOWN_LIMITS.md).

## 5. Doze delays the restart (score 8)

Scenario: the phone is idle and the screen is off. Android lets an allow-while-idle alarm through about once per 9 minutes per app, so a restart that is due in 5 minutes, or in 60 s under lockdown, can take longer.

Frequency (estimate): every night on a phone that is idle and unplugged. It matters only when the process is dead (rank 2) at the same time.

What the app does: the alarm is `setExactAndAllowWhileIdle` when allowed (`Watchdog.kt:133 (setExactAndAllowWhileIdle)`), else `setAndAllowWhileIdle` (`Watchdog.kt:134 (setAndAllowWhileIdle)`). A start from an inexact alarm can be refused, and then the alert is posted.

How the user recovers: wake the phone and open the app, or wait. The delay itself is the one number nobody has measured (docs/RIG_EXTRA_CHECKS.md, R4). Treat any minute-scale claim as wrong under Doze.

## 6. Another VPN takes over (score 6)

Scenario: the user starts a different VPN app, or revokes the permission in Settings. Android allows one VPN at a time.

Frequency (estimate): common for people who also run a work or privacy VPN, perhaps one in five users, several times a month.

What the app does: `YtVpnService.kt:964 (onRevoke)` disarms the watchdog (the restart must not fight the other VPN), posts the "filter stopped" alert and tears down. The watchdog does not restart it, by design (docs/RESTART_PATHS.md, intro).

Fail mode: open, with an alert. How the user recovers: tap the alert to start again (the other VPN then stops).

## 7. The Wi-Fi network sets an HTTP proxy (score 6)

Scenario: a school, work or hotel network gives the phone a proxy. The browser then sends YouTube to that proxy, not through the filter.

Frequency (estimate): uncommon at home, regular at some workplaces. A few percent of sessions.

What the app does: it detects the proxy and Home says YouTube is not filtered, with the status line reading "on, nothing filtered yet" instead of "on" (`HomeStatusLine.kt:3 (Wi-Fi proxy)`, note `HomeScreen.kt:635 (Attn.PROXY)`).
What the app does: it detects the proxy and Home says YouTube is not filtered, with the status line reading "on, nothing filtered yet" instead of "on" (`HomeStatusLine.kt:3 (Wi-Fi proxy)`, note `HomeScreen.kt:635 (Attn.PROXY)`).

How the user recovers: change to another network, or turn off the proxy in the Wi-Fi settings. The app cannot change it.

## 8. No supported browser (score 6)

Scenario: the user has no supported browser installed, or Chrome is being updated and for a moment looks missing.

Frequency (estimate): mid-update misses happen at every Chrome update and last seconds; a phone without a supported browser is rare.

What the app does:
- Without a supported browser the VPN is not opened, because every app would see a forged certificate (`StartGate.kt:13 (disarmsOnMissingBrowser)`, `Browsers.kt:11 (Browsers)`).
- A watchdog, boot or system start disarms only on the 2nd miss in a row. Misses closer than 5 minutes count once (`StartGate.kt:75 (NoBrowserCount)`). The first miss is retried at least 60 s later.
- A user start disarms at once.

Fail mode: the filter is off and stays off after the disarm. How the user recovers: install or update a supported browser and open the app, then press Start.

- After the disarm, one "filter stopped" alert with the browser-missing text is posted, so the user hears about it even when the app process is gone (`YtVpnService.kt:183 (StopAlert.showBrowserMissing)`, `WatchdogRestart.kt:76 (showBrowserMissing)`). It is cleared when a filter is up again (`YtVpnService.kt:465 (clearBrowserMissing)`). Before this change the only sign was the Home error line, which lives in memory.

Not read: nothing open here.

## 9. Android refuses to start the foreground service (score 6)

Scenario: Android 14 and 15 limit which foreground service types may start from the background. The manifest declares `systemExempted|specialUse` (`AndroidManifest.xml:65 (foregroundServiceType)`).

Frequency (estimate): unknown. The type was never tested on a device (docs/device-checks.md, the Android 14 and 15 check). Treat it as unproven.

What the app does: a refused start posts the "filter stopped" alert at once when the watchdog is armed, and for a system start even when it is not (`StartGate.kt:65 (fgsRefusedAlert)`).

How the user recovers: tap the alert, which starts the filter from the foreground.

## 10. IPv6-only network without 464XLAT (score 6)

Scenario: a network with no IPv4 at all. The filter hides IPv6 addresses of YouTube names on purpose, so YouTube has nowhere to connect (`DnsUtil.kt:34 (AAAA for a YouTube name)`).

Frequency (estimate): rare, some mobile carriers abroad. Most IPv6-only networks have 464XLAT and work.

What the app does: when the tun is built for a network without IPv4, one notification says YouTube may not load and to switch to a network with IPv4 (`YtVpnService.kt:465 (StopAlert.showIpv6Only)`, `WatchdogRestart.kt:80 (showIpv6Only)`). It is cleared when a tun is built for a network with IPv4. Before this change nothing was shown.

How the user recovers: press Stop, or switch network.

## 11. Low-heap phone (score 4)

On a phone whose app heap is under about 175 MiB the rewrite limits drop, and at 128 MiB at most 64 TCP connections run at once, the 65th is reset (docs/KNOWN_LIMITS.md, docs/MEMORY.md). Frequency (estimate): rare on current phones; the default heap steps from 96 MiB to 192 MiB by RAM class. Recovery: close other tabs; no app action.

## 12. No exact-alarm permission (score 4)

On Android 12 and 12L the user can switch "Alarms and reminders" off. The inexact alarm is used (`Watchdog.kt:134 (setAndAllowWhileIdle)`), and an alert is posted when no alarm can be set (`WatchdogRestart.kt:71 (showNoAlarm)`). The receiver re-arms when the permission returns (`Watchdog.kt:264 (ExactAlarmReceiver)`). Frequency (estimate): rare, only users who change the switch. Recovery: turn the permission back on.

## 13. The filter-list signing key cannot be rotated (score 4)

One ECDSA public key is built into the app (`FilterList.kt:392 (PUBLIC_KEY_B64)`). If the private key leaks or is lost, the list can no longer be updated, or a forged list could be signed, until a new app version ships. Frequency (estimate): very low. Impact is high but limited to the filter list: it cannot change the app or open the CA. Recovery: a new release. The list is checked at most every 24 hours, 1 hour after a failed try (`FilterList.kt:586 (INTERVAL_MS)`, `FilterList.kt:588 (OFFLINE_RETRY_MS)`).

## 14. Private DNS or an unlisted DoH server hides names (score 3)

Strict Private DNS sends names to the provider, so the filter does not see them. Home notes it (`HomeAttention.kt:9 (PRIVATE_DNS)`, `HomeScreen.kt:113 (privateDnsNote)`). Only 34 DoH host names and 11 addresses are blocked. Frequency (estimate): Private DNS is a common setting (Android default is "automatic", which is handled); strict mode and an unlisted DoH server are uncommon. Effect: filtering is weaker, nothing breaks. Recovery: set Private DNS to automatic or off.
Strict Private DNS sends names to the provider, so the filter does not see them. Home notes it (`HomeAttention.kt:9 (PRIVATE_DNS)`, `HomeScreen.kt:113 (privateDnsNote)`). Only 34 DoH host names and 11 addresses are blocked. Frequency (estimate): Private DNS is a common setting (Android default is "automatic", which is handled); strict mode and an unlisted DoH server are uncommon. Effect: filtering is weaker, nothing breaks. Recovery: set Private DNS to automatic or off.

## Not covered here

- Content problems (wrong filtering, missed cards): docs/TESTED-LOG.md and docs/SELECTOR-AUDIT.md.
- Data loss on update: the update paths are in docs/RESTART_PATHS.md, rows 6 and 7.
- Every likelihood number above is an estimate to be replaced by the first real-phone results from the device checks (docs/device-checks.md).
