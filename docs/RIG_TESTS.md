# Rig tests for the VPN agent

## Watchdog after a process kill, healthy tick interval
Healthy running service re-arms the watchdog every 5 min (exact, was 60 s). Check that it still restarts the service.
1. Start the filter, wait for isRunning (Home shows it on) and one watchdog tick (<= 5 min).
2. `adb shell am kill com.ytfocus.app` is not enough (it spares a foreground service); use `adb shell run-as com.ytfocus.app kill -9 <pid>` or `adb shell kill -9 <pid>` on a debug build.
3. Do not touch the app. Wait up to 5 min + 30 s (6 min if the screen is off / Doze).
4. PASS: the VPN key icon and the "running" notification return without opening the app; `logcat | grep "watchdog: service not running, restarting"` shows once. FAIL: nothing returns, or a "start refused" alert shows.
5. Repeat once with the screen off (Doze) and once with "Block connections without VPN" on (expected 60 s retry).
Report real times (kill to restart). WatchdogInterval.RUNNING_EXACT stays true; only try false (inexact) if this passes and the battery gain is wanted.
