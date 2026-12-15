# What a keyword list costs in memory

Measured on the launch tree (`37f508aa`), not changed. This records what a long keyword list costs in the page and
what the cheapest fix looks like, so the next person does not have to measure it again.

## How the numbers were taken

- Node v22.23.3 with jsdom 31.0.1, `--expose-gc`, two forced collections before every reading, `heapUsed` read three
  times per configuration: after jsdom is built (base), after the real `app/src/main/assets/injection.js` of `37f508aa`
  is evaluated with the list in `__YTF_CONFIG__`, and after a first scan of 200 cards.
- One JSDOM per configuration, so no reading inherits another's heap. The list cost is the delta against the same
  configuration with 0 lines.
- Lines are the four shapes the box really holds: a plain phrase, `=` exact word, a Vietnamese phrase with a `!`
  exclusion, and a long multi-word phrase.
- **Not a phone.** This is V8 in jsdom, so read the numbers as a comparison between representations on one machine, not
  as device figures. The product cap is 2 000 lines (`KeywordText.MAX_LINES`), so 2 000 is the size that matters and
  10 000 only shows how the cost scales.

## What the list costs

Deltas against the same page with no list at all, so the script and jsdom's own cost are subtracted:

| lines | added by the eval (the list) | added after a first scan of 200 cards |
| --- | --- | --- |
| 0 | 0.9 MB | 2.3 MB |
| 2 000 | 4.4 MB | 12.7 MB |
| 10 000 | 20.4 MB | 28.6 MB |

About 2 KB per line, linear in the list. At the cap that is 4.4 MB of page heap before any card is judged. The scan
column is 8.3 MB at every size, so it is the 200 cards' own DOM, not the index; the list is the eval column.

## Where the 2 KB per line goes

Measured by switching parts of the page off in a copy of `injection.js`, same harness, 2 000 and 10 000 lines:

| what is kept | 2 000 lines | 10 000 lines |
| --- | --- | --- |
| the whole list as it is now (rules + automaton) | 4.22 MB | 19.17 MB |
| the same, with the automaton never built (`anyOf` returns false) | 0.88 MB | 2.30 MB |
| the normalised phrase strings only, no rules, no automaton | 0.78 MB | 2.18 MB |
| `CFG.keywords` dropped right after parsing, automaton still built | 4.10 MB | 19.60 MB |

So the split at the cap is roughly: **the automaton 3.3 MB, the phrase strings 0.85 MB, the rule objects 0.25 MB**.
The Aho-Corasick trie is the cost, not the rule list, and it is built on the first scan rather than at page load.

An earlier probe that reported "0.78 MB if the list is kept as strings" was measuring this same strings figure while
silently switching the automaton off: an array of strings has no `.text`, so `anyOf` threw and no trie was built. The
number was right for the strings and wrong as a statement about the list.

## What was tried: packing the rules

The rules are now packed (`packRules` in `injection.js`): the phrases stay strings and the mode and the exclusions go
into typed arrays, with `anyOf` reading either shape. Behaviour is identical (all gates and the new differential test
below), and it saves **0.23 MB at the cap** (4.68 MB before, 4.45 MB after, median of five runs of
`tools/keyword-index-heap-bench.js` at 2 000 lines) and 1.2 MB at 10 000. That is 5%, not the 4x the strings-only
figure suggested, because the objects were never the cost.

## The change that would actually fix it

Replace the trie with something that does not need one node object per character. The cheapest shape for a list this
size is a bucket index on the first characters of each phrase (a `Uint32Array` of bucket starts over the sorted
phrases, then a linear scan inside the bucket): a few hundred KB for any list size instead of 3.3 MB at the cap, and
for 2 000 lines the average bucket holds one or two phrases, so the scan is a handful of `indexOf` calls per text.
It has to keep the memo, the counter hooks and the same verdicts; the same gates below are the proof.

## How to prove nothing changed

- The counter gates already in the repo must report the same work counts, not merely pass: `tools/sweep-budget-test.js`
  (chars walked, verifications), `tools/dom-perf-test.js` at 20 000 keywords (at most 2 000 verifications for 500
  non-matching cards), and the per-capture numbers in `tools/inject-perf-work.json` and `tools/dom-fuzz-work.json`.
  Those hooks sit on the scan loop and on the `ytfStats.verif++` line, so the packed reader has to keep both lines where
  they are; if a hook cannot be found the gate fails loudly instead of passing with no count.
- The vector suites pin the semantics on both sides: `tools/kw-modes-vectors-test.js`,
  `tools/channel-match-vectors-test.js`, `tools/keyword-box-vectors-test.js`, `tools/ime-vi-vectors-test.js`,
  `tools/eq-matrix-test.js`, plus the fuzzers `tools/blocker-fuzz-test.js` and `tools/jsmatch.js`.
- Add one differential test while doing it: the old object matcher and the packed matcher both kept in the test file,
  run over the corpus with the same lines and titles, and every per-title verdict compared. That is the check the
  counter gates cannot give, because they only see the totals.

## Not measured

The app side has the same shape (`JsonFilter.Kw` per line plus `MatchIndex`) and holds the list for the whole process,
so it is worth the same treatment; its heap was not measured here because that needs a JVM bench, and no JVM figure is
claimed.
