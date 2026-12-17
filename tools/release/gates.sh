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
# A gate that did not run is a FAIL, never a PASS. --allow-skip alone accepts any skip (local dev);
# --allow-skip <gate>... accepts a skip only for the gates named, so one expected skip cannot also
# cover a gate that silently did not run.
ALLOW_SKIP_ALL=0
ALLOW_SKIP_NAMES=""
while [ $# -gt 0 ]; do
  case "$1" in
    --out) OUT="$2"; shift 2 ;;
    --allow-skip)
      shift
      while [ $# -gt 0 ]; do
        case "$1" in --*) break ;; *) ALLOW_SKIP_NAMES="$ALLOW_SKIP_NAMES $1"; shift ;; esac
      done
      [ -n "$ALLOW_SKIP_NAMES" ] || ALLOW_SKIP_ALL=1 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
ROOT=$(pwd)
JOURNAL=$(mktemp)
trap 'rm -f "$JOURNAL"' EXIT
FAILED=0
SKIPPED=0
SKIPPED_NAMES=""

jsonesc() { printf '%s' "$1" | tr -d '\000' | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/	/ /g' | awk '{printf "%s%s", sep, $0; sep=" "}'; }

record() { # name status detail seconds
  printf '{"gate":"%s","status":"%s","detail":"%s","seconds":%s}\n' \
    "$(jsonesc "$1")" "$2" "$(jsonesc "$3")" "$4" >> "$JOURNAL"
  printf '%-26s %-8s %ss  %s\n' "$1" "$2" "$4" "$(printf '%s' "$3" | head -c 300)"
  case "$2" in
    FAIL) FAILED=$((FAILED+1)) ;;
    SKIP) SKIPPED=$((SKIPPED+1)); SKIPPED_NAMES="$SKIPPED_NAMES $1" ;;
  esac
}

run_gate() { # name command...
  name=$1; shift
  start=$(date +%s)
  log=$(mktemp)
  if "$@" > "$log" 2>&1; then
    record "$name" PASS "$(tail -1 "$log")" $(( $(date +%s) - start ))
  else
    # keep the failure readable: the last lines, plus the first compile/test error when there is one
    detail=$(tail -6 "$log" | tr '\n' ' ')
    first=$(grep -m1 -E "^e: |Unresolved reference|^FAIL |AssertionError|expected:|^> Task .* FAILED|BUILD FAILED" "$log" | cut -c1-300)
    record "$name" FAIL "${first:-$detail}" $(( $(date +%s) - start ))
    # and the whole log on stdout, so the run page keeps what the gate saw
    echo "--- $name log (last 40 lines of $(wc -l < "$log") )"
    tail -40 "$log"
  fi
  rm -f "$log"
}


skip_gate() { # name why
  record "$1" SKIP "$2" 0
}

write_report() {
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
}

# ---- preflight --------------------------------------------------------------------------------
# Every tool this script will call, checked once, by name, before any gate runs. A gate whose tool
# is missing must never look like a gate that passed: the list is printed and the run stops here.
BT=${YTF_BUILD_TOOLS:-}
if [ -z "$BT" ] && [ -n "${ANDROID_HOME:-}" ]; then
  BT=$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)
fi
missing=""
need_cmd() { command -v "$1" > /dev/null 2>&1 || missing="$missing $1"; }
need_file() { [ -x "$1" ] || missing="$missing $(basename "$1")"; }
for t in python3 node git sha256sum mktemp sed awk tr cut head tail sort date grep wc basename; do need_cmd "$t"; done
if [ "${SKIP_JVM:-0}" != "1" ]; then need_cmd gradle; fi
if [ -n "${APK:-}" ]; then
  need_file "$BT/apksigner"
  need_file "$BT/aapt2"
fi
if [ -n "$missing" ]; then
  record preflight FAIL "missing tools:$missing" 0
  write_report
  echo "GATES FAILED (preflight): missing$missing -> $OUT"
  exit 1
