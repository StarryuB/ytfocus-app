# Mutant checks of the dom-fuzz harnesses (2026-12-08)

Method: a copy of injection.js with ONE line changed is passed to a harness with INJ=<file>. The app source is never changed. A harness "catches" a mutant when FAIL counts are not empty (the unmutated app has FAIL {} on the same seeds). jsdom only, no phone.

## dom-fuzz-desktop-and-rich (VT=1, seeds 1-75 x 32 configs, 29586 cards checked)

| mutant | change | result |
| --- | --- | --- |
| m1 | foldMarks fast path returns the string unchanged (no accent fold) | FAIL 7 |
| m2 | cardBlocked: no hideChannels branch | FAIL 879 |
| m3 | observer: no rejudge of a text node replaced inside a card | FAIL 7, only YTM-COMPACT-CHANNEL-RENDERER (channel.html.gz) |
| m4 | no show-only (showKw/showCh) | FAIL about 6500 |
| m5 | scanCard0: no hideShorts branch | FAIL 638 |
| control | virtual clock runs same-time timers LIFO instead of FIFO | FAIL {} (VT is not sensitive to this order) |

## dom-fuzz-lazy-skeleton (VT=1 CAND=1, seeds 1-75 x 32 configs, 29586 cards, 1799 probes, 736 wanting hidden)

| mutant | change | result |
| --- | --- | --- |
| a1 | as m1 | FAIL 6 |
| a2 | as m2 | FAIL 684 (35 flicker candidates) |
| a3 | as m3 | FAIL 1 (channel.html.gz), caught weakly |
| a4 | observer does not markDirty an added element, only sets overflow | FAIL {} (survives, see below) |
| a5 | scanCard0 does not reset an auto-hidden card (data-ytf-auto) on recycle | FAIL {} (survives, see below) |
| a6 | no unhide of a keyword-hidden card after a title change | FAIL 751, all FALSE-POSITIVE |
| control | LIFO for same-time timers | FAIL {} |

### a4: near-equivalent survivor
With a4 every added element sets overflow = true, so `if (hadEl) { if (overflow || inCard) markDirty(tg) }` always marks the parent. flushDirty then runs scanNode(parent): querySelectorAll(CONT_ALL) over the whole parent subtree, a superset of the added subtree, plus scanCard on the closest card and its wrappers, plus scanMixHero inside the subtree. Duplicate marks of one parent are judged once per round. So the verdict for each card is the same. The only differences found are cost (the parent container is scanned instead of only the new node) and a node that is removed again before the flush. This is an argument from reading the code in one attempt, not a formal proof. Logged as a known near-equivalent survivor. Do not dig further.

### a5: coverage gap of lazy-skeleton, not an app escape
lazy-skeleton has no auto-hidden (Short, playlist) card that gets recycled, so it cannot see a5. Other harnesses do:
- dom-fuzz-real-cards, seeds 1-20: FAIL 51 (23 + 28), all FALSE-POSITIVE playlist cards in dom-lockup-3b1b-playlists and dom-lockup-search-playlist (library path).
- dom-fuzz-shorts-nested, 200 seeds (INJ patched in by a copy of the harness): FAIL 49 (29 "video wrapper hidden", 20 "card recycled from a Short, was hidden"). The same harness on the unmutated app: FAIL {}.

## dom-fuzz-real-cards oracle
The oracle reads EXTRA_CHANNEL from injection.js (the yt-lockup-view-model metadata row), so it follows the app. Without it, keyword "with" vs the channel "CodeWithHarry" gave 3 false positives (seed 2 mode 4). With it: 20 seeds, 4796 cards checked, 2370 hidden, FAIL {}. Mutant m2 on 3 seeds: FAIL 60.

## Not tested
Other seed ranges for the mutants, other timer orders for the VT control, a real phone, Kotlin.

## dom-fuzz-shorts-nested (200 seeds from seed 1, INJ patched into a copy of the harness, tip c7422c53)

Base (unmutated app): FAIL {}.

| mutant | result |
| --- | --- |
| m1 no accent fold | FAIL {}, survives |
| m2 no hideChannels | FAIL {}, survives |
| m3 no rejudge of replaced text | FAIL {}, survives |
| a4 observer does not markDirty an added element | FAIL {}, survives (near-equivalent, see above) |
| a5 no autoHid reset on recycle | FAIL 49, caught (29 "video wrapper hidden", 20 "card recycled from a Short, was hidden") |
| a6 no unhide of a keyword-hidden card | FAIL {}, survives |

