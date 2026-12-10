#!/bin/bash
# Release-candidate node gate: needs the real captured pages (RealDataPresenceTest fails without them), then every node test, then the timing probe alone.
# Usage: bash tools/run-rc.sh   (from anywhere). Exit 1 on any failure. No network, relative paths, jsdom through JSDOM_PATH.
cd "$(dirname "$0")/.."
export YTF_REQUIRE_REAL=1
export PARITY_MIN_PASS=395   # pinned: the number of gates the RC run must pass (all of them, none skipped under PARITY_STRICT_SKIP); a caller's PARITY_MIN_PASS is overwritten here, not honored
export PARITY_STRICT_SKIP=1   # a test that says SKIPPED: is a failure in the release gate
export YTF_FILTERS_REPO=${YTF_FILTERS_REPO:-/data/ytfocus/pub-filters}   # clone of ytfocus-filters for dry-run-release-test.js (without it the test says SKIPPED:, which fails the gate here through PARITY_STRICT_SKIP)
real=${YTF_REAL_DIR:-/data/ytfocus}
if ! ls -d "$real"/real* >/dev/null 2>&1; then echo "RC FAILED: no $real/real* directory (real captured pages)"; exit 1; fi
if [ -z "$(find "$real"/real* -type f 2>/dev/null | head -1)" ]; then echo "RC FAILED: $real/real* has no files (empty capture dirs would make the real-data tests skip)"; exit 1; fi
bash tools/run-parity.sh || exit 1

# The timing probe runs alone and only on a quiet machine (1-minute load average below 4): up to 3 tries, 30 s apart, then FAIL (never SKIP).
tries=0
while :; do
  load=$(awk '{print $1}' "${RC_LOADAVG_FILE:-/proc/loadavg}" 2>/dev/null || echo 0)
  if awk -v l="$load" 'BEGIN{exit !(l < 4)}'; then break; fi
  tries=$((tries+1))
  if [ $tries -ge 3 ]; then echo "FAIL tools/dom-perf-test.js (machine too busy: load $load, not below 4 after 3 tries; not skipped)"; echo "RC FAILED: tools/dom-perf-test.js"; exit 1; fi
  echo "load $load is 4 or more; waiting 30 s before dom-perf (try $tries of 3)"; sleep 30
done
out=$(timeout "${PARITY_TIMEOUT:-180}" node tools/dom-perf-test.js 2>&1); rc=$?
# same verdict rules as run-parity.sh: non-zero exit, FAIL / not ok line, empty output, "ran 0 cases" / "0 pass", a SKIP line or an (indented) SKIPPED: line all fail the RC gate (a probe that ran nothing must not read PASS)
why=""
[ $rc -ne 0 ] && why="rc=$rc"
echo "$out" | grep -qE '^\s*(FAIL|not ok)' && why="$why FAIL line"
[ -z "$(echo "$out" | tr -d '[:space:]')" ] && why="$why empty output"
echo "$out" | grep -qiE '(^|[^0-9])ran 0 cases|(^|[^0-9])0 pass(ed)?([^a-z]|$)|^\s*SKIP([^P]|$)' && why="$why ran nothing or skipped"
echo "$out" | grep -qE '^\s*SKIPPED:' && why="$why SKIPPED"
if [ -n "$why" ]; then echo "$out" | grep -E '^\s*(FAIL|SKIP)' | head -3; echo "FAIL tools/dom-perf-test.js ($why, load $load)"; echo "RC FAILED: tools/dom-perf-test.js"; exit 1; fi
echo "PASS tools/dom-perf-test.js (alone, load $load)"
echo "RC ALL PASS"
