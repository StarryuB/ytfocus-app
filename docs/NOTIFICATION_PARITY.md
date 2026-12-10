# Notification parity: code against docs

Read from the code first (`WatchdogRestart.kt` StopAlert.post and its helpers, `YtVpnService.kt` for ids 1, 2 and 3, `Certs.kt` for id 8, `NotifTargets.kt`, `NotifChannels.kt`, both `strings.xml`), then compared with `docs/NOTIFICATIONS.md` and README item 4 (EN and VI). Nothing here was measured on a phone. `tools/notif-parity-test.js` re-reads the code and fails when a row or a doc drifts.

| Id | Alert | Title EN / VI | Button | Tap (PendingIntent target, from code) | Channel | Visibility | Doc says | Match |
|---|---|---|---|---|---|---|---|---|
| 1 | Running | YTFocus is filtering YouTube / YTFocus đang lọc YouTube | Stop / Dừng (service intent ACTION_STOP, request code 1) | opens Home (`NotifTargets.pending` HOME, request code 0) | `ytfocus_vpn` low, ongoing | secret | NOTIFICATIONS.md row 1: same channel, title, Stop button | yes |
| 2 | Filter stopped | YTFocus filter stopped / Bộ lọc đã dừng | none | starts the filter (HOME + ytf_action=start, request code 7). Certificate variant (`showCaFailed`): opens the Certificate page (CERT, request code 5), text `ca_failed` | `ytfocus_alert2` high | private | NOTIFICATIONS.md row 2 and body 2 match; README names the title | yes |
| 3 | VPN permission reset | Turn YTFocus back on / Bật lại YTFocus | none | starts the filter (request code 7) | `ytfocus_info` default | private | NOTIFICATIONS.md row 3 and body 3 match | yes |
| 4 | Auto-restart is off | Auto-restart is off / Không tự bật lại | none | opens Home (request code 0) | `ytfocus_info` default | private | NOTIFICATIONS.md row 4 and body 4 match | yes |
| 5 | Network is blocked | Network is blocked / Mạng bị chặn | none | opens the system VPN settings (ACTION_VPN_SETTINGS, NEW_TASK, request code 5): not the app | `ytfocus_alert2` high | private | VI body said "tắt chặn", code says "tắt mục chặn"; README said every alert opens the app | fixed |
| 6 | No supported browser | No supported browser / Thiếu trình duyệt | none | starts the filter (request code 7) | `ytfocus_alert2` high | private | NOTIFICATIONS.md row 6 and body 6 match | yes |
| 7 | No IPv4 on this network | No IPv4 on this network / Không có IPv4 | none | opens Home (request code 0) | `ytfocus_info` default | private | NOTIFICATIONS.md row 7 and body 7 match | yes |
| 8 | Certificate replaced | Filter needs the certificate / Bộ lọc cần chứng chỉ | none | opens the Certificate page (CERT, request code 5); posted from `Certs.kt` when a new CA replaced the old one; text is `home_cert_paused`; cleared when the store scan finds the CA installed, or by the tap | `ytfocus_alert2` high | private | NOTIFICATIONS.md row 8, body 8 and "Where each one is posted" (added) | fixed |

## Same for every row

- Ids 2 to 8 are autoCancel, BigTextStyle, `setOnlyAlertOnce`, no buttons, private visibility with no public version. Id 1 has the only button, is ongoing and secret, and re-posts itself through its delete intent (request code 3, ACTION_REFRESH_NOTIF).
- Alert text is built through `L10n.wrap`, so it follows the app language, not the language the service started in.
- Request codes: Home 0, Certificate 5, Status 6 (no alert uses it), start 7. The "Network is blocked" PendingIntent also uses code 5 but targets the system settings activity, so it is a different PendingIntent from the Certificate one.

## Cleared when

From the code: `StopAlert.clear*`, `Watchdog.disarm`, the service (`NOTIFICATIONS.md` has the line refs).

| Id | Alert | Cleared when |
|---|---|---|
| 1 | Running | the service stops |
| 2 | Filter stopped, or certificate unreadable | a filter runs again, or the tap (autoCancel) |
| 3 | VPN permission reset | a filter runs again, or the tap |
| 4 | Auto-restart is off | an alarm can be set again, or a Stop |
| 5 | Network is blocked | a running tick, or a Stop |
| 6 | No supported browser | a filter runs, a Stop, or the tap |
| 7 | No IPv4 on this network | a start on a network with IPv4, a Stop, or the tap |
| 8 | Certificate replaced | the store scan (`isCaInstalledOrNull`) finds the CA installed, or the tap (autoCancel) |

## Differences found and fixed

1. `docs/NOTIFICATIONS.md`, body 5 (VI): the doc ended "tắt chặn", `strings.xml` ends "tắt mục chặn". The doc now equals the string.
2. README item 4, EN and VI: "Tap an alert to open the app" was not true for "Network is blocked", which opens VPN settings. Both now say so.
3. `docs/NOTIFICATIONS.md` and `docs/RISKS.md` pointed to lines that no longer hold the symbol (`notify(2`, `notify(3`, `notifyStoppedIfUnexpected`, `notifyCaFailed`). Refs updated for this base; run `python3 tools/doc_consistency.py` after any merge that moves `YtVpnService.kt`.
4. Id 8 (a replaced CA, `StopAlert.showCaReplaced`, added after the first seven) was in no doc: NOTIFICATIONS.md, README item 4 (EN and VI) and this table now list it. It is cleared when the store scan finds the CA installed (see "Cleared when").

Checked and already right: ids and channels of all eight, EN and VI titles, bodies 2, 3, 4, 6, 7, tap targets, visibility, importance, the title length limit (28 EN, 24 VI, limit 40) and the longest body (id 4: 132 EN, 127 VI). `docs/DOZE_PATHS.md` (alert id 4 when no alarm can be set), `docs/START_PATHS.md`, `docs/device-checks.md` and `docs/RC_CHECKLIST.md` name alerts only by title or id, and those agree with the code.
