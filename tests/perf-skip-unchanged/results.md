# Skip unchanged cards in the global sweep: results

Base: aaefd05b. Measured in node + jsdom (stand-in, not a real browser). Kotlin not touched.

## scanCard counts (tools/skip-unchanged-test.js)
- Continuation, 4 x 50 cards appended onto 1000: base 1400, patched 200 (ceiling 300). Red before the change, green after.
- Single 200-card insert: 2400 to 1400 (the rest is the observer parent rescan, a separate item).
- Retitle in place 102 to 4; recycle same tag/retag 102 to 3; nested wrapper 42 to 2-4; library navigate back and forth 150 = 150 (no skipping across navigation).
- Hidden sets identical to base in every case.

## Mutants (flushDirty disabled so only the sweep catches a retitle)
- Base and patched: 12 hidden, correct.
- voidMarks as no-op: 10 hidden, red.
- No takeRecords before the sweep: 10 hidden, red.

## Suites
- dom-fuzz-seeded: 60/60 PASS.
- Full suite (tools/*-test.js and tests/dom-regression/*.mjs), base vs patched, per-file exit code and PASS/FAIL counts: identical except the new test file (exit 0, 2 PASS) and one release dry-run test whose PASS count was 0 in the base run and 1 in the patched run (it passes when run alone on the patched tree). Files with non-zero exit: base 28, patched 28. Files with FAIL lines in patched: 22.
- Hidden-set dump (17 fixtures x 5 configs): base and patched identical (85 lines).

## Not checked
Real Chrome, real YouTube, Kotlin build.
