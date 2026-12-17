# Gates that never run

A gate in this list is wired into the pipeline but cannot pass or fail. A green board does not mean these passed: each one reports SKIP, and some of them SKIP every time. Read the SKIP line as "not checked", never as green.

Add a gate here when it is found to skip for a reason that no run can clear, and remove it once a run actually executes it.

## apk-cert-continuity (release workflow)

- What it would check: the signing certificate of the built APK against the fingerprint recorded in `tools/release/cert-pin.txt`, so a release cannot go out under a different key than the one before it. `tools/release/gates.sh:186` calls `run_gate apk-cert-continuity apk_cert_matches "$APK" "$CERT_FP_PIN"`.
- Why it never runs: `tools/release/cert-pin.txt` is not in the repo, so the same file falls through to `skip_gate apk-cert-continuity "no certificate pin recorded yet"` (gates.sh:188). Release run 50029013627 reports exactly that line: `apk-cert-continuity SKIP 0s no certificate pin recorded yet`.
- A second reason it cannot run today: the workflow signs with `signing: ephemeral` (the default), and its own step says `ephemeral key in this run: no certificate pin to hold to`. A certificate generated inside the run cannot be held to a pin recorded in the repo. The workflow also passes `--allow-skip apk-cert-continuity`, so the SKIP does not fail the run.
- What would make it run: sign with a stable key, and commit the fingerprint the pack step already prints ("certificate pin for the next release: <sha256>" in the step summary) as `tools/release/cert-pin.txt`.

## fd leak on the relay truncated-body path (JVM tests)

- What it would catch: an early `return false` in `Http1.kt`'s truncated-body branch (the branch for an origin that closes before its own Content-Length) sits inside the `try`, so it skips both paths that own the origin socket, `pool.giveBack` on the success path and `sock.close()` in the catch. `finally` only releases the body budget and the watchdog, so one descriptor of a dead origin stays open per truncated answer.
- Why there is no gate: no test goes red if that early return comes back. Counting file descriptors on the JVM side does not work as a gate: the JVM reclaims a dropped Socket's descriptor through a Cleaner, so the count settles back to baseline and a real leak reads as clean. The mutant run showed exactly that: with the fix removed and only the fd-count assertion left, the test stayed green.
- How to measure it instead: ask the origin side whether it saw the connection close, rather than counting descriptors on this side. That measurement does not exist yet; when it lands it gets its own bundle.
- State today: the fix is in, and the gap is open. Do not read a green relay fuzz run as proof that this path is covered.
