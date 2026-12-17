# Gates that never run

A gate in this list is wired into the pipeline but cannot pass or fail. A green board does not mean these passed: each one reports SKIP, and some of them SKIP every time. Read the SKIP line as "not checked", never as green. One entry below is closed and kept for its measurement note; its heading says so.

Add a gate here when it is found to skip for a reason that no run can clear, and remove it once a run actually executes it. An entry may also stay after it is gated when the part worth keeping is the measurement method and not the gap: its heading then says closed, names the gate that now runs it, and says why the note is kept (the fd-leak entry below is that one case).

## apk-cert-continuity (release workflow)

- What it would check: the signing certificate of the built APK against the fingerprint recorded in `tools/release/cert-pin.txt`, so a release cannot go out under a different key than the one before it. `tools/release/gates.sh:208 (run_gate apk-cert-continuity)` calls `run_gate apk-cert-continuity apk_cert_matches "$APK" "$CERT_FP_PIN"`.
- Why it never runs: `tools/release/cert-pin.txt` is not in the repo, so the same file falls through to `skip_gate apk-cert-continuity "no certificate pin recorded yet"` (`tools/release/gates.sh:210 (skip_gate apk-cert-continuity "no certificate pin recorded yet")`). Release run 50029013627 reports exactly that line: `apk-cert-continuity SKIP 0s no certificate pin recorded yet`.
- A second reason it cannot run today: the workflow signs with `signing: ephemeral` (the default), and its own step says `ephemeral key in this run: no certificate pin to hold to`. A certificate generated inside the run cannot be held to a pin recorded in the repo. The workflow also passes `--allow-skip apk-cert-continuity`, so the SKIP does not fail the run.
- What would make it run: sign with a stable key, and commit the fingerprint the pack step already prints ("certificate pin for the next release: <sha256>" in the step summary) as `tools/release/cert-pin.txt`.

## fd leak on the relay truncated-body path (JVM tests): closed 2026-12-17, now gated

Kept here because the measurement method is the part that is easy to get wrong.

- The gate: `RelayFuzzTest.aTruncatedBodyOnAHeldAnswerClosesTheOriginSocketInsteadOfAbandoningIt`.
- How it measures: the origin answers a document request with `text/html` over HTTP/1.0, so the body takes the buffered path that holds the early return; it then calls `shutdownOutput()` so the relay sees the body truncated, keeps the socket and reads from it. `-1` means the relay closed the connection, a timeout means the socket was abandoned. No descriptor counting, no dependence on GC, no counter added to production code.
- It has teeth: with the fix removed the case fails with `read=-2 (still open)`; with the fix it passes.
- Why counting descriptors cannot be the measurement: the JVM reclaims a dropped Socket's descriptor through a Cleaner, so a real leak settles back to baseline and reads as clean. An fd-count assertion stayed green with the fix removed, which is why it was withdrawn.
- Without `shutdownOutput()` the relay never sees the truncation: it waits, logs "Read timed out" twice and takes the 502 path, so the case would not measure what its name says.

## postmerge-check.sh step 4 (JVM tests)

`tools/postmerge-check.sh` step 4 runs only where gradle and `local.properties` exist. Three SKIP doors, and none of them is red:

- `YTF_PM_SKIP_JVM=1`
- no `local.properties` in the worktree
- no gradle at `$GRADLE`

On a machine without a JDK the script reports `0 red` while one of its five steps never ran. The SUMMARY line names the skip (`skipped: jvm(no local.properties)`), but the `0 red` reads as five green steps unless you know.

CI does not run `postmerge-check.sh` at all: no workflow and no runner calls it. `grep -rn "postmerge-check" .github/ tools/` names the script itself and `tools/postmerge-refs-test.js`, which reads the script without running it. So this step has no automatic gate. JVM coverage for merges comes from the rig's full-suite pre-flight, not from this script.

The other four steps are not a gap: they duplicate `run-node-checks.sh` and `run-python-gates.sh`, which CI does run, so wiring the whole script into CI would run them twice.

Do not turn the three SKIP doors red. That would make the script unusable on a machine without a JDK, and people would set `YTF_PM_SKIP_JVM=1` to get past it, which is the opposite of what the gate is for. A loud, named SKIP in the SUMMARY is enough, as long as it is written down here.

## postmerge-check.sh: the files its steps call are not checked to exist

Each step runs other scripts by path, and until 2026-12-17 no gate or test read the script to see whether those paths were in the tree. A step can therefore call a file that was deleted months ago and keep calling it, and the only thing anyone notices is a step that fails every time. That is how the doc gates step ended up calling the Vietnamese doc-quote pin, a test that is not on main at all: it lives only on the `demo/*` branches, and the four files of that pin were deleted with the other Vietnamese documents. None of the five is named here on purpose: docs-links-test reads every repo path in a doc, inside backticks and inside code blocks too, as a path that has to exist, so naming a deleted file turns this page red. The step could only fail, so it read as broken and would have been ignored. The line was removed on 2026-12-17 and the five gates that remain are green (`tools/postmerge-check.sh:81 (python3 tools/doc-sim.py)` is the first of them).

`tools/postmerge-refs-test.js` now reads the script, drops comment lines, and requires every `tools/*.js|.py|.sh` path it names to exist, with a floor on how many refs it found so an empty match cannot pass. It runs from `tools/run-node-checks.sh`. What it does not cover: a path built at run time from a variable, and whether the arguments a step passes are still the right ones.
