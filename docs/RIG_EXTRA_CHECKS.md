# Rig: extra checks (not JVM)

Status: UNRUN. Written without a device; every command is a first try. Fix a wrong command in this file and in `tools/rig-extra.sh` together.

Run all short checks with one command: `tools/rig-extra.sh` (one check: `tools/rig-extra.sh R3`; the long Doze check: `R4_RUN=1 tools/rig-extra.sh R4`).
Each check prints PASS, FAIL (the guarded behaviour is wrong), RECORD (numbers to write down, no verdict), SKIP (a precondition is missing; it says which) or ERROR (a command failed). Output goes to `$OUT` (default `/tmp/rig-extra-<time>`), the exit code is 1 on any FAIL or ERROR.

## Needs
- `adb` with exactly one device (`ADB="adb -s <serial>"` to pick one). A rooted device or an emulator image with `su`: the service and the receivers are not exported, so the shell uid cannot start them. Without root the script prints `NO ROOT` and runs nothing.
- `com.ytfocus.app` installed and set up: VPN permission granted, CA installed, a supported browser present. `P=com.ytfocus.app` below.
- Run under the rig lock and restore the rig VPN afterwards. The script changes this app's prefs, appops, Wi-Fi state and alarms and puts them back; it touches nothing of other apps.
- Settings: `PKG`, `PROXY_PORT`, `BROWSER`, `WAIT` (seconds for a start to settle, default 8), `CYCLES` (R6, default 200), `R7_CYCLES` (default 10).

## Helpers (same as in the script)
- Root command: `adb shell su -c "<cmd>"`.
- User start: `am start-foreground-service -n $P/.vpn.YtVpnService -a $P.START`. User stop: `am startservice -n $P/.vpn.YtVpnService -a $P.STOP`.
- System start (what Always-on sends): `am start-foreground-service -n $P/.vpn.YtVpnService -a android.net.VpnService`. Boot start: `am broadcast -n $P/.vpn.BootReceiver -a android.intent.action.BOOT_COMPLETED`.
- Pending alarms of the app: `adb shell dumpsys alarm | grep -E "(RTC|ELAPSED)[A-Z_]* #[0-9]+: Alarm\{.*$P"`. A watchdog tick is a broadcast to `WatchdogReceiver`, request code 77.
- Notification id N: `adb shell dumpsys notification --noredact | grep -E "NotificationRecord.*pkg=$P .*id=N "`.
- Running: `adb shell dumpsys activity services $P | grep isForeground=true`.
- Log (debug build adds `life:` lines): `adb logcat -d -s YTFocus`.

## R1. A system start fails after an app force-stop
Why: an app force-stop clears the watchdog alarm and the armed flag stays true. A failed system start must schedule its own retry.
Steps:
1. User start; wait for the filter. Check `dumpsys alarm` shows the tick (else SKIP).
2. Break the CA: `su -c "chmod 000 /data/data/$P/files/ca/*"` (the CA is under `filesDir/ca`).
3. `adb shell am force-stop $P`. Check `dumpsys alarm` shows nothing for the app.
4. System start (or toggle Always-on off and on in VPN settings, or reboot).
5. Wait 8 s, read the alarms. Wait 60 s, read them again. Then `chmod 644` the files and wait 90 s.
Expect: after step 5 a retry alarm exists (about 20 s out). With the CA still broken the retries go on with the back-off. The "CA unreadable" notice shows once. After the repair the next retry brings the filter up and the lockdown alert (id 5) is gone.
Record: notification ids 2 and 5 after step 5.
FAIL if: no alarm after the failed system start, or the filter does not return after the repair.

## R2. Foreground start refused on a system start that was never armed
Why: a system start refused at startForeground while the watchdog was never armed used to be silent.
Steps:
1. User stop, force-stop, `su -c "rm -f /data/data/$P/shared_prefs/watchdog*.xml"` so the armed flag is false. "Block connections without VPN" off.
2. `adb shell cmd appops set $P FOREGROUND_SERVICE deny` (some Android versions refuse: SKIP, write the api level; a debug build may have a test switch).
3. System start. Wait 8 s.
Expect: notification id 2 ("filter stopped") is posted. Before the fix: nothing, no retry.
Cleanup: `cmd appops set $P FOREGROUND_SERVICE allow`.
FAIL if: no notification id 2.

## R3. A boot start killed before startForeground
Why: a boot or update start whose `startForegroundService` call returned has no fallback alarm. If the process dies before `onStartCommand` reaches `startForeground`, the armed flag stays true and nothing may retry. No JVM test covers it. The result decides whether a fix is needed.
Steps (repeat for the delays 0.05, 0.1, 0.2, 0.3, 0.5 s):
1. Filter running (armed). Kill the process: `su -c "pkill -9 -f $P"`; clear the log.
2. In one shell line: `su -c "am broadcast -n $P/.vpn.BootReceiver -a android.intent.action.BOOT_COMPLETED; sleep <delay>; pkill -9 -f $P"`.
3. Read the alarms and the log (`ForegroundServiceDidNotStartInTime`). Wait up to 100 s for the service to come back.
Expect (wanted): a retry alarm exists after step 2, or the service is back within about 90 s.
Record: per delay, alarm present, service back (yes or no), whether the did-not-start-in-time exception shows.
FAIL if: at some delay neither holds. Then the fallback alarm must be scheduled before `startForegroundService` returns.

