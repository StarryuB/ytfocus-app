# Foreground service type, Android 15 limits and standby

Read from the manifest, the code and the Android pages listed at the end (fetched 2026-12-08). Not run on a phone. The app targets API 36 and its minSdk is 30.

| Question | Code or manifest | Rule in the Android pages | Result |
|---|---|---|---|
| Is a type declared? | `android:foregroundServiceType="systemExempted\|specialUse"` on `YtVpnService` | From API 34 every foreground service must declare its types | Yes |
| Are the matching permissions declared? | `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SYSTEM_EXEMPTED`, `FOREGROUND_SERVICE_SPECIAL_USE` | One permission per type | Yes |
| Does `startForeground` pass a declared type? | API 34 and up: `FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED`, then `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` if the first throws. Below 34: no type | The type passed must be one the manifest declares | Yes |
| Is `systemExempted` allowed for this app? | The app is a VPN app and holds `USE_EXACT_ALARM` | The type is open to VPN apps set up in Settings, and to holders of the exact alarm permissions | Yes (second criterion holds even before the user sets the VPN up) |
| Does `specialUse` need a property? | `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` with a text value | A `specialUse` service must declare it | Yes |
| Android 15 timeout | No `onTimeout` in the service. Neither declared type is `dataSync` or `mediaProcessing` | Only `dataSync` (6 h in 24 h) and `mediaProcessing` have a timeout. The pages list no timeout for `systemExempted` or `specialUse` | No timeout expected |
| Android 15 start from `BOOT_COMPLETED` | `BootReceiver` starts the service | Refused types: `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection`, `microphone` | Not refused: our types are not on the list (targetSdk 36 does not change this) |
| Android 16 (targetSdk 36) | none | The Android 16 behaviour pages list no foreground service change that applies | No change needed |
| Restricted standby bucket | Watchdog uses `setExactAndAllowWhileIdle` | A restricted app can invoke one alarm per day. VPN apps are exempt from the restricted bucket, as are apps the user set to Unrestricted | If YTFocus is the user's VPN, it is exempt. If Android does not treat it as the VPN, one alarm per day is the limit, which the restart paths already say cannot be fixed in the app (docs/DOZE_PATHS.md) |
| Does the ongoing notice keep the service in the foreground? | `startForeground(1, ...)`, id 1 | A foreground service must show a notification. Whether a user can swipe it away on Android 13 and up was not checked in the pages above | The service is foreground because `startForeground` was called, with the notice as its required part. Dismissal not checked |

Sources:
- https://developer.android.com/develop/background-work/services/fgs/changes
- https://developer.android.com/develop/background-work/services/fgs/service-types
- https://developer.android.com/about/versions/15/behavior-changes-15
- https://developer.android.com/about/versions/16/behavior-changes-16
- https://developer.android.com/topic/performance/appstandby
