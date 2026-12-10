# p95 cpu, GC, and a chunked sweep (jsdom stand-in, NOT Chrome, NOT a phone)

Tree 8d7741cb. `NODE_PATH=<jsdom> node --expose-gc tools/p95-cpu-gc-bench.js 8d7741cb <base|chunk50|noinj> 30 500`
30 reps per cell, fresh jsdom per rep, gc() before every rep, 500 cards (100 match), cpu from card insertion to the last matching card hidden (5 ms polling included).
gc_ms = V8 gc entries (perf_hooks) inside the window. cpu_ex_gc = cpu - gc_ms (estimate: concurrent GC helper threads also count in process cpu).
noinj = same page without injection.js: the cost of building 500 cards in jsdom itself.

## Is the p95 above 100 ms GC? No.

| page | kw | cpu p50 / p95 | gc ms p50 / p95 | cpu minus gc p50 / p95 | no-injection control cpu p50 / p95 |
|---|---|---|---|---|---|
| home | 200 | 97.6 / 110.4 | 3.0 / 4.4 | 94.5 / 107.3 | 47.1 / 72.6 |
| home | 2000 | 103.2 / 115.9 | 2.4 / 2.9 | 100.8 / 113.4 | 46.5 / 54.2 |
| search | 200 | 97.0 / 117.4 | 2.8 / 3.3 | 94.0 / 114.4 | 45.0 / 54.8 |
| search | 2000 | 95.9 / 104.9 | 2.5 / 2.9 | 93.4 / 102.1 | 43.7 / 52.0 |
| watch | 200 | 92.7 / 111.9 | 2.5 / 5.4 | 90.3 / 108.7 | 44.8 / 49.6 |
| watch | 2000 | 93.3 / 102.7 | 2.3 / 2.8 | 91.5 / 100.3 | 42.6 / 48.0 |

GC is 2.3-5.4 ms of the window (1 gc event at p50). Removing it moves p95 by 3 ms at most. The suspicion that GC caused the p95 above 100 ms is refuted for this setup.
Where the cpu goes: about 45 ms of the ~95 ms is jsdom building the 500 cards (control). The longest single scanNode call is 26-28 ms at p50 (p95 27-46 ms). The rest is observer and class changes in jsdom. In this run the p95 of the whole window is 102-117 ms; the earlier 204 ms outlier (startup-cold results) did not repeat in 30 reps (not explained).

## Chunked sweep what-if (chunk50: scanNode card loop runs 50 cards per rAF; in-memory patch, injection.js untouched)

| page | kw | variant | cpu p95 | longest block p50 / p95 ms | all matching hidden p50 / p95 ms |
|---|---|---|---|---|---|
| home | 200 | base | 110.4 | 27.8 / 31.2 | 71.4 / 77.8 |
| home | 200 | chunk50 | 124.7 | 7.3 / 9.4 | 194.7 / 197.3 |
| home | 2000 | base | 115.9 | 27.2 / 30.1 | 71.3 / 75.1 |
| home | 2000 | chunk50 | 116.1 | 8.4 / 20.0 | 194.5 / 237.8 |
| search | 200 | base | 117.4 | 26.6 / 29.2 | 69.4 / 74.8 |
| search | 200 | chunk50 | 129.2 | 7.2 / 13.4 | 194.6 / 237.3 |
| search | 2000 | base | 104.9 | 26.4 / 27.7 | 70.0 / 72.7 |
| search | 2000 | chunk50 | 116.4 | 7.7 / 9.6 | 194.5 / 196.3 |
| watch | 200 | base | 111.9 | 26.5 / 45.6 | 70.5 / 111.9 |
| watch | 200 | chunk50 | 103.9 | 7.0 / 7.5 | 187.9 / 190.9 |
| watch | 2000 | base | 102.7 | 25.6 / 27.2 | 68.9 / 71.7 |
| watch | 2000 | chunk50 | 103.3 | 7.8 / 8.9 | 188.1 / 190.5 |

Result: chunking does not lower the p95 of total cpu (equal or up to 12 ms worse). It lowers the longest main-thread block from ~27 ms to ~7-8 ms (p95 7.5-20), and delays the last matching card from ~70 ms to ~190 ms (about 7 more frames at jsdom's 60 Hz rAF).
Not proposed as a fix: the page code promises a blocked card never shows (cards are judged before the next paint); this variant lets cards in later batches paint for several frames. Only worth it if a real device shows the 27 ms block causing jank, which this bench cannot show.
Not checked: phone, Chrome, real frame times, a batch size other than 50.
