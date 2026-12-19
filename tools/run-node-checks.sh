#!/bin/sh
# Runs every Node check in the repo from the repo root: tools/*-test.js, tools/oracle-probe-model.js, app/src/test/*-test.js, and tools/doc-sim.py.
# Last line: "OK n" or "FAIL n" (n = checks run). Fewer than NODE_CHECKS_MIN (default 1) checks is a FAIL: an empty root must not read as green. See tools/README-tools.txt.
# Usage: JSDOM_PATH=/path/to/node_modules/jsdom sh tools/run-node-checks.sh [root]
# inject-perf-test.js and inject-perf-broken-test.js require('jsdom') by bare name: also export NODE_PATH=<the node_modules dir containing jsdom>.
# A check that needs a file the checkout does not have FAILs, unless the name is in tools/node-checks-fixture-allowlist.txt (then SKIP-FIXTURE, not PASS). Exit 1 if any check FAILs.
# Not a compiler and not Gradle. tools/static-kotlin-check.py IS in this tree, with its allow list
# (tools/static-kotlin-check.allow) and its own test, and no runner calls the checker: it is a heuristic run by
# hand. Its test, tools/static-kotlin-check-test.js, is in the list below like every other *-test.js.
#
# Splitting the suite (CI runs the checks in parallel shards; nothing is skipped):
#   --list                     print the checks this root would run, one per line, and exit 0. CI compares the
#                              union of the shard name files against this list, so a check cannot quietly vanish.
#   NODE_CHECKS_SHARD / NODE_CHECKS_SHARDS   run only shard SHARD of SHARDS (1-based). Every check goes to exactly
#                              one shard: index % SHARDS == SHARD - 1 over the same list --list prints. The floor
#                              below then applies to the sum over shards, which the CI coverage job enforces, so a
#                              shard job sets NODE_CHECKS_MIN=0; with SHARDS > 1 and no explicit floor the floor is
#                              off here and the coverage job's pin is the gate.
#   NODE_CHECKS_NAMES=FILE     write every check this run took (the string --list prints) to FILE.
#   NODE_CHECKS_TIMING=1       print "TIME <ms> <check>" for every check, so a CI log carries per-check timings.
mode=run
root=.
for a in "$@"; do
  case "$a" in
    --list) mode=list ;;
    -*) echo "usage: sh tools/run-node-checks.sh [root] [--list]" >&2; exit 2 ;;
    *) root=$a ;;
  esac
done
cd "$root" || exit 2