fi
record preflight PASS "every tool this script calls is present" 0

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
# build-tools are resolved and checked in the preflight above; a `cmd | head` pipeline would report
# head's exit status, so the tools are called directly and their own exit code decides the gate.
apk_certs() {
  out=$("$BT/apksigner" verify --print-certs "$1" 2>&1) || { printf '%s\n' "$out"; return 1; }
  printf '%s\n' "$out"
}
apk_badging() { # apk: the version inside the APK must be the one the tree states
  out=$("$BT/aapt2" dump badging "$1" 2>&1) || { printf '%s\n' "$out"; return 1; }
  line=$(printf '%s\n' "$out" | grep -m1 '^package:') || { printf 'no package: line in aapt2 output\n'; return 1; }
  apk_name=$(printf '%s\n' "$line" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
  apk_code=$(printf '%s\n' "$line" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p")
  [ -n "$apk_name" ] && [ -n "$apk_code" ] || { printf 'could not read versionName/versionCode from the APK\n'; return 1; }
  tree_name=$(sed -n 's/^[[:space:]]*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)
  tree_code=$(sed -n 's/^[[:space:]]*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
  if [ "$apk_name" != "$tree_name" ] || [ "$apk_code" != "$tree_code" ]; then
    printf 'the APK states %s vc%s, the tree states %s vc%s\n' "$apk_name" "$apk_code" "$tree_name" "$tree_code"
    return 1
  fi
  printf '%s\n' "$line"
}
apk_version_fields() { # apk -> "code name", read from the same badging parse
  line=$(apk_badging "$1") || return 1
  printf '%s\n' "$line" | sed -n "s/.*versionCode='\([^']*\)'.*versionName='\([^']*\)'.*/\1 \2/p"
}
apk_sha_matches() { # apk expected
  # a failed sha256sum must not read as a match against an empty expectation
  got=$(sha256sum "$1" | cut -d' ' -f1) || { printf 'sha256sum failed on %s\n' "$1"; return 1; }
  [ -n "$got" ] || { printf 'empty sha256 for %s\n' "$1"; return 1; }
  [ -n "$2" ] || { printf 'no expected sha256 given\n'; return 1; }
  printf 'sha256 %s (expected %s)\n' "$got" "$2"
  [ "$got" = "$2" ]
}
apk_cert_matches() { # apk pin-file
  want=$(head -1 "$2" 2>/dev/null)
  [ -n "$want" ] || { printf 'the pin file %s is empty\n' "$2"; return 1; }
  certs=$(apk_certs "$1") || { printf '%s\n' "$certs"; return 1; }
  printf '%s\n' "$certs" | grep -q "$want"
}
version_identity() { # apk: the tag must not already carry this versionName under another versionCode
  # apk_badging already decides whether the APK and the tree agree; this gate reads the same numbers
  # and asks the published side, which tools/release/version-identity.sh decides
  fields=$(apk_version_fields "$1") || return 1
  set -- $fields
  "$ROOT/tools/release/version-identity.sh" "$2" "$1" "${GITHUB_REPOSITORY:-}"
}

if [ -n "${APK:-}" ]; then
  if [ ! -x "$BT/apksigner" ] || [ ! -x "$BT/aapt2" ]; then
    record apk-signature FAIL "no build-tools with apksigner/aapt2 (BT=${BT:-unset}); APK gates cannot run" 0
    record apk-version SKIP "no build-tools" 0
  else
    run_gate apk-signature apk_certs "$APK"
    run_gate apk-version apk_badging "$APK"
  fi
  if [ -n "${APK_SHA256:-}" ]; then
    run_gate apk-sha256 apk_sha_matches "$APK" "$APK_SHA256"
  else
    skip_gate apk-sha256 "APK_SHA256 not set"
  fi
  if [ -n "${CERT_FP_PIN:-}" ] && [ -f "$CERT_FP_PIN" ]; then
    run_gate apk-cert-continuity apk_cert_matches "$APK" "$CERT_FP_PIN"
  else
    skip_gate apk-cert-continuity "no certificate pin recorded yet"
  fi
  if [ -n "${GITHUB_TOKEN:-}${GH_TOKEN:-}" ] && [ -n "${GITHUB_REPOSITORY:-}" ] && command -v gh > /dev/null 2>&1; then
    run_gate version-identity version_identity "$APK"
  else
    skip_gate version-identity "no gh token in this run: the published releases were not compared"
  fi
else
  skip_gate apk-signature "APK not set"
  skip_gate apk-version "APK not set"
  skip_gate apk-sha256 "APK not set"
  skip_gate apk-cert-continuity "APK not set"
  skip_gate version-identity "APK not set"
fi

write_report

echo "GATES $([ "$FAILED" -eq 0 ] && [ "$SKIPPED" -eq 0 ] && echo OK || echo "FAILED=$FAILED SKIPPED=$SKIPPED") -> $OUT"
[ "$FAILED" -eq 0 ] || exit 1
if [ "$SKIPPED" -gt 0 ] && [ "$ALLOW_SKIP_ALL" != "1" ]; then
  if [ -z "$ALLOW_SKIP_NAMES" ]; then
    echo "GATES FAILED: $SKIPPED gate(s) did not run; name the expected one(s) with --allow-skip <gate>" >&2
    exit 1
  fi
  for n in $SKIPPED_NAMES; do
    case " $ALLOW_SKIP_NAMES " in
      *" $n "*) echo "GATES: $n did not run (allowed by --allow-skip $n)" ;;
      *) echo "GATES FAILED: gate $n did not run and is not in the --allow-skip list" >&2; exit 1 ;;
    esac
  done
fi
exit 0
