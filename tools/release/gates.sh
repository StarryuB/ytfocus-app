#!/bin/sh
# Every gate that must pass before an APK is released, in the order RELEASING.md asks for.
# One line per gate, then a JSON file and (in Actions) a markdown table on the step summary.
#
#   sh tools/release/gates.sh --out /tmp/release-gates.json
#   SKIP_JVM=1 sh tools/release/gates.sh            # no Gradle on this machine
#   APK=out/app.apk APK_SHA256=... sh tools/release/gates.sh
#
# Exit 0 only when every gate passed. A gate that was not run is FAIL unless --allow-skip,
# because a release with an unrun gate is not a checked release.
set -u
OUT=/tmp/release-gates.json
ALLOW_SKIP=0
while [ $# -gt 0 ]; do
  case "$1" in
    --out) OUT="$2"; shift 2 ;;
    --allow-skip) ALLOW_SKIP=1; shift ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
ROOT=$(pwd)
JOURNAL=$(mktemp)
trap 'rm -f "$JOURNAL"' EXIT
FAILED=0
SKIPPED=0

jsonesc() { printf '%s' "$1" | tr -d '\000' | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/	/ /g' | awk '{printf "%s%s", sep, $0; sep=" "}'; }

record() { # name status detail seconds
  printf '{"gate":"%s","status":"%s","detail":"%s","seconds":%s}\n' \
    "$(jsonesc "$1")" "$2" "$(jsonesc "$3")" "$4" >> "$JOURNAL"
  printf '%-26s %-8s %ss  %s\n' "$1" "$2" "$4" "$(printf '%s' "$3" | head -c 300)"
  case "$2" in FAIL) FAILED=$((FAILED+1)) ;; SKIP) SKIPPED=$((SKIPPED+1)) ;; esac
}

run_gate() { # name command...
  name=$1; shift
  start=$(date +%s)
  log=$(mktemp)
  if "$@" > "$log" 2>&1; then
    record "$name" PASS "$(tail -1 "$log")" $(( $(date +%s) - start ))
  else
    record "$name" FAIL "$(tail -3 "$log")" $(( $(date +%s) - start ))
  fi
  rm -f "$log"
}

skip_gate() { # name why
  record "$1" SKIP "$2" 0
}

# 1. The version bump reached every place that states the current build.
run_gate version-sync python3 tools/release/prepare.py --check
# 2. The repo's own version gate (CHANGELOG heading, release notes, STATUS, RC files).
run_gate version-sync-js node tools/version-sync-test.js
# 3. Nothing Vietnamese in the text a release publishes.
run_gate release-english python3 tools/release/english-only.py
# 4. The bundled filter list parses and carries an integer version.
run_gate filters-bundled python3 - <<'PY'
import json, sys
d = json.load(open("filters/filters.json", encoding="utf-8"))
v = d.get("version")
assert isinstance(v, int) and v > 0, "filters.json version is %r" % (v,)
assert d.get("css"), "filters.json has no css"
print("filters.json version %d, %d css bytes" % (v, len(d["css"])))
PY
# 5. Node checks (the jsdom suite and the model tests).
if [ "${SKIP_NODE:-0}" = "1" ]; then
  skip_gate node-checks "SKIP_NODE=1"
else
  run_gate node-checks sh tools/run-node-checks.sh .
fi
# 6. JVM unit tests.
if [ "${SKIP_JVM:-0}" = "1" ]; then
  skip_gate jvm-unit-tests "SKIP_JVM=1"
else
  run_gate jvm-unit-tests sh -c 'gradle testDebugUnitTest --no-daemon --build-cache --stacktrace'
fi
# 7. The APK itself: signature, certificate, and the version inside it.
if [ -n "${APK:-}" ]; then
  run_gate apk-signature sh -c "apksigner verify --print-certs \"$APK\" | head -3"
  run_gate apk-version sh -c "aapt2 dump badging \"$APK\" | grep -E '^package:' | head -1"
  if [ -n "${APK_SHA256:-}" ]; then
    run_gate apk-sha256 sh -c "test \"\$(sha256sum \"$APK\" | cut -d' ' -f1)\" = \"$APK_SHA256\""
  else
    skip_gate apk-sha256 "APK_SHA256 not set"
  fi
  if [ -n "${CERT_FP_PIN:-}" ] && [ -f "$CERT_FP_PIN" ]; then
    run_gate apk-cert-continuity sh -c \
      "apksigner verify --print-certs \"$APK\" | grep -q \"\$(head -1 \"$CERT_FP_PIN\")\""
  else
    skip_gate apk-cert-continuity "no certificate pin recorded yet"
  fi
else
  skip_gate apk-signature "APK not set"
  skip_gate apk-version "APK not set"
  skip_gate apk-sha256 "APK not set"
  skip_gate apk-cert-continuity "APK not set"
fi

{
  printf '{\n "root": "%s",\n "commit": "%s",\n "gates": [\n' "$(jsonesc "$ROOT")" "$(git rev-parse HEAD 2>/dev/null || echo unknown)"
  awk 'NR>1{printf ",\n"} {printf "  %s", $0}' "$JOURNAL"
  printf '\n ],\n "failed": %d,\n "skipped": %d\n}\n' "$FAILED" "$SKIPPED"
} > "$OUT"

if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "## Release gates"
    echo
    echo "| gate | result | seconds | detail |"
    echo "|---|---|---|---|"
    sed -e 's/^{//' -e 's/}$//' "$JOURNAL" | while IFS= read -r line; do
      g=$(printf '%s' "$line" | sed -n 's/.*"gate":"\([^"]*\)".*/\1/p')
      s=$(printf '%s' "$line" | sed -n 's/.*"status":"\([^"]*\)".*/\1/p')
      t=$(printf '%s' "$line" | sed -n 's/.*"seconds":\([0-9]*\).*/\1/p')
      d=$(printf '%s' "$line" | sed -n 's/.*"detail":"\(.*\)","seconds".*/\1/p' | cut -c1-200)
      echo "| $g | $s | $t | $d |"
    done
  } >> "$GITHUB_STEP_SUMMARY"
fi

echo "GATES $([ "$FAILED" -eq 0 ] && [ "$SKIPPED" -eq 0 ] && echo OK || echo "FAILED=$FAILED SKIPPED=$SKIPPED") -> $OUT"
[ "$FAILED" -eq 0 ] || exit 1
[ "$SKIPPED" -eq 0 ] || [ "$ALLOW_SKIP" = "1" ] || exit 1
exit 0