Reading: this harness exercises Shorts and auto-hide (data-ytf-auto) logic only. It does not change keywords, channels or titles in a way that depends on fold, hideChannels, retitle rejudge or unhide, so those mutants survive. Do not use a shorts-nested PASS as evidence for keyword, channel or title logic. (Inferred from the results; its keyword configuration was not read in full.)

## dom-fuzz-real-cards mutant map (seeds 1-20, 2 chunks x 10 x 32 configs, 4796 cards, tip c7422c53)

| mutant | result |
| --- | --- |
| m1 no accent fold | FAIL 1 (MISS, dom-lockup-3b1b-playlists, lib), caught weakly, 1 failure in 20 seeds |
| m2 no hideChannels | FAIL 60 on seeds 1-3, caught |
| m3 no rejudge of replaced text | FAIL {}, survives (real-cards has no retitle op, so TXTONLY does not apply; m3 is caught on normal cards only in desktop-and-rich and lazy-skeleton with TXTONLY=1, see the last section) |
| a5 no autoHid reset | FAIL 51, caught |
| a6 no unhide of a keyword-hidden card | FAIL 296 (148 + 148), all FALSE-POSITIVE, caught |

## Sensitivity map (which harness sees which mutant)

| mutant | desktop-and-rich | lazy-skeleton | real-cards | shorts-nested |
| --- | --- | --- | --- | --- |
| m1 / a1 fold | caught (7) | caught (6) | caught weakly (1) | survives |
| m2 / a2 hideChannels | caught (879) | caught (684) | caught (60) | survives |
| m3 / a3 rejudge text | caught (7, channel cards only); caught on normal cards with TXTONLY=1 (63) | caught weakly (1, channel cards only); caught on normal cards with TXTONLY=1 (34) | survives (no retitle op) | survives |
| a4 added element | not run | survives | not run | survives |
| a5 autoHid reset | survives (caught with AUTOFLIP=1 KEEP=1, synthetic: 358) | survives (caught with AUTOFLIP=1 KEEP=1, synthetic: 352) | caught (51) | caught (49) |
| a6 unhide kwHid | not run | caught (751) | caught (296) | survives |

Not tested: other seed ranges, a real phone, Kotlin. A "not run" cell is not a pass.
## m3 / a3 (no rejudge of in-place text) is caught on normal video cards with TXTONLY=1 (supersedes "channel cards only")

Root cause of the earlier survival: the retitle op rewrote the title text node (characterData, the path m3 removes) AND, right after, the aria-label of the title node and its [aria-label] children (tools/dom-fuzz-lazy-skeleton.js:101, tools/dom-fuzz-desktop-and-rich.js:89). The app handles an aria-label change through the attributes branch (injection.js about 1105-1109: closest card, markDirty), which rejudges the card, so m3 stayed hidden on every card that has an aria-label. A channel card (ytm-compact-channel-renderer) has none, so only there the characterData path was the sole trigger.

Change: the aria-label rewrite is skipped for about half of the retitles when TXTONLY=1 and the title has a real text node (`if(!(process.env.TXTONLY&&node&&R()<0.5))`). With TXTONLY unset, R() is not called, so seeds and counts are unchanged. The oracle is unchanged: the app reads the title text first and uses aria-label only when the text is empty.

Results (VT=1 CAND=1, seeds 1-75 x 32 configs, 29586 cards checked, tip c7422c53):
- unset, unmutated app: lazy-skeleton checked 29586 / hidden 10013 / 1799 probes / 736 wanting / 0 candidates, desktop-and-rich hidden 11943, both FAIL {} (same as before the change).
- TXTONLY=1, unmutated app: FAIL {} on both (lazy-skeleton hidden 9991, 1827 probes, 758 wanting, 0 candidates; desktop-and-rich hidden 11908).
- TXTONLY=1 with m3: lazy-skeleton FAIL 34, desktop-and-rich FAIL 63. Not only channel cards: channel-videos, channel-videos-real, watch, watch-kotlin-live, watch-playlist-hydrated and search cards also fail (MISS and FALSE-POSITIVE).

Use TXTONLY=1 runs when checking retitle logic. Not tested: other seed ranges, real-cards (it has no retitle op), a real phone.

## TXTONLY=1 sensitivity map for the other mutants (VT=1 CAND=1, seeds 1-75 x 32 configs, tip 554f1355)

