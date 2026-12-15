# YTFocus 1.60 release notes (DRAFT)

Changes between the previous build and this one. versionCode 70, versionName 1.60.

## Verified
- A blocked card is hidden before it is ever painted. A card whose title arrives in a later mutation than the card itself used to be judged one frame late, in the rAF batch, so it could be painted once and then vanish: 100% of hidden cards had a 1-frame gap (2-35 ms) between entering the DOM and being hidden, 51-128 cards per query on m-search (2026-12-12). The observer now judges the containing card synchronously in its own callback, which runs before the next paint. Same two queries, two runs each: every hidden card is hidden in the frame it enters the DOM, 0 one frame later (106/106 and 125/129 on "tingles", 8/8 and 9/9 on "rain sounds"). The 300 ms hold for untitled cards was removed: it never ran in any measured run. (`tools/kw-hide-before-paint-test.js`)

## Not verified
- Measured in a Chromium harness that injects into the served HTML, not on a device. The device run follows the build; the rig's topic filter cuts cards at the data layer, so the DOM-hiding path is not exercised there.