## R4. Doze, standby and the exact-alarm permission (long, R4_RUN=1)
Why: JVM tests cannot model Doze delays. Record the real numbers.
Steps:
1. Filter running. `dumpsys battery unplug`, `input keyevent 26`, `dumpsys deviceidle force-idle`. Kill the service. Time until it is back (max 25 min).
2. `dumpsys deviceidle unforce`, `am set-standby-bucket $P restricted`, start again, force-idle, kill, time again.
3. API 31-32: `cmd appops set $P SCHEDULE_EXACT_ALARM deny`. API 33+: `cmd appops set $P USE_EXACT_ALARM deny` (the OS may refuse: write down the answer). Start, `dumpsys alarm | grep $P` should show a non-exact alarm, kill the service and time it.
Expect: the alarm still fires under Doze (`setExactAndAllowWhileIdle`), later than 60 s: Doze lets an allow-while-idle alarm through about once per 9 minutes per app. Without the exact permission the filter returns, or notification id 2 shows because the start from an inexact alarm was refused.
Record: the three times, the appops answer, the alarm lines. Write the Doze time in docs/KNOWN_LIMITS.md: a minute-scale claim in the docs is wrong under Doze.
Cleanup: `deviceidle unforce`, `battery reset`, standby bucket `active`, appops `allow`.
Note: the id 4 notice ("no restart alarm") needs both alarm calls to fail and cannot be forced on a device. The JVM model covers it.

## R5. A boot or system start cut short while it opens the tunnel
Why: if a tun or proxy thread dies while a start is still opening the tunnel, the run is torn down from another thread and the start ends as "stale". That path used to schedule no retry.
Steps:
1. Armed filter, user stop, kill the process.
2. Hold the port the 1.0 build bound (8964) so a build that still bound a fixed port would fail: `su -c "nc -l -p $R5_PORT"` in the background. A current build picks a port the OS chooses, so the filter must come up anyway, on a port of its own; that is what R5 now checks. The stale-start race R5 used to provoke needs another trigger (a `kill -9` of a `ytfocus-tun` thread, by hand).
3. Boot start. Wait 6 s.
4. `adb logcat -d -s YTFocus | grep -iE "stale|a tearDown ran while this start was opening"`, then the alarms.
5. Kill the `nc`. Wait 60 s.
Expect: the log shows the stale start, a retry alarm is pending (about 20 s), and after the port is free the filter comes up by itself.
SKIP if: the log shows no stale start (a bind failure may fail the start normally, which already retries). Second race by hand: send the boot start and `kill -9` a tun thread (`ps -T -p <pid>`, thread name `ytfocus-tun`).
FAIL if: a stale start leaves no alarm, or the filter does not return.
Cleanup: the `nc` is killed by pid.

## R6. Two hundred Stop and Start cycles around a link change
Why: a rebuild thread (link change, browser change) or the crash-recovery thread checks that its run is still current, then tears down. A Stop and a Start between the check and the teardown used to let it end the new run. The JVM model covers the ordering. Only a device shows the real timing and any other thread that tears down without a run number.
Steps: filter running, then 200 times: `svc wifi disable`, 0.1 to 0.3 s, user stop, 0.01 to 0.09 s, user start, 0.1 to 0.3 s, `svc wifi enable`, wait 3 s and check the filter is running. After the loop wait 2 minutes and check again (`dumpsys activity services $P`, and the Status page).
Expect: the filter is running after every Start, the log shows `start: accept` and no `tearDown` after it before the next Stop.
Record: cycles with the filter off after the last Start, and the count of `tearDown already done for this run` lines (the gate refusing a stale caller).
FAIL if: any cycle ends with the filter off, or it is not running after 2 minutes. Before the fix a stale thread could end the new run and the filter stayed off until the next watchdog tick.
Cleanup: `svc wifi enable`.

## R7. Origin sockets after a Stop
Why: a stopped proxy used to leave up to 32 idle TLS origin sockets open until the garbage collector ran. The JVM test covers the pool. Only a device shows the descriptor count.
Steps: ten times: user start, open four pages in the browser (YouTube mobile, a YouTube feed, example.com, wikipedia.org) with `am start -a android.intent.action.VIEW -d <url> $BROWSER`, read `ls /proc/<pid>/fd | wc -l` as root, user stop, wait 2 s (no extra GC), read it again.
Expect: the count after each Stop returns to the idle baseline and does not grow across the cycles.
Record: the count after the first and the last Stop.
FAIL if: the count after the last Stop is more than 8 above the first. Before the fix it grew by up to 32 per cycle until a GC ran. The threshold 8 is a guess: adjust it after the first real run.
