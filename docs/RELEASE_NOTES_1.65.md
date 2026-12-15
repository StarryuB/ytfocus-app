# YTFocus 1.65 release notes (DRAFT)

Changes between the previous build and this one. versionCode 75, versionName 1.65.

## Verified
- No app-imposed limit ends a filtered page: a card that survives six emptied batches (hide-only) or twenty-one pages (Show-only) is reached. The pull stops only on a visible card, a missing continuation sentinel, YouTube own end-of-results message, or the 60 s safety stop. (`LateSurvivorTest`, `tools/fill-end-test.js` 5/5)
- The continuation cut of 1.64 is not in this build: nothing the app does ends a filtered page any more, so the 1.64 line about releasing the token after 3 empty batches (hide-only) or 20 (Show-only) does not describe 1.65. (`LateSurvivorTest`, `RealContinuationTest`)
- The filler scrolls the document to the bottom before dispatching its scroll events, so the continuation sentinel really enters the viewport. Rig 2026-12-12 with the previous build: "cooking" had the spacer at 666 px, the sentinel in the DOM, page 770 px / viewport 513 px, 34 s of nudges and no continuation; a synthetic scroll event alone never moves the viewport. (`tools/fill-end-test.js`)
- A results page with no visible card keeps pulling continuations, whichever layer removed the cards: the filler now starts when no result card is visible (also when the JSON layer cut every item and no hidden node exists), stops on the first visible card or on YouTube's own end-of-results message, and ends after 60 s with neither, logging `[ytf] fill stop`. Rig 2026-12-12 before this build: "cooking" 0 cards / 0 visible / blank after 25 s and two swipes; "neovim setup" 3 -> 12 cards after two swipes, so continuations themselves work. (`tools/fill-end-test.js`)
- A filtered search page is never left blank and the filter never stops pulling. Two caps used to end such a page: the JSON layer cut the continuation token after 5 fully filtered batches (20 in Show-only), so YouTube ended the list; the DOM filler stopped nudging after 6 tries / 20 per page. Both are gone: the continuation token is always kept in both token forms and in every position, so a page whose batches are all blocked keeps paging until an unblocked card survives, and the nudge loop stops only when an unblocked card is visible. (`tools/fill-cap-test.js` 215 nudges / 433 cards, `tools/fill-refill-test.js`, `tools/fill-budget-test.js` 9/9, `EmptyStreakBoundaryTest` 5/5, `RealContinuationTest`)

## Not verified
- The device numbers for a fully blocked search and for a mixed search follow the build; the rig measurement is recorded in STATUS.md.
