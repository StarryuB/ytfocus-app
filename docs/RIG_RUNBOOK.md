# Rig runbook (rig "Y")

Written only from what is in the rig scripts (182 files copied from Y, file dates 2026-12-07 16:35; read, not run) and the repo docs. Where a script does not say, this file says "not seen". The scripts live on Y under `/tmp`, `/tmp/fin`, `/data/vpnres`, `/data/tmp`; the repo copies of the QA probes are in `tools/rig-qa/` (see `docs/RIG_QA.md`, `tools/rig-qa/EXPECTATIONS.md`). Other docs: `docs/RIG_TESTS.md`, `docs/RIG_EXTRA_CHECKS.md`, `docs/rig-automation-notes.md`.

## The rig as the scripts see it
- Device: an Android container, adb serial `127.0.0.1:5555`, docker container name `rig-b-android` (`docker exec rig-b-android sh -c ...`). The app user for traffic tests is uid 10089 (`docker exec -u 10089`).
- Browser: Cromite `org.cromite.cromite` (activity `com.google.android.apps.chrome.Main`). CDP: `adb forward tcp:9341 localabstract:chrome_devtools_remote`; other scripts source `/data/tmp/cdp-common.sh` (`cdp_up`, `$CDP_PORT`).
- App: `com.ytfocus.app/.MainActivity`, service `.vpn.YtVpnService`, tun device `tun0`.
- Debug prop: `debug.ytf.mode` (modes a, b, c, full), set with `setprop`; scripts reset it (`instjob.sh` sets it to empty).

## Rules every job follows
1. One job at a time: `/tmp/rig.lock`. Two shapes exist, check the first lines of a script before running it:
   - lock inside: `exec 9>/tmp/rig.lock; flock 9` (job3..job11, heap, qa_lap8/9, qa136*, diag9, topics_z15, ccajob). Run directly, never wrap in another flock (ccajob.sh and job11.sh say so; they use `flock -w 3500`, then print LOCKTIMEOUT).
   - lock by the caller: header says "runs under /tmp/rig.lock" (cspjob, domjob, fault_job*, rigtest*, qab, notifdeny, netcapjob, modesjob via the chains). Run as `flock -w 3000 /tmp/rig.lock bash ./job.sh` as the chain scripts do. The chains (`chain*.sh`, order in their first comment line, e.g. chain3: install134, ttfb14, job6, job11, job19, chrome-ca, mljob4, topics 5A/5B, modes, replay, restore) take the lock per step.
