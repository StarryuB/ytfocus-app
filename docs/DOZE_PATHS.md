# Doze and standby paths

How the restart alarm behaves under Doze, App Standby and a missing exact-alarm permission. Read from the source and the Android documentation, not measured: the real delays are the open item in RIG_EXTRA_CHECKS.md (R4) and the overnight check in RC_CHECKLIST.md (A4).

Sources: developer.android.com/training/monitoring-device-state/doze-standby, developer.android.com/develop/background-work/services/alarms, developer.android.com/reference/android/app/AlarmManager, developer.android.com/about/versions/14/changes/schedule-exact-alarms.

## The alarm

`Watchdog.schedule` uses `setExactAndAllowWhileIdle` when exact alarms are allowed (API 30 always, API 31 and 32 when `canScheduleExactAlarms` is true, API 33 and up through `USE_EXACT_ALARM`), otherwise `setAndAllowWhileIdle`. If the exact call throws, it falls back to the inexact one; if that throws too, no alarm is set and alert id 4 says so. No other alarm call is used: plain `set`, `setExact`, `setRepeating` and `setAlarmClock` are deferred by Doze or change the system UI, and a test pins that none of them appears.

The consent probe is scheduled inexact (`preferExact = false`, `ConsentGate.PROBE_MS` = 15 min): a start it would trigger cannot work while the app-op is blocked, so the probe must not spend the one exact slot the restart itself uses, and a Doze slot of delay costs nothing.

## Paths

| Situation | What the system does | What the filter does |
| --- | --- | --- |
| Service running, device in Doze | The process and the foreground service stay. Allow-while-idle alarms fire, but not more than once per nine minutes per app (Android guide); the AlarmManager reference says "such as 15 minutes" | The 5 minute running tick is not affected in a way that matters: the service is up |
| Service killed, device in Doze | The restart alarm (3 s after a crash, the first one only; a repeat uses the back-off; 5 s after a swipe from Recents; 20 s after boot or an update; 20 s after the app is opened or the exact permission is granted again; 60 s down tick, then the back-off up to 10 min) fires at the next allowed slot: 9 to 15 minutes in the worst case | The filter is off for that long. This is the system limit. The numbers are not measured |
| Device out of Doze, App Standby bucket | Exact allow-while-idle alarms are not delayed by a bucket as a normal alarm is, but a bucket can limit how often an alarm fires (the guide says standby limits apply to alarms) | No code can change it |
| Battery exemption granted (Setup, battery step) | Partial Doze exemption: network and partial wake locks are allowed. The guide says the regular alarms of an exempt app still do not fire in Doze, and the allow-while-idle limit stays | Helps the traffic the proxy carries during Doze, not the alarm delay. The step opens the settings list; the manifest has no direct-prompt permission. The step can be skipped |
| "Restricted" battery use | The app is background restricted: alarms and starts can be blocked | Home shows the battery note while the filter runs or the watchdog is armed (`BackgroundLimits`) |
| API 31 or 32, exact permission on (default for an app that declares it, the user can turn it off) | Exact allow-while-idle | As above |
| API 31 or 32, exact permission turned off by the user | The system clears the app's exact alarms and stops the app. When the permission is granted again the system sends a broadcast | `ExactAlarmReceiver` schedules the 20 s restart if the watchdog is armed and the service is down; before that nothing runs. While it is off, `schedule` uses the inexact alarm: it can come late (up to an hour outside Doze per the guide) and a start from it may be refused (alert id 2). Not changed |
| API 33 and up | `USE_EXACT_ALARM` is granted at install and the user cannot revoke it. Play restricts it to alarm and calendar apps; the app is sideloaded (the permission decision stays with the owner) | Exact alarms always |
| API 34 fresh install | `SCHEDULE_EXACT_ALARM` is denied by default for apps targeting 13 and up | Not relevant: the manifest declares it only up to API 32 and `USE_EXACT_ALARM` covers 33 and up |

## One alarm at a time

There is one alarm slot (`Watchdog.schedule` always uses the same `PendingIntent`), so the latest call wins. When the service is down with a back-off alarm pending (up to 10 min), opening the app or granting the exact permission again replaces a pending back-off alarm with a 20 s one (`rearmDelayMs`). The down count is kept, so a restart that fails again goes on with the back-off. The user is looking at the app then, so this is intended. See WATCHDOG_STATE_TABLE.md.

## Gaps

None found that a code change fixes with certainty. One documentation error was fixed: device-checks.md section 1 said the permission is off by default on Android 12, and section G said on. The guide for Android 14 describes the change as "no longer pre-granted", so it was on before. Medium-high confidence, not tested on a device. The Doze alarm delay under a real VPN foreground service is unmeasured.
