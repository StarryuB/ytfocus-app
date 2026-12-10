# Foreground start paths

Every call to `startForegroundService` obliges the service to call `startForeground` within a few seconds
(the system limit is about 10 s on current releases; the code treats 5 s as the budget). Missing it ends the
process with `ForegroundServiceDidNotStartInTimeException`. This table lists each call site and what the service
does with that start. It is read from the source, not run.

## Call sites

| Caller | Intent | Reaches `startForeground`? |
| --- | --- | --- |
| Home start button and consent result | `ACTION_START` | Yes, see the service paths below |
| Setup VPN step | `ACTION_START` | Yes, same service path |
| `WatchdogReceiver` | start with the watchdog extra | Yes, or the ignored watchdog start path, which answers first |
| `BootReceiver` | start with the boot extra | Yes, same |
| `ReplaceReceiver` | start with the boot extra | Yes, same |
| Always-on, system start | null intent | Not a `startForegroundService` call, the system binds and starts it; the same service path runs |
| Home stop button | `ACTION_STOP` | Not sent with `startForegroundService` (`StopPolicy.needsForegroundStart` is false), it uses `startService` |
| Language change in `MainActivity` | `ACTION_REFRESH_NOTIF` | Not sent with `startForegroundService`, it uses `startService` |
| Notification delete intent and Stop action | refresh and stop | `PendingIntent.getService`, never the foreground variant |

## Service paths in `onStartCommand`

Before the `startForegroundCompat` call there are exactly five exits.

1. Stop intent: not a foreground start, no obligation.
2. Refresh with a tun open: not a foreground start; the service is already foreground.
3. Refresh without a tun: not a foreground start; it stops itself.
4. Ignored watchdog start (the user's Stop disarmed the watchdog after the alarm fired): this one is a foreground start. The service calls `startForegroundCompat` first, then tears down, removes id 1 and ends the start by id.
5. Second start intent in a run with a tun open (`StartGate.Step.NOTHING`): a foreground start in the system's eyes, but the service is already foreground (a tun is only opened after `startForeground`), so the system drops the pending requirement when the start is delivered. Medium confidence: this is Android framework behaviour, read from memory of its source, not run here.

After the call: `failStart`, no browser, a refused type and a stop request all come later. They cannot cause the exception, because `startForeground` was already answered.

## What runs before the call

`onCreate` runs first: channel migration, the debug flag, filter list load from assets and disk, the saved settings read with a 2 s cap, and starting a background refresh thread. No proxy, no CA load, no network on the main thread. In `onStartCommand` nothing heavy sits before the call (the proxy and CA come after it). Worst case before `startForeground` is the 2 s settings cap plus disk reads: inside the budget.

## Refusals

`startForegroundCompat` tries system exempted, then special use, and returns false when both throw. The service then reports it (`StartFailPolicy.fgsRefusedAlert`) and stops. That is a refused type, not a missed deadline.

## Gaps

None found that cause the exception. Not covered: a `buildRunningNotification` that throws (a crash, not this exception), and an app process that is slow to start (Application and service creation on a heavily loaded device): nothing in the code can shorten that.
