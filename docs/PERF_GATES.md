# Performance gates

How the performance and time-bound tests decide pass or fail. Two kinds:

- **Counter gate**: counts work (characters walked by the keyword automaton, keyword verifications). The count does not depend on machine speed or load. It is the same on every run, so the bound is tight.
- **Time gate**: compares a wall-clock time with a budget. The budget is scaled by a speed measured in the same run, so a loaded machine moves the budget. It catches only large slowdowns.

All numbers are for jsdom under Node on the build box, not a phone. A time gate answers "not grossly slower", not "fast".

## How the scaling works

- `tools/calib.js` times a fixed jsdom workload in the run and divides by a base value (34 ms). The factor is never below 1. The jsdom time gates multiply their budget by it and print it (`calib[...]`).
- `anyof-perf-test.js` scales by its own plain-loop speed instead.
- JVM tests wrap fixed time limits in `Slow.ms` / `Slow.sec` (`YTF_SLOW_FACTOR` or `-Dytf.slow.factor`, default 1). The JVM tests have time gates only.
- Counter gates read two hooks that the test inserts into its own copy of `injection.js`: the keyword scan loop and the `ytfStats.verif++` line. If either line moves, the test fails with "hooks not found" instead of passing with no count.

## Gates

| Gate | Kind | Limit | Catches | Does not catch |
| --- | --- | --- | --- | --- |
| `tools/sweep-budget-test.js` (500 cards, 4 keywords, hideShorts off and on) | time | median of 5 under 60 ms x calib | a sweep several times slower | a +30% slowdown (run-to-run noise is as large) |
| same | counter | chars walked at most 45000 (clean: 36458), verifications 0 | keyword scanning done twice, a lost text memo, a verification on cards with no hit | slowdown outside keyword matching (DOM work) |
| `tools/sweep-real-test.js` (real capture, 60 and 500 cards) | time | cold sweep of 500 under 30 ms x calib, each function under 5 ms per call x calib | one function becoming much slower | small slowdowns |
| same | counter | chars at most 2000 (clean: 1585), verifications 0 | as above, on a real page | as above |
| `tools/inject-perf-test.js` (11 captures x 3 flag sets) | time | median of init + sweep under 40 x calib ms | a capture where init + sweep jumps | small slowdowns |
| same | counter | per capture and flag set, in `tools/inject-perf-work.json`: chars at most 125% of the clean value, verifications exactly the clean value | extra scanning on any one page type | slowdown outside keyword matching |
| `tools/dom-fuzz-test.js` (10 malformed-DOM cases) | time | sweep under max(50, 50 x nodes / 500) ms x calib | a hang or runaway cost on hostile DOM | small slowdowns |
| same | counter | per case, in `tools/dom-fuzz-work.json`: chars at most 125% of the clean value, verifications exactly the clean value | a quadratic or repeated scan on a long text, a 5000-node batch scanned twice | the cost of DOM handling |
| `tools/dom-perf-test.js` (20000 keywords) | counter | 500 non-matching cards: at most 2000 verifications; a repeated text: 0 new verifications | a return to the plain loop over all keywords | wall time |
| same | time | first pass at most 100 ms or at most 0.6 x the plain loop | the automaton losing its speed advantage | |
| `tools/anyof-perf-test.js` (20000 keywords, 6 MiB page) | time | budgets scaled by the plain-loop speed measured in the run | quadratic growth on long texts, a slow index build | small slowdowns |
| JVM tests using `Slow.ms` / `Slow.sec` | time | fixed base limit x slow factor | a hang or an unbounded wait | a slow but finite path. Not run while gradle is paused |

## A gate that fails on a one-core box, not in the code

`sweep-budget-test.js` case `hideShorts=true` (cold sweep of 500 cards, median under 60 ms x calib) fails on a 1 vCPU
machine with the **unmodified** script: baseline ratio 2.02 against a limit of 1.70, and 2.11 for the bucket-index
branch on the same box, while `hideShorts=false` sits at 1.62-1.68. The same branch passes both cases on the 4 vCPU box
(ratios 1.41 and 1.58). Do not widen the limit and do not edit the test: run that case on a box with more than one
core, and read the counter line (`chars`, `verif`) instead, which is machine independent.

## Updating a counter bound

A counter bound moves only when the code legitimately scans more. Run the test with `DUMP=1` (it prints `WORK "<case>": [chars,verif]`), check the change is intended, and rewrite the JSON. Chars get 25% slack. Verifications get none. Do not widen a bound to make a run pass.

## Mutation check

Each counter gate was checked against a copy of `anyOf` that scans every text twice with the memo cleared (+100% keyword work). The clean script passed and the mutated one failed on every run, including under load. The wall time of the mutated runs stayed under the time limits, so the counter is the gate that catches it.
