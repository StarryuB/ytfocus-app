#!/usr/bin/env bash
# Runs node tests with jsdom resolvable. Usage: tools/run-node-tests.sh tools/foo-test.js [args]   (several files: tools/run-node-tests.sh --all runs every tools/*-test.js and prints a PASS/FAIL count)
# Most tests do a plain require('jsdom') and the repo has no package.json, so jsdom comes from NODE_PATH. Order: existing NODE_PATH with jsdom, JSDOM_DIR/node_modules, tests/dom-regression/node_modules, ./node_modules, /data/ytfocus/node_modules.
set -u
cd "$(dirname "$0")/.."
has() { [ -d "$1/jsdom" ]; }
found=""
for d in ${NODE_PATH:+${NODE_PATH//:/ }} ${JSDOM_DIR:+"$JSDOM_DIR/node_modules"} tests/dom-regression/node_modules node_modules /data/ytfocus/node_modules; do
  if has "$d"; then found="$(cd "$d" && pwd)"; break; fi
done
if [ -z "$found" ]; then
  echo "run-node-tests: jsdom not found (looked in NODE_PATH, JSDOM_DIR/node_modules, tests/dom-regression/node_modules, node_modules, /data/ytfocus/node_modules). Run tools/setup-node-modules.sh or set JSDOM_DIR." >&2
  exit 2
fi
export NODE_PATH="$found${NODE_PATH:+:$NODE_PATH}"
export JSDOM_PATH="${JSDOM_PATH:-$found/jsdom}"
if [ "${1:-}" = "--all" ]; then
  pass=0; fail=0; failed=""
  for t in tools/*-test.js; do
    if node "$t" >/dev/null 2>&1; then pass=$((pass+1)); else fail=$((fail+1)); failed="$failed $t"; fi
  done
  echo "node tests: $pass passed, $fail failed (exit code only; jsdom from $found)"
  [ -z "$failed" ] || echo "failed:$failed"
  [ "$fail" -eq 0 ]
  exit $?
fi
[ $# -ge 1 ] || { echo "usage: tools/run-node-tests.sh tools/<name>-test.js | --all" >&2; exit 64; }
exec node "$@"
