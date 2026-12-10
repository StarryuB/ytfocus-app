# matcher memo churn (node stand-in running the real injection.js matcher, NOT phone/Chrome). Tree abf17af6.
Bench: tools/matcher-memo-churn-bench.js <rev> [calls]. 2000 keyword lines (9-12 letter strings, plain/=exact/!excl; hidden=0 in every row so each call is a full scan, no early exit), 60000 calls per row, per-call ms.
memo cap as shipped (clear all at 4096) vs no clear vs no memo:
| case | mean | p95 | p99 | p99.9 | max |
| repeat (1000 titles, all memo hits) shipped | 0.0001 | 0.0002 | 0.0003 | 0.0005 | 0.009 |
| unique (every title new) shipped | 0.0030 | 0.0041 | 0.0048 | 0.0115 | 0.763 |
| cycle6000 (6000-title loop) shipped | 0.0029 | 0.0040 | 0.0044 | 0.0096 | 0.040 |
| cycle6000 no clear | 0.0003 | 0.0020 | 0.0036 | 0.0043 | 0.034 |
| repeat / unique / cycle6000 no memo | 0.0028 / 0.0030 / 0.0032 | 0.0037 / 0.0039 / 0.0041 | | | 0.053 / 0.792 / 0.040 |
Findings: a memo miss costs ~3 us (Aho-Corasick scan), a hit ~0.1 us. Thrash (unique or cyclic titles over 4096) = same as no memo, never worse. The clear itself shows no spike: the 0.76 ms max in "unique" lands on the same call index (31634) in the no-memo run, so it is GC/noise, not the clear. Worst realistic case: 10000 unseen titles = ~30 ms of matcher time in total.
Not measured: Chrome/phone speed (expect slower, same ratio); the DOM work around each card (far larger than 3 us). Conclusion: no real thrash cost; LRU / half-clear would only help the cyclic case (3 us -> 0.3 us per title) and is not worth a change.
