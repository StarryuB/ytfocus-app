# Rig QA expectations (lap8.py, qa136.py, qa_lap9.sh)

Written for QA to compare against a lap report on APK z15 (6eade2d1, versionCode 49). Source: reading the scripts at lane/qa-probe-fix + static checks with `tools/rig-qa/probe_lint.py`
(run on z15 app + current probes: 87 items, no drift; on z19: 97 items, no drift). Nothing here was run on a device.

"Static" = the strings/ids the check needs exist in the app (probe_lint). "Device" = only a device run can say PASS/FAIL (rendering, rig state, YouTube, timing).
"Runs on z15" = the check is reachable on 6eade2d1 (its strings and commits are present); it does not say PASS.

## lap8.py (UI, uiautomator, VI locale, portrait then landscape)
| ID | Expectation | Kind | Runs on z15 | Note |
|---|---|---|---|---|
| S1 | Home has no skipped-page line with count 0 (`chưa được lọc: 0`, `%1$d`) | Device | yes | string exists (status_page_skipped, shown only for HomeNotice.PAGE_SKIPPED); whether 0 is ever rendered is not proven by code reading |
| S2 | pageSkipped>0 line renders | Device | NOT-RUN always | prints NOT-RUN: rig cannot force it |
| C1 | cert row present, spoken state "Đã cài", a `✓` node | Device | yes (dd2583b in z15) | row title is `Chứng chỉ` since z15 (was `Chứng chỉ HTTPS`), regex fixed in 261fa867; before that fix this printed FAIL "no cert row" |
| C2 | no "Cần chú ý" state at Home | Device | yes | only runs if C1's state nodes exist, else skipped |
| C3 | break the cert, state turns "Cần chú ý" | Device | NOT-RUN always | |
| C4 | transient "Đang kiểm tra" state | Device | NOT-RUN always | |
| C5 | tap cert row opens cert page ("Quay lại" present, still a cert row, not the "Ẩn thành phần trang" page) | Device | yes | `Quay lại` (back_label) is new since 1.38, present in z15 |
| C6 | no `QUIC` text at Home | Static + Device | yes | 66e4407 (QUIC note dropped) is in z15; no QUIC in values-vi or ui/ at z15/z19, so PASS expected. Absence probe, allowlisted in lint |
| K1 | help text "Mỗi dòng một từ khóa" absent at Home | Static + Device | yes | string exists, so the absence is not vacuous |
| R1.pre | tapping "Chặn theo từ khóa" opens keywords page | Device | yes | |
| K2 | fold row "Cú pháp từ khóa" exists, help hidden, value shows `+` | Device | yes | 66e4407 in z15. Else NOT-RUN with "APK lacks 66e4407" |
| K5 | fold row height >= 96 px | Device | yes | |
| K3 | tap fold row shows help | Device | yes | |
| R1 | rotate to landscape keeps keywords page | Device | yes | |
| R4 | help stays open after rotate | Device | yes | |
| K4 | rotate back, tap fold row, help hides | Device | yes | |
| T1 | topic editor fold row: no long hint, `+`, height >= 96 | Device | only if rig has a topic named `Programming` or `Lập trình` | regex widened in 261fa867. VI preset name is `Lập trình`; stored name depends on rig state. Else FAIL "Programming topic not found" = probe/rig state, not app |
| T2 | tap shows hint "Đặt = trước..." | Device | same as T1 | |
| R2 | landscape stays in the topic editor | Device | same as T1 | |
| R3 | hint stays open after rotate | Device | same as T1 | |
| T3 | rotate back, tap folds hint | Device | same as T1 | |
| R6 | rotation settings restored | Device | yes | |

## qa136.py (pages through CDP on port 9341, Cromite, needs tun0)
Per page, every 5 s for 60 s (E6back 30 s): PASS if within the window any of: >=1 visible card, >=1 `ytm-message-renderer`, >=1 visible notice text ("Đã ẩn bởi bộ lọc YTFocus", "Kết quả đã bị ẩn", EN twins), or `#ytf-blocked-notice`.
| Pages | Expectation | Kind | Runs on z15 |
|---|---|---|---|
| E2.0..E2.4 | search "kotlin coroutines" shows cards/notice | Device (YouTube + filter) | yes |
| E1 | search "french" | Device | yes |
| N8vi, N8en | home, hl=vi / hl=en | Device | yes |
| E3.0..E3.2 | a watch page from a kotlin search | Device | yes, needs a `/watch?v=` link on the results page |
| E6back | home again, 30 s | Device | yes |
The printed fields are NOT assertions: `hidden`, `msg`, `blocked`, `empty`, `emptyH`, `notices`, `filtering`, `vid`, `body`, and now `ytfCss`. The old `ytfJs` was informational too, so `ytfJs=false` never made a page FAIL by itself; it only looked like a regression in the log. The card selector (`ytm-video-with-context-renderer`...) is YouTube's DOM, not the app's, and can drift without any app change.

## qa_lap9.sh
| Check | Kind | Runs on z15 |
|---|---|---|
| versionCode gate == 49 | Device | yes (that is z15); anything else = whole job NOT-RUN |
| R7light: fd count last <= first + 8, sampled 15 s | Device | yes |
| RECORD logcat counts (tearDown, stale, ForegroundServiceDidNotStart, start: accept) | Device, not an assertion | yes, but see below |
Logcat caveat: since z15 most app logs go through `Dbg` (FLAG_DEBUGGABLE only); `ProxyLog` uses tag `YTF-PROXY`. On a release APK the counts are partial or 0 because nothing is logged. 81cbc0d0 adds YTF-PROXY and a RECORD line saying whether the APK is debuggable. `ForegroundServiceDidNotStartInTime` is an Android system message (never in app code).

## Other rig scripts (static part only, lint clean at z15 and z19)
tools/rig-extra.sh, rig-ca-flow.sh, rig-ca-flow-parse.py, rig-forge-stats.sh and /tmp/rig_vpn_ensure.sh (on the Y/rig-a host, present) reference: components `.MainActivity`, `.vpn.YtVpnService`, `.vpn.BootReceiver`; actions `com.ytfocus.app.START/STOP`; tags `YTFocus`, `YTF-CA`, `YTF-PROXY`, `YTF-TTFB`; log texts "isCaInstalled total=", "tcp flow", "proxy replied", "TLS handshake rejected repeatedly", "tearDown already done for this run", "TTFB forge"; no default proxy port (the OS picks one at start; R5 holds the old 8964 on purpose). All found in the app source. These parse logs of a debuggable build only (rig-ca-flow-parse.py says so itself: release build = N/V).
Not reachable from here: a separate machine "Y" with its own /tmp (only /tmp/rig_vpn_ensure.sh exists on this host; /tmp/rig_state_check.sh and /tmp/fin/* do not). Those are not linted.
