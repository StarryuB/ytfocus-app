#!/bin/bash
# Runs every node test: tools/*-test.js, tests/dom-regression/*-test.mjs, app/src/test/*-test.js, tests/acceptance/*/*-test.mjs.
# A test fails on non-zero exit, timeout, a line starting with FAIL / "not ok", empty output, "ran 0 cases", "0 pass", or a line starting with SKIP (a test that ran nothing must not look green).
# Usage: bash tools/run-parity.sh [--live]   (from anywhere). Exit 1 if any fail.
# Default skips the timing probe (LIVE below: dom-perf-test.js measures milliseconds, so it is flaky on a busy machine; run-rc.sh runs it alone at the end). --live runs it too.
cd "$(dirname "$0")/.."
export NODE_PATH=${NODE_PATH:-} JSDOM_PATH=${JSDOM_PATH:-}
# jsdom tests do require(process.env.JSDOM_PATH): it must be the jsdom package dir (has package.json), not its parent node_modules. A wrong value makes ~15 tests die with "Cannot find module" and run-parity only logs FAIL (rc=1).
[ -z "$JSDOM_PATH" ] || [ -f "$JSDOM_PATH/package.json" ] || { echo "FATAL run-parity: JSDOM_PATH=$JSDOM_PATH has no package.json (use .../node_modules/jsdom)" >&2; exit 97; }
LIVE=" dom-perf-test.js "
WITH_LIVE=0; [ "$1" = "--live" ] && WITH_LIVE=1
[ -e tests/dom-regression/node_modules/jsdom ] || [ -n "$JSDOM_PATH" ] || bash tools/setup-node-modules.sh || { JSDOM_TESTS=$(grep -l jsdom tools/*-test.js tests/dom-regression/*-test.mjs app/src/test/*-test.js tests/acceptance/*/*-test.mjs 2>/dev/null | wc -l); echo "WARN: jsdom missing (see tools/setup-node-modules.sh); $JSDOM_TESTS jsdom tests will FAIL (not skipped)"; }
# tools/*-test.js do a plain require('jsdom'): they resolve it from NODE_PATH, so give them the repo's own copy (the .mjs tests find it next to themselves)
[ -e tests/dom-regression/node_modules/jsdom ] && case ":$NODE_PATH:" in *":$PWD/tests/dom-regression/node_modules:"*) ;; *) export NODE_PATH="$PWD/tests/dom-regression/node_modules${NODE_PATH:+:$NODE_PATH}" ;; esac
pass=0; fail=0; probes=0; failed=""; skipped=0; skiplist=""
# a failing --list-probes must not read as "no probes" (probes assert nothing and would be counted as passes): fail the run
PROBES=$(python3 tools/check-node-asserts.py --list-probes) || { echo "PARITY FAILED: check-node-asserts.py --list-probes exited non-zero (the probe list is unknown, probes would count as passes)"; exit 1; }
PROBES=" $(echo "$PROBES" | tr '\n' ' ') "
if out=$(python3 tools/check-test-skips.py 2>&1); then pass=$((pass+1)); echo "PASS tools/check-test-skips.py"; else fail=$((fail+1)); failed="$failed tools/check-test-skips.py"; echo "$out"; echo "FAIL tools/check-test-skips.py"; fi
if out=$(python3 tools/skips-documented-test.py 2>&1); then pass=$((pass+1)); echo "PASS tools/skips-documented-test.py"; else fail=$((fail+1)); failed="$failed tools/skips-documented-test.py"; echo "$out"; echo "FAIL tools/skips-documented-test.py"; fi
if out=$(python3 tools/check-gradle-test-config.py 2>&1); then pass=$((pass+1)); echo "PASS tools/check-gradle-test-config.py"; else fail=$((fail+1)); failed="$failed tools/check-gradle-test-config.py"; echo "$out"; echo "FAIL tools/check-gradle-test-config.py"; fi
if out=$(python3 tools/check-r8-reflection.py 2>&1); then pass=$((pass+1)); echo "PASS tools/check-r8-reflection.py"; else fail=$((fail+1)); failed="$failed tools/check-r8-reflection.py"; echo "$out"; echo "FAIL tools/check-r8-reflection.py"; fi
if out=$(python3 tools/check-src-pins.py --check 2>&1); then pass=$((pass+1)); echo "PASS tools/check-src-pins.py"; else fail=$((fail+1)); failed="$failed tools/check-src-pins.py"; echo "$out"; echo "FAIL tools/check-src-pins.py"; fi
if out=$(python3 tools/check-src-pins-test.py 2>&1); then pass=$((pass+1)); echo "PASS tools/check-src-pins-test.py"; else fail=$((fail+1)); failed="$failed tools/check-src-pins-test.py"; echo "$out"; echo "FAIL tools/check-src-pins-test.py"; fi
if out=$(python3 tools/doc-line-refs-test.py 2>&1); then pass=$((pass+1)); echo "PASS tools/doc-line-refs-test.py"; else fail=$((fail+1)); failed="$failed tools/doc-line-refs-test.py"; echo "$out"; echo "FAIL tools/doc-line-refs-test.py"; fi
if out=$(python3 tools/doc-line-refs.py --check 2>&1); then pass=$((pass+1)); echo "PASS tools/doc-line-refs.py"; else fail=$((fail+1)); failed="$failed tools/doc-line-refs.py"; echo "$out"; echo "FAIL tools/doc-line-refs.py"; fi
if out=$(python3 tools/rig-qa/probe_lint.py 2>&1); then pass=$((pass+1)); echo "PASS tools/rig-qa/probe_lint.py"; else fail=$((fail+1)); failed="$failed tools/rig-qa/probe_lint.py"; echo "$out"; echo "FAIL tools/rig-qa/probe_lint.py"; fi
if out=$(python3 tools/rig-qa/probe_lint.py --self-test 2>&1); then pass=$((pass+1)); echo "PASS tools/rig-qa/probe_lint.py --self-test"; else fail=$((fail+1)); failed="$failed tools/rig-qa/probe_lint.py --self-test"; echo "$out"; echo "FAIL tools/rig-qa/probe_lint.py --self-test"; fi
if out=$(python3 tools/filters-publish-check-test.py 2>&1); then pass=$((pass+1)); echo "PASS tools/filters-publish-check-test.py"; else fail=$((fail+1)); failed="$failed tools/filters-publish-check-test.py"; echo "$out" | tail -5; fi
if out=$(python3 tools/check-gates-test.py 2>&1); then pass=$((pass+1)); echo "PASS tools/check-gates-test.py"; else fail=$((fail+1)); failed="$failed tools/check-gates-test.py"; echo "$out"; echo "FAIL tools/check-gates-test.py"; fi
if out=$(python3 tools/jvm-list-check.py 2>&1); then pass=$((pass+1)); echo "PASS tools/jvm-list-check.py"; else fail=$((fail+1)); failed="$failed tools/jvm-list-check.py"; echo "$out"; echo "FAIL tools/jvm-list-check.py"; fi
if out=$(python3 tools/jvm-list-check.py --self-test 2>&1); then pass=$((pass+1)); echo "PASS tools/jvm-list-check.py --self-test"; else fail=$((fail+1)); failed="$failed tools/jvm-list-check.py --self-test"; echo "$out"; echo "FAIL tools/jvm-list-check.py --self-test"; fi
if out=$(python3 tools/coverage-map.py --self-test 2>&1); then pass=$((pass+1)); echo "PASS tools/coverage-map.py --self-test"; else fail=$((fail+1)); failed="$failed tools/coverage-map.py --self-test"; echo "$out"; echo "FAIL tools/coverage-map.py --self-test"; fi
if out=$(python3 tools/coverage-map.py --check 2>&1); then pass=$((pass+1)); echo "PASS tools/coverage-map.py --check"; else fail=$((fail+1)); failed="$failed tools/coverage-map.py --check"; echo "$out"; echo "FAIL tools/coverage-map.py --check"; fi
if out=$(python3 tools/changelog-truth.py 2>&1); then pass=$((pass+1)); echo "PASS tools/changelog-truth.py"; else fail=$((fail+1)); failed="$failed tools/changelog-truth.py"; echo "$out"; echo "FAIL tools/changelog-truth.py"; fi
if out=$(python3 tools/changelog-truth.py --self-test 2>&1); then pass=$((pass+1)); echo "PASS tools/changelog-truth.py --self-test"; else fail=$((fail+1)); failed="$failed tools/changelog-truth.py --self-test"; echo "$out"; echo "FAIL tools/changelog-truth.py --self-test"; fi
if out=$(python3 tools/check-node-asserts.py 2>&1); then pass=$((pass+1)); echo "PASS tools/check-node-asserts.py"; else fail=$((fail+1)); failed="$failed tools/check-node-asserts.py"; echo "$out"; echo "FAIL tools/check-node-asserts.py"; fi
for x in tools/*-test.js tests/dom-regression/*-test.mjs tests/dom-regression/preset-*-test.cjs app/src/test/*-test.js tests/acceptance/*/*-test.mjs; do
  [ -f "$x" ] || continue
  [ "$(basename "$x")" = splice-diff-test.mjs ] && x=tests/dom-regression/splice-diff-run.sh   # 5000 pages in 20 processes of 250 (one process runs out of heap)
  case "$LIVE" in *" $(basename "$x") "*) [ $WITH_LIVE = 1 ] || { skiplist="$skiplist $x"; echo "SKIP $x (live, use --live)"; skipped=$((skipped+1)); continue; } ;; esac
  case "$x" in *.sh) out=$(timeout "${PARITY_TIMEOUT_SPLICE:-600}" bash "$x" 2>&1); rc=$? ;; *) tmo="${PARITY_TIMEOUT:-180}"; [ "$(basename "$x")" = strings-quotes-test.js ] && tmo="${PARITY_TIMEOUT_STRINGS_QUOTES:-300}"   # spawns strings-quotes.py ~160x: 200-250s under load, 180s was too tight
    out=$(timeout "$tmo" node "$x" 2>&1); rc=$? ;; esac
  why=""
  [ $rc -ne 0 ] && why="rc=$rc"
  echo "$out" | grep -qE '^\s*(FAIL|not ok)' && why="$why FAIL line"
  [ -z "$(echo "$out" | tr -d '[:space:]')" ] && why="$why empty output"
  echo "$out" | grep -qiE '(^|[^0-9])ran 0 cases|(^|[^0-9])0 pass(ed)?([^a-z]|$)|^\s*SKIP([^P]|$)' && why="$why ran nothing or skipped"
  # "SKIPPED:" = the test cannot run on this machine and says so (e.g. no ytfocus-filters clone): counted as skipped, neither pass nor fail. PARITY_STRICT_SKIP=1 (run-rc.sh) makes it a failure.
  SKIPPED_HERE=0; echo "$out" | grep -qE '^\s*SKIPPED:' && SKIPPED_HERE=1
  [ $SKIPPED_HERE = 1 ] && [ "${PARITY_STRICT_SKIP:-0}" = 1 ] && why="$why skipped (PARITY_STRICT_SKIP)"
  if [ -z "$why" ] && [ $SKIPPED_HERE = 1 ]; then
    skipped=$((skipped+1)); skiplist="$skiplist $x"; echo "SKIPPED $x ($(echo "$out" | grep -E '^\s*SKIPPED:' | head -1 | cut -c1-120))"
  elif [ -n "$why" ]; then
    fail=$((fail+1)); failed="$failed $x"; echo "FAIL $x ($why)"; echo "$out" | tail -15 | sed 's/^/    | /'   # the last 15 lines of the failing test (a red gate must say why; a green one prints nothing)
  else
    case "$PROBES" in *" $x "*) probes=$((probes+1)); echo "INFO $x (probe: asserts nothing, not counted as a pass)" ;; *) pass=$((pass+1)); echo "PASS $x" ;; esac
  fi
done
echo "PARITY TOTAL pass=$pass fail=$fail probes=$probes skipped=$skipped (probes assert nothing and are not counted; skipped gates did not run)"
[ $skipped -gt 0 ] && echo "PARITY SKIPPED $skipped:$skiplist (not counted as pass)"
# a glob that matched nothing (wrong cwd, missing checkout) must not read as green: this tree has ~145 gates
MINP=${PARITY_MIN_PASS:-390}   # run-rc.sh sets its own pinned value and ignores the caller's PARITY_MIN_PASS
if [ $fail -eq 0 ] && [ $pass -lt $MINP ]; then echo "PARITY FAILED: only $pass gates ran, expected at least $MINP (PARITY_MIN_PASS)"; exit 1; fi
[ $fail -eq 0 ] && echo "PARITY ALL PASS" || { echo "PARITY FAILED:$failed"; exit 1; }
