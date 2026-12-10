# Doze, standby, Battery Saver, Data Saver and background limits

Each system limit against the three things the app depends on: the watchdog alarm, the filter list fetch and the foreground service. Read from the source and the Android pages already cited in DOZE_PATHS.md and FGS_TYPES_AND_STANDBY.md, not measured on a device. Confidence is medium unless a row says otherwise. Where a row says "no pin", no test or doc check fails if that behaviour changes.

## What the code does in each place

- Watchdog: one alarm (`setExactAndAllowWhileIdle`, inexact fallback), set by `Watchdog.schedule`, gated by `Watchdog.isArmed`. It reads no power or data state.
- Filter fetch: `Filters.refresh()` starts a plain thread. It is called from the service `onCreate`, from `PageInjector` and from `MainActivity`. It uses no alarm, no WorkManager and no JobScheduler. It runs at most once per 24 h, and once per hour after a failure (`FilterUpdater.INTERVAL_MS`, `OFFLINE_RETRY_MS`). So it only runs while the process is alive and something asked.
- Foreground service: `startForeground(1, ...)` with `systemExempted`, then `specialUse` if the first throws (API 34 and up).
- Home note: `BackgroundLimits.pick` reads two flags only: `isBackgroundRestricted` and `restrictBackgroundStatus`.

## Matrix

| Limit | Watchdog alarm | Filter fetch | Foreground service | Pin |
| --- | --- | --- | --- | --- |
| Doze, service running | Allow-while-idle alarms fire at most about once per 9 to 15 minutes. The 5 minute tick can be later, nothing depends on it | The thread runs. Whether the network is open for a VPN foreground service in Doze is not verified; a fetch that fails is an OFFLINE outcome and retries after an hour | Stays | Alarm: DozeAlarmModelTest, DozeDocPinTest. Fetch: no pin |
| Doze, service killed | Restart waits for the next allowed slot, 9 to 15 minutes at worst | Not running | Not running | Documented in DOZE_PATHS.md, no measurement |
| App Standby bucket (active to rare) | Exact allow-while-idle alarms are not deferred by a bucket, the number of calls can be limited | Not limited by a bucket while the process is up | Not affected | No pin |
| App Standby, restricted bucket | One alarm per day unless the app is the user's VPN, which is exempt | Same as above | Not affected | FGS_TYPES_AND_STANDBY.md only, no pin |
| Battery Saver on | Ordinary alarms are deferred, allow-while-idle alarms still run (medium confidence, from the pages, not the repo) | Background network can be limited for apps that are not foreground. Not verified for a VPN service | A running foreground service stays | The app does not read the Battery Saver state anywhere (`isPowerSaveMode` is not called). No pin that says so, and no Home note for it |
| Data Saver on, app not whitelisted | None | Blocked while the app is in the background, like the proxy's own upstream connections; the fetch ends OFFLINE and retries after an hour | Stays up, but the filtered browser traffic cannot leave | Home note while running: ytf-BackgroundLimitsTest (`dataSaverShowsOnlyWhileRunningAndNotWhitelisted`). Fetch under Data Saver: no pin |
| Background restriction ("Restricted" battery use) | Alarms and starts from the background can be blocked | Blocked or delayed with the process | Can be stopped by the system | Home note while running or armed: ytf-BackgroundLimitsTest (`restrictedBatteryShowsWhileTheFilterIsOnOrTheWatchdogIsArmed`, `batteryWinsOverDataSaver`) |
| Exact alarm permission off (API 31 and 32) | Inexact alarm, can be late | Not affected | Not affected | DozeAlarmModelTest, DozeRearmTest |

## Places with no pin

1. The fetch has no alarm or job behind it. If someone adds a WorkManager or alarm for it, the Doze, Standby and Battery Saver rows above change, and nothing fails. `tools/no-background-fetch-test.js` now holds the statement: no alarm, job or work API outside `Watchdog.kt`, no work library, a plain thread in `Filters.refresh`, and exactly the four call sites (service create, page injector, main activity, Home retry).
2. Data Saver and the fetch: the Home note says Data Saver may block the app while running, but the fetch result in that state (OFFLINE, retry in an hour) has no test that ties the two.
3. Battery Saver is not read. If it blocks the filtered traffic, Home says nothing. This is a product gap only if a device shows the block; not verified.
4. `BackgroundLimits.pick` takes the `restricted` flag but not the standby bucket, so a restricted bucket (one alarm per day when the app is not seen as the VPN) shows no note. Not verified that the case occurs for a user's own VPN.

## Open

Device checks that would settle rows marked not verified are in RIG_EXTRA_CHECKS.md (R4) and device-checks.md.

## Proposal: the restricted standby bucket (no app change made)

Today `BackgroundLimits.pick(restricted, dataSaverStatus, running, watchdogArmed)` takes one battery input, `restricted`, which Home reads from `ActivityManager.isBackgroundRestricted`. That flag is true when the user chose Restricted battery use for the app. The standby bucket is a different signal: the system can put an app in the restricted bucket by itself after days without use, and then `isBackgroundRestricted` can still be false. The app never reads the bucket.

### What the user sees today, case by case

| Case | `restricted` | What Home shows | What really happens (medium confidence, from the Android pages, not measured) |
| --- | --- | --- | --- |
| User chose Restricted battery use, filter running or watchdog armed | true | The battery note | Alarms and background starts can be blocked. The note is right |
| System put the app in the restricted bucket, app is the user's VPN | false | Nothing | The app is exempt from the restricted bucket as a VPN app, so nothing is lost. Nothing to show is right |
| System put the app in the restricted bucket, Android does not treat it as the user's VPN (for example the service is down and Always-on is off) | false | Nothing | One alarm per day. A crash restart may come about a day late. The user sees a stopped filter and no reason |
| Bucket is working set, frequent or rare | false | Nothing | Exact allow-while-idle alarms are not deferred by these buckets. Nothing to show is right |

Only the third row is a gap, and only if the exemption does not apply. Nothing in the repository can show whether it applies; it needs a device check (RIG_EXTRA_CHECKS.md R4 already sets the restricted bucket with `am set-standby-bucket`).

### Proposed change, for the coordinator to decide

1. Read the bucket for the app's own package with `UsageStatsManager.getAppStandbyBucket()` (API 28 and up; no permission is needed for the calling app). Treat a value of 45 or more (`STANDBY_BUCKET_RESTRICTED`) as restricted. Wrap it in `runCatching` and read it as "not restricted" on any failure, like the other two reads in `HomeReads.read`.
2. Add an input `restrictedBucket: Boolean` to `pick`, with a new `Note.STANDBY`. Order: BATTERY first, then STANDBY, then DATA_SAVER. STANDBY shows only when the watchdog is armed and the filter is not running, so the exempt case (row 2, filter running) shows nothing. When the filter runs, the app is the active VPN and the row does not apply.
3. The note text names the cause and the fix, and points to the app's battery settings, the same screen as the BATTERY note. Wording to be written with the string audit; it must not claim the filter will not restart, only that the system may delay the restart.
4. Tests to add with the change: `pick` with the bucket flag for each row above (running or not, armed or not, with and without `restricted`), and a Home read test that a throwing bucket read gives no note.

Cost: one new read, one enum value, one string in two languages, one Home line. Risk: a false note for a user whose app is exempt while down. That is why the proposal limits it to armed and not running.

Not decided: whether the third row happens on real devices. If the device check shows the exemption always applies, drop the proposal and keep this section as the record.