| mutant | desktop-and-rich | lazy-skeleton | without TXTONLY (before) |
| --- | --- | --- | --- |
| base (unmutated) | FAIL {} (hidden 11908) | FAIL {} (hidden 9991) | FAIL {} |
| m1 fold | FAIL 7 | FAIL 6 | 7 / 6 |
| m2 hideChannels | FAIL 890 | FAIL 686 | 879 / 684 |
| m3 rejudge text | FAIL 63 | FAIL 34 | 7 / 1 |
| a5 autoHid reset | FAIL {} (survives) | FAIL {} (survives) | not run / 0 |
| a6 unhide kwHid | FAIL 1404 | FAIL 764 | not run / 751 |

TXTONLY only changes the m3 verdict. The small differences for m2 and a6 come from the changed random draws of the retitle op, not from a change in the app. a5 still survives on both harnesses with TXTONLY=1.

## a5 (no autoHid reset on recycle): why it survived, and the AUTOFLIP gate

Cause 1 (harness): setContent wipes every attribute of the recycled slot, including the hidden class and data-ytf-auto. YT keeps attributes it does not know. KEEP=1 keeps the marks (class ytf-keyword-hidden and data-ytf-*). KEEP=1 alone changes nothing: TXTONLY=1 KEEP=1, 75 seeds, base FAIL {} and a5 FAIL {} on both, hidden 9991 / 11908 as before.

Cause 2 (pool): the recycle op picks a pool card with the same TAG. In the units of the pool, the only top-level tag that is auto-hidden is YTM-SHORTS-LOCKUP-VIEW-MODEL, and it holds Shorts only. All other top-level tags (YTM-RICH-ITEM-RENDERER, YTM-COMPACT-VIDEO-RENDERER, YTM-VIDEO-WITH-CONTEXT-RENDERER, YTM-COMPACT-CHANNEL-RENDERER) hold other-kind cards only. Playlists exist only as nested YT-LOCKUP-VIEW-MODEL pool cards. So an auto-hidden card is never recycled into a visible kind. Measured (desktop-and-rich, 40 seeds, 948 recycles): 9 recycles of an auto-hidden card, all short to short. A same-tag cross-kind recycle gave 0 events.

Gate: AUTOFLIP=1 (needs KEEP=1, only when hideShorts is on). SYNTHETIC: one YTM-RICH-ITEM-RENDERER per run gets real Shorts markup from the pool nested inside it, the app auto-hides it, then the slot is recycled into a normal rich-item pool card. Own RNG (seed*131+mode*17+5), so the random-op stream is unchanged. The oracle is unchanged. It prints the number of such recycles.

Results (VT=1 CAND=1 TXTONLY=1 KEEP=1 AUTOFLIP=1, seeds 1-75 x 32 configs, tip 20055ed2):
- unmutated app: FAIL {} on both (596 auto-hide then recycle events per harness; lazy-skeleton hidden 9998, desktop-and-rich hidden 11898).
- a5: lazy-skeleton FAIL 352, desktop-and-rich FAIL 358, all FALSE-POSITIVE hidden on rich-item cards (channel-videos and channel-videos-real).

Not tested: a Shorts item nested in a rich-item is synthetic markup, not a captured real card. Other seed ranges, real-cards and shorts-nested with these flags, a real phone, Kotlin.

## Check that KEEP=1 AUTOFLIP=1 does not shift the map (tip 28aab733, seeds 1-75 x 32 configs)

Runs under TXTONLY=1 KEEP=1 AUTOFLIP=1 VT=1 CAND=1 on desktop-and-rich and lazy-skeleton. Mutants are one-line changes of injection.js (INJ=...).

| mutant | desktop-and-rich | lazy-skeleton | TXTONLY map above (without KEEP/AUTOFLIP) |
| --- | --- | --- | --- |
| m1 fold | FAIL 7 | FAIL 6 | 7 / 6, same |
| m2 hideChannels | FAIL 890 | FAIL 686 | 890 / 686, same |
| a6 unhide kwHid | FAIL 1567 | FAIL 858 | 1404 / 764, higher |

The gates do not lower what is caught. m1 and m2 do not go through the auto-hide path, so their counts are equal. a6 rises because the AUTOFLIP recycle also leaves a keyword-hidden card to be unhidden. m3 was not re-run under the gates in this check.

dom-fuzz-real-cards and dom-fuzz-shorts-nested have no KEEP or AUTOFLIP gate (the flags do nothing there). Run without gates:
- real-cards, 20 seeds: unmutated FAIL {}; a5 FAIL 51.
- shorts-nested, 200 seeds: unmutated FAIL {}; a5 FAIL 49 (a copy of the harness with INJ support was used, the committed harness has no INJ).
Both catch a5 on their own. Not tested: the gates ported to these two harnesses, other seed ranges, a real phone, Kotlin.

