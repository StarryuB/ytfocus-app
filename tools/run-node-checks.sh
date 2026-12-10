#!/bin/sh
# Runs every Node check in the repo from the repo root: tools/*-test.js, tools/oracle-probe-model.js, app/src/test/*-test.js, and tools/doc-sim.py.
# Last line: "OK n" or "FAIL n" (n = checks run). Fewer than NODE_CHECKS_MIN (default 1) checks is a FAIL: an empty root must not read as green. See tools/README-tools.txt.
# Usage: JSDOM_PATH=/path/to/node_modules/jsdom sh tools/run-node-checks.sh [root]
# inject-perf-test.js and inject-perf-broken-test.js require('jsdom') by bare name: also export NODE_PATH=<the node_modules dir containing jsdom>.
# A check that needs a file the checkout does not have FAILs, unless the name is in tools/node-checks-fixture-allowlist.txt (then SKIP-FIXTURE, not PASS). Exit 1 if any check FAILs.
# Not a compiler and not Gradle. static-kotlin-check is not included: it is not in this tree.
cd "${1:-.}" || exit 2
fail=0; n=0
# A missing fixture or module is a FAIL unless its name is in tools/node-checks-fixture-allowlist.txt (one name per line, a comment above each saying why it is optional; empty = nothing is optional).
allow=$(mktemp); grep -vE '^[[:space:]]*(#|$)' tools/node-checks-fixture-allowlist.txt > "$allow" 2>/dev/null
run() { n=$((n+1)); out=$("$@" 2>&1); rc=$?
  if [ $rc -eq 0 ]; then echo "PASS  $*"; else
    miss=$(echo "$out" | grep -E "ENOENT|Cannot find module|no such file" | head -1)
    if [ -n "$miss" ] && [ -s "$allow" ] && echo "$miss" | grep -qFf "$allow"; then echo "SKIP-FIXTURE  $*  ($(echo "$miss" | cut -c1-140))"
    else echo "FAIL  $* (exit $rc)${miss:+, missing input not in tools/node-checks-fixture-allowlist.txt}"; echo "$out" | tail -5 | sed 's/^/      /'; fail=1; fi; fi; }
for f in tools/*-test.js tools/oracle-probe-model.js app/src/test/*-test.js; do [ -f "$f" ] && run node "$f"; done
[ -f tools/doc-sim.py ] && run python3 tools/doc-sim.py .
rm -f "$allow"
# a glob that matched nothing (wrong root, missing checkout) must not read as green. Floor: NODE_CHECKS_MIN env, else
# tools/NODE_CHECKS_MIN.pin (first non-comment line; the pinned real count, like PARITY_MIN_PASS in run-parity.sh), else 1.
# A pin file that exists but holds no readable number is a FAIL, never a silent floor of 1. No pin file at all keeps floor 1 (local dev);
# tools/node-checks-pin-test.js makes a deleted pin red inside the suite.
if [ -z "${NODE_CHECKS_MIN:-}" ] && [ -f tools/NODE_CHECKS_MIN.pin ]; then
  NODE_CHECKS_MIN=$(grep -vE '^[[:space:]]*(#|$)' tools/NODE_CHECKS_MIN.pin 2>/dev/null | head -1 | tr -d '[:space:]')
  case "$NODE_CHECKS_MIN" in ''|*[!0-9]*) echo "NODE-CHECKS FAILED: tools/NODE_CHECKS_MIN.pin exists but its first non-comment line is not a number"; exit 1;; esac
fi
MINN=${NODE_CHECKS_MIN:-1}; case "$MINN" in ''|*[!0-9]*) MINN=1;; esac
if [ $fail -eq 0 ] && [ $n -lt $MINN ]; then echo "NODE-CHECKS FAILED: only $n checks ran, expected at least $MINN (NODE_CHECKS_MIN)"; exit 1; fi
if [ $fail -eq 0 ]; then echo "OK $n"; else echo "FAIL $n"; fi
exit $fail
