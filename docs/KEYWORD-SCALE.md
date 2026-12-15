# Keywords at scale: 20, 1 000 and 10 000 lines

What a real list costs in the page, what the matcher does with it, and the two rules added for large lists
(`ch:` channel blocks and a time budget per regular expression).

## How these numbers were taken

- Machine: InstaBox `hark`, 4 vCPU x64, node v22.23.3, jsdom 31.0.1. **Not a phone**: a phone is slower by an
  unmeasured factor, so read the numbers as a comparison between list sizes on one machine, not as device timings.
- Fixture: a feed of 500 cards (titles from `tools/corpus/corpus.js`, 40 channel names). Every 10th card carries a
  keyword from the list, the rest are ordinary titles.
- One sweep = every one of the 500 titles is rewritten, so every card is judged again; 20 sweeps per list size, and
  p50/p95 are taken over those sweeps.
- Command: `NODE_PATH=<jsdom> node --expose-gc tools/kw-scale-bench.js 1,20,1000,10000 20 500`
- Memory: `tools/keyword-index-heap-bench.js`, one fresh process per size (200 cards), so the heap is not shared
  between runs.

## What the matcher costs (main, before this change)

| keywords | eval (parse + compile) | first flush (index build + first sweep) | sweep p50 | sweep p95 | per card p50 | per card p95 | list parse |
|---|---|---|---|---|---|---|---|
| 1 | 30.9 ms | 89.3 ms | 69.2 ms | 92.2 ms | 0.04 ms | 0.06 ms | 0.1 ms |
| 20 | 14.2 ms | 76.5 ms | 67.5 ms | 80.5 ms | 0.04 ms | 0.07 ms | 0.1 ms |
| 1 000 | 18.3 ms | 63.3 ms | 68.3 ms | 127.4 ms | 0.05 ms | 0.07 ms | 3.5 ms |
| 10 000 | 56.2 ms | 64.1 ms | 60.0 ms | 66.6 ms | 0.04 ms | 0.06 ms | 30.2 ms |

Memory (fresh process, 200 cards): the list costs 0.82 MB at 20 keywords, 2.79 MB at 1 000, **20.43 MB at 10 000**;
the Aho-Corasick index adds the same ~8.2 MB at every size.

## What that says

The matcher is already the right data structure: one Aho-Corasick pass per text, decisions memoised per title. The
per-card cost is flat from 20 to 10 000 keywords (0.04–0.05 ms p50, 0.06–0.07 ms p95), and a whole 500-card sweep
is dominated by the DOM work around it (about 58–70 ms), not by matching. A first-character bucket list or a second
index would not move these numbers.

What does grow with the list is what happens once per page load: parsing the lines (`parse_list` 30 ms at 10 000) and
the heap they hold (about 20 MB, roughly 2 KB per line, because every rule is a JS object with its own exclusion
array). That is the next thing to change, not the search structure; it is not fixed in this change.

## Added for large lists

**`ch:Name` blocks a whole channel.** The title is not consulted at all; the channel name must match as a whole word,
exactly like the Hide-channel list of a Topic. An empty `ch:` line is dropped, and a `ch:` line is never a keyword.
Vectors: tests/fixtures/kw-rules-vectors.json (`ch:` cases, both layers).

**A pattern that runs too long switches itself off.** Each evaluation of a `re:` line is timed; one that takes more
than 8 ms is disabled for the session and counted (`data-ytf-re-off` on the page, `KeywordRule.disabledPatterns` in
the app), and every later card is judged as if the line were not there. The budget is a property, so a test can lower
it; `KeywordRuleRegexBudgetTest` and the DOM test `tools/kw-rules-dom-test.js` (case R8) prove the switch-off.

## After

Re-measured on the same machine and fixture with these two rules in place (they add one loop over the channel list
per card and one timer per regex evaluation; the bench list has no `ch:` lines, so the loop is over an empty array):

| keywords | eval | first flush | sweep p50 | sweep p95 | per card p50 | per card p95 |
|---|---|---|---|---|---|---|
| 20 | 12.1 ms | 65.5 ms | 62.8 ms | 77.7 ms | 0.04 ms | 0.06 ms |
| 1 000 | 20.1 ms | 66.4 ms | 67.4 ms | 84.9 ms | 0.05 ms | 0.06 ms |
| 10 000 | 54.3 ms | 69.9 ms | 64.8 ms | 75.4 ms | 0.05 ms | 0.06 ms |

The differences are inside the run-to-run spread of this machine (the same code measured 57–74 ms p50 across runs);
nothing here got slower in a way these numbers can resolve.

## Behaviour at 20 keywords is unchanged

`tests/fixtures/kw-rules-vectors.json` (50 cases: accents, word boundary, regex, scopes, exclusions, `ch:`) runs
through both layers (`KeywordRuleVectorsTest` on the JVM, `tools/kw-rules-vectors-test.js` against the real
`injection.js`), `KwFuzzTest` compares the JVM matcher with its independent Python reference over 30 000 rows,
`BlockerFuzzTest` compares `JsonFilter.Blocker` with the real `cardBlocked`, and the repo's own `eq-matrix`,
`start-excl-matrix` and `preset-*` matrices pin the old syntax.