## AUTOFLIP refinement: m3 no longer masked (tip c19e7fa7, seeds 1-75 x 32 configs)

Problem: under TXTONLY=1 KEEP=1 AUTOFLIP=1 m3 was caught 34 (lazy-skeleton) / 61 (desktop-and-rich), 2 fewer than the 63 with TXTONLY=1 alone. Cause: the AUTOFLIP recycle (setContent plus about 300 ms of extra virtual time) happened before the oracle read. A card that m3 had left with a stale verdict could be judged again by the recycle, or by the app sweep during the extra time, and then agreed with the oracle.

Fixes in both harnesses (AUTOFLIP only, nothing changes when it is unset):
1. AUTOFLIP skips rich-items that already disagree with the oracle. Alone this gave desktop-and-rich 62.
2. The verdict of every card is read into a Map at the same time point as a run without AUTOFLIP (after the normal 150 ms wait, before the flip). Only the flipped card is judged live. This gave 63.

Results (TXTONLY=1 KEEP=1 AUTOFLIP=1 VT=1 CAND=1, desktop-and-rich / lazy-skeleton):

| run | result |
| --- | --- |
| unmutated | FAIL {} / FAIL {} |
| m3 | FAIL 63 / FAIL 34 (before the fix 61 / 34) |
| a5 | FAIL 358 / FAIL 352 (same as before) |
| m1 | FAIL 7 / FAIL 6 (same) |
| m2 | FAIL 890 / FAIL 686 (same) |
| a6 | FAIL 1606 / FAIL 888 (before the fix 1567 / 858, higher) |

Decision: the gates are not ported to dom-fuzz-real-cards and dom-fuzz-shorts-nested. Both already catch a5 (51 and 49 without gates), real-cards has no retitle op, and AUTOFLIP needs synthetic Shorts markup nested in a rich-item, which adds an assumption and catches no mutant that is not caught already.

Not tested: other seed ranges, a real phone, Kotlin.

## Map on a new seed range, seeds 76-150 (lane b6584ff2, 75 seeds x 32 configs)

Runs under TXTONLY=1 KEEP=1 AUTOFLIP=1 VT=1 CAND=1. Mutants are one-line changes of injection.js (INJ=...). Seeds 1-75 in brackets.

| run | desktop-and-rich | lazy-skeleton |
| --- | --- | --- |
| unmutated | FAIL {} | FAIL {} |
| m1 fold | FAIL 5 (7) | FAIL 6 (6) |
| m2 hideChannels | FAIL 946 (890) | FAIL 727 (686) |
| m3 rejudge text | FAIL 73 (63) | FAIL 18 (34) |
| a5 autoHid reset | FAIL 377 (358) | FAIL 376 (352) |
| a6 unhide kwHid | FAIL 1346 (1606) | FAIL 1040 (888) |

No mutant survives on the new range and the unmutated app is clean. The counts change with the seed range, since each range draws other cards and ops. m1 is the weakest mutant (5 to 7 fails): few cards carry accents. m3 on lazy-skeleton drops from 34 to 18 but is still caught.

dom-fuzz-real-cards and dom-fuzz-shorts-nested on the same new range, without gates (they have none), tip a32b150b:
- real-cards, 20 seeds from 76 (4815 cards): unmutated FAIL {}; a5 FAIL 55 (51 on seeds 1-20).
- shorts-nested, 200 seeds from 76: unmutated FAIL {}; a5 FAIL 40 (49 on seeds 1-200). A copy of the harness with INJ support was used.

Not tested: seed ranges beyond 150, m1/m2/m3/a6 on real-cards and shorts-nested, a real phone, Kotlin.

## real-cards and shorts-nested: m1, m2, a6 and a4 (seeds 76+, tip a32b150b, no gates)

dom-fuzz-real-cards (20 seeds from 76, 4815 cards) and dom-fuzz-shorts-nested (200 seeds from 76) have no KEEP or AUTOFLIP gate. The unmutated app is FAIL {} on both. Mutants are one-line changes of injection.js (INJ=...); shorts-nested was run from a copy of the harness with INJ support.

| mutant | real-cards | shorts-nested | real-cards on seeds 1-20 (before) |
| --- | --- | --- | --- |
| m1 fold | FAIL 4 (weak) | survives | 1 |
| m2 hideChannels | FAIL 345 | survives | 60 |
| a5 autoHid reset | FAIL 55 | FAIL 40 | 51 (shorts-nested 49 on seeds 1-200) |
| a6 unhide kwHid | FAIL 338 | survives | 296 |
| a4 added element | survives | survives | not run |

