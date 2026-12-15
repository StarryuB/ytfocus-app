# Boot, update and background-start paths

Read from the source and the Android documentation, not run on a device. `tools/boot-update-model-test.js` models the platform rules below and checks that every service start or stop call in the app is guarded.

Sources: developer.android.com/develop/background-work/services/fgs/restrictions-bg-start, developer.android.com/about/versions/15/behavior-changes-15, developer.android.com/develop/background-work/services/fgs/service-types.

## Receivers

| Receiver | Broadcast | Does |
| --- | --- | --- |
| `BootReceiver` | `BOOT_COMPLETED` | armed watchdog, or not armed but the user's last choice is on (see "The boot gate"): reset the down count, start the service with the boot extra; a refusal sets the 20 s alarm |
| `ReplaceReceiver` | `MY_PACKAGE_REPLACED` | same as boot: the same gate and the same start |
| `ExactAlarmReceiver` | exact-alarm permission changed or granted (API 31 and 32) | armed and not running: 20 s alarm |
| `WatchdogReceiver` | the watchdog alarm | not armed: nothing. Running: reset the down count. Down: next alarm, then start with the watchdog extra; a refusal posts alert id 2 once per down episode |

## The boot gate (reboot and app update)

Both receivers make one decision, in `bootLikeStart`: the filter comes back when the watchdog is armed, or when it is not armed but the user's own last choice says on (`Settings.wantOn` true). It does not come back when the user pressed Stop (`wantOn` false) or when the app was never set up (`wantOn` null). Armed alone cannot be the only condition: the disarms that are not the user's Stop, such as no usable browser for a moment, the CA unreadable, or another VPN taking the tunnel, clear the armed flag while the choice stays on, and a reboot then left the filter down until the user opened the app. When the gate passes on `wantOn` alone the receiver arms the watchdog before starting, so a start that fails still takes the retry-and-tell path. The rule is `bootStartAllowed(armed, wantOn) = armed || wantOn == true` in `Watchdog.kt`.

Not received: `LOCKED_BOOT_COMPLETED`. Nothing in the manifest is direct boot aware, so the system delivers `BOOT_COMPLETED` after the first unlock, when the credential storage (the watchdog preferences, the saved settings, the CA) can be read. An Always-on VPN start before the first unlock waits for the same unlock.

An app update ends the process. The armed flag is in the preferences and survives. The new process starts with `isRunning` false and the update receiver starts the service. The VPN consent is kept by the system.

## By Android version

| Android (API) | Start from `BOOT_COMPLETED` or update | Start from the alarm | Start from the UI | `startForeground` type | What the app does on a refusal |
| --- | --- | --- | --- | --- | --- |
| 11 (30) | allowed (a receiver may start a foreground service) | allowed | allowed; `startService` throws when the app is already in the background | no type | the call is inside `BootStart.run`, `WatchdogRestart.attempt` or `UiStart.call` |
| 12, 12L (31, 32) | exempt from the background limit | not assumed exempt: an exact alarm is exempt only for an action the user asked for. A refusal throws `ForegroundServiceStartNotAllowedException` (an `IllegalStateException`) | allowed while visible; refused when the click lands after the app left the visible state | no type | boot and update: fallback alarm. Alarm: alert id 2. UI: the start error line (the generic "could not start" text) |
| 13 (33) | same | same | same | no type; the notification permission is a runtime permission, a denied one hides the notice but the service runs | same |
| 14 (34) | same; `systemExempted` and `specialUse` are not on the refused list | same | same | a type is required: `systemExempted` first (allowed for VPN apps and holders of the exact alarm permission), then `specialUse`; both throws are caught, a refused start ends with `stopSelf` and the alert | same |
| 15 (35) | the refused list for `BOOT_COMPLETED` is dataSync, camera, mediaPlayback, phoneCall, mediaProjection, microphone: not ours | same | same | same | same |

## Doze and standby

See DOZE_PATHS.md: an alarm in Doze fires at the next allowed slot, which is why a boot or crash restart can take minutes there. A user who turned battery optimization off for the app is exempt from the background start limit.

## What was found

The Home start button, the consent result and the Stop button called `startForegroundService` or `startService` with no guard. A refusal there threw in a click handler and ended the process, with the running filter in it. They now go through `UiStart.call`, which logs the refusal and, for a start, sets the generic start error.
