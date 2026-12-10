# Swiping the running notice and denied notification permission

Read from the code and the Android pages listed at the end (fetched 2026-12-08). Not run on a phone.

| Case | Code | What Android does (page) | What the user sees | Result |
|---|---|---|---|---|
| The user swipes away the running notice (id 1) on Android 14 and later | `setOngoing(true)` and a delete intent (`ACTION_REFRESH_NOTIF`, `PendingIntent.getService`) in `buildRunningNotification` | `setOngoing(true)` no longer blocks a swipe from Android 14. It stays non-dismissible when the phone is locked and on "Clear all". Exceptions: CallStyle, device policy controller, media, the default search selector (behavior-changes-all) | The notice goes. The delete intent reaches the service, which posts id 1 again (`nm.notify(1, ...)`) while a tun is open. `setOnlyAlertOnce(true)` keeps the re-post silent | The notice comes back (platform side of the re-post: medium confidence, not tested). The filter keeps running. A swipe never stops it |
| The same swipe on Android 11 to 13 | Same | Not dismissible while the service runs | Nothing to swipe | None |
| Swipe while no tun is open | `ACTION_REFRESH_NOTIF` with no tun: "refresh ignored", `stopSelf(startId)` | n/a | No notice | Nothing to show |
| The service after a swipe | The service is still foreground (`startForeground` was called) | Foreground services stay listed in the Task Manager (Android 13 page) | Still listed as running | Yes |
| Notification permission denied from the start (Android 13 and later) | `MainActivity` asks once the setup is done. The filter does not need the permission to start | A denied app's foreground service is not shown in the drawer but stays in the Task Manager (Android 13 page) | The running notice, the Stop action and the "filter stopped" alerts are not shown | The filter runs without an indicator in the drawer |
| The same, while the filter runs | `NotifNote.show(enabled, running)` is true when `areNotificationsEnabled()` is false or the alerts channel is blocked | n/a | Home note: "Notifications are off. You won't know if the filter stops." Tapping it opens this app's notification settings. It is also listed on the Status page. No note while the filter is off | Covered |
| The user blocks only the alerts channel | `NotifNote.enabled` reads the alerts channel importance | n/a | Same Home note | Covered |

Sources:
- https://developer.android.com/about/versions/14/behavior-changes-all
- https://developer.android.com/about/versions/13/changes/notification-permission
