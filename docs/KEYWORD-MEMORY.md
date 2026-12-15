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

The same list, stored three ways, same harness, same 2 000 and 10 000 lines:

| representation | 2 000 lines | 10 000 lines |
| --- | --- | --- |
| `{mode, text, excl: [{text, word}]}` per line (what the tree does now) | 4.4 MB | 20.4 MB |
| the same objects with the exclusion list always empty | 4.35 MB | 19.8 MB |
| the normalised phrase string only | 0.78 MB | 2.18 MB |
| current, with `CFG.keywords` dropped right after parsing | 4.19 MB | 19.6 MB |

So the cost is the rule object per line, not the configuration it came from: dropping the raw `CFG.keywords` array
after parsing saves 0.3-0.6 MB, while keeping only the normalised strings saves 3.6 MB at the cap and 18 MB at 10 000.
Exclusions are not the driver either (removing them changes almost nothing); the per-line object itself, its `mode`
string and the arrays that hold them are.

## The change that would fix it

Store the list packed instead of one object per line:

- `txt: string[]` the normalised phrases (the only part that is real data),
- `mode: Uint8Array` one byte per line (0 contains, 1 exact word, 2 starts-with),
- `exTxt: string[]` the exclusion texts, `exStart: Uint32Array` and `exCnt: Uint8Array` (where a line's exclusions
  begin and how many), `exWord: Uint8Array` the whole-word flag of each exclusion.

That is 6 bytes of metadata per line plus the strings, and it is expected to land near the 0.8-1.0 MB measured for
strings only at the cap, against 4.4 MB now. `parseKw` keeps its normalisation exactly as it is; it becomes the
builder of the packed form rather than the producer of retained objects.

Only four places read the rules: `buildIdx` (needs the phrase), `anyOf` (phrase, mode, exclusions), `exclOk` and the
`.length` tests in `cardBlocked` / `topicActive` / the Shorts paths. The automaton and the memo are untouched.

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
