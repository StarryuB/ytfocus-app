#!/usr/bin/env bash
# Broken-input sweep: every test that reads INPUT must FAIL when INPUT is broken. A test that stays green is vacuous for that input (SURVIVES).
# Usage: bash tools/broken-input-sweep.sh --input REL_PATH --break empty|truncate|delete|garbage [--root DIR] [--timeout S] [--tests "GLOBS"] [--allow FILE]
#   --break   empty = 0 bytes; truncate = first half; delete = file removed; garbage = "}{<<" appended
#   --tests   globs relative to the root (default: tools/*-test.js tools/*-test.py tests/dom-regression/*-test.mjs app/src/test/*-test.js tests/acceptance/*/*-test.mjs)
#   --allow   file of "input|mode|test" lines (# comments): survivors listed there are reported "allowed" (give the reason in a comment) and do not fail the sweep
# Works on a throw-away copy of the tree (the source is never touched). Each selected test is first run on the intact copy; one that fails there is "PRE-FAIL"
# and not counted. Output: one line per test (caught / SURVIVES / allowed / PRE-FAIL), then "SWEEP ...". Exit 1 when a survivor is not allowed, 2 on bad usage.
# Needs JSDOM_DIR/JSDOM_PATH/NODE_PATH in the environment when the tests use jsdom (the copy has no node_modules).
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; INPUT=; MODE=; TMO=90; ALLOW=
TESTS="tools/*-test.js tools/*-test.py tests/dom-regression/*-test.mjs app/src/test/*-test.js tests/acceptance/*/*-test.mjs"
while [ $# -gt 0 ]; do case "$1" in
  --input) INPUT="$2"; shift 2;; --break) MODE="$2"; shift 2;; --root) ROOT="$2"; shift 2;; --timeout) TMO="$2"; shift 2;;
  --tests) TESTS="$2"; shift 2;; --allow) ALLOW="$2"; shift 2;; *) echo "unknown argument: $1" >&2; exit 2;; esac; done
case "$MODE" in empty|truncate|delete|garbage) ;; *) echo "--break must be empty|truncate|delete|garbage" >&2; exit 2;; esac
[ -n "$INPUT" ] || { echo "--input is required" >&2; exit 2; }
ROOT="$(cd "$ROOT" && pwd)"; base="$(basename "$INPUT")"
sel=()
set -f   # the globs are expanded inside the root, not here
for g in $TESTS; do for f in $(cd "$ROOT" && set +f && ls $g 2>/dev/null); do grep -qF -- "$base" "$ROOT/$f" 2>/dev/null && sel+=("$f"); done; done
set +f
if [ ${#sel[@]} -eq 0 ]; then echo "SKIP no test mentions $base"; exit 0; fi
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
(cd "$ROOT" && tar cf - --exclude=.git --exclude=node_modules --exclude=build --exclude=.gradle .) | tar xf - -C "$W"
[ -n "$JSDOM_DIR" ] && [ -d "$JSDOM_DIR/node_modules" ] && ln -s "$JSDOM_DIR/node_modules" "$W/node_modules"
cp -p "$W/$INPUT" "$W/.input.orig" 2>/dev/null || { echo "FAIL input not found: $INPUT" >&2; exit 2; }
runt() { case "$1" in *.py) timeout "$TMO" python3 "$1";; *) timeout "$TMO" node "$1";; esac; }
green() { local out rc; out=$(cd "$W" && runt "$1" 2>&1); rc=$?; [ $rc -eq 0 ] && ! printf '%s\n' "$out" | grep -qa "^FAIL\|^not ok\|FAILED"; }
brk() { case "$MODE" in
  empty) : > "$W/$INPUT";; delete) rm -f "$W/$INPUT";;
  truncate) head -c $(( $(wc -c < "$W/.input.orig") / 2 )) "$W/.input.orig" > "$W/$INPUT";;
  garbage) printf '\n}{<<\n' >> "$W/$INPUT";; esac; }
n=0; c=0; s=0; p=0; a=0; bad=0
for t in "${sel[@]}"; do
  if ! green "$t"; then echo "PRE-FAIL $t"; p=$((p+1)); continue; fi
  n=$((n+1)); brk
  if green "$t"; then
    if [ -n "$ALLOW" ] && grep -qxF -- "$INPUT|$MODE|$t" "$ALLOW" 2>/dev/null; then echo "allowed $t"; a=$((a+1)); else echo "SURVIVES $t"; s=$((s+1)); bad=1; fi
  else echo "caught $t"; c=$((c+1)); fi
  cp -p "$W/.input.orig" "$W/$INPUT"
done
echo "SWEEP $INPUT $MODE: $n tests, $c caught, $s survive, $a allowed, $p pre-fail" | sed 's/, 0 allowed//'
exit $bad
