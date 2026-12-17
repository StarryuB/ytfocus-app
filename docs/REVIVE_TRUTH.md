# Revive after reboot and after a kill: the audit index (2026-12-08, no new defect)

A re-verification of the reboot/kill lifecycle against base 6e355214. The owning documents are
listed per answer; this file adds only the per-question mapping and the consolidated list of the
silent cases, so the next audit checks drift instead of re-deriving.

## 1. Is there a BOOT_COMPLETED receiver?

Yes: `.vpn.BootReceiver` (AndroidManifest.xml:50-52), body at Watchdog.kt:186 (BootReceiver). The
armed watchdog means the filter was on: `Watchdog.resetDown`, then `BootStart.run` starts the
service now with the boot extra; a refused start falls back to the 20 s alarm
(Watchdog.kt:223 (BOOT_RESTART_MS)). BOOT_COMPLETED is exempt from the background FGS limits and
the app's types are not on the Android 15 refused list. Same shape for an app update:
Watchdog.kt:166 (ReplaceReceiver). Owner doc: BOOT_UPDATE_PATHS.md. Pins: BootStartTest,
BootFailTest, BootConsentTest, BootLifecycleModelTest.

## 2. Does the filter come back in its pre-reboot state?

The durable bit is the armed flag in the `ytf_watchdog` preferences, written with commit()
(Watchdog.kt:22 (isArmed)); it survives reboot and process death, and a boot with it false does
nothing (BootStartTest.filterOffDoesNothing). The VPN consent persists across reboots (system
state). Settings (toggles, keywords, channels) live in DataStore; the filter list and the CA are
on disk (BOOT_STORAGE.md table). One honest window: a settings read slower than 2 s after a cold
start applies the built-in defaults until the first value arrives (LOW_MEMORY_KILL.md, "Silent
cases"). Nothing in the boot path itself can silently turn an armed filter off.

## 3. Killed service: who revives it?

| Case | Reviver | Evidence |
| --- | --- | --- |
| Process killed (low memory, kill -9, OEM cleaner) | system sticky restart (START_STICKY) or the watchdog alarm, which lives in the system and survives the process | RESTART_PATHS.md row 3; pins CrashRestartPinTest, SystemStartRetryTest |
| Swipe from Recents | the service stays (AndroidManifest.xml:58 stopWithTask="false"); an OEM that kills the process anyway: alarm pulled to 5 s (YtVpnService.kt:957 (onTaskRemoved), TaskRemovedPolicy) | pins TaskRemovedTest |
| Always-on VPN set | the system restarts the service itself with action android.net.VpnService, even from state E | WATCHDOG_STATE_TABLE.md row "Always-on start"; pins AlwaysOnTest |
| Force-stop | nobody until Always-on, an app open (MainActivity.kt:115 (rearmDelayMs)), a boot or an update | WATCHDOG_STATE_TABLE.md state E; pins OemKillTest |

A sticky null-intent start while disarmed is refused (StartGate.kt:40 (stickyStartAllowed)), so a
process that dies right after the user's Stop does not bring the filter back.

## 4. Do UI and notification match the real service state after each case?

Home reads the live state from `YtVpnService.isRunning` (HomeScreen.kt:130) and the stored
flags (armed, down) from the same preferences the watchdog uses, so the button and the status line
cannot disagree with the restarter about whether the filter should be on. The notification side is
fully tabled in NOTIFICATIONS.md: id 1 running (posted by the service itself), id 2 stopped or
restart refused, id 4 no alarm, id 5 blocked under lockdown. A stale "stopped" alert is cleared by
any successful start (StaleStoppedAlertTest). A process that is dead posts nothing - the alert
appears at the restart attempt, which is the first moment anything is running to post it.

## The silent cases, consolidated (all already documented; none new)

1. Force-stop without Always-on, app never opened: off and silent. Android gives no callback; not
   fixable in the app (RESTART_PATHS.md row 5, state E).
2. Kill, OEM blocks the sticky restart, Doze delays the alarm: off up to ~5 minutes plus a Doze
   slot with no alert, because nothing is running to post one (LOW_MEMORY_KILL.md). Always-on with
   lockdown closes the gap.
3. A boot start whose process dies before startForeground has no fallback alarm (RESTART_PATHS.md
   row 7; the rig case R3 in RIG_EXTRA_CHECKS.md decides).
4. Kill in the window between a boot start and `Watchdog.arm`: state E (WATCHDOG_STATE_TABLE.md
   observation 4).
5. The 2 s settings-defaults window after a cold start (LOW_MEMORY_KILL.md).

Cases 1 and 4 are Android limits; 3 waits on a rig measurement; 2 and 5 are documented low-risk
windows. None is a code defect found by this audit, so there is no RED.
