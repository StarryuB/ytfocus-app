# dom-perf long lists (jsdom, dev, NOT phone numbers)

Tree 8055c979. `NODE_PATH=<jsdom> node --expose-gc tools/dom-perf-long-lists-bench.js 5000,10000 home,search,watch 60`
(one config per process for a clean heap number). N cards, every 10th title matches a keyword; then 50 title mutations/s for 60 s (random card, 50% match).
Real rate 48.8-49.2 mutations/s (the bench loop itself is busy at N=10000).

| page | N | cold settle ms | warm sweep ms | flush p50 / p95 / max ms | max dirty list | cpu % | heap growth MB | matching not hidden at end |
|---|---|---|---|---|---|---|---|---|
| home | 5000 | 300 | 283 | 8.5 / 13.8 / 21 | 16 | 74 | 20.2 | 0 |
| home | 10000 | 300 | 891 | 19.9 / 28.2 / 30 | 42 | 95 | 25.1 | 0 |
| search | 5000 | 300 | 210 | 0.3 / 0.7 / 1.2 | 10 | 63 | 25.3 | 0 |
| search | 10000 | 300 | 945 | 1.7 / 3.3 / 5.2 | 46 | 97 | 29.6 | 0 |
| watch | 5000 | 100 | 230 | 4.9 / 6.9 / 12 | 7 | 44 | 25.4 | 0 |
| watch | 10000 | 100 | 659 | 13.4 / 15.1 / 17 | 10 | 74 | 29.2 | 0 |

Limits borrowed from tools/worst-case-bench.js: flush p95 <= 50 ms, heap growth <= 8 MB.
- flush p95: all <= 28.2 ms, under 50. No flush got more than 300 dirty nodes, so the 300 cap never hit.
- Cards not processed: 0 matching cards left unhidden, 0 missed in the first sweep.
- warm sweep 10000 cards: 659-945 ms (one pass, jsdom). No limit exists for this number.
- flush cost grows with N on home (8.5 -> 19.9 p50) and watch (4.9 -> 13.4) and stays small on search. Cause not measured.
- Heap growth 20-30 MB is over 8 MB. Controls (same page, no injection): -0.5 / -0.7 MB. Empty MutationObserver on same targets: -0.4 MB.
  Time series on search N=5000: 20 s (998 mut) +10.8 MB, 60 s (2992) +25.1 MB, 120 s (5999) +38.6 MB. Growth slows but did not stop. Not shown to be a leak, not shown to be bounded. Not run: longer than 120 s, Chrome heap.
Not checked: phone, Chrome, real YouTube DOM weight, other card tags.
