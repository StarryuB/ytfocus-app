#!/bin/sh
# postmerge-check.sh: everything that has to pass after the lane branches are merged onto lane/rc19.
#
# Run it from the repo root (or anywhere: the script finds the root from its own path):
#   sh tools/postmerge-check.sh
#
# It stops at the first red step and prints which step it was. The node floor is read from
# tools/NODE_CHECKS_MIN.pin, never hardcoded, so a branch that adds checks keeps working.
# dom-fuzz is a timing fuzz: it runs 3 times and 2 of 3 is reported as a pass (1 of 3 is red).
#
# Environment (all optional):
#   JSDOM_PATH   jsdom package dir. Default /work/ytf/node_modules/jsdom. It must be the
#                package itself, not node_modules: pointing it at node_modules makes every
#                jsdom test die with MODULE_NOT_FOUND.
#   NODE_PATH    node_modules dir. Default /work/ytf/node_modules.
#   GRADLE       gradle binary. Default /work/ytf/build/gradle-8.14.3/bin/gradle.
#   YTF_PM_SKIP_JVM=1  skip the JVM step (e.g. while another agent holds the build lock).
set -u

ROOT=$(cd "$(dirname "$0")/.." && pwd) || exit 2
cd "$ROOT" || exit 2

JSDOM_PATH="${JSDOM_PATH:-/work/ytf/node_modules/jsdom}"
NODE_PATH="${NODE_PATH:-/work/ytf/node_modules}"
GRADLE="${GRADLE:-/work/ytf/build/gradle-8.14.3/bin/gradle}"
export JSDOM_PATH NODE_PATH

# Per-step logs stay on disk after the run: a red step must leave its evidence behind.
TMP="${YTF_PM_LOG_DIR:-/work/ytf/tmp-build/postmerge-logs}"
mkdir -p "$TMP" || exit 2

PIN=$(grep -vE '^[[:space:]]*(#|$)' tools/NODE_CHECKS_MIN.pin 2>/dev/null | head -1 | tr -d '[:space:]')
[ -n "$PIN" ] || { echo "postmerge-check: tools/NODE_CHECKS_MIN.pin is missing or has no number" >&2; exit 2; }

START=$(date +%s)
STEPS=0
RED=""
SKIPPED=""

note() { printf '%s\n' "$*"; }

# step NAME CMD... : one gate. Returns non-zero when the gate is red.
step() {
  name=$1; shift
  STEPS=$((STEPS + 1))
  note ""
  note "== [$STEPS] $name"
  if "$@"; then
    note "-- ok: $name"
    return 0
  fi
  RED="$name"
  note "-- RED: $name"
  return 1
}

# ---- 1. node suite, with the floor read from the pin
node_suite() {
  sh tools/run-node-checks.sh > "$TMP/node.log" 2>&1
  rc=$?
  if [ $rc -ne 0 ]; then
    # name every red check with its own output, not just the last six lines
    grep -n '^FAIL  node' "$TMP/node.log" | while IFS=: read -r ln rest; do
      note "   $rest"
      sed -n "$((ln + 1)),$((ln + 5))p" "$TMP/node.log" | sed 's/^/      /'
    done
  fi
  tail -3 "$TMP/node.log"
  got=$(grep -oE '^(OK|FAIL) [0-9]+$' "$TMP/node.log" | tail -1 | awk '{print $2}')
  note "pin $PIN, this tree ran ${got:-?} check(s)"
  [ $rc -eq 0 ] || return 1
  if [ -n "${got:-}" ] && [ "$got" -lt "$PIN" ]; then
    note "fewer checks ran than the pin ($got < $PIN): the tree is truncated or a test file was dropped"
    return 1
  fi
  return 0
}

# ---- 2..7 doc gates
doc_gates() {
  python3 tools/doc-sim.py || return 1
  python3 tools/strings-quotes.py || return 1
  node tools/status-audit-test.js || return 1
  node tools/docs-links-test.js || return 1
  node tools/version-sync-test.js || return 1
  # the Vietnamese doc quote pin (tools/vi-doc-quotes-test.js) is gone with the Vietnamese documents it pinned: neither it,
  # nor tools/vi-doc-quotes.py, nor docs/vi-proposals.md, nor docs/RELEASE_NOTES_1.39.vi.md exists on main. Its successor for
  # the strings that still exist is tools/strings-quotes-test.js, which runs the same matrix over the current checkers (it
  # names vi-doc-quotes.py only as the older check, under CHECKER=). The step stays red if any of the five above fails.
}