m3 was not run here: real-cards has no retitle op, and shorts-nested survives it per the earlier table.

Why shorts-nested survives m1, m2 and a6: it only checks hideShorts on nested Shorts, with no keyword, channel or accent in its configs, so those mutants cannot change a verdict there. This is an inference from the harness configuration, not checked line by line. It is the scope of the harness, not an app gap.

## a4 (observer: an added element sets overflow instead of markDirty) on all four harnesses

Mutant: in the observer, `if (marks < 300) { marks++; markDirty(an2[k]); } else overflow = true;` becomes `overflow = true;`. Seeds 76-150 (75 seeds x 32 configs) with TXTONLY=1 KEEP=1 AUTOFLIP=1 VT=1 CAND=1 on desktop-and-rich and lazy-skeleton; seeds 76+ without gates on real-cards (20 seeds) and shorts-nested (200 seeds).

| harness | a4 |
| --- | --- |
| desktop-and-rich | FAIL {}, survives (12123 hidden) |
| lazy-skeleton | FAIL {}, survives (9874 hidden) |
| real-cards | FAIL {}, survives |
| shorts-nested | FAIL {}, survives |

a4 survives everywhere, as expected of a near-equivalent mutant (see the a4 section above): with overflow set, the parent is marked and judged over its whole subtree, a superset of the added element, so the verdicts do not change, only the cost. The unmutated app on these ranges is FAIL {} (desktop-and-rich and lazy-skeleton at lane b6584ff2, same harness code; real-cards and shorts-nested at a32b150b).

Not tested: seed ranges beyond 150, a4 on seeds 1-75 with the gates, a real phone, Kotlin.

## VNFOLD gate: more cards with Vietnamese diacritics, so m1 is caught many times

Why m1 (foldMarks fast path returns the string unchanged) was the weakest mutant (5 to 7 fails): the fixtures hold few titles with diacritics, so a missing fold rarely changes a verdict.

Gate: VNFOLD=1 (default off; with it unset nothing changes). SYNTHETIC: the 16 titles are a fixed list written for this gate (Vietnamese with a to a-circumflex, e-circumflex, o-circumflex, o-horn, u-horn, tone marks, d-stroke), not captured from YouTube. Own RNG (seed*977+mode*13+3), so the random-op stream is untouched. Per run: one keyword is taken from a title of the list, written with or without marks, and added to the config; about a third of the cards (at least one) get a list title that contains that keyword, written with marks, without marks, or decomposed (NFD); text node and aria-label are both rewritten. The oracle folds the new title as before. Only when the config has no hideChannels (mode&8) the keyword is added.

Oracle gap found by this gate (not an app bug): the app folds d-stroke to d on purpose (injection.js norm, comment "incl. Vietnamese d-stroke"; replace of the d-stroke, eth variants by d). The harness fold had no rule for it, so a keyword with d-stroke against a title with plain d gave FALSE-POSITIVE hidden (ls 18, dr 22 on 20 seeds). The rule is added to the oracle fold of both harnesses, only when VNFOLD=1.

Run: TXTONLY=1 KEEP=1 AUTOFLIP=1 VNFOLD=1 VT=1 CAND=1, seeds 1-75 x 32 configs, tip a32b150b with the gate patch, desktop-and-rich / lazy-skeleton. Gated map before in brackets.

| run | desktop-and-rich | lazy-skeleton |
| --- | --- | --- |
| unmutated | FAIL {} | FAIL {} |
| m1 fold | FAIL 1188 (7) | FAIL 952 (6) |
| m2 hideChannels | FAIL 890 (890) | FAIL 686 (686) |
| m3 rejudge text | FAIL 130 (63) | FAIL 70 (34) |
| a5 autoHid reset | FAIL 357 (358) | FAIL 352 (352) |
| a6 unhide kwHid | FAIL 1587 (1606) | FAIL 890 (888) |

m1 is caught about 150 times more often. Small decreases: a5 on desktop-and-rich by 1, a6 on desktop-and-rich by 19 (1.2 percent). Likely cause (not checked per card): the Vietnamese retitle rewrites some cards that would have shown an a5 or a6 mismatch. Both are still caught strongly.

Two earlier versions, for the record. Pilot (20 seeds, keyword in every config, d-stroke rule missing): m1 475 / 547, base FAIL 18 / 22 (the oracle gap above). Version 1 with the oracle rule, 75 seeds, keyword in every config: base FAIL {}, m1 1754 / 2102, m3 99 / 178, but m2 only 424 / 594 instead of 686 / 890: the extra keyword hides cards by itself and masked the missing hideChannels branch. Hence the keyword is not added when the config has hideChannels.

