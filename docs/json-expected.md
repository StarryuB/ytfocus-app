# JSON-layer tests: expected results (written BEFORE any run)

Status: none of the classes below were compiled or run (gradle paused). "Expected" is a prediction from reading the code, not a result.
Branch order: empty-fast c16c04b, json-shapes5 0306687, json-robust 9e7953f, next-real 41cc295, search-browse-real 9812664, channel-featured 5833eeb, empty-shell e4e6da6, empty-shelf b0d042c. json-shelf 5db2348 = unhook-gap de8577f + b0d042c. json-coverage 9dd68e5 is on origin/main 465e29a (no chain).

| Branch | Test class | Without its fix | With its fix | Notes |
|---|---|---|---|---|
| empty-shelf b0d042c | EmptyShelfTest (new tests in the class) | RED: a shelfRenderer.content.horizontalListRenderer/verticalListRenderer whose items were all filtered stays as an empty shell | GREEN. Last measured full suite 706/0/0 | measured earlier, not a prediction |
| json-shelf 5db2348 | ShelfTest.flagOffByDefaultAndNeedsNothing | compile error (field used by test exists on unhook-gap, but needsJsonFilter ignores it): assertTrue(needsJsonFilter) fails | GREEN | Config(hideShorts/hidePlaylist/hideMixes=false) must give needsJsonFilter false |
| json-shelf | ShelfTest.kotlinAndJsUseTheSameShelfList | n/a (new const) | GREEN if injection.js is found at one of the tried paths; otherwise SKIPPED (check the skip count). Fails if the two regexes drift | compares text between "var INAPT_SHELF = /" and "/;" |
| json-shelf | ShelfTest.realCapturesFlagOnDropsPeopleAlsoSearch | RED (3 real WEB hl=en files keep the inapt shelves) | GREEN expected. Risk: a shelf with a matching subtitle sits in a section that has other children, so the "no new empty section" check could differ | SKIPPED if /work/ytf/real4en is missing |
| json-shelf | ShelfTest.syntheticShelvesTitleAndSubtitle | RED | GREEN expected. 'Top news' and 'Ordinary' must remain; 'Mọi người cũng tìm kiếm' as a TITLE is matched by neither list entry ('moi nguoi cung tim' is not in the list), so that case may fail. Prediction: 1 failure on the title-only VI case unless the shared list has it | the subtitle form of the same text also needs 'moi nguoi cung tim', which is not in the list either |
| json-coverage 9dd68e5 | RealCoverageTest (9 tests) | (no product change; tests of existing behaviour) | Expected GREEN or SKIPPED. Uncertain ones: playlistPageHideAppliesShowOnlyDoesNot (exempt path: process(text, true) hide matching; my accuracy() skips the show-only half), nextMixRelatedLockupsStillFiltered (lockups on next_mix include a mix/playlist type: hidePlaylist=false/hideMixes=false set, so only keywords act), searchPlaylistLockupsFollowHidePlaylist (the RD check assumes Mix content ids start with RD) | any failure is first a test-assumption problem; compile errors are possible (never compiled) |
| json-coverage | RealCoverageTest.watchNextMixPanelHideKeywordRemovesItsItems, watchNextMixPanelIsKeptWhenShowOnlyIsExempt | n/a | GREEN expected. playlistPanelVideoRenderer IS in VIDEO_KEYS (95d0c17f), and Hide always wins: a Hide keyword removes matching watch-queue items. Only Show-only is exempt on an own-list watch (process(text, true)): the queue stays whole. (The first version of this row said the queue is untouched by keywords; the r11d run showed 25 -> 23 and that claim was dropped.) | a RED on the first is a product finding |

Other expectations
- ConfigTest: the toggle set is unchanged (json-shelf adds no toggle); the count is whatever `Config.TOGGLE_FIELDS` holds, 30 in this build.
- Full suite on json-shelf: previous 706 + 4 = 710 expected, and whatever unhook-gap adds. Do not count on exact numbers.
- All tests that read /work/ytf/... use Assume, so a missing capture directory means SKIPPED, not failed.

Known weak spot found while writing this table: the shared shelf list has no 'moi nguoi cung tim' (VI "Mọi người cũng tìm kiếm"). Real hl=vi captures never showed that wording, so it is unconfirmed; ShelfTest's synthetic case asserts it is dropped and will probably fail until the list gets that entry in both injection.js and JsonFilter.
