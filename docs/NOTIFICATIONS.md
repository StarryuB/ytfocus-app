# Notifications

Every notification the app posts, read from the code. Nothing here was measured on a physical phone. `File.kt:N (symbol)` refs are checked by tools/doc_consistency.py.

## The table

| Id | Name | Channel | Importance | Title (EN / VI) | Tap | Cleared when |
|---|---|---|---|---|---|---|
| 1 | Running | `ytfocus_vpn` | low, ongoing, silent on re-post | "YTFocus is filtering YouTube" / "YTFocus đang lọc YouTube" | opens Home; the Stop button stops the filter | the service stops (`YtVpnService.kt:268 (buildRunningNotification) (nm.notify(1, buildRunningNotification(nm)))`) |
| 2 | Filter stopped, or certificate unreadable | `ytfocus_alert2` | high | "YTFocus filter stopped" / "Bộ lọc đã dừng" | starts the filter (stopped), or opens the Certificate page (certificate unreadable) | a filter runs again, or the tap (autoCancel) |
| 3 | VPN permission reset | `ytfocus_info` | default | "Turn YTFocus back on" / "Bật lại YTFocus" | starts the filter | a filter runs again, or the tap |
| 4 | Auto-restart is off | `ytfocus_info` | default | "Auto-restart is off" / "Không tự bật lại" | opens Home | an alarm can be set again, or a Stop |
| 5 | Network is blocked | `ytfocus_alert2` | high | "Network is blocked" / "Mạng bị chặn" | opens the system VPN settings | a running tick, or a Stop |
| 6 | No supported browser | `ytfocus_alert2` | high | "No supported browser" / "Thiếu trình duyệt" | starts the filter, which fails again and lets Home show the browser error with its "Get Chrome" action | a filter runs, a Stop, or the tap |
| 7 | No IPv4 on this network | `ytfocus_info` | default | "No IPv4 on this network" / "Không có IPv4" | opens Home | a start on a network with IPv4, a Stop, or the tap |
| 8 | Certificate replaced | `ytfocus_alert2` | high | "Filter needs the certificate" / "Bộ lọc cần chứng chỉ" | opens the Certificate page | the store scan finds the certificate installed (`Certs.kt:268 (StopAlert.clearCaReplaced)`), or the tap (autoCancel) |

Ids 2 and 4 to 8 posted by the helper use autoCancel and `setOnlyAlertOnce`. The service's own ids 2 and 3 use both too (`YtVpnService.kt:1000 (nm.notify(2, Notification.Builder)`, `YtVpnService.kt:1029 (nm.notify(3, Notification.Builder)`). All text is picked in the app language (L10n). The helper is `WatchdogRestart.kt:88 (post)`.

Bodies:
- 2: "The VPN stopped, so YouTube is no longer filtered. Tap to turn it back on." / "VPN đã dừng nên YouTube không còn được lọc. Chạm để bật lại." The unreadable-certificate variant shows the `ca_failed` text (`WatchdogRestart.kt:63 (showCaFailed)`).
- 3: "Android reset the VPN permission. Tap to turn the filter back on." / "Android đã đặt lại quyền VPN. Chạm để bật lại bộ lọc."
- 4: "YTFocus could not set its restart timer, so it cannot bring the filter back by itself. Open the app and check that the filter is on." / "YTFocus không đặt được hẹn giờ khởi động lại nên không tự bật lại bộ lọc được. Hãy mở ứng dụng để xem bộ lọc có đang bật không."
- 5: "YTFocus cannot start, and Android blocks connections without VPN. Tap to open VPN settings and turn the block off." / "YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt mục chặn."
- 6: "YTFocus needs Chrome or Cromite and found none. The filter is off. Tap to try again." / "YTFocus cần Chrome hoặc Cromite nhưng không tìm thấy. Bộ lọc đang tắt. Chạm để thử lại." Home keeps the longer `browser_missing` line, which lists the browsers.
- 7: "This network has only IPv6, so YouTube may not load while the filter is on. Switch to a network with IPv4." / "Mạng này chỉ có IPv6 nên YouTube có thể không tải được khi bật bộ lọc. Hãy đổi sang mạng có IPv4."
- 8: "Filter paused for YouTube: the browser does not trust the certificate. Tap to install again." / "Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ. Chạm để cài lại." It reuses the Home line `home_cert_paused`, under its own title `vpn_cert_needed`.

