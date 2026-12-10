# Uncaught exception sweep

System calls that can throw on Android 11 to 15, whether the code catches them, and what an uncaught one costs. Read from the source, not run on a device. `tools/uncaught-sweep-test.js` and `UncaughtSweepPinTest` hold the calls that were fixed. A throw on the main thread, in a coroutine without a handler or in a service callback ends the process, and the VPN service lives in it.

| Call | Where | Exception | Caught | Cost if not |
| --- | --- | --- | --- | --- |
| `startForegroundService`, `startService` from Home | HomeScreen | `ForegroundServiceStartNotAllowedException`, `IllegalStateException` | yes, `UiStart.call` | process ends |
| same from boot, update and alarm receivers | Watchdog.kt | the same | yes, `BootStart.run`, `WatchdogRestart.attempt`, `Uncaught.guard` | receiver killed, no fallback alarm |
| `startForeground` | YtVpnService | the same, `SecurityException`, type refused | yes, three catches | service stops, filter off |
| consent dialog launch (`vpnPerm`, `vpnLauncher`) | Home, Setup | `ActivityNotFoundException` where no VPN dialog exists | yes, `UiStart.call` | process ends |
| `VpnService.prepare` | Home, Setup | `SecurityException`, `IllegalStateException` | yes, `runCatching`; a failure goes on to the start, which reports consent missing | process ends |
| notification permission launch | MainActivity, Setup | `ActivityNotFoundException` where there is no permission controller | yes, `runCatching` | process ends at the first frame |
| refresh of the running notification | YtVpnService, `onStartCommand` | `RuntimeException` from the notification service | yes, `runCatching` | process ends |
| `startActivity` for settings pages | Home, Setup, Cert | `ActivityNotFoundException` | yes: `openVpnSettings`, `runCatching`, `try` | process ends |
| `AlarmManager.setExactAndAllowWhileIdle` | Watchdog.schedule | `SecurityException` (12 and up when the permission is off), `IllegalStateException` (too many alarms) | yes, `scheduleAlarm` falls back to the inexact alarm, then to alert id 4 | no restart alarm |
| `registerDefaultNetworkCallback` | YtVpnService | `SecurityException`, `TooManyRequestsException` | yes; the netpoll thread is the fallback | start fails |
| `unregisterNetworkCallback`, `unregisterReceiver` | tearDown | `IllegalArgumentException` | yes, each tearDown step is its own try | later steps skipped |
| `PackageManager` queries | YtVpnService, Browsers | `NameNotFoundException`, `RuntimeException` | yes | start fails |
| `NotificationManager.notify` and `createNotificationChannel` for alerts | StopAlert, notifyStoppedIfUnexpected | `RuntimeException` (a revoked notification permission does not throw on 13 and up: the notice is dropped. Medium confidence) | yes, every caller wraps it | process ends |
| preferences | Watchdog, Setup, AlwaysOn | an unreadable file or a wrong type | `SafePrefs` for reads; our own writes use one type per key | wrong state |
| DataStore | Settings | `IOException`, `CorruptionException` | yes, `guarded("edit")` and the `unreadable` check | settings lost or crash |
| key store and CA scan | Certs | `KeyStoreException`, `IOException` | yes, `isCaInstalledOrNull` returns null; `caDaysLeftOr` | Home or Setup crash |

## Not a throw but a gap

`VpnService.protect` returns a boolean that `ProxyServer`, `OriginPool` and `TcpBridge` do not read. A false return (the tun was revoked) would send that socket through the tun. The code paths stop within a moment of a revoke (`onRevoke` tears down), so this is not changed here. Medium-low confidence that it is reachable.

## What was fixed

The consent dialog launch and `VpnService.prepare` in Home and Setup, the notification permission launch in MainActivity and Setup, and the notification refresh in `onStartCommand` were not guarded. Each is now wrapped, in one small commit per file.
