# USE_EXACT_ALARM and Google Play

Checked 2026-12-08 against the sources below. This note is about the manifest line `USE_EXACT_ALARM`. No code was changed.

## What the app declares and does

- The manifest declares `USE_EXACT_ALARM` and `SCHEDULE_EXACT_ALARM` (the second capped at API 32).
- The only alarm is the watchdog that restarts the filter after a crash, a reboot or an update, and ticks while it runs (5 minutes healthy, 60 seconds in lockdown). It uses `setExactAndAllowWhileIdle`, and `setAndAllowWhileIdle` when exact alarms are not allowed.
- Without the exact permission the watchdog still works, with a later and less exact tick, and the app posts a notice that no exact alarm could be set.

## What Google Play says

- `USE_EXACT_ALARM` is a restricted permission. An app may declare it only if its core, user-facing function needs precisely timed actions. The two named examples are an alarm or timer app and a calendar app that shows event notifications. Apps that ask for it are reviewed and can be refused on Google Play. A Play Console declaration is asked for.
  Source: https://support.google.com/googleplay/android-developer/answer/9888170
- For any other use case Google points to `SCHEDULE_EXACT_ALARM`, which the user grants, or to inexact alarms.
  Source: https://support.google.com/googleplay/android-developer/answer/16558241
- Android's own guidance says the same: `USE_EXACT_ALARM` is granted on install and cannot be revoked, is limited to calendar and alarm-clock apps, and an app that does not qualify cannot publish a version with it in the manifest on Play. `setAndAllowWhileIdle` is the suggested call for an action that must happen after a time even in idle.
  Sources: https://developer.android.com/develop/background-work/services/alarms and https://developer.android.com/about/versions/14/changes/schedule-exact-alarms

## Conclusion

- A VPN filter watchdog is neither an alarm, a timer nor a calendar app. It does not match the two named use cases, so on Google Play the `USE_EXACT_ALARM` line would be a refusal risk. The policy text does not name VPN or watchdog apps either way; the match above is a reading of the text, not a Google decision.
- The release is a signed APK built by the coordinator and installed directly (RELEASING.md has no Play upload step). Outside Google Play the policy does not apply, and `USE_EXACT_ALARM` is granted on install on Android 13 and newer, so the watchdog is exact on those versions without a user step.
- If the app is ever put on Google Play, the choice is to drop `USE_EXACT_ALARM` and keep `SCHEDULE_EXACT_ALARM` without the API 32 cap (the user then grants it in system settings; the app already checks `canScheduleExactAlarms`, listens for the permission change, and falls back to the inexact alarm), or to qualify and declare. That change is not made here.

## Not checked

The full current Play Console declaration wording, and whether a review would accept a watchdog as core alarm functionality. Both are Google's decision.