### VNFOLD on new seeds 151-225 (not used while building the gate)

Same run line as above (TXTONLY=1 KEEP=1 AUTOFLIP=1 VNFOLD=1 VT=1 CAND=1), 75 seeds from 151 x 32 configs, on 02da902f (gate patch). Seeds 1-75 in brackets.

| run | desktop-and-rich | lazy-skeleton |
| --- | --- | --- |
| unmutated | FAIL {} (FAIL {}) | FAIL {} (FAIL {}) |
| m1 fold | FAIL 1138 (1188) | FAIL 939 (952) |
| m2 hideChannels | FAIL 865 (890) | FAIL 697 (686) |
| a5 autoHid reset | FAIL 372 (357) | FAIL 360 (352) |
| a6 no unhide kwHid | FAIL 1569 (1587) | FAIL 869 (890) |

Reading: no new base FAIL, m1 stays at the same order (about 1000) and the other mutants stay within a few percent, so the gate does not look overfitted to seeds 1-75. m2/a5/a6 differ by seed range, not by the gate (a6 dr -18, ls -21 and m2 dr -25 are the same size as the gate-off variation). Limit: the 16 titles are the same synthetic list for every seed, so a new seed range does not test a new corpus; a different title list is not tested.

### VNFOLD=2: 64-title corpus (overfit check)

VNFOLD=2 (default off; VNFOLD=1 is unchanged and keeps the 16 titles) uses 64 SYNTHETIC titles: the 16 above plus 48 written for this check, not captured from YouTube. They mix full marks, vi+en, digits, emoji, punctuation, upper case, d-stroke and eth (U+00F0) in titles. Same keyword/retitle logic, same own RNG. The oracle fold is unchanged.

Run: TXTONLY=1 KEEP=1 AUTOFLIP=1 VNFOLD=2 VT=1 CAND=1, seeds 1-75 x 32 configs, desktop-and-rich / lazy-skeleton, on b70216f0 plus this patch. 16-title numbers (VNFOLD=1, seeds 1-75) in brackets.

| run | desktop-and-rich | lazy-skeleton |
| --- | --- | --- |
| unmutated | FAIL {} (FAIL {}) | FAIL {} (FAIL {}) |
| m1 fold | FAIL 1096 (1188) | FAIL 883 (952) |
| m2 hideChannels | FAIL 890 (890) | FAIL 686 (686) |
| a5 autoHid reset | FAIL 356 (357) | FAIL 351 (352) |
| a6 no unhide kwHid | FAIL 1595 (1587) | FAIL 891 (890) |

m3 and a4 with VNFOLD=2 (same run line, seeds 1-75 x 32, on 23fbd201): m3 rejudge text FAIL 130 / 70 (VNFOLD=1: 130 / 70; without VNFOLD: 63 / 34), a4 added element FAIL {} / FAIL {} (survives, near-equivalent as before; the unmutated app is also FAIL {}).

Reading: base has no new FAIL on the larger corpus, m1 stays at the same order (about 1000, 7 to 8 percent lower than with 16 titles), the others are within 8 of the 16-title numbers. No overfit to the 16 titles is visible. Limit: the 48 new titles are still written by the same author as the 16, so they share habits; real YouTube titles are not tested.

### VNFOLD eth patch: eth / capital eth titles and a guard (found by hex-parity r190)

Two holes in the gate. (1) A mutant of injection.js norm that drops eth (U+00F0) or capital eth (U+00D0) from the d-stroke class survived, because none of the 16 titles held either letter. norm replaces the class before toLowerCase, so capital eth is not the same case as eth. Fix: two titles added to the list, 'Quê hương ðẹp như mơ' (eth) and 'Ðồng quê mùa gặt' (capital eth), now 18 titles (VNFOLD=2 holds them too, 66); the "no marks" variant of a title maps d-stroke and eth to d, capital to D. (2) A mutant of the ORACLE fold (the regex in tools/dom-fuzz-*.js, not the app) that drops d-stroke or capital d-stroke left no title holding the keyword (the keyword is folded from a lowercased word, the title is folded from the capital) and crashed with TypeError on cand[0].normalize. Now the harness prints "VNFOLD: no title holds the keyword" and records a FAIL on purpose (kind "VNFOLD no title holds the keyword").

