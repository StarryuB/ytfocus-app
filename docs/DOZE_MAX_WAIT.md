# Longest wait before the filter is back, by restart path

Companion to DOZE_PATHS.md. It adds the number the code sets for each restart alarm and the longest the filter can stay off once the system slot is added. Read from Watchdog.kt and the Android pages named in DOZE_PATHS.md. Not run on a phone, not measured. The system slot figures (nine minutes in the Android guide, "such as 15 minutes" in the AlarmManager reference) are quoted from those pages, not from this repo.

## Delay the code asks for

| Path | Constant or rule | Delay asked |
| --- | --- | --- |
| Crash or rebuild restart | `RESTART_MS`, or the back-off delay when the service already went down more than once (the larger of the two) | 3 s, later up to 10 min |
| Task removed restart | `TaskRemovedPolicy.SOON_MS` | 5 s |
| Boot or app update, start refused | `BOOT_RESTART_MS`; 60 s when no browser is installed | 20 s, or 60 s |
| Service down, first tick | `WatchdogBackoff.delayMs` with `INTERVAL_MS` | 60 s |
| Service down, later ticks | 1, 2, 4, 8 minutes, then `MAX_MS` | up to 10 min |
| Service down with "Block connections without VPN" | lockdown keeps `INTERVAL_MS` | 60 s every time |
| Service running | healthy tick | 5 min (60 s in lockdown) |

## Longest time the filter stays off

The alarm is `setExactAndAllowWhileIdle`, or `setAndAllowWhileIdle` when exact alarms are off. In Doze either one fires at the next allowed slot, so the longest wait is the delay asked plus one system slot.

| Situation | Longest wait by this reading | Who limits it |
| --- | --- | --- |
| Screen on or device not idle, exact alarm | the delay asked, plus a few seconds | the code |
| Doze, crash or task removed restart | 3 s or 5 s, then 9 to 15 min | the system |
| Doze, boot restart refused | 20 s, then 9 to 15 min | the system |
| Doze, down ticks after the first | up to 10 min, then 9 to 15 min: about 25 min in the worst case | the code and the system |
| Doze, exact permission off (API 31 and 32) | the same, and the inexact alarm can be later again | the system |
| Restricted standby bucket, app not the user's VPN | one alarm per day | the system |
| Battery saver on, service killed | not read from the repo. The pages say Battery saver defers ordinary alarms and limits background work. Allow-while-idle alarms are the kind this app uses, so the wait should match the Doze row. Low confidence | the system |
| Battery saver on, service running | no restart is needed: a foreground service keeps running | none |

The 25 minute figure is the sum of the 10 minute cap and the 15 minute slot. It is an upper bound under the worst reading, not a measured delay.

## What the app does about it

- With "Block connections without VPN" the down tick never backs off, so a lockdown user waits one slot per attempt, not 10 minutes plus a slot.
- While the filter is off the browser connects directly and unfiltered. Nothing in the app can move the system slot.
- The battery exemption in Setup helps traffic during Doze, not the alarm slot.

## Gaps

None that a code change fixes with certainty. Open item: the real delay under a VPN foreground service is not measured (RIG_EXTRA_CHECKS.md R4, RC_CHECKLIST.md A4). Confidence: high that the delays asked match the constants, medium on the system slot figures, low on Battery saver.
