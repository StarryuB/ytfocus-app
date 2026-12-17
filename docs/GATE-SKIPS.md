# Gate skips

Every place where a test or a script can skip instead of run. A skip is not a pass: the run must say so out loud, and each one is listed here with a reason. `tools/skips-documented-test.py` (part of `tools/run-parity.sh`) fails when a skip site is not in this table, when the count in a row is wrong, when a row has no class or reason, or when `tools/check-test-skips.py` allows a file that has no skip call. Add the row in the same commit as the new skip.

Classes:

- valid: the skip is the right behaviour on a machine that lacks the thing (root user, a JVM without TLS 1.3, no Pillow). Nothing to do.
- enable: the test is meant to run and today it is off or silent. Someone has to turn it on or decide.
- dead: the skip can never fire in this tree, or the allowance has no skip behind it. Remove it when touching the file.

Last measured on the merged tree af876c7e (Kotlin not compiled or run; counts are from the text).

## JVM tests (app/src/test)

| File | Sites | Class | Why, and what to do |
| --- | --- | --- | --- |
| `app/src/test/java/com/ytfocus/app/proxy/DestGateRedTest.kt` | 4 | enable | Four @Ignore: the DEST_GATE behaviour is not implemented; the rig Sec-Fetch-Dest measurement is done (z15, see docs/DEST_GATE_EVIDENCE.md), and the allow/deny decision itself is still pending. The branch named in the reason does not exist on the remote. Needs the owner's or the coordinator's decision: implement and drop the @Ignore, or delete the four tests. |
| `app/src/test/java/com/ytfocus/app/RealData.kt` | 1 | valid | The shared helper every real-data test calls. It skips only when a capture is absent and the run did not declare `YTF_REQUIRE_REAL=1`; the reason it prints names `YTF_REAL2_DIR` and both variables, and a run that declares captures it does not have is RED, not skipped. Gradle counts it as skipped and never as a pass, and the skip ceiling keeps a run without captures from reading as green. |
| `app/src/test/java/com/ytfocus/app/inject/RealDataPresenceTest.kt` | 1 | valid | The presence guard for the skips above. With neither `YTF_REQUIRE_REAL=1` nor `YTF_NO_REAL=1` set it skips with a reason naming both variables, because a correct tree on a machine without the captures is not a code fault; the declaration check itself still runs, and a run that claims captures it does not have, or says it has none while carrying them, is RED. |
| `app/src/test/java/com/ytfocus/app/proxy/ProxyRelayBenchTest.kt` | 1 | valid | Opt-in throughput bench, runs only with YTF_BENCH set. Not a correctness test. |
| `app/src/test/java/com/ytfocus/app/proxy/ProxyBindTest.kt` | 2 | valid | Two `assumeTrue` in the LAN probe: a host with no non-loopback IPv4 address, or one that cannot reach its own LAN address (a wildcard listener there is refused), cannot run that check and says so inline instead of passing. The address assertions themselves never skip. |
| `app/src/test/java/com/ytfocus/app/proxy/TlsEdgeOracleTest.kt` | 2 | valid | Assume on the TLS protocol versions this JVM supports (a protocol the JDK lacks cannot be tested). The reason is printed inline. |
| `app/src/test/java/com/ytfocus/app/data/SettingsStoreHostileTest.kt` | 3 | valid | Three `assumeTrue` on a read-only folder or file really blocking the write (`readOnlyDirIsEnforced`): root ignores file permissions, so the test cannot fail there and says so inline. Runs on the normal-user build machine. |
| `app/src/test/java/com/ytfocus/app/inject/FileWritersHostileTest.kt` | 2 | valid | Skips when the process is root, because root ignores file permissions. The build machine runs as a normal user (rig-a: uid 1000), so they run there. |
| `app/src/test/java/com/ytfocus/app/proposal/SilentCasesProposalRedTest.kt` | 2 | enable | Two @Ignore: the silent cases that are still open (a failed prefs write is only logged; a screen may show a saved state after a failed write). The Add-topic case closed 2026-12-17 and now runs. |
| `app/src/test/java/com/ytfocus/app/inject/ContinuationReplayTest.kt` | 2 | valid | Assume the rig-only continuation capture directory (and the watch-related capture subdirectory) is present (override -Dytf.continuation.capture=PATH); the reason is printed inline and the tests run unchanged where the fixture exists. |
| `app/src/test/java/com/ytfocus/app/inject/ContinuationAuditTest.kt` | 1 | valid | Assume the rig-only continuation capture directory is present (override -Dytf.continuation.capture=PATH); the reason is printed inline and the test runs unchanged where the fixture exists. |
| `app/src/test/java/com/ytfocus/app/inject/FilterResetFailureTest.kt` | 2 | valid | Assume a read-only folder really blocks the delete and the copy (Perms.createBlocked: skips as root, and a refused create counts as blocked instead of throwing); root ignores file permissions. Runs on the normal-user build machine. |


## Node tests and scripts

