#!/bin/bash
# Never run splice-diff-test.mjs with its default N=5000 in one process: exit 134 (heap out of memory, also at 2 GB). 250 per process peaks at about 0.8 GB RSS (measured), so this runner fits under --max-old-space-size=2048 with about 2.4x margin.
# 20 x 250 = 5000 random pages (a jsdom window per page leaks; one process cannot do 5000). Needs jsdom (JSDOM_PATH) and parse5 next to it.
export SPLICE_DIFF_RUNNER=1
cd "$(dirname "$0")"; mkdir -p /tmp/splice-diff; rm -f /tmp/splice-diff/chunk*.json
rc=0
for i in $(seq 1 20); do node splice-diff-test.mjs 250 $((i*7919)) --dump=/tmp/splice-diff/chunk$i.json > /tmp/splice-diff/chunk$i.log 2>&1 || { rc=1; echo "chunk $i exit non-zero (see /tmp/splice-diff/chunk$i.log)"; }; done
sed 's#/tmp/rd#/tmp/splice-diff#g' splice-diff-agg.mjs > /tmp/splice-diff/agg.mjs && node /tmp/splice-diff/agg.mjs || { rc=1; echo "splice-diff aggregator failed or crashed (exit non-zero): the verdict is unknown"; }
exit $rc
