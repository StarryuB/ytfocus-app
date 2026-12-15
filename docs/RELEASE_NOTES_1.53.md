# YTFocus 1.53 release notes (DRAFT)

Changes between the previous build and this one. versionCode 63, versionName 1.53.

## Changes
- A rich section emptied by the round that hid its last card is hidden in that same round. The flush judged the cards of a touched subtree after it had already looked at the section around them, so a section whose last visible card was hidden by a recycled title kept its header and an empty gap until the next sweep. The sections a round touches are now rejudged once every card has been judged. (`tools/rich-section-emptied-test.js`)
- A blocked Short's Next-button wait window no longer survives the visit. It was only cleared inside the on-page branch, so a second visit to the same Short compared the clock with the first visit's start and showed the unavailable page about 250 ms in, before the reel's Next button had its second to appear. Every path change now resets the whole visit state. (`tools/shorts-skip-test.js`)
- After the Next press the app waits on the page's own load state, not on a guessed deadline: a navigation in flight, page data arriving, or a player still fetching keep the wait alive, so a next Short that takes seconds still arrives without a flash. The Shorts feed has no end state (swiping past a channel's last Short loads Shorts from other channels), so this path never concludes "last Short": if nothing arrives and the page goes idle, the app undoes its own hiding and leaves the page exactly as YouTube has it. It never shows the unavailable page on the Shorts path and never navigates back. One long cap (15 s) stops a hung page from keeping the reel hidden forever. (`tools/shorts-skip-test.js`, `tools/shorts-flash-test.js`, `tools/shorts-overlay-test.js`)

- The "Results hidden" page is gone. Hiding is CSS only, as Unhook does it: the script reads the page and adds a class, and `filters.json` hides it (`.ytf-keyword-hidden { display: none !important; }`). Nothing is inserted in place of a hidden container and no text is written. On a search page only the query can hide the results, and a DOM the selectors do not match is left exactly as YouTube has it, so failing to find the container can never hide the page. (`tools/search-hide-css-only-test.js`)

## Not verified on a real phone
- All three changes are checked by node tests that drive the real injection script in jsdom, plus the JVM suite on this tree.

## Build
- RC24 is built from e310747d4df4c259b8125c5b8f64154e9737a3ea on lane/rc19. APK `ytf-rc24-e310747d-release.apk`,
  sha256 `1f0cd5d4aec7621cb04c5af06ef31e126e50a509ebed49dfb7c14d9e36c19e29`, 3.297.525 B, versionCode 63 / versionName 1.53.
