# Doze / standby / background-limit matrix

Each row: mechanism | API | effect on the service | code that handles it | what checks it.
Tags: [DOC] quoted from a developer.android.com page read for this table, [AOSP] read in android14-release source, [INFER] my inference, not sourced, [UNVERIFIED] no source read and no run. Nothing here was run on a device or on the rig.

Sources (all fetched):
- D1 https://developer.android.com/training/monitoring-device-state/doze-standby
- D2 https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- D3 https://developer.android.com/about/versions/14/changes/schedule-exact-alarms
- D4 https://developer.android.com/training/basics/network-ops/data-saver
- D5 https://developer.android.com/develop/background-work/services/fgs/service-types
- D6 https://developer.android.com/topic/performance/appstandby
- D8 https://developer.android.com/topic/performance/power/power-details
- D15 https://developer.android.com/about/versions/15/behavior-changes-15
- A1 https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/core/java/android/net/NetworkPolicyManager.java
- A2 https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/services/core/java/com/android/server/net/NetworkPolicyManagerService.java

| # | Mechanism | API | Effect | Code | Check |
|---|-----------|-----|--------|------|-------|
| 1 | Doze, alarms | AlarmManager.setExactAndAllowWhileIdle / setAndAllowWhileIdle | Standard alarms are deferred to the maintenance window; the two AllowWhileIdle calls fire in Doze but "can't fire alarms more than once per nine minutes, per app" [D1]. While-idle alarms limited to 7 per hour [D8]. So a 3 s crash restart or the 60 s lockdown retry can wait up to 9 min in Doze while the service is down [DOC + INFER on the combination] | Watchdog.schedule, scheduleAlarm (only AllowWhileIdle calls) | DozeDocPinTest.theWatchdogUsesOnlyTheAllowWhileIdleAlarms, DozeAlarmModelTest |
| 2 | Doze, network | (system) | "Suspends network access" [D1]. AOSP: an uid whose process state is at most BOUND_FOREGROUND_SERVICE, or has POWER_RESTRICTED_NETWORK (default for FOREGROUND_SERVICE), is allowed [A1 isProcStateAllowedWhileIdleOrPowerSaveMode, default capabilities]. So a running foreground service keeps its network in Doze [AOSP reading; INFER that our service reaches that state] | startForeground(1, n, type) in YtVpnService.startForegroundCompat | none on a device. Needs a rig run with the doze force commands (the D1 page says adb commands exist; I did not read them) |
| 3 | Doze, NetworkCallback | registerDefaultNetworkCallback | [UNVERIFIED] no page read says callbacks are held or delivered in Doze. The process is alive while the FGS runs [INFER] | YtVpnService.kt:398-420, netpoll fallback | none |
| 4 | Doze, tun thread / wake locks | (system) | "Ignores wake locks" [D1]. CPU scheduling of our threads in Doze while the FGS runs: [UNVERIFIED] | none (no wake lock taken) | none |
| 5 | App Standby buckets | UsageStatsManager.getAppStandbyBucket | Restricted: one alarm per day, network disabled; Rare: 1 alarm per hour, network disabled [D8]. VPN apps are exempt from entering the restricted bucket, and so are apps holding USE_EXACT_ALARM [D6]. An app that "runs a long running foreground service" is in the active bucket [D6] | none (bucket is not read, not needed by this reading) | none |
| 6 | Background FGS start, Android 12+ | startForegroundService from a receiver | ForegroundServiceStartNotAllowedException unless an exemption holds: boot / package-replaced receiver, "invokes an exact alarm to complete an action that the user requests", user turns battery optimization off, user action on UI/notification [D2]. The watchdog restart comes from an alarm receiver: exact alarm is listed, an inexact alarm is not listed [D2; INFER that the inexact fallback is therefore refused] | WatchdogReceiver (Watchdog.kt:138) through WatchdogRestart.attempt (catch, StopAlert.show once per episode), scheduleAlarm INEXACT fallback logs the warning, StartFailPolicy.fgsRefusedAlert | WatchdogRestart tests, IgnoredWatchdogStartTest, DozeAlarmModelTest |
| 7 | Exact alarm permission | SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM, canScheduleExactAlarms | SCHEDULE_EXACT_ALARM is denied by default for new installs targeting 13+ on Android 14; USE_EXACT_ALARM is granted on install [D3]. The same page says USE_EXACT_ALARM is for calendar and alarm clock apps and a Play publish needs the policy [D3]. Whether this app is published on Play: [UNVERIFIED], flag for the owner | manifest (USE_EXACT_ALARM, SCHEDULE_EXACT_ALARM maxSdk 32), ExactAlarmReceiver re-arms when armed and down | DozeRearmTest, DozeDocPinTest.theManifestKeepsTheTwoExactAlarmPermissions |
| 8 | FGS type | startForeground(id, n, type) | systemExempted is allowed for VPN apps and for holders of SCHEDULE_EXACT_ALARM or USE_EXACT_ALARM; else ForegroundServiceTypeNotAllowedException [D5]. The 6 h timeout is for dataSync (and mediaProcessing) [D15], not for these two types | startForegroundCompat: systemExempted, then specialUse, then a false return that stops with an error | NotifRunningTest, ytf-FgsTest, ManifestFgsTest |
| 9 | Boot FGS restriction | BOOT_COMPLETED receiver | Barred types: dataSync, camera, mediaPlayback, phoneCall, mediaProjection, microphone [D15]. Ours are not in the list | BootReceiver, ReplaceReceiver via BootStart.run (throw -> 20 s alarm fallback) | BootStartTest |
| 10 | Data Saver | ConnectivityManager.restrictBackgroundStatus | Blocks background metered data; the user can allow-list an app [D4]. Nothing in D4 exempts VPN apps [DOC: absent]. AOSP: an uid with process state at most BOUND_FOREGROUND_SERVICE passes the restrict-background check [A1 isProcStateAllowedWhileOnRestrictBackground], and FOREGROUND_SERVICE state is inside that [A1]. So while the FGS runs the note "Data Saver may block YTFocus" is probably a false alarm [AOSP reading, INFER] | BackgroundLimits.pick (DATA_SAVER when running and status ENABLED), attn_data_saver string | ytf-BackgroundLimitsTest pins the logic only. Not changed: needs a rig run with Data Saver on and the allow-list commands from D4 before any change |
| 11 | Battery "Restricted" | ActivityManager.isBackgroundRestricted | "User manually restricts app battery": alarm and job execution is restricted [D8]. Turning battery optimization off is an FGS-start exemption [D2] | BackgroundLimits.pick -> Note.BATTERY, Home attention row | ytf-BackgroundLimitsTest |

## Gaps found
- No path without handling by reading. No RED added.
- Row 1: not a bug, a limit: in Doze a down service restarts after up to 9 min whatever the 3 s / 60 s schedule says. Doc'd, not fixable.
- Row 10: the Data Saver hint may fire when it is not needed. Needs a run.
- Row 7: Play policy for USE_EXACT_ALARM, owner decision.
