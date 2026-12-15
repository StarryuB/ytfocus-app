#!/bin/sh
# Full selector-group coverage check over the whole corpus.
# jsdom does not release a page document promptly, so one process cannot hold the whole
# corpus (it runs out of heap around 300 pages on a 2 GB box). Collect in shards, then
# compare the summed result with the pinned baseline.
# Usage: sh tests/dom-corpus/run-group-check.sh [shards]   (default 14)
set -e
N=${1:-14}
TMP=$(mktemp -d)
i=0
while [ "$i" -lt "$N" ]; do
  node --expose-gc tests/dom-corpus/group-coverage.js --collect --shard "$i/$N" --out "$TMP/gc-$i.json" > /dev/null
  i=$((i + 1))
done
FILES=$(ls "$TMP"/gc-*.json | tr '\n' ',' | sed 's/,$//')
node tests/dom-corpus/group-coverage.js --check --merge-shards "$FILES"
rm -rf "$TMP"