2. Start a job with `bash /tmp/rig_vpn_ensure.sh`; measurement jobs abort when it exits non-zero (tun0 down). It re-taps the Home switch at fixed coordinates (360,308) after setting `font_scale 1.0`, so a job that leaves a different font scale or locale breaks it.
3. End a job with `bash /tmp/rig_vpn_ensure.sh && bash /tmp/rig_state_check.sh <jobname>`. Rule from the coordinator (2026-12-07): force-stopping `com.ytfocus.app` kills the VPN, so every job that force-stops must end like this. Several jobs say "no force-stop, no pm clear, no pref changes".
4. `rig_state_check.sh` prints: version, tun0, the app CA (source of truth: the app's own `files/ca/cert.der`, not the Downloads PEM), self-heals `/data/misc/user/0/cacerts-added/<hash>.0` if missing, and `PREFS-DRIFT` against `/data/tmp/rig-baseline.decoded`.
5. `restore_baseline.sh` force-stops the app, pushes `/tmp/prefs122.b64` as the prefs file, restarts, prints `PREFS MATCH BASELINE (decoded)` or `PREFS STILL DRIFT`, then ensure + state check, last line `RESTORE-BASELINE-DONE`.
6. `lockfix.sh` is a watchdog: if the lock holder pid (from `/proc/locks`) is dead but an adb fork-server still holds an fd on `rig.lock`, it kills that server and restarts it without the fd. That is why adb is started with `3>&- 9>&-` in `rig_vpn_ensure.sh`: a child that inherits fd 9 keeps the lock after the job ended.
7. Install jobs check the apk sha256 first and abort on mismatch (`instjob.sh APK SHAPREFIX VERNAME VERCODE LOG`, `modesjob.sh`).

## Reading a result
- Job log: `/tmp/fin/<name>.txt` (or a `*.log` in `/data/vpnres`, or `/data/shared/ytf-critic/` for fault jobs and T2c). The last line is `DONE` for jobs that write one. `NO-TUN0` before `DONE` means the job aborted without measuring. `LOCKTIMEOUT` means another job held the lock.
- `RES <id> PASS|FAIL|NOT-RUN <detail>` lines (lap8, qa_lap9). `GATE NOT-RUN` or `RES GATE NOT-RUN versionCode=N != 49`: wrong build installed, the whole job skipped (topics_z15, qa_lap9). `RECORD ...` lines are counts, not verdicts.
- `qa136.py` (repo copy `tools/rig-qa/qa136.py`): per page `RESULT <name> first_ok_s=<n> PASS|FAIL`; PASS only means a first OK time was recorded (qa136.py line 37). The other printed fields are information, not asserts; see `tools/rig-qa/EXPECTATIONS.md`.
- Fault rig: `ytf-fault-rig2.sh SCENARIO`, scenarios: ipv6 video-plays vpn-drop doze cromite-kill app-kill app-force-stop net-change ca-removed. Prints PASS/FAIL lines, does not install anything. `fault_job*.sh` wrap it under the lock and write `fault-<scenario>.txt`.

## Job families (what each does, from the scripts)
| Script(s) | What it does |
|---|---|
| `qa_lap9.sh` | z15 gate (versionCode 49): version gate, `lap8.py` (UI), `qa136.py` (pages, fd sampling), logcat RECORD counts, state check. About 22 min, log `/tmp/fin/lap9.txt`. `qa_lap9b.sh` reruns the UI part only. `qa_lap8.sh` about 6 min, `qa136.sh` about 14 min (needs tun0), `qa136b/c.sh` hint fold T1-T3 about 2 min |
| `job3`..`job10`, `job.sh` | tun0 rx/tx byte counters around downloads as uid 10089 vs root (`job6`: `dl.sh`, with `srv.py` as the server); logs `/tmp/fin/tpN.txt` |
| `job11.sh <tag>` | app relay RSS/PSS/threads/fd with 8 parallel uploads then 8 big downloads; `/tmp/fin/tp11_<tag>.txt`, peak sample line |
| `ccajob.sh` | Chrome-CA flow: `tools/rig-ca-flow.sh` on Cromite, log `/tmp/fin/ca_z15.txt`, parsed by `tools/rig-ca-flow-parse.py` |
| `diag9.sh` | read-only diagnosis of the filter: app state, `logcat -s YTFocus`, CA files, then a CDP page check |
| `domjob.sh`, `dump3/4/5job.sh`, `hydrjob.sh`, `hydr2job.sh`, `shelfjob.sh` | DOM dump (`ytf-dom-dump.js`) and shelf probes (en and hl=vi) through CDP into `/data/ytfocus/real5` (domjob). Others not read in detail |
| `modesjob*.sh`, `replayjob.sh`, `netcapjob*.sh`, `ev20*job.sh`, `evjob.sh`, `measjob.sh`, `cspjob.sh`, `probejob.sh` | `modesjob.sh` installs a debug-modes apk (sha-checked), loops `debug.ytf.mode` a,b,c,full through `modes.py`, then reinstalls `ytf-134.apk` (sha-checked). Netcap: QUIC off with the Cromite flag file backed up and restored. The rest: purpose from the name only, not read |
| `rig_device*.sh` | onboarding rig on a fresh first-run state (`pm clear`, no uninstall). v4+ runs the full wizard with the CA install; polite lock (poll `-n`, run last) |
| `rig_repair*.sh`, `rig_fix.sh`, `rig_nav*.sh` | repair/navigation helpers. `rig_repair.sh` waits for `rig.lock` then runs. Headers only, details not seen |
| `soak.sh`, `soak2.sh`, `rigtest*.sh`, `qab.sh`, `flowcap.sh` | `soak.sh`: health sample every 60 s, a browser load every 5 min under the lock (120 s max wait), csv `/data/vpnres/soak.csv`. `soak2.sh`: one short adb call every 10 min for two hours, no lock, `soak3.csv`. `qab.sh` QUIC A/B. Others: headers only |
| `notifdeny.sh` | Android 13+ POST_NOTIFICATIONS denied, filter started, Home must show "Notifications are off". Does not `pm clear` |
| `topics_z15.sh` | gate 49, prefs sha before/after against `/data/tmp/rig-baseline.sha`, then `topics_job5A.sh` |
| `uidump.sh [regex]` | prints text nodes with centres and TAPS the first node whose text/desc matches the regex (case-insensitive). It acts, it does not only read |

## Traps already hit
- `#ytf-js` is gone after load. `injection.js` removes its own script element at start (1a34485e, T15: page JS could read the keywords). A probe that reads `getElementById('ytf-js')` reports false on every page; use `#ytf-css`. `meas.py` reads that element's text and so returns "no #ytf-js (not injected)". The page HTML still contains `id="ytf-js"` (check the response body, as `csp.py` does).
- The CA file name has a hash: `Download/YTFocus-CA-<8 hex>.pem` (first 8 hex of the CA SHA-256; earlier `YTFocus-CA*.pem` are removed first). A script that taps `YTFocus-CA.pem` exactly will not match. The Downloads PEM can also be stale: trust `files/ca/cert.der`.
- `Chứng chỉ HTTPS` became `Chứng chỉ` (EN `HTTPS certificate` became `Certificate`) at z15. Probes that match the old title report "no cert row". `probe_lint.py` finds this.
- logcat: most app logs go through `Dbg`, which writes only for a DEBUGGABLE build. Tags: `YTFocus` (service and tcp), `YTF-PROXY` (ProxyLog), `YTF-CA`, `YTF-TTFB`. A release APK shows nothing for these, so a 0 count is not evidence. `ForegroundServiceDidNotStartInTime` is an Android system line, grep the whole logcat for it.
- Locale and font: `rig_vpn_ensure.sh` assumes `font_scale 1.0`; lap8 is Vietnamese-locale only and rotates the screen (the script header says rotation is restored in `finally`).
- A job that force-stops the app drops tun0. Always finish with ensure + state check.
- A stale lock: if no job runs but `flock` waits, look for an adb fork-server holding `rig.lock` (what `lockfix.sh` handles).
- The lap8 topic rows need a topic named `Programming` or `Lập trình` in the stored prefs, otherwise T1-T3/R2/R3 fail as "topic not found".

## Not seen in the scripts (do not rely on this file for it)
How to bring Y up from nothing, the contents of `/tmp/prefs_decode.py`, `/tmp/prefs122.b64`, `/data/tmp/cdp-common.sh`, `/tmp/job19.sh`, `/tmp/cont/mljob4.sh`, `topics_job5A/5B.sh` (not in the copied set), what the `chain*` numbers 10 to 36 each tested, and which scripts are still in use (all copies are dated 2026-12-07 16:35).
