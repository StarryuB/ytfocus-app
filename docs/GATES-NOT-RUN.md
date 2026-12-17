# Gates that never run

A gate in this list is wired into the pipeline but cannot pass or fail. A green board does not mean these passed: each one reports SKIP, and some of them SKIP every time. Read the SKIP line as "not checked", never as green.

Add a gate here when it is found to skip for a reason that no run can clear, and remove it once a run actually executes it.

## apk-cert-continuity (release workflow)

- What it would check: the signing certificate of the built APK against the fingerprint recorded in `tools/release/cert-pin.txt`, so a release cannot go out under a different key than the one before it. `tools/release/gates.sh:186` calls `run_gate apk-cert-continuity apk_cert_matches "$APK" "$CERT_FP_PIN"`.
- Why it never runs: `tools/release/cert-pin.txt` is not in the repo, so the same file falls through to `skip_gate apk-cert-continuity "no certificate pin recorded yet"` (gates.sh:188). Release run 50029013627 reports exactly that line: `apk-cert-continuity SKIP 0s no certificate pin recorded yet`.
- A second reason it cannot run today: the workflow signs with `signing: ephemeral` (the default), and its own step says `ephemeral key in this run: no certificate pin to hold to`. A certificate generated inside the run cannot be held to a pin recorded in the repo. The workflow also passes `--allow-skip apk-cert-continuity`, so the SKIP does not fail the run.
- What would make it run: sign with a stable key, and commit the fingerprint the pack step already prints ("certificate pin for the next release: <sha256>" in the step summary) as `tools/release/cert-pin.txt`.
