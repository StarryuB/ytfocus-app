#!/bin/sh
# The python gates of tools/run-parity.sh, on their own, so a CI job can run them.
# tools/run-parity.sh runs these between the node tests; CI ran only tools/run-node-checks.sh, so none
# of them ever ran there: six were red on the tree while CI was green (2026-12-15).
# A gate that cannot run here says SKIPPED with the reason and is never counted as a pass; the skip has
# to be named in SKIP_HERE below, so an expected skip cannot also cover a gate that silently did not run.
# Exit 1 if any gate fails, or if a skip is not the expected one.
cd "$(dirname "$0")/.." || exit 2
pass=0; fail=0; skip=0; failed=""
run() { # name command...
  name=$1; shift
  out=$("$@" 2>&1); rc=$?
  if [ $rc -eq 0 ]; then pass=$((pass+1)); echo "PASS  $name  $(printf '%s' "$out" | tail -1 | cut -c1-110)"; else
    fail=$((fail+1)); failed="$failed $name"
    echo "FAIL  $name (exit $rc)"; printf '%s\n' "$out" | tail -6 | sed 's/^/      /'
  fi
}
skip_gate() { # name why
  skip=$((skip+1)); echo "SKIPPED  $1 ($2)"
}
# Gates that cannot run on the public snapshot, with the reason. One line each: name|why.
SKIP_HERE="changelog-truth|the public snapshot is one squashed commit, so every SHA CHANGELOG.md cites is gone from the history; run it in the private tree, where the commits exist
changelog-truth-self-test.py|its baseline assertion needs the same commits as changelog-truth"
skips_for() { # name -> why, or empty
  printf '%s\n' "$SKIP_HERE" | while IFS='|' read -r n w; do [ "$n" = "$1" ] && printf '%s' "$w"; done
}
maybe_skip() { # name
  w=$(skips_for "$1")
  [ -n "$w" ] && { skip_gate "$1" "$w"; return 0; }
  return 1
}
run check-test-skips.py        python3 tools/check-test-skips.py
run skips-documented-test.py   python3 tools/skips-documented-test.py
run check-node-asserts.py      python3 tools/check-node-asserts.py
run check-gradle-test-config.py python3 tools/check-gradle-test-config.py
run check-r8-reflection.py     python3 tools/check-r8-reflection.py
run check-src-pins.py          python3 tools/check-src-pins.py --check
run check-src-pins-test.py     python3 tools/check-src-pins-test.py
run doc-line-refs-test.py      python3 tools/doc-line-refs-test.py
run doc-line-refs.py           python3 tools/doc-line-refs.py --check
run probe_lint.py              python3 tools/rig-qa/probe_lint.py
run probe_lint-self-test.py    python3 tools/rig-qa/probe_lint.py --self-test
run filters-publish-check-test.py python3 tools/filters-publish-check-test.py
run check-gates-test.py        python3 tools/check-gates-test.py
run jvm-list-check.py          python3 tools/jvm-list-check.py
run jvm-list-check-self-test.py python3 tools/jvm-list-check.py --self-test
run coverage-map-self-test.py  python3 tools/coverage-map.py --self-test
run coverage-map.py            python3 tools/coverage-map.py --check
maybe_skip changelog-truth || run changelog-truth.py python3 tools/changelog-truth.py
maybe_skip changelog-truth-self-test.py || run changelog-truth-self-test.py python3 tools/changelog-truth.py --self-test
echo "PY-GATES pass=$pass fail=$fail skipped=$skip"
[ $fail -eq 0 ] || { echo "PY-GATES FAILED:$failed"; exit 1; }
echo "PY-GATES OK"
