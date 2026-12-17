#!/bin/sh
# One command that reproduces tests/fixtures/blocker-fuzz.json exactly: the fixed-seed cases (python, seed 20261207) and then
# the answer the PAGE SCRIPT gives for each of them (node, the real cardBlocked from injection.js). Two steps because the cases
# and the answers come from two languages; neither is copied from the file being checked.
#   sh tools/gen-blocker-fuzz.sh              rewrite tests/fixtures/blocker-fuzz.json
#   sh tools/gen-blocker-fuzz.sh --out DIR    write DIR/blocker-fuzz.json (what tools/generated-inputs-check.py does)
# No jsdom, no JVM, no network: the page script is evaluated with new Function and a stub CFG.
set -e
cd "$(dirname "$0")/.." || exit 2
out=tests/fixtures/blocker-fuzz.json
if [ "$1" = "--out" ]; then mkdir -p "$2" && out="$2/blocker-fuzz.json"; fi
python3 tools/gen-blocker-fuzz.py --out "$out" >/dev/null
node tools/blocker-fuzz-test.js --file "$out" --write | tail -1
