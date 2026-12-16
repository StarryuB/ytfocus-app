tools/ registry (only the entries added by the publish checklist lane; the rest are described in their file headers)

filters-publish-check.py       Run BEFORE signing or publishing a new filters.json. Exit 0 = ok, 1 = problems (one FAIL line each).
                               python3 tools/filters-publish-check.py CANDIDATE [--bundled FILE] [--live FILE] [--floor N] [--presets-kt FILE] [--quiet]
                               Checks: version above 13 (or --floor) and above the live published version; JSON parses; size under 1,000,000 bytes;
                               every required selector group non-empty and each selector well formed; css { } balanced (same algorithm as
                               FilterList.cssBalanced); version not above 900000 and not more than 1000 over --live; preset limits and unique ids; no user-hostile keyword (plain keyword under 3 characters,
                               =word or ^prefix under 2); every keyword also in Presets.kt; the bundled copy is byte-identical to the candidate.
filters-publish-check-test.py  Mock test of the above (39 cases). Run by tools/run-parity.sh.

filters/app-parse-model.py      Port of FilterList.parse (read from the Kotlin, not the app). filters-publish-check.py runs it: a list it refuses is not signed.
filters/hostile-inputs-test.py  133 hostile inputs (nesting, sizes, numbers, unicode, selectors, css): app model verdict vs maintainer gate. Fails if the gate passes what the app refuses.
filters-publish-check-test.py  Mock test of the above (24 cases). Run by tools/run-parity.sh.
docref-lines-check.py          Docs that name a Kotlin file:line pin vs the real line (--auto-sym follows symbol renames). Run at the re-anchor step at the end of the chain; fix real drift, keep marked false positives.
Scripts in tools/. Run each from the repo root (the folder with README.md, docs/ and app/).
Needs: node for the .js files, python3 for the .py file, nothing else to install except jsdom where noted.
run-node-checks.sh: runs all the checks below in one go and ends with one line, "OK n" or "FAIL n" (n = checks that ran). Needs JSDOM_PATH set to the jsdom folder, and NODE_PATH set to the node_modules folder containing it (inject-perf-test.js and inject-perf-broken-test.js require jsdom by bare name). A run with fewer than NODE_CHECKS_MIN checks (default 1) is a FAIL, so an empty root cannot read as green; pin NODE_CHECKS_MIN to the real count in CI. When the env var is unset the floor comes from tools/NODE_CHECKS_MIN.pin (currently 380, the number `sh tools/run-node-checks.sh --list .` prints on this tree; it read 326 when measured on 2026-12-11 at 432e5cc8 and the checks added since raised the count); a pin file that exists but holds no number is a FAIL (never a silent floor of 1); without the pin file the floor is 1, and node-checks-pin-test.js turns a deleted pin red.
  CI runs the checks in shards instead of one long job: NODE_CHECKS_SHARD=i NODE_CHECKS_SHARDS=n takes every check whose index in the
  list is i-1 mod n, and --list prints that list so the CI coverage job can prove the shards together ran every check once. A shard
  holds a fraction of the suite, so the floor above is off in a shard run and the coverage job owns the pin; set NODE_CHECKS_MIN
  explicitly if you want a floor in a shard. NODE_CHECKS_NAMES=FILE records the checks a run took, NODE_CHECKS_TIMING=1 prints each
  check's duration. tools/node-checks-shard-test.js pins that split.
gradle-shard-classes.py: splits the JVM suite the same way for CI: every top-level class/object under app/src/test/java goes to one
  shard, balanced by @Test count, and --verify (with --names-glob and --results-dir) proves after the run that every class ran once.
  tools/gradle-shard-test.js pins it. The Gradle Test block itself is untouched (maxParallelForks stays 1: process-wide relay state).
  JSDOM_PATH=/path/to/node_modules/jsdom sh tools/run-node-checks.sh
docs-numbers-test.js: numbers repeated in several docs equal the constants in app/src/main. Text only. node tools/docs-numbers-test.js
doc-sim.py: stand-in for the Gradle doc tests (parity, UI quotes, history mark, wording, toggles, claims, README vs code). Not the real tests. python3 tools/doc-sim.py
page-visible-footprint-test.js: what a YouTube page script can see of YTFocus (jsdom, synthetic secrets). Needs JSDOM_PATH.
oracle-probe-model.js: model of how many fake-card probes recover a keyword list (jsdom, synthetic). Needs JSDOM_PATH.
app/src/test/topics-dom-test.js and keyword-exposure-dom-test.js: jsdom page tests. Need JSDOM_PATH and fixture files that are only in a full checkout (filters/filters.json, tests/dom-regression/fixtures).
A check that needs a missing fixture FAILs, unless its name is in tools/node-checks-fixture-allowlist.txt (empty); an allowed one prints SKIP-FIXTURE: that is not a pass.
doc-sim.py reads app/build.gradle.kts, filters/filters.json and TESTING.md when they exist; without them those three checks print SKIP.
Exit code: 0 when nothing failed, 1 when a check failed. None of these is Gradle and none compiles Kotlin.
Known reds on a bare z20 tree are listed in the report that came with each patch; read it before trusting a red or a green.
gradle-pins-test.js: app/build.gradle.kts and app/proguard-rules.pro: release minify and shrink on, proguard file exists and does not switch shrinking off, no debuggable flag, signing secrets only from the environment, and no reflection on an app class (a new one needs a keep rule). Text only. node tools/gradle-pins-test.js
Add a new tools/*-test.js and it is picked up by run-node-checks.sh by name.
For the real result run the Gradle unit tests; see TESTING.md.
broken-input-sweep.sh: breaks one input (empty, truncate, delete or garbage) on a throw-away copy of the tree and runs every test that mentions that file: each must FAIL, one that stays green is printed SURVIVES (vacuous for that input). A test that already fails on the intact copy is PRE-FAIL. --allow FILE lists accepted survivors as "input|mode|test" with a reason comment. bash tools/broken-input-sweep.sh --input filters/filters.json --break empty. Test: node tools/broken-input-sweep-test.js (mock repo).
publish-gate.js                The gate for syncing this repo to the public snapshot: scans the export tree (or only what differs from --compare), decompresses every .gz before scanning, scans git commit metadata, and exits 1 on any finding (2 on a usage or read error). Not a test.
                               node tools/publish-gate.js --tree DIR --private-sha SHA [--public-sha SHA] [--compare DIR] [--manifest FILE]   See docs/PUBLISH_GATE.md
publish-gate-test.js: proves the gate bites: plants a fake number, a build-box path inside a .gz, a token shape, a build output, a broken fixture and a changed file under --compare in throw-away trees and requires a non-zero exit; also requires the gate, this test and docs/PUBLISH_GATE.md to scan clean. node tools/publish-gate-test.js
