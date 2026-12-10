# mutation-storm baseline (jsdom, dev, NOT phone numbers)

Tree 8055c979 (z22 batch 3 stage 1). Run: `NODE_PATH=$PWD/tests/dom-regression/node_modules node tools/mutation-storm-bench.js 200,300,301,600,2000 8055c979`
All N titles rewritten in one synchronous block; wait for quiet, then 5 s more.

| N | hidden after | not_hidden (also 5 s later) | scanCard calls | scanCard/record | flushDirty runs | MO callbacks | cpu_ms |
|---|---|---|---|---|---|---|---|
| 200 | 200 | 0 | 200 | 0.99 | 2 | 2 | 125 |
| 300 | 300 | 0 | 300 | 0.99 | 2 | 2 | 98 |
| 301 | 300 | 1 | 300 | 0.99 | 2 | 2 | 114-145 |
| 600 | 300 | 300 | 300 | 0.50 | 2 | 2 | 73-187 |
| 2000 | 300 | 1700 | 300 | 0.15 | 2 | 2 | 122-172 |

Same result on 9f10d98d (older ancestor). cpu_ms is noisy (run to run 2x).
Reading: flushDirty handles at most 300 dirty nodes per flush; the rest of the list is dropped, not re-queued. Cards past 300 stay unhidden in this harness.
Not checked: phone, a real periodic sweep outside jsdom, the dom-fuzz fix 24293075 (not pushed).


## Post-fix (5d22850a, observer marks every record + flushDirty re-queues over 300)

Measured on z22 2026-12-08, same harness (tools/mutation-storm-bench.js, jsdom):

| N | hidden_after | not_hidden | hidden_5s_later | scanCard_per_record | flushDirty_runs | cpu_ms | to_quiet_ms |
|---|---|---|---|---|---|---|---|
| 2000 | 2000 | 0 | 2000 | 1 | 9 | 473 | 410 |

Every record is judged exactly once (scanCard_per_record 1), nodes over the 300 cap are re-queued instead of dropped, and the page goes quiet in 410 ms. mutation-burst-all-judged-test.mjs: 10/10 (was 3/10 before the fix).
## After the fix: tree 8d7741cb (lane/dom-fuzz-mutation-observer-storm), same bench, 3 s extra wait

`NODE_PATH=<jsdom> STORM_EXTRA_MS=3000 node tools/mutation-storm-bench.js 300,301,2000,3000,5000 8d7741cb`

| N | not_hidden (also later) | scanCard calls | scanCard/record | flushDirty runs | MO callbacks | cpu_ms | to_quiet_ms |
|---|---|---|---|---|---|---|---|
| 300 | 0 | 300 | 0.99 | 3 | 3 | 127 | 161 |
| 301 | 0 | 301 | 0.99 | 4 | 3 | 175 | 159 |
| 600 (earlier run) | 0 | 600 | 1.00 | 4 | 3 | 149 | 176 |
| 2000 | 0 | 2000 | 1.00 | 9 | 4 | 419-685 | 333-974 |
| 3000 | 0 | 3000 | 1.00 | 13 | 4 | 1063 | 847 |
| 5000 | 0 | 8000 | 1.60 | 12 | 3 | 2745 | 2537 |

Before (8055c979): not_hidden 1 / 300 / 1700 at N=301 / 600 / 2000, scanCard capped at 300.
Reading: every card is judged now. Cost grows with the number of cards judged (2000 cards: 0.4-0.7 s cpu in jsdom, was 0.12 s for 300 of them). Above 3000 records the code does one full-page pass, so N=5000 does 1.6 scanCard per record (8000 calls, 2.7 s cpu).
jsdom on dev, not a phone. cpu_ms varies up to 2x between runs. Not checked: phone, Chrome, how long the page is unresponsive on a real device during the 2000-card case.
