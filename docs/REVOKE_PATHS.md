# Revoke and tun-closed paths

How the filter service behaves when the system or the user takes the VPN away. Read from the source, not run on a device.

## Teardown order

`tearDown` runs each step on its own, so one failing step cannot leave the others undone: CA trust note, network callback, package watch, proxy stop, proxy thread interrupt, tun fd close, tun thread join (500 ms), stop foreground, `stopSelf`, `isRunning` false. `isRunning` flips last, so Home shows the filter as on until the whole teardown is done. A gate (`TearDownGate`) lets one teardown run per run, so a second caller (revoke, recovery thread, `onDestroy`) does nothing.

## Paths

| Path | Entry | Alert | Watchdog | Home afterwards |
| --- | --- | --- | --- | --- |
| Another VPN app takes over | `onRevoke` | id 2 "filter stopped" (if running or a tun is open and no Stop was requested) | disarmed first, not restarted: restarting would fight the other VPN | Start button; Start asks for consent again |
| Another app becomes Always-on VPN | `onRevoke`, flags re-read first | same | same | same; the Always-on flag is now off, so Stop is a normal Stop |
| User disconnects or forgets the VPN in system settings | `onRevoke` | same | disarmed, not restarted (the user chose this) | Start button |
| Tun fd closed with no `onRevoke` (read returns -1 or throws) | `TunReader` exit CLOSED or ERROR, then `recoverAfterCrash` | id 2 | stays armed: short restart (3 s for the first crash, then the back-off) | Start until the restart lands |
| Fd closed by the system just before `onRevoke` arrives | tun thread first, then `onRevoke` | one id 2 only: the recovery thread sets the stop flag, so the revoke adds none | `onRevoke` disarms and cancels the alarm; an alarm set a moment after is ignored by the receiver because the armed flag is off | Start button |
| Revoke while a start is still opening the tun | `onRevoke` with `isRunning` false and a tun open | id 2 (the revoke policy counts an open tun) | disarmed | Start; the start notices the spent gate and closes what it opened (`abortStaleStart`) |

## Order inside `onRevoke`

Flags are recorded first (the user may have turned Always-on off), then `Watchdog.disarm` (a tick cannot restart the service during the teardown), then the alert, then `super.onRevoke()`, then `tearDown`. `onRevoke` never schedules or arms the watchdog.

## Lockdown

With "Block connections without VPN" on and the filter off, the network is blocked. A user can turn the VPN off while Always-on and the block are still ours, so `onRevoke` posts the "network is blocked" alert (id 5, `StopAlert.showLockdownStuck`) when the recorded lockdown flag is on. It is posted after `Watchdog.disarm`, which clears id 5, and next to the id 2 "filter stopped" alert. Both stay until the user acts or a later start succeeds. Home also shows the lockdown note (lockdown recorded, filter off, watchdog not retrying) with a button to VPN settings. When the system moves or clears lockdown with the Always-on entry (another app takes over), the recorded flag is off after the re-read at the top of `onRevoke` and id 5 is not posted.

## Stray alarm

`Watchdog.schedule` does not set the armed flag and `WatchdogReceiver` returns first when it is not set, so an alarm that outlives a revoke or a Stop wakes the receiver and does nothing.