Run: TXTONLY=1 KEEP=1 AUTOFLIP=1 VNFOLD=1 VT=1 CAND=1, seeds 1-75 x 32, on e74c0fc1 plus this patch.

| run | desktop-and-rich | lazy-skeleton |
| --- | --- | --- |
| unmutated | PASS, FAIL {} | PASS, FAIL {} |
| app mutant: eth dropped from the class | FAIL 62 | FAIL 52 |
| app mutant: capital eth dropped | FAIL 35 | FAIL 27 |
| oracle mutant: d-stroke dropped | FAIL 50, 15 lines of the new message, no TypeError | not run |
| oracle mutant: capital d-stroke dropped | FAIL 13, 20 lines of the new message, no TypeError | not run |

The oracle mutants are untracked copies of the harness (not committed). That the two app mutants survived before the patch is hex-parity's finding; I did not re-run them on the old 16 titles. The two added titles change the random draws of VNFOLD=1 (the list is longer), so the earlier VNFOLD=1 tables (m1 1188 / 952 and the rest) can no longer be compared number by number with a new run; I did not re-run m1, m2, m3, a5, a6 with the 18 titles. Not tested: the oracle mutants on lazy-skeleton, VNFOLD=2 with these patches.

Not tested: m3 and a4 on 151-225, real-cards and shorts-nested with VNFOLD (no gate there, by decision), a real phone, Kotlin.

## VNFOLD=3: REAL titles from corpus.json (overfit check against a hand-written list)

VNFOLD=3 (default off) reads the titles at run time from tests/dom-regression/corpus/corpus.json (captured from m.youtube.com on 2026-12-05, the field `title` of the cards of all sources); nothing is copied into the harness. Kept: 93 titles with at least 2 Vietnamese letters with marks and length 12 or more. Dropped, not trimmed: 41 Shorts aria strings that carry a view-count / "play Short" tail (a trimmed string would be a made-up fixture). The harness prints "VNFOLD=3: real titles from corpus.json 93". Same keyword / retitle logic and own RNG as VNFOLD=1 and 2, oracle unchanged.

Topic limit: the Vietnamese sources of the corpus are three searches (nhac tre, hai kich, game thu), so the titles cover music, comedy and games only. 68 of the 134 candidate strings (clean and Shorts) hold a d-stroke, 101 digits, 18 emoji, 1 is not NFC (counts for all 134, not for the 93).

Run: TXTONLY=1 KEEP=1 AUTOFLIP=1 VNFOLD=3 VT=1 CAND=1, seeds 1-75 x 32 configs, desktop-and-rich / lazy-skeleton, on e74c0fc1 plus this patch. VNFOLD=1 numbers (16 titles) in brackets.

| run | desktop-and-rich | lazy-skeleton |
| --- | --- | --- |
| unmutated | FAIL {} (FAIL {}) | FAIL {} (FAIL {}) |
| m1 fold | FAIL 973 (1188) | FAIL 782 (952) |
| m2 hideChannels | FAIL 890 (890) | FAIL 686 (686) |
| m3 rejudge text | FAIL 129 (130) | FAIL 70 (70) |
| a5 autoHid reset | FAIL 358 (357) | FAIL 352 (352) |
| a6 no unhide kwHid | FAIL 1590 (1587) | FAIL 890 (890) |

Reading: no new base FAIL, m1 stays at the same order (about 1000, 18 percent lower than with the 16 hand-written titles), the others are equal or within 3. So the gate does not depend on the hand-written list. Not tested: titles outside music / comedy / games, other seed ranges with VNFOLD=3, real-cards and shorts-nested, a real phone, Kotlin.
## KEEP and AUTOFLIP are on by default (a5 dies in a run without flags)

Decision (Main, 2026-12-09): dom-fuzz-desktop-and-rich and dom-fuzz-lazy-skeleton now run with KEEP and AUTOFLIP on when the variables are unset. KEEP=0 turns KEEP off, AUTOFLIP=0 turns AUTOFLIP off, for debugging. AUTOFLIP needs KEEP, so KEEP=0 also turns AUTOFLIP off. TXTONLY, VNFOLD, VT and CAND are unchanged (still off unless set). The old env KEEP=1 AUTOFLIP=1 still works (any value except 0 means on). real-cards and shorts-nested have no such gate and are unchanged.

Run: VT=1 CAND=1 only (no TXTONLY, no VNFOLD), seeds 1-75 x 32 configs, on cb4fd0b7 plus this patch. "on" = no KEEP/AUTOFLIP variable, "off" = KEEP=0 AUTOFLIP=0 (the old default). desktop-and-rich / lazy-skeleton.