# The one list both a full run and --list use, in run order.
# Gates whose file name does not match the globs below, so a glob alone would never run them: this list is explicit,
# and tools/gate-registry-test.js fails when a file in tools/ is neither run here nor listed with a reason in
# tools/gates-not-run.txt. Adding a gate means adding it here (or giving the file a -test name).
# generated-inputs-check.py is python, not a node file: it regenerates every generated fixture and doc in a copy of the
# tree and compares. It needs node and jsdom (the selector case) beside python3, so it belongs in the shard job
# that already installs jsdom. It sat outside every runner until 2026-12-18, which is how a fixture drifted from
# its generator and the selector audit lost a row.
EXTRA_GATES="
tools/add-topic-limit-options.js
tools/check-gates-test.py
tools/check-gradle-test-config.py
tools/check-node-asserts.py
tools/check-r8-reflection.py
tools/check-src-pins-test.py
tools/check-test-skips.py
tools/dead-strings-audit.js
tools/dialog-state-audit.js
tools/doc-line-refs-test.py
tools/filters-publish-check-test.py
tools/focus-order-table.js
tools/focus-sequence-model.js
tools/font-scale-measure.js
tools/generated-inputs-check.py
tools/jvm-list-check.py
tools/settings-toggles-persist.js
tools/settings-untouched-drop-bilingual.js
tools/setup-back-nav.js
tools/shortsredir.js
tools/skips-documented-test.py
tools/status-cooccurrence.js
tools/status-page-values.js
tools/strings-audit.py
tools/topics-screen-states.js
tools/empty-error-states-table.js
tools/topics-add-at-limit-red.js
tools/home-tail-audit.js
tools/home-error-actions.js
tools/settings-language-switch.js
"
list_checks() {
  for f in tools/*-test.js tools/oracle-probe-model.js app/src/test/*-test.js; do [ -f "$f" ] && echo "node $f"; done
  # a report script that also asserts: it sat unrun for weeks after the comment strip broke its source slice
  [ -f tests/dom-regression/keyword-syntax-vs-real-titles.mjs ] && echo "node tests/dom-regression/keyword-syntax-vs-real-titles.mjs"
  # The JS side of the Kotlin-vs-JS fixture. It sat unrun for weeks because it lives in tests/ (the glob above only
  # covers tools/ and app/src/test/), so the fixture drifted from the matcher in silence until a Kotlin gate caught it
  # (2026-12-18: "^Nhạc" and "remix!sĩ" still expected the old folded phrase).
  [ -f tests/dom-regression/kotlin-js-fixtures-test.cjs ] && echo "node tests/dom-regression/kotlin-js-fixtures-test.cjs"
  # A box-input report that also asserts. Its slice markers into injection.js died when the normalization region was
  # renamed, so it exited 2 with nothing in CI to see it (2026-12-19: "FAIL slice /* ---------- text normalization");
  # it lives in tests/ and the glob above never reached it. Registered so the next rename is a red check.
  [ -f tests/dom-regression/keyword-box-edge-inputs.mjs ] && echo "node tests/dom-regression/keyword-box-edge-inputs.mjs"
  for f in $EXTRA_GATES; do [ -f "$f" ] || continue; case "$f" in *.py) echo "python3 $f";; *) echo "node $f";; esac; done
  [ -f tools/doc-sim.py ] && echo "python3 tools/doc-sim.py ."
  return 0
}

if [ "$mode" = list ]; then
  list_checks
  exit 0
fi

shards=${NODE_CHECKS_SHARDS:-1}
shard=${NODE_CHECKS_SHARD:-1}
case "$shards" in ''|*[!0-9]*) echo "NODE-CHECKS FAILED: NODE_CHECKS_SHARDS=$shards is not a number"; exit 2;; esac
case "$shard" in ''|*[!0-9]*) echo "NODE-CHECKS FAILED: NODE_CHECKS_SHARD=$shard is not a number"; exit 2;; esac
if [ "$shards" -lt 1 ] || [ "$shard" -lt 1 ] || [ "$shard" -gt "$shards" ]; then
  echo "NODE-CHECKS FAILED: shard $shard is outside 1..$shards"; exit 2
fi
names=${NODE_CHECKS_NAMES:-}
timing=${NODE_CHECKS_TIMING:-0}
[ -n "$names" ] && : > "$names"

now_ms() { t=$(date +%s%N 2>/dev/null); case "$t" in ''|*[!0-9]*) echo 0;; *) echo $(( t / 1000000 ));; esac; }

fail=0; n=0; i=0
# A missing fixture or module is a FAIL unless its name is in tools/node-checks-fixture-allowlist.txt (one name per line, a comment above each saying why it is optional; empty = nothing is optional).
allow=$(mktemp); grep -vE '^[[:space:]]*(#|$)' tools/node-checks-fixture-allowlist.txt > "$allow" 2>/dev/null
run() { n=$((n+1)); [ -n "$names" ] && printf '%s\n' "$*" >> "$names"
  start=$(now_ms)
  out=$("$@" 2>&1); rc=$?
  end=$(now_ms)
  if [ "$timing" = 1 ] && [ "$start" != 0 ]; then echo "TIME $(( end - start ))ms $*"; fi
  if [ $rc -eq 0 ]; then echo "PASS  $*"; else
    miss=$(echo "$out" | grep -E "ENOENT|Cannot find module|no such file" | head -1)
    if [ -n "$miss" ] && [ -s "$allow" ] && echo "$miss" | grep -qFf "$allow"; then echo "SKIP-FIXTURE  $*  ($(echo "$miss" | cut -c1-140))"
    else echo "FAIL  $* (exit $rc)${miss:+, missing input not in tools/node-checks-fixture-allowlist.txt}"; echo "$out" | tail -5 | sed 's/^/      /'; fail=1; fi; fi; }
# A here-document, not a pipe: the counters must survive the loop.
while IFS= read -r check; do
  [ -n "$check" ] || continue
  i=$((i+1))
  if [ "$shards" -gt 1 ] && [ $(( (i - 1) % shards )) -ne $(( shard - 1 )) ]; then continue; fi
  # shellcheck disable=SC2086
  run $check
done <<CHECKS
$(list_checks)
CHECKS
rm -f "$allow"
# a glob that matched nothing (wrong root, missing checkout) must not read as green. Floor: NODE_CHECKS_MIN env, else
# tools/NODE_CHECKS_MIN.pin (first non-comment line; the pinned real count, like PARITY_MIN_PASS in run-parity.sh), else 1.
# A pin file that exists but holds no readable number is a FAIL, never a silent floor of 1. No pin file at all keeps floor 1 (local dev);
# tools/node-checks-pin-test.js makes a deleted pin red inside the suite.
read_pin() {
  grep -vE '^[[:space:]]*(#|$)' tools/NODE_CHECKS_MIN.pin 2>/dev/null | head -1 | tr -d '[:space:]'
}
MINN=1
if [ -n "${NODE_CHECKS_MIN+x}" ]; then
  MINN=$NODE_CHECKS_MIN
elif [ "$shards" -gt 1 ]; then
  # a shard holds a fraction of the suite: the CI coverage job enforces the pin over all shards. The pin is still
  # read here so a broken pin cannot hide behind sharding.
  MINN=0
  if [ -f tools/NODE_CHECKS_MIN.pin ]; then
    pv=$(read_pin)
    case "$pv" in ''|*[!0-9]*) echo "NODE-CHECKS FAILED: tools/NODE_CHECKS_MIN.pin exists but its first non-comment line is not a number"; exit 1;; esac
  fi
elif [ -f tools/NODE_CHECKS_MIN.pin ]; then
  MINN=$(read_pin)
  case "$MINN" in ''|*[!0-9]*) echo "NODE-CHECKS FAILED: tools/NODE_CHECKS_MIN.pin exists but its first non-comment line is not a number"; exit 1;; esac
fi
case "$MINN" in ''|*[!0-9]*) MINN=1;; esac
if [ $fail -eq 0 ] && [ $n -lt $MINN ]; then echo "NODE-CHECKS FAILED: only $n checks ran, expected at least $MINN (NODE_CHECKS_MIN)"; exit 1; fi
if [ $fail -eq 0 ]; then echo "OK $n"; else echo "FAIL $n"; fi
exit $fail
