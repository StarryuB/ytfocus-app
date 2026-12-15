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

## What was done

Two changes, in this order, both measured with `tools/keyword-index-heap-bench.js` on the same 4 vCPU box, 200 cards,
five runs per size, min and max reported because the spread is tiny:

| lines | before (`e599138`) | rules packed | **bucket index (`e4a2f4b`)** |
| --- | --- | --- | --- |
| 20 | 0.85 MB | 0.85 MB | 0.82 MB (min 0.82, max 0.83) |
| 2 000 | 4.68 MB | 4.45 MB | **1.05 MB** (min 1.05, max 1.05) |
| 10 000 | 20.38 MB | 19.20 MB | **1.73 MB** (min 1.71, max 1.73) |

1. **The rules are packed** (`packRules`): the phrases stay strings and the mode and the exclusions go into typed
   arrays, and `anyOf` reads either shape. That alone saved 0.23 MB at the cap, because the objects were never the
   cost.
2. **The app sends the lists parsed** (`JsonFilter.packForPage`): each rule travels as `[mode, phrase, exclusions]` in the
   same field the raw lines used, so the page never normalises a line twice and the injected config does not grow a second
   copy of the same list (the 1 MiB bound in `ConfigFlowSurvivesRedTest`). Page-side eval fell from 15.5 ms p50 to 7.5 ms
   at 2 000 lines and from 42.3 ms to 7.9 ms at 10 000.
3. **The trie is replaced by a bucket index**: the phrases are sorted by their first two code units and each text
   position costs one binary search plus a scan of that one bucket. One-character phrases are kept aside. That is
   where the memory went: 3.3 MB of trie nodes at the cap became 16 KB of index. The raw `CFG.keywords` and the other
   three lists are dropped once packed, since nothing reads them afterwards (the Shorts check now asks the packed
   list).

**The 1 MB target at the cap was not met: 1.05 MB.** What is left is the phrase strings themselves, about 0.23 MB from
20 lines to 2 000 (2 000 normalised strings), not the index, which is 16 KB. Getting under 1 MB would mean storing the
phrases in one large string with offsets instead of 2 000 separate strings; that was deliberately not done, because it
adds a layer of indirection to the hottest loop for 50 KB.

At 10 000 lines the change is 20.38 MB to 1.73 MB, so the headroom above the product cap is no longer a cliff.

## Four bugs this change hit, and how to avoid them

Three were caught by the repo's own tests, one was made while fixing them:

- **Signed shift.** `(c << 16) | c2` is signed in JavaScript, so any code unit above 0x7FFF makes the key negative and a
  `Uint32Array` comparison then orders it wrongly. Symptom: CJK and Hangul keywords silently stopped matching (44 cases
  in `tools/blocker-fuzz-test.js`). Avoid it by `>>> 0` on both the build and the lookup side.
- **A one-character phrase in `^` mode.** The separate one-character path checked the word boundary but not that the hit
  is at position 0, so `^x` matched anywhere (20 fuzz cases). Symptom: cards hidden that should not be. Any shortcut
  path has to repeat every mode check, not just the one that looks relevant.
- **Reading the packed list before it exists.** `preHideShorts` runs at load, before the rules are packed, so asking
  the packed list threw `Cannot read properties of undefined`. Symptom: the whole script dies and no filtering happens
  (`tools/redirect-gates-test.js`, exit 1). Anything that can run before the pack step has to fall back to the raw
  config.
- **A new config name.** Reading `CFG.kwN` broke `tools/config-roundtrip-test.js`, which checks that `injection.js` only
  reads the names `toJson` writes. Symptom: CI red on a name the app never sends. Do not add a field to the page
  config for a value the page can compute; derive it instead.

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