| run | on (new default) | off (old default) |
| --- | --- | --- |
| unmutated | FAIL {} / FAIL {} | FAIL {} / FAIL {} |
| a5 autoHid reset | FAIL 355 / 351 (dies) | survives / survives |
| m1 fold | FAIL 7 / 6 | FAIL 7 / 6 |
| m2 hideChannels | FAIL 879 / 684 | FAIL 879 / 684 |
| m3 rejudge text | FAIL 7 / 1 | FAIL 7 / 1 |
| a6 no unhide kwHid | FAIL 1572 / 869 | FAIL 1367 / 751 |

Reading: a5 is caught without any flag. m1, m2, m3 are equal in both modes; a6 rises with the default (the AUTOFLIP recycle also leaves a keyword-hidden card to be unhidden, as in the earlier gate check). m1 and m3 stay weak in this plain run (7 / 6 and 7 / 1): they need VNFOLD=1 (or 2, 3) and TXTONLY=1 to be caught many times, see the sections above. Three of the 24 runs were killed by the machine (out of memory, 6 node processes at once on an 8 GB host) and were re-run alone with the same settings: a6 desktop-and-rich off, m1 lazy-skeleton off, m3 lazy-skeleton on; the numbers in the table are from the re-runs.

a5 on real-cards and shorts-nested today (no gate there, INJ=mutant, shorts-nested from an untracked copy of the harness with the INJ line added, not committed), same cb4fd0b7: unmutated FAIL {} on both; a5 real-cards 20 seeds from 76: FAIL 55 (map before: 55, same seeds); shorts-nested 200 seeds from 76: FAIL 40 (map before: 40).

Not tested: other seed ranges in the default mode, a4 in the default mode, a5 on seeds 1-20 of real-cards and 1-200 of shorts-nested today, a real phone, Kotlin.

## VNFOLD: oracle mutant without capital eth survived (found by hex-parity r191), fixed with a reference fold

Problem: a mutant of the ORACLE fold regex in tools/dom-fuzz-*.js that drops capital eth (U+00D0) survived under VNFOLD=1 (desktop-and-rich and lazy-skeleton, 75 seeds x 32 configs: PASS / PASS, reproduced on 7b6c4b46), although the app mutant without capital eth was caught (35 / 27) and the oracle mutants without d-stroke and without capital d-stroke were caught.

Cause (read from the code, confirmed by the result below): the VNFOLD retitle took the keyword (vnTok) and the candidate titles with the same fold as the oracle. With an oracle fold that misses capital eth, the title with capital eth ("Ðồng quê mùa gặt") no longer contained the keyword "dong" and was filtered out of the candidates, so the oracle and the app could never disagree about it (the other mutants were caught only through the empty-candidate guard of the previous section or through other titles).

Fix: a second fold, foldRef, in both harnesses. It always folds d-stroke, capital d-stroke, eth and capital eth to d, like the app. vnTok and the candidate filter use foldRef; the oracle verdict still uses fold. The unmutated harness draws exactly the same cards and keywords as before (foldRef equals fold when fold is not mutated). The empty-candidate guard stays as a safety net, but with foldRef it no longer fires for these mutants: they now fail as FALSE-POSITIVE (the app hides the card, the mutated oracle says it must not be hidden).

Run: VNFOLD=1 VT=1 CAND=1 (default KEEP and AUTOFLIP on), seeds 1-75 x 32 configs, on 7b6c4b46 plus this patch. desktop-and-rich / lazy-skeleton.

| run | before the fix (on 7b6c4b46) | after the fix |
| --- | --- | --- |
| unmutated | PASS / PASS | PASS (FAIL {}) / PASS (FAIL {}) |
| oracle without capital eth | PASS / PASS (survives) | FAIL 36 / 27 (FALSE-POSITIVE) |
| oracle without d-stroke | dies (earlier run: 50, with the guard message) | FAIL 97 / 87 (FALSE-POSITIVE) |
| oracle without capital d-stroke | dies (earlier run: 13, with the guard message) | FAIL 14 / 11 (FALSE-POSITIVE) |
| app m1 fold, TXTONLY=1 | not run on this tip | FAIL 1245 / 1002 (older VNFOLD=1 map on cb4fd0b7: 1188 / 952) |

The mutant copies of the harness are untracked files and are not committed. Not tested: VNFOLD=2 and 3 with the fix (the harness change is the same code path; not run), other seed ranges, m2, m3, a5, a6 with the fix (unchanged by construction, not run), oracle mutants that drop only eth (lowercase), a real phone, Kotlin.