| File | Sites | Class | Why, and what to do |
| --- | --- | --- | --- |
| `tools/vi-length-risk-test.js` | 1 | valid | Prints SKIPPED: when Pillow is not installed (vi-length-risk.py imports it); `tools/run-parity.sh` counts it as skipped, never as a pass, and `PARITY_STRICT_SKIP=1` (run-rc.sh) makes it a failure. Install Pillow to run it. |
| `tools/parity-skip-ok-test.js` | 1 | valid | Pins the SKIPPED: contract itself; its skip site is the pattern text it checks, not a real skip. |
| `tools/run-parity-skips-test.js` | 1 | valid | Same: pins the runner skip counting; the site is pattern text. |
| `tools/run-rc.sh` | 3 | valid | The RC gate's own verdict rules for the timing probe: the lines test its output for SKIP / SKIPPED: and fail the gate on them. Pattern text, not a skip. |
| `tools/gate-failloud-test.js` | 3 | valid | Fixture text: stub test outputs that say SKIPPED: to prove run-parity.sh and run-rc.sh fail on them. Pattern text, not a skip. |
| `tools/dry-run-release-test.js` | 1 | enable | Prints SKIP (and fails the parity gate) when no ytfocus-filters clone is found. Set YTF_FILTERS_REPO; `tools/run-rc.sh` defaults it. |
| `tools/filters/dry-run-release.sh` | 1 | enable | The script behind the test above: exits 2 with SKIP when YTF_FILTERS_REPO has no clone. |
| `tools/privacy-claims-test.js` | 1 | dead | The SKIP branch for a tree without app/build.gradle.kts. Every tree of this app has the file, so it never fires. |
| `tests/dom-regression/compare-aria.mjs` | 1 | valid | Skips one page when its fixture file is absent. Not part of `tools/run-parity.sh` (the name has no -test). |
| `tools/run-node-checks.sh` | 1 | valid | Fails a check whose input file the checkout lacks, unless the name is in tools/node-checks-fixture-allowlist.txt (empty); an allowed one prints SKIP-FIXTURE. It is not a pass and the script says which file. |
| `tools/run-a11y-checks.sh` | 2 | valid | A check file that is not on this branch is SKIP and does not fail the run; the summary line counts it. |
| `tools/doc-sim.py` | 0 | dead | The row said 1; the scanner finds no skip line in the file now, so the entry is dead. The simulation still lists what it could not run, it just does not print a line the scanner matches. |
| `tools/runcss.py` | 1 | valid | Lists the CSS checks the Chromium engine could not run, one line each, with the count in the summary. |
| `tools/rig-extra.sh` | 8 | valid | A rig check prints SKIP (exit 20) with the missing precondition: filter not up, no nc on the device, long check without R4_RUN=1, and so on. The summary shows it. |
| `tools/run-python-gates.sh` | 2 | valid | Its `skip_gate` prints SKIPPED with the reason for a gate that cannot run on this tree, and the skip has to be named in SKIP_HERE, so an expected skip cannot cover a gate that silently did not run. |
| `tools/changelog-truth.py` | 2 | valid | Prints SKIPPED and exits 3 when BASE (the 1.38 commit) is not in this history, which is every squashed public snapshot; `tools/run-python-gates.sh` counts exit 3 as SKIPPED, never a pass, and a BASE that resolves with a cited SHA that does not stays red. |
| `tools/es-layout-audit.py` | 1 | valid | Prints SKIP and exits 0 when Pillow is missing or was built without raqm (the text layout engine the measurement needs): the line names what is missing, and no measurement is reported. Not part of `tools/run-parity.sh`. |
| `tools/release/gates.sh` | 2 | valid | `skip_gate` records a gate that did not run as SKIP, never PASS, and the summary line prints `SKIPPED=`; `--allow-skip <gate>` has to name the gate, so an expected skip cannot also cover a gate that silently did not run. |
| `tools/rig-vi-en-audit.py` | 1 | valid | A screen whose app state is missing (VPN up, a deleted topic, a fresh install) is reported SKIPPED with the reason, never faked as captured. |
| `tools/run-parity.sh` | 5 | valid | The runner itself: it prints SKIP for the live timing probe (run it with --live or through `tools/run-rc.sh`), prints SKIPPED for a test whose output has a line starting with "SKIPPED:", lists SKIPPED-ENV lines and counts them apart from passes (PARITY_STRICT_SKIP=1, set by `tools/run-rc.sh`, makes a skip a failure), and fails a test that prints SKIP. |
| `tools/broken-input-sweep.sh` | 1 | valid | Prints SKIP and exits 0 when no test mentions the given base name; the line says which base had no coverage. |

## Allowances with no skip behind them

| File | Sites | Class | Why, and what to do |
| --- | --- | --- | --- |
| `app/src/test/java/com/ytfocus/app/proxy/ChunkChargeLateTest.kt` | 0 | dead | Was in the WHITELIST of `tools/check-test-skips.py`; the file has no skip call. Entry removed. |
| `app/src/test/java/com/ytfocus/app/inject/GridShelfInaptTest.kt` | 0 | dead | Same: allowed one skip, has none. Entry removed. |
| `tools/json-scan-mention-vector-test.js` | 2 | enable | Two SKIP lines: the vector and its fixture are ready, but the assertion needs the JVM JSON filter and #72 is not on this tree. The second line names the pre-fix tree it must be red on. Turn it on when #72 lands. |
| `tools/deflate-lying-gzip-vector-test.js` | 2 | enable | Two SKIP lines for #74: the fixtures (a gzip header on uncompressed text, raw deflate, zlib deflate) are proven with zlib in the file, the decode assertion needs the JVM decoder. Turn it on when #74 lands. |
