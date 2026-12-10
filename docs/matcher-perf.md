# Matcher timing (node, NOT a phone)

Real injection.js norm+anyKw (Aho-Corasick), cold first call per card (decisions are memoised per title), node v22 on rig Y. A phone is slower, by an unmeasured factor. Reproduce: node tests/dom-regression/matcher-perf-test.cjs. Ceiling pinned at 20 ms/card (about 5x the worst cold sample, 4.05 ms, a JIT/GC outlier).

```
   10 kw index build (1st call)     mean 0.301 p99 0.301 max 0.301 ms/card
   10 kw corpus(2038 cards)         mean 0.009 p99 0.019 max 0.994 ms/card
   10 kw len 100                    mean 0.011 p99 0.044 max 0.044 ms/card
   10 kw len 500                    mean 0.045 p99 0.079 max 0.079 ms/card
   10 kw len 2000                   mean 0.185 p99 0.447 max 0.447 ms/card
   10 kw len 10000                  mean 0.817 p99 1.425 max 1.425 ms/card
   10 kw a x5000                    mean 0.100 p99 0.100 max 0.100 ms/card
   10 kw a-space x2500              mean 0.127 p99 0.127 max 0.127 ms/card
   10 kw combining x2000            mean 0.070 p99 0.070 max 0.070 ms/card
   10 kw vi-diacritics x3000        mean 0.198 p99 0.198 max 0.198 ms/card
   10 kw fullwidth x3000            mean 0.110 p99 0.110 max 0.110 ms/card
   10 kw zalgo words x100           mean 0.104 p99 0.104 max 0.104 ms/card
   10 kw =word near-miss x3000      mean 0.052 p99 0.052 max 0.052 ms/card
  100 kw index build (1st call)     mean 0.594 p99 0.594 max 0.594 ms/card
  100 kw corpus(2038 cards)         mean 0.009 p99 0.022 max 0.518 ms/card
  100 kw len 100                    mean 0.011 p99 0.014 max 0.014 ms/card
  100 kw len 500                    mean 0.043 p99 0.091 max 0.091 ms/card
  100 kw len 2000                   mean 0.172 p99 0.703 max 0.703 ms/card
  100 kw len 10000                  mean 0.712 p99 1.136 max 1.136 ms/card
  100 kw a x5000                    mean 0.321 p99 0.321 max 0.321 ms/card
  100 kw a-space x2500              mean 0.415 p99 0.415 max 0.415 ms/card
  100 kw combining x2000            mean 0.072 p99 0.072 max 0.072 ms/card
  100 kw vi-diacritics x3000        mean 0.201 p99 0.201 max 0.201 ms/card
  100 kw fullwidth x3000            mean 0.117 p99 0.117 max 0.117 ms/card
  100 kw zalgo words x100           mean 0.102 p99 0.102 max 0.102 ms/card
  100 kw =word near-miss x3000      mean 0.057 p99 0.057 max 0.057 ms/card
  500 kw index build (1st call)     mean 2.555 p99 2.555 max 2.555 ms/card
  500 kw corpus(2038 cards)         mean 0.009 p99 0.021 max 0.078 ms/card
  500 kw len 100                    mean 0.011 p99 0.025 max 0.025 ms/card
  500 kw len 500                    mean 0.036 p99 0.057 max 0.057 ms/card
  500 kw len 2000                   mean 0.126 p99 0.173 max 0.173 ms/card
  500 kw len 10000                  mean 0.651 p99 0.964 max 0.964 ms/card
  500 kw a x5000                    mean 0.144 p99 0.144 max 0.144 ms/card
  500 kw a-space x2500              mean 0.449 p99 0.449 max 0.449 ms/card
  500 kw combining x2000            mean 0.072 p99 0.072 max 0.072 ms/card
  500 kw vi-diacritics x3000        mean 0.212 p99 0.212 max 0.212 ms/card
  500 kw fullwidth x3000            mean 0.134 p99 0.134 max 0.134 ms/card
  500 kw zalgo words x100           mean 0.104 p99 0.104 max 0.104 ms/card
  500 kw =word near-miss x3000      mean 0.075 p99 0.075 max 0.075 ms/card
 2000 kw index build (1st call)     mean 6.612 p99 6.612 max 6.612 ms/card
 2000 kw corpus(2038 cards)         mean 0.010 p99 0.017 max 4.053 ms/card
 2000 kw len 100                    mean 0.009 p99 0.026 max 0.026 ms/card
 2000 kw len 500                    mean 0.035 p99 0.097 max 0.097 ms/card
 2000 kw len 2000                   mean 0.131 p99 0.197 max 0.197 ms/card
 2000 kw len 10000                  mean 0.904 p99 4.051 max 4.051 ms/card
 2000 kw a x5000                    mean 0.129 p99 0.129 max 0.129 ms/card
 2000 kw a-space x2500              mean 0.202 p99 0.202 max 0.202 ms/card
 2000 kw combining x2000            mean 0.066 p99 0.066 max 0.066 ms/card
 2000 kw vi-diacritics x3000        mean 0.179 p99 0.179 max 0.179 ms/card
 2000 kw fullwidth x3000            mean 0.077 p99 0.077 max 0.077 ms/card
 2000 kw zalgo words x100           mean 0.105 p99 0.105 max 0.105 ms/card
 2000 kw =word near-miss x3000      mean 0.071 p99 0.071 max 0.071 ms/card
  800 kw DENSE 800kw hay a x5000    mean 3.576 p99 3.576 max 3.576 ms/card
  800 kw DENSE 800kw hay a x500     mean 0.062 p99 0.062 max 0.062 ms/card
  800 kw DENSE 800kw hay a x100     mean 0.015 p99 0.015 max 0.015 ms/card
worst cold ms/card (corpus, <=500 chars, dense<=500) max ms/card at 2000 kw: 4.053 ceiling 50
ok
```