# ---- 8 the fill / no-cut group: one red test fails the step and names itself
FILL_TESTS="fill-after-blocked-test fill-latency-test fill-end-test fill-budget-test fill-cap-test fill-refill-test continuation-sentinel-test"
fill_group() {
  bad=""
  for t in $FILL_TESTS; do
    if [ ! -f "tools/$t.js" ]; then
      note "missing tools/$t.js (renamed or dropped?)"
      bad="$bad $t"
      continue
    fi
    if node "tools/$t.js" > "$TMP/$t.log" 2>&1; then
      note "ok   $t"
    else
      note "FAIL $t"
      tail -3 "$TMP/$t.log" | sed 's/^/       /'
      bad="$bad $t"
    fi
  done
  [ -z "$bad" ] || { note "red:$bad"; return 1; }
  return 0
}

# ---- 9 JVM: the classes the lane branches add, plus the two that pin the no-cut rule
jvm_tests() {
  if [ "${YTF_PM_SKIP_JVM:-0}" = "1" ]; then
    SKIPPED="$SKIPPED jvm(YTF_PM_SKIP_JVM=1)"
    note "skipped: YTF_PM_SKIP_JVM=1"
    return 0
  fi
  if [ ! -f local.properties ]; then
    SKIPPED="$SKIPPED jvm(no local.properties)"
    note "skipped: no local.properties in this worktree (copy it from a built worktree)"
    return 0
  fi
  if [ ! -x "$GRADLE" ]; then
    SKIPPED="$SKIPPED jvm(no gradle at $GRADLE)"
    note "skipped: no gradle at $GRADLE (set GRADLE=...)"
    return 0
  fi
  HOME="${HOME_OVERRIDE:-~}" JAVA_HOME="${JAVA_HOME_OVERRIDE:-/usr/lib/jvm/java-21-openjdk-amd64}" \
    TMPDIR="${TMPDIR_OVERRIDE:-/work/ytf/tmp-build}" \
    flock /tmp/ytf-build.lock "$GRADLE" --offline --no-daemon --max-workers=2 \
      -Dorg.gradle.jvmargs=-Xmx1536m :app:testDebugUnitTest -q --console=plain \
      --tests '*A11yFocusOrderScreensTest' --tests '*A11ySweep16Test' \
      --tests '*JsonFuzzNewTest' --tests '*JsonLatencyTest' \
      --tests '*LateSurvivorTest' --tests '*RealContinuationTest' > "$TMP/jvm.log" 2>&1
  rc=$?
  tail -5 "$TMP/jvm.log"
  return $rc
}

# ---- 10 dom-fuzz: 3 runs, 2 of 3 counts as a pass
dom_fuzz() {
  pass=0
  for i in 1 2 3; do
    if node tools/dom-fuzz-test.js > "$TMP/dom-fuzz-$i.log" 2>&1; then
      pass=$((pass + 1))
    else
      note "run $i red: $(grep -m1 '^FAIL' "$TMP/dom-fuzz-$i.log" | cut -c1-120)"
    fi
    [ "$i" -lt 3 ] && sleep 5
  done
  note "dom-fuzz $pass/3"
  [ "$pass" -ge 2 ]
}

step "node checks (floor from tools/NODE_CHECKS_MIN.pin = $PIN)" node_suite || { note ""; note "stopped at step $STEPS: $RED"; exit 1; }
step "doc gates (doc-sim, strings-quotes, status-audit, docs-links, version-sync)" doc_gates || { note ""; note "stopped at step $STEPS: $RED"; exit 1; }
step "fill / no-cut group ($FILL_TESTS)" fill_group || { note ""; note "stopped at step $STEPS: $RED"; exit 1; }
step "JVM tests (new lane classes + LateSurvivorTest, RealContinuationTest)" jvm_tests || { note ""; note "stopped at step $STEPS: $RED"; exit 1; }
step "dom-fuzz x3 (2 of 3 is a pass)" dom_fuzz || { note ""; note "stopped at step $STEPS: $RED"; exit 1; }

END=$(date +%s)
note ""
note "SUMMARY: $STEPS steps, 0 red, $((END - START)) s${SKIPPED:+, skipped:$SKIPPED}"
note "pin read from tools/NODE_CHECKS_MIN.pin: $PIN"
note "logs: $TMP"
exit 0