## Where each one is posted

- 2: the service when the filter went off without a Stop (`YtVpnService.kt:973 (notifyStoppedIfUnexpected)`), the watchdog when a restart is refused (`Watchdog.kt:158 (WatchdogRestart.attempt)`), and the certificate variant after six unreadable reads (`YtVpnService.kt:324 (StopAlert.showCaFailed)`).
- 3: the service when VPN consent is missing at start.
- 4: when no restart alarm can be set (`WatchdogRestart.kt:71 (showNoAlarm)`), once per episode.
- 5: the watchdog tick while the network stays blocked, once per down episode (`Watchdog.kt:154 (WatchdogRestart.lockdownStuck)`): a notice the user dismissed does not come back at the next tick. A failed start under lockdown (the user pressed Start) and a revoke post it every time and mark the episode. A running tick or a Stop ends the episode.
- A restart the system makes with no intent (a sticky restart) does not start the filter while the watchdog is disarmed, so a process that dies right after the user's Stop does not bring the filter back (`YtVpnService.kt:279 (StartGate.stickyStartAllowed)`).
- 6: a failed start for a missing browser that nothing will retry (`YtVpnService.kt:183 (StopAlert.showBrowserMissing)`).
- 7: a started filter whose tun was built for a network without IPv4 (`YtVpnService.kt:465 (WatchdogRestart.ipv6Notice)`), once per episode (`WatchdogRestart.kt:34 (ipv6Notice)`).
- 8: a new certificate replaced the old one (expired, rejected or damaged), possibly made while nobody has the app open (`Certs.kt:101 (StopAlert.showCaReplaced)`). The store scan (`isCaInstalledOrNull`) cancels it once the verdict says installed (`Certs.kt:268 (StopAlert.clearCaReplaced)`).

## Review findings

Fixed:
1. Id 6 opened Home with no start. The browser error line lives in the process that failed, so after the process died Home showed nothing. The tap now starts the filter, so the failure is rebuilt in the new process and Home shows the error and "Get Chrome".
2. Ids 6 and 7 outlived their reason. A Stop left them on the shade. `Watchdog.kt:111 (disarm)` now clears both, and clears the IPv6 episode flag. The no-browser start posts id 6 after its disarm, so the order is safe.
3. Id 7 came back at every start on a network without IPv4 after the user had swiped it away. It is now once per episode: a start on a network with IPv4, or a Stop, ends the episode.

Reviewed, left as is:
- Id 3 is on the info channel (default importance) although the filter is off and YouTube is unfiltered. A test pins that choice. Moving it to the alert channel would make it pop up. That is a product decision.
- Id 6 is on the alert channel because the filter is off. An update of Chrome that looks like a missing browser for a few seconds does not post it: only the second miss in a row disarms (docs/RISKS.md, risk 8).
- Id 1 is cleared by the foreground service itself. A swipe on Android 14 and later posts it again through the delete intent.

## Text review

- A crash restart used to wait a fixed 3 s whatever the count, so a repeating crash could post id 2 every 5 to 10 seconds. A start clears id 2, so `setOnlyAlertOnce` on it does not silence the next crash: the new post is a fresh notification. What bounds the pops is the restart delay: after the first crash it uses the watchdog back-off (`RebuildGate.kt:25 (CrashRestart)`), so a repeating crash pops about 10 times an hour at most (model, docs/RESTART_PATHS.md). `setOnlyAlertOnce` stays for the case where the alert is still shown.
- Id 6 had the title "filter stopped" and a body that ended with the outcome after a long list of browsers. A collapsed notification cuts the end. It has its own title and a short body that starts with the need and says the filter is off.
- Titles: the longest is 28 characters in EN and 24 in VI; the limit is 40 (a title is one line). A test checks every `alert_*_title` and `notif_title`.
- Bodies use the expanded style (BigTextStyle) everywhere, so nothing is cut when the user expands them. The longest (id 4) is 132 characters in EN and 127 in VI. Each body starts with what happened, then what to do, so the collapsed line still carries the meaning.
- The lock screen: ids 2 to 8 use private visibility and set no public version, so on a locked phone Android shows its own generic "content hidden" line for the app. Nothing of the body appears there. Id 1 is secret. The titles are therefore not relied on on the lock screen.
