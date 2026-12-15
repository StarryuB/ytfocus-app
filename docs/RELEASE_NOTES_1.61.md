# YTFocus 1.61 release notes (DRAFT)

Changes between the previous build and this one. versionCode 71, versionName 1.61.

## Verified
- A filtered search page is never left blank and the filter never stops pulling. Two caps used to end such a page: the JSON layer cut the continuation token after 5 fully filtered batches (20 in Show-only), so YouTube ended the list; the DOM filler stopped nudging after 6 tries / 20 per page. Both are gone: the continuation token is always kept in both token forms and in every position, so a page whose batches are all blocked keeps paging until an unblocked card survives, and the nudge loop stops only when an unblocked card is visible. (`tools/fill-cap-test.js` 215 nudges / 433 cards, `tools/fill-refill-test.js`, `tools/fill-budget-test.js` 9/9, `EmptyStreakBoundaryTest` 5/5, `RealContinuationTest`)

## Not verified
- The device numbers for a fully blocked search and for a mixed search follow the build; the rig measurement is recorded in STATUS.md.
