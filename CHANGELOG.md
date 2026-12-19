# Changelog

Only items checked by a test or on the rig are under "Verified". Everything else is listed under "Not verified".

## 1.3 (versionCode 81)

- Release 1.3 on 2026-12-19, from 72 commits between v1.2 and the merge of the release branch. Generated from the commit log: nothing in this section is a verification claim.

### Behaviour changes
- `showOnChannels` is on by default: a Show-only topic now filters channel pages too, for anyone who has never touched that switch (`e9e432c`, #130)
- Home says when there is no rule yet: with no keyword, no topic and no kept channel, one row says so and opens Block by keyword, and it leaves the moment a rule exists (`2eee693`, #138)
- The setup wizard is three screens and the step count lives in the header as "Step 1 of 3" instead of three progress bars; the count stacks under the title when the two do not fit (`68d7319`, `8f7a7d4`, `ee9bc36`, #134)

### Fixes
- the keyword box composes NFC before it measures, so a pasted line that arrives decomposed is not cut for the wrong length (`a2b3725`)
- hideHeader keeps the Sign in button: the rule hides only the Open App button, so a phone with no Google account keeps its way in (`2f1f8ed`, #129)
- a blocked Short is hidden in the player container too, not only on the Shorts page (`2f1f8ed`, #129)
- a keyword that blocks nothing says so in one line instead of sitting there silently (`9431a1c`, #132)
- an emoji keyword matches its variants, and a bang before punctuation is read as part of the phrase (`9431a1c`, #132)
- the channel name is read after the last "by" in a video aria-label, and co-authors are counted (`f15281a`, #106)
- an earlier mention of `ytInitialData` no longer swallows the real assignment (`fb374e8`, #72)

### New
- accented keywords: an accented keyword matches only its own accents, an unaccented one matches both spellings (`8e03738`, #119)

### Tests
- the keyword box has no known failures left: the VS16 row stopped failing when #132 began dropping U+FE0E/U+FE0F in the exact form, and the report is regenerated (`1a57985`, #143)
- the bundled filter list cannot change without a version bump: `filters/filters.json` is pinned per version by the sha256 of its content with `version` and `updated` removed (`c494184`, #137)
- the proxy lock gate now also catches the guarded access being deleted, not only an access escaping the lock (`55f3023`, #140)
- the dead-selector count is pinned exactly at 72 and the deleted count at 6, instead of a floor of 66 (`5fae4d3`, #141)
- the emu-measure workflow builds the app, drives real Chrome on an Android emulator and records what the filter does on m.youtube.com; dispatch only (`28b011e`, #135)
- the emulator probe counts the cards the mobile page really renders, so its report no longer reads 0/0 (`b58945e`, #139)

### Docs
- the merge log lives in the repo and is current through #142 (`12db906`, #121; `b9aeb58`, #142; `5f2bdc6`, #144)
- the accent rule is stated one-way in the four places that still said two-way (`d644b9a`, #128)
- A11Y.md drops the warn ratios, and the Home/sub-page chevron rule is written down (`b01e47e`, `5b43d03`, #134)

### Build
- the release workflow's two-build proof, and the signing certificate continuity gate, run on every release (`016306a`)

## 1.2 (versionCode 80)

- Release 1.2 on 2026-12-17, from 132 commits between v1.1 and ab75ecc. Generated from the commit log: nothing in this section is a verification claim.

### Performance
- one query per card group, and ask for the byline only when the first item is metadata (`9b7e836`)
- read Chrome's DevTools port from DevToolsActivePort and say why the endpoint did not come up (`6f28735`)
- judge a card once per batch, cache the page kind, read each attribute once (`ea5dd2b`)

### Tests
- the LAN probe skips instead of passing, and never needs the internet (`5fdce2f`) (#105)
- a rule change must not move what the published filter list hides (`0b75659`) (#101)
- hold every size token to its number, not only to its name (`9fd76b2`) (#100)
- prove the proxy bind is loopback, with a control that the proof can fail (`c7be12e`) (#93)
- splicing a comment-heavy page must not cost seconds (`72b3085`)
- a degenerate body is "not passed" at every place the app parses JSON (`778820c`)
- the node-check floor is 382, the count this tree actually yields (`383eb39`)
- pin the Vietnamese keyword matrix against the real injection.js (`399bf1f`)
- one tap opens the keyword syntax help and a second tap closes it (`84bf93e`)
- scroll to a node before tapping it, and make CI check it (`101d088`)
- scroll to the keyword syntax row before tapping it (`a8bb5b8`)
- VpnConsentGrantedTest carries the deadline rule the pin gate requires (`fd571d6`)
- take the best of three runs, keep every ceiling (`da54d5f`)

### Docs
- GATES-NOT-RUN refs follow gates.sh after #95 moved the two lines (`721a1b0`) (#103)
- how to measure what the page script costs the user, and why 8-12 reps is not enough (`0687911`) (#92)
- record apk-cert-continuity as a gate that never runs (`fd5c3d5`) (#87)
- re-anchor the markDirty line ref after the perf commit moved lines (`8682c22`)
- re-anchor the markDirty line ref after the injection.js commits moved lines (`4be0a9a`)
- keep the device sentence the gate anchors on, list the two vector skips, pin 386 (`24edf44`)
- say why selAudit and skipSwipeUp have no test (`5825e0e`)
- record that i/y folding is not supported, with the numbers (`d66c2d4`)
- the corpus holds 1,120 pages, not 1,118 (`f1b1919`)
- re-anchor the FilterList.kt line refs after the body-shape and pinned-copy commits moved lines (`e46a6a5`)
- re-anchor the FilterList.kt line refs after the filter-list lane moved lines (`0cd87b9`)
- re-anchor the line refs on the merged main, and check a ref against its function (`a352965`)
- re-anchor the line refs the dynamic proxy port moved (`38f80ed`)
- the vi-kw suite prints 94, not 82 (`e35e442`)
- the last two places that held the 1.0 notes to this tree's toggle count (`4f026a0`)
- RELEASE_NOTES_1.0 describes the published v1.0 asset, not an earlier build (`b179054`)
- say that no watch capture has comments, so that path rests on a synthetic fixture (`c364cbb`)
- line refs follow the five lines YtVpnService.kt gained at 376 (`82e2757`)
- the Runner column of tools/README.md says what the runners really do (`e2e7204`)
- the five skip sites the gate could not find in GATE-SKIPS.md (`68c5bfb`)
- static-kotlin-check is in this tree, and a runner does list its test (`7169d89`)
- row 10 runs on the Status page too, not only on Home (`98421a3`)
- what to check by hand after running doc-line-refs --fix (`9dab851`)
- the Home row counts four 5 s loops, not two (`767814c`)
- the same stale refs in the wake-up table, back on their real lines (`4ba38b2`)
- put the RISKS.md file:line refs back on their real lines (`f20f252`)
- what the idle cost actually is, measured on the rig (`38439fb`)
- the published 1.1 release notes, not the draft (`63075e4`)
- I18N.md keeps its examples in English (`3c755a8`)

### Build
- run lintDebug and lintRelease as separate steps, upload both reports (`1483363`) (#96)
- lint the release variant too (R8 rules have no other gate) (`a7ccc7d`) (#88)
- one run per commit (push on main, pull_request for every branch) (`41b8027`)
- use the proven SDK step for the lint job (it never ran: setup-android@v3 failed at sdkmanager) (`6d7fe7e`)
- run :app:lintDebug as a gate on Error severity only (`48a2feb`)
- run the python gates in the node-checks job (shard 1) (`09aece1`)
- run the 19 python gates, so green means every gate ran (`080c377`)
- run doc-line-refs in the node-checks job (`630641d`)

### Other
- dom-corpus: an ad card is a card, so hideInapt gets an oracle (`ab75ecc`) (#107)
- release: the checklist names the version it is for, and the gate reads those sentences (`da6eeb3`) (#104)
- settings area: 28 commits from the settings lane, rebased onto main (`3b0a9ff`) (#97)
- ui: toggle off state and the Home status line, measured against the reference (`37f8412`) (#34)
- blocker-fuzz: one command reproduces the whole fixture, answers from the page script (`a0b4a4d`) (#102)
- dom-corpus: score every captured page (TYPES was 3 pages short) (`661e2c8`) (#98)
- doc-line-refs: check .sh/.py/.js/.mjs refs, and require the symbol to be unique (`9718e6f`) (#94)
- release: one place judges the APK's version, and no flag called none raises a number (`ea87b38`) (#95)
- release: give the Gates step the job token so version-identity can run (`06e8b99`) (#91)
- json: one "--!>" lookup per page instead of one per comment (`2f3ee03`)
- doc-sim: the 1.0 filter version is a pin, not a mirror of this tree (`f0b8fa7`) (#90)
- release: --bump none keeps the tree's versionCode, and a gate for one name one code (`559bf36`) (#86)
- postmerge-check: drop the doc gate whose file is not on main (`531545d`) (#85)
- tests/dom-corpus: a grid cell is exempt only when it owns one hidden card (`958ea31`)
- tests/dom-corpus: a grid cell the filter owns is not a stray hide (`4e461b7`)
- shorts skip: test the media-event wiring too (`66609f1`)
- shorts skip: pull the timing decision out of skipBlockedShort so it can be tested (`f7012fe`)
- keyword-syntax report: repair its source slice and put it in the node suite (`86bb156`)
- selector health: on a page we could not query, claim nothing (`e67f55c`)
- keyword exclusions: the canonical matcher trims and normalises like the other one (`acec9d9`)
- text: read a selector group in priority order, so a keyword sees the channel name and not "12K views" (`e882cc0`)
- page channel: read the page header first, not the first channel link in the document (`186d1ff`)
- selector verdicts: check that a LIVE verdict's capture exists and matches (`64b5360`)
- selector verdicts: the two :has() guide entries are LIVE, not DEAD (`7ea1006`)
- card kind: follow the Shorts / playlist / mix link, not the first link on the card (`7f3320c`)
- whitelist: take the byline item that is a channel name, not the first one (`5d3df59`)
- whitelist: read the desktop channel link, not the node that repeats the name (`34442f5`)
- tests/dom-corpus: do not score a blocked page, and the desktop comment capture (`323c892`)
- tests/dom-corpus: desktop Explore and a signed-out Subscriptions page, and a keyword-safe oracle (`24b7a86`)
- tests/dom-corpus: ship the over-hide measurement, with its oracle written down (`fd4a480`)
- filters-remote-stale-vector: assert the shipped STALE, stop skipping (`12d0d7c`)
- tests/dom-corpus: 35 real pages from the rig capture of 2026-12-17 (`d8200e1`)
- vectors: ready-made cases for #72, #73 and #74 that skip until each fix lands (`5cfd3e3`)
- tests/dom-corpus: measure the watch-comments page too (`07cdc4e`)
- tests/dom-corpus: re-collect the group baseline on the 1,120-page corpus (`d448b14`)
- filters: the pinned copy is asked only when a mirror could not say what main holds (`194f0a1`)
- filters: who is at fault for a refused body is its shape, in three branches (`4d5b8dd`)
- filters: a 200 that is not a filter list is the network, not a rejected list (`57dfa4c`)
- filters: a published list older than ours is not a successful refresh (`d50dddf`)
- filters: a mirror that is not newer no longer ends the chain before the pinned copy (`6669301`)
- rig: hold the old fixed port in R5 instead of assuming it (`7eff259`)
- proxy: bind a port the OS picks instead of the fixed 8964 (`12f286b`)
- whitelist: read the byline item before the merged byline, cut the metadata on the fallback (`bbe4a39`)
- doc-sim: the 1.0 release notes are held to the published asset's toggle count, not this tree's (`946c94a`)
- tools: measure scan cost at 2160-card feeds and a 200-card watch recommendation column (`1f801e9`)
- i18n and pins: the two new strings in Spanish, the table regenerated, three dead literals replaced (`4674703`)
- settings backup: the half rule follows Config.TOGGLE_FIELDS, not the number 29 (`1ad256c`)
- settings: refuse a backup that lost most of its toggles, and say how many went back to defaults (`49ca2bc`)
- coverage map: drop activateVpnAllowed and writeToDownloads, both now named by a test (`430ed53`)
- real data: the run must say which machine it is, and a skip stops counting as a pass (`2da7701`)
- vpn consent: the decision has a test, and the presence guard stops passing silently (`30b84de`)
- coverage map: a test for the evidence ledger, four functions recorded with a reason, and three pins corrected (`d03486a`)
- gates: es-layout-audit's skip site is documented, and the skip-ceiling line no longer reads as one (`793ea37`)
- gates: a snapshot mode for changelog-truth, and a reason on every recorded entry (`526042c`)
- coverage map: record the 10 functions no test names (`2980e56`)
- src pins: review the 7 the gate reports, with the reason for each (`42c1eac`)
- check-src-pins: a source file it cannot read is a failure, not a skip (`b753a81`)
- mixpage: assert the class behaviour, not that the string exists (`c910faf`)
- filters-publish-check: an unreadable Presets.kt is a failure, not a silent pass (`fbf184e`)
- gate: count skipped JVM tests and cap them (`55c75f9`)
- tests: the warm-lock case proves the drop-close started instead of assuming it (`2f9eb7d`)
- release: record 1.1 in the tree (versionCode 79, release notes, cert pin) (`a0070b0`)
- Merge origin/main (ef33480) into lane/rc-clock-b (`da48f50`)
- tests: the fixed wall-clock ceilings in relay/mitm/fetcher tests scale (batch B) (`68b93ad`)
- tests: the ten real-clock cases scale with Slow.ms (batch A, 4 of 10) (`1ed517b`)
- assets: drop the comments in injection.js (138498 -> 81097 bytes; APK 2820411 -> 2738138) (`1dbb27c`)
- packaging: stop shipping datastore's multi-process counter (4 x 16 KB of page slots) (`9f007c5`)
- i18n: two Spanish strings trimmed to the budget after the rebase moved the columns (`2718dde`)
- i18n: nine Spanish strings shortened to fit 320 dp, with the measurement that found them (`231356b`)
- i18n: DeadStringsTest counts the third language name (`66b2481`)
- i18n: the Spanish rows fit the budget, and the Kotlin pins follow the registry (`fc774f9`)
- i18n: drop the unused import the static Kotlin check flags in NumbersLocaleTest (`2310f91`)
- i18n: the four strings the 1.0 build added, in Spanish, and the table regenerated on the new tree (`872d55a`)
- i18n: gap-ui counts language_es as a proper name, like the other language names (`a34371f`)
- i18n: Spanish as the third language, to prove the frame end to end (`b0063ca`)
- i18n: switch-access counts the Settings radio row once, from Languages.all (`fe0e530`)
- i18n: state-descriptions counts the Settings radio row once, from Languages.all (`6314fc7`)
- i18n: the five source pins that assumed two hardcoded language rows follow Languages.all (`11c3270`)
- i18n: one language list for the picker, Home and L10n, plus per-language guards and the string table (`f0ac3b3`)

## 1.1 (versionCode 79)

- Release 1.1 on 2026-12-16, from 127 commits between v1.0 and 6c0de33. Generated from the commit log: nothing in this section is a verification claim.

### New
- a whitelist hide names itself in ytfRemovedCause (`b6a48dd`)

### Fix
- FilterConfig imports JSONArray again for the whitelist list (`0d9e159`)
- the JSON Blocker counts the whitelist as an active rule (`cd70766`)
- needsJsonFilter counts the whitelist, so the JSON layer runs when it is the only rule (`ef82073`)
- the whitelist runs with no keywords set, and a real-feed count proves the two hides stay apart (`d44818e`)
- the RST window is the flow's own window, not the 64 KiB constant (`f57b495`)
- the receive window reopens against the window the flow really advertises (`32940a1`)
- no new config name for the keyword count (`e338b9a`)
- the Shorts pre-hide reads the keyword count without the raw list (`18f3b38`)
- green the two node checks that PR #24 was red on (`c67b259`)

### Performance
- a kwp marker, not an extra array element, says the lists are canonical (`19bfb47`)
- the parsed list keeps the JSONArray shape, marked by its first element (`d005545`)
- the page takes canonical lines, so the config keeps its size (`e8c3192`)
- the lists travel parsed in the same field, not as a second copy (`7928bdf`)
- the app sends the keyword list already parsed (`a39edb5`)
- drop the raw keyword lines after they are packed (`37916bc`)
- bucket index for the keyword scan instead of a trie (`fbd5c37`)
- pack the keyword list instead of one object per line (`4e1b54e`)
- measurement harness, budgets and CI gate (no change to the app) (`e5a50b6`)

### Tests
- the window backpressure case is decided by protocol state, not by the clock (`ba159a8`)
- every count pin that a thirtieth toggle and a third text box move (`bfc5426`)
- the needsJsonFilter pin turns every other reason off first (`6184eac`)
- the store-vector fixture and count know whitelistOn, and the page's whitelist name (`428b5dc`)
- whitelist matcher (name rule, decision, empty list, off, hide rules, separate count) (`89dd851`)
- the synthetic client retransmits from snd.una like a real stack (`423c64e`)
- warm the JIT before timing the 1M-character keyword (`e8b840b`)
- a keyword line that normalises to nothing is dropped by the packer, not corrupted (`90e3a13`)
- settings-store-vectors knows the parsed list names the page reads (`c00b4db`)
- the topicActive source pin follows the packed list (`47e795b`)
- retransmit the SYN like a real stack, and record the pool limit it exposes (`821f1b3`)

### Docs
- README section for the channel whitelist (rule, suffixes, unknown channel) (`33d683b`)
- the periodic wake-ups, and the battery model after the two fixes (`f0c0c61`)
- the flow window is upWindow(), and what the two 65535 bugs did (`d543049`)
- the four bugs this change hit, each with its symptom and how to avoid it (`7cedb36`)
- the three-column memory table, the target that was missed, the two bucket-index bugs, and the one-core gate note (`c0a8d25`)
- the automaton is the memory cost, not the rule list (corrected), and what packing measured (`3236621`)
- what a keyword list costs in memory on the launch tree, and the packed list that would fix it (`20416b7`)
- the two TcpBridgeCoreTest cases that need Gradle, not a direct JUnit run (`01b42c3`)
- drop the script that built the removed demo image (`e033efd`)
- new README hero image (`4ea6a38`)
- English prose in the tested log (`64dada8`)
- English evidence log and strings audit (`0674393`)

### Build
- run both suites in shards, with a coverage job that proves nothing dropped (`08fa78d`)
- perf gate workflow (`d9bdebc`)
- ride out Maven outages — three attempts with a pause, and cache the Robolectric jars (`e599138`)
- retry the unit test task once when Maven drops the Robolectric jar (`e7a6b76`)

### Chore
- drop the JSONArray import FilterConfig no longer uses (`41aa2b4`)

### Other
- Merge remote-tracking branch 'origin/main' into lane/rc-clock-tests (`e73bb93`)
- Merge remote-tracking branch 'origin/main' into lane/rc-clock-tests (`95e2534`)
- Merge remote-tracking branch 'origin/main' into lane/rc-clock-tests (`0c7994a`)
- Merge remote-tracking branch 'origin/main' into lane/rc-sweep-budget (`431e0b5`)
- tests: the ten real-clock cases wait on a condition or scale with the machine (`d9a5834`)
- Merge remote-tracking branch 'origin/main' into lane/rc-sweep-budget (`4c58c94`)
- page surface: baseline the new playlist description selector, and regenerate the mobile-evidence row (`1ca825b`)
- page surface: pin the mobile home capture when its file is in the tree, skip it when it is not (`91f59d1`)
- page surface: list the corpus lane's mobile home capture, and skip it until it is in the tree (`eb73860`)
- page surface: measure watch, playlist, channel and feed on the real captures, and hide the playlist description (`df97dde`)
- sweep-budget: the verdict is the work the sweep does, not a wall-clock ratio (`990a745`)
- config: the SPA event names, the JSON renderer-key groups and the comment body are filter-list values (`39f216b`)
- Merge remote-tracking branch 'origin/main' into lane/rc-vi-menu-labels (`280ba6b`)
- Merge remote-tracking branch 'origin/main' into lane/rc-perf (`ad3c912`)
- menu: the Shorts, Explore and Subscriptions entries are found by endpoint, not by label (`a1d3d74`)
- Docs: move every Http1.kt line citation the new branches shifted (`44e79cf`)
- Filter-list audit: notice downloaded selectors that stopped matching (`fc1caec`)
- Selector health: report a group that fell to zero, recover by structure, keep readable evidence (`2111196`)
- Merge remote-tracking branch 'origin/main' into lane/rc-perf (`66fe6c2`)
- ca: the two pins follow the new contract (`cdab346`)
- ca: the removal line names the Android 13+ level too (`92e1d60`)
- ca: the step list follows the page the app actually opens (`97b3b63`)
- ca: open the deepest Settings page the device answers, drop the dead KeyChain branch (`f9c7eaf`)
- ca: Android 13 needs More security settings too (AOSP 13-16), not 14 (`991fe32`)
- Merge remote-tracking branch 'origin/main' into lane/rc-apk-size (`963bafe`)
- merge: the whitelist sits on the packed keyword path from #45 (`94fe30b`)
- docs+test: the whitelist pins re-measured on main after ae43c3d (`35cb8e5`)
- docs+test: the whitelist reaches every count pin, and it defaults off (`04615ae`)
- wip: whitelist settings page (toggle, box, channel count) and its route (`ceaa209`)
- wip: whitelist storage and the name-matching test (`2173ca0`)
- wip: channel whitelist core (config, both matchers, distinct DOM marker) (`8edeaad`)
- Merge remote-tracking branch 'origin/main' into lane/rc-filters-v2-1.0 (`2c8e23c`)
- Merge remote-tracking branch 'origin/main' into lane/rc-filters-v2-1.0 (`da7a511`)
- Merge remote-tracking branch 'origin/main' into lane/battery-wakeups (`7885137`)
- Merge remote-tracking branch 'origin/main' into lane/battery-wakeups (`40819a4`)
- Merge remote-tracking branch 'origin/main' into lane/rc-keyword-parse-once (`93d8926`)
- watch: park the stall sweep when no guard exists (`6ae4f6d`)
- watchdog: write an episode flag only when its value changes (`c2b3413`)
- Merge origin/main (ae43c3d) into lane/rc-filters-v2-1.0 (`f7b5275`)
- privacy docs: say what actually leaves the phone; declare every external write (`dc32106`)
- Merge origin/main (5fa5066) into lane/rc-browsers2 (`81ee4c5`)
- Merge origin/main (f661bfe) into lane/rc-browsers2 (`e9a64e4`)
- revert docs/CI.md: the CI lane owns that file (PR #38) (`0e59371`)
- evidence(quic): the device half, measured on a clean container (`12b9b86`)
- rig(quic-ipv6): write the four numbers the device row has to answer (`e8684be`)
- rig(quic-ipv6): the shared scenario proves the two names share an address before it reads a verdict (`8a9343f`)
- evidence(vpn): measure the QUIC and IPv6 routes around the filter on the 1.0 tree (`7210617`)
- Merge origin/main (f661bfe) into lane/rc-dom-corpus (`75baba8`)
- HttpStreamFuzz3Test: wait for the origin hit instead of reading the counter the moment the client flow ends (`ca0ff77`)
- release: run the release pipeline on Actions, on top of tools/release.sh (`01d4823`)
- DeadStringsTest: count the flat token, the merge left a space in it so the pin read 0 (`e3a591e`)
- Merge origin/main (582b2ba) into lane/rc-readme-docs (`2b89041`)
- packaging: drop library files the app never reads (APK 2831377 -> 2754875) (`9195b26`)
- res: keep only en, vi and es locale configs (APK 2966545 -> 2831377) (`db94ee9`)
- mipmap: drop the launcher PNGs minSdk 30 can never use (APK 3049025 -> 2966545) (`8eb9ab1`)
- font: subset Inter to the characters the app draws (APK 3393089 -> 3049025) (`45bd527`)
- tests/dom-corpus: the first mobile home feed with real cards, and a keyword case on it (`289f940`)
- tests/dom-corpus: count one page once, and let the report show every page type (`f9ebed2`)
- tests/dom-corpus: baseline the four comment entry points (`292a26a`)
- scroll-work: say which tree a red came from (`a3d544c`)
- tests/dom-corpus: harness and baselines as measured on the 1.0 tree (`c467813`)
- tests/dom-corpus: capture watch pages with the comment panel opened, and wait for card text (`c8cc31d`)
- tests/dom-corpus: selector-group coverage matrix and a gate that goes red when a group dies on a page type (`ad97684`)
- tests/dom-corpus: real captured DOM corpus, property test, seeded fuzz, selector gate (`e701fef`)
- Merge origin/main (582b2ba) into lane/rc-browsers2 (`61f3120`)
- settings: back up and restore every setting as a versioned JSON file (`582b2ba`) (#8)
- tests: re-measure the header and container tables for the four v2 captures (`43430f0`)
- tests: pins for the four v2 captures (inapt-sweep measurement table) (`fab7099`)
- filters v2 port part 4: a hidden Shorts lockup takes its empty grid cell with it (`041beba`)
- filters v2 port part 3: music.youtube.com pages are filtered (`7a1794f`)
- filters v2 port part 2: an embedded player of a blocked video is blocked too (`d880fee`)
- filters v2 port part 1: one container query per pass, and no pass when nothing changed (`e68485f`)
- Merge remote-tracking branch 'origin/main' into lane/rc-browsers2 (`973bde0`)
- Browsers: register the picker in the node checks (screen count, home order, rotation audit, terminology pin, browser claims) and re-anchor the doc line refs (`285573e`)
- Browsers: run the picker rebuild inside the refresh branch, before the notification rebuild (`7434a80`)
- Browsers: send the picker action down the existing refresh branch instead of adding an exit (`a40f8ad`)
- Browsers: keep the refresh condition first so the stop-branch pins still find their marker (`f3e0691`)
- Browsers: pin the new browser strings in the docs and keep the service exit counts (`e868ad0`)
- Browsers: read the covered-browser count in HomeReads, not in composition (HomeColdStartTest) (`c94fd75`)
- Browsers: pick which installed browsers the filter covers (rebased onto the 1.0 launch tree) (`f0d07d4`)

## 1.0 (versionCode 78)
Release candidate: the launch build of YTFocus. versionName 1.0, versionCode 78, continuing from versionCode 77 so a build already installed upgrades in place.
- The release build is reproducible: `tools/release.sh` builds the release, re-signs it with apksigner (which drops AGP's per-build dependency block) and verifies the signature, and two separate `--fresh` runs on one commit gave the same sha256, so the artifact depends only on the source tree. (5241981be)
- Nothing in the app changed between 1.67 and this build: the filter, the proxy, the UI, the settings and the topics are the 1.67 tip. Everything the app does is in the 1.12 to 1.67 sections below, each with the test or rig run that pins it. (7d9f56af)
- The receive window reopens after a full queue again. The reopen ACK compared the queued bytes against a constant 64 KiB window instead of the window the flow really advertises (32 KiB at a 128 MiB heap, 24 KiB at 96 MiB), so on a low-heap phone an upload that filled the queue left the browser with window 0 and nothing in flight, waiting for its own zero-window probe. Measured on the JVM at a 96 MiB heap: the client stalled at 25,160 bytes of 8 MiB before, and after the fix that case passes 5 of 5 runs and 20 of 20 at the default heap. (`TcpBridgeCoreTest.fastClientAgainstSlowOriginIsHeldBackByTheAdvertisedWindow`, `WindowReopenModelTest`)
- QUIC and IPv6 evidence, measured on the JVM: sixteen cases replay the app's own decision code (`UdpPolicy`, `YtIpSet`, `VpnPlan`, `DnsUtil`, `WatchdogRestart`) and print the table in `docs/QUIC_IPV6_EVIDENCE.md`. Three findings worth knowing for 1.0. An address learned for another site keeps its QUIC forwarded until a YouTube name is seen on it, and such a packet is not counted as YouTube QUIC, so the app's own counter cannot show it. That 300 s window is refreshed by every forwarded packet, measured as six of six packets across 20 minutes against an idle address that expires at 301 s. On a network with no IPv4 the tun is built without any IPv6 route, so the ICMPv6 sink cannot run and filtering there rests on the DNS relay alone (AAAA for YouTube names answered NODATA, the IPv6-only notice once per episode). Measured on a device too, on a clean Android container with the filter on: no UDP/443 packet on either interface in 3 of 3 runs and the page came back over http/1.1 through the proxy, while one run with the filter off loaded the same page over h3 with 400 UDP/443 packets in 103 ms; a raw UDP/443 probe shows the block is per-uid and not global (shell uid: 5 of 5 packets out on eth0; browser uid: 5 of 5 into tun0, none out). The shared-address case did not run (the two names resolved to different addresses) and the probe sends datagrams, not a QUIC handshake. (`QuicIpv6BypassEvidenceTest`) (cda819c)
## 1.67 (versionCode 77)
- The JSON filter is faster: 10.07 ms to 3.26 ms at p95 on a 202 KB youtubei response, output byte-identical (144/144). (`JsonLatencyTest`, `JsonByteIdentityRedTest`) (d5b8ecdb)
- A reboot or an app update brings the filter back when the user left it on, not only while the watchdog is armed: the gate reads the synchronous `user_on` flag that only Start and Stop change. (`tools/boot-update-model-test.js`) (3c356afe)
- The rebuild debounce counts on the monotonic clock and is clamped to 60 s, so a clock set back cannot stop the tunnel rebuild. (`RebuildGate.waitMs`, `tools/thread-lifetime-test.js`) (43949119)
- The CA pause ends by itself within 10 s once the store holds the CA, instead of waiting for Home to see the transition. (`CaPauseRecheckTest`) (0d66a2d2)
- The certificate step says what skipping costs, with a line about installing it later. (`setup_skip_cert`, `setup_skip_cert_note`) (ace66a88)
Suite at this tip: 4625 inject tests, 332 node checks, 4647 JVM tests with one confirmed flake, 10 real YouTube pages as fixtures.

## 1.66 (versionCode 76)
- The pull no longer moves the page. Each nudge saves the scroll offset, scrolls the document to the bottom so the continuation sentinel is really in view, dispatches its events and restores the offset in the same frame, so the search header stays where the user left it while the page keeps pulling. (`tools/fill-budget-test.js`) (0636bbf2)

## 1.65 (versionCode 75)
- Nothing the app does ends a page it filtered any more. The continuation cut of 1.64 is gone: a card that survives several emptied batches is reached (pinned at six emptied batches for hide-only and twenty-one pages for Show-only), because that card can sit deeper than any fixed limit. The pull now stops only on a visible card, on a continuation sentinel that YouTube no longer sends, on YouTube own end-of-results message, or on the 60 s safety stop that logs `[ytf] fill stop`. (`LateSurvivorTest`, `tools/fill-end-test.js`) (e54d3d30)

## 1.64 (versionCode 74)
- A filtered results page now ends the way YouTube ends it. After the last consecutive batch with no card at all (3 for hide-only, 20 for Show-only, the depth measured on the rig where a match sat at continuation 9) the continuation token is released, so YouTube draws its own No results instead of leaving the page blank; a card that survives resets the count. The DOM side still pulls whenever no card is visible, scrolls the sentinel into view, stops on a visible card or on YouTube own message, and keeps a 60 s safety stop. (`EmptyStreakBoundaryTest`, `RealContinuationTest`, `tools/fill-end-test.js`) (da68d991)

## 1.63 (versionCode 73)
- The filler now scrolls the document to the bottom before it dispatches its scroll events. Measured on the rig 2026-12-12 with the previous build: query "cooking", spacer #ytf-fill at 666 px, the continuation sentinel present in the DOM, page 770 px against a 513 px viewport, 34 s of nudges and no continuation at all, because a synthetic scroll event does not move the viewport and the sentinel never enters it. The page has no visible card while this runs, so nothing moves on screen. (`tools/fill-end-test.js`, `tools/fill-test.js`) (da68d991)

## 1.62 (versionCode 72)
- A results page with no visible card keeps pulling continuations, whichever layer removed the cards. The filler used to nudge only when a .ytf-keyword-hidden node existed, so a search whose items were all cut in the JSON layer (no hidden node in the DOM at all) never pulled again and stayed blank (measured on the rig 2026-12-12: query "cooking", 0 cards, 0 visible, 25 s and two swipes). The pull now starts whenever no result card is visible, stops on the first visible card or on YouTube's own end-of-results message, and ends after 60 s with neither, logging `[ytf] fill stop` instead of hanging the page. (`tools/fill-end-test.js`, `tools/fill-test.js`, `tools/fill-cap-test.js`, `tools/fill-refill-test.js`) (da68d991)

## 1.61 (versionCode 71)
- A filtered search page is never left blank, and the filter never stops pulling. Two caps used to end such a page: the JSON layer cut the continuation token after 5 fully filtered batches (20 in Show-only), so YouTube ended the list and the page had nothing left to draw; and the DOM filler stopped nudging after 6 tries / 20 per page. Both are gone. The continuation token is now always kept, in both token forms (continuationItemRenderer, continuationItemViewModel) and in every position, so a page whose batches are all blocked keeps paging until an unblocked card survives; the nudge loop stops only when an unblocked card is visible. (`tools/fill-cap-test.js`, `tools/fill-refill-test.js`, `tools/fill-budget-test.js`, `EmptyStreakBoundaryTest`, `RealContinuationTest`) (0636bbf2)

## 1.60 (versionCode 70)
- A blocked card is hidden before it is ever painted. A card whose title arrives in a mutation after the card itself used to be judged one frame late (the rAF batch), so it could be painted once and then vanish: measured on m-search 2026-12-12, 100% of hidden cards had a 1-frame gap (2-35 ms) between entering the DOM and being hidden, 51-128 cards per query. The observer now judges the card that contains a changed node synchronously in its own callback, which runs before the next paint. Same two queries, two runs each: every hidden card is hidden in the frame it enters the DOM (0 one frame later), 106/106 and 125/129 on "tingles", 8/8 and 9/9 on "rain sounds". The 300 ms hold that guarded untitled cards is gone: it never ran in any measured run (held = 0), so the title is there before the first judgement. (`tools/kw-hide-before-paint-test.js`) (c1b622e5)

## 1.59 (versionCode 69)
- A page the filter emptied still loads more. The infinite-scroll sentinel (ytm-continuation-item-renderer) used to sit inside the block the filter hid, at height 0, so YouTube never asked for the next page (measured 2026-12-12: 0 visible cards, 27 hidden nodes, 18 s, no request). The sweep now never hides a block that holds a sentinel and hides its cards one by one; with the sentinel alive the same page pulled 60 -> 155 cards and 16 -> 97 visible in six scroll rounds. The filler now keys on visible cards instead of page height, so a tall page whose cards are all hidden still nudges. (`tools/continuation-sentinel-test.js`) (28fd4d30)

## 1.58 (versionCode 68)
- A blocked video shows "Video unavailable" again instead of a blank page. m.youtube.com enforces Trusted Types, so the icon's innerHTML write threw after the page had already been hidden and before the overlay was added: body had 121 children, none visible, no overlay (measured 2026-12-12 in Chromium with a mobile user agent on m.youtube.com). The icon is now built with createElementNS/setAttribute, the page is hidden only after the overlay is in the DOM, and sweep() is wrapped in a try/catch that logs the error instead of dropping every later stage silently. (`tools/tt-overlay-test.js`) (e24a63ef)

## 1.57 (versionCode 67)
- A blocked search query no longer takes the page with it. On the m.youtube.com variant where the only match for the results list wraps the whole page (topbar, pivot bar), hiding that container left a white page: no search box, no bottom nav (rig 2026-12-12: "asmr" white while "guitar" on the same build kept both bars). The rule now uses the first match that holds no page chrome and, when there is none, hides the result cards themselves. (`tools/search-qb-chrome-test.js`) (e503fa4e)

## 1.56 (versionCode 66)
- The feed spacer can no longer grow without limit: a document whose `scrollHeight` reads 0 made it add another 1.5 screens on every pass (measured 2700 px against a 1350 px cap). It is now `min(need - h, need)`, so it tops the page up to 1.5 screens and never more; one element, no pointer events, removed as soon as nothing is hidden, nudges still 6/20 per round/page. (`tools/fill-budget-test.js`) (0636bbf2)
- Not verified: no device run. docs/KNOWN_LIMITS.md records the two deliberate exceptions to "hidden must not hold space": this spacer, and the Shorts `visibility: hidden` skip state. (426bc4eb)

## 1.55 (versionCode 65)
- hideSidebar, hideDescription and hidePlaylist hid nothing on the mobile site: their rules named only desktop selectors. They now name `ytm-single-column-watch-next-results-renderer`, `ytm-crawler-description` and `panel-container`, counted before and after on committed captures (1 -> 0 each). hideSidebar and hideRecommended no longer claim the same element. (`tools/toggle-real-hidden-test.js`) (d4130360)
- Not verified: no device run. disableAnnotations is recorded as doing nothing on today's YouTube (annotations retired in 2019, 0 of its 3 selectors in any capture); it stays in the UI but is not a working toggle. (`docs/toggle-status.md`) (426bc4eb)

## 1.54 (versionCode 64)
- The mixes toggle now hides the mix card the mobile site draws: a mix in a signed-out `m.youtube.com` results page is `ytm-compact-radio-renderer`, and the rule named only `ytd-radio-renderer`, `ytd-compact-radio-renderer` and `ytm-radio-renderer`. (`tools/css-sync-test.js`, `tools/selector-coverage-pin-test.js`) (206ca6df)
- Not verified: the measurement behind it is a live signed-out capture, not a device run. 39 of the 69 distinct selector strings in `filters.json` were seen on a real page and 30 were not; none were deleted. (`docs/SELECTOR_LIVE_VERIFICATION.md`) (426bc4eb)

## 1.53 (versionCode 63)
- The "Results hidden" page is removed: hiding is CSS only (the script adds a class, `filters.json` hides it), nothing is inserted in its place, and a search page whose container the selectors cannot find is left as YouTube has it. (`tools/search-hide-css-only-test.js`) (024f95ea)
- A rich section emptied by the round that hid its last card is hidden in that same round, instead of keeping its header and an empty gap until the next sweep. (`tools/rich-section-emptied-test.js`) (2bfb279b)
- A blocked Short's Next-button wait window no longer survives the visit: coming back to the same Short gives the button its grace again instead of showing the unavailable page ~250 ms in. (`tools/shorts-skip-test.js`) (47d31d3e)
- After the Next press the wait follows the page's load state, not a guessed deadline; the Shorts path never concludes "last Short", never shows the unavailable page and never navigates back - when nothing arrives it undoes its own hiding and leaves the page as YouTube has it. (`tools/shorts-skip-test.js`, `tools/shorts-flash-test.js`, `tools/shorts-overlay-test.js`) (47d31d3e)

## 1.52 (versionCode 62)
- The "Video unavailable" overlay's state is captured once, when it goes up, and never rewritten while it stays up: a sweep that still matches no longer overwrites it with the overlay's own placeholder, so the overlay stays while the real title still matches. (`tools/watch-overlay-follows-page-test.js`) (0ea1a1e3)

## 1.51 (versionCode 61)
- A channel that never matched no longer keeps the "Video unavailable" overlay up after the title that did match stops matching. (`tools/watch-overlay-follows-page-test.js`) (0ea1a1e3)

## 1.50 (versionCode 60)
- The "Video unavailable" overlay clears when the same watch page stops matching on the title, not only on the channel, and a channel that arrives late no longer drops a block the title still justifies. (`tools/watch-overlay-follows-page-test.js`) (0ea1a1e3)

## 1.49 (versionCode 59)
- Opening the app for the first time after an install turns the filter on in that same session, with no second open. (`FirstOpenSessionTest`) (3826461e)
- Leaving a blocked video gives the feed its spacer and the "Hidden by YTFocus filter" line back, so an all-filtered feed keeps loading. (`tools/fill-after-blocked-test.js`) (0ea1a1e3)
- The "Video unavailable" overlay follows the page it was raised for and clears when the same watch page stops matching. (`tools/watch-overlay-follows-page-test.js`) (0ea1a1e3)

## 1.48 (versionCode 58)
- The interface starts in English on every device; Vietnamese stays a choice in Settings. (`L10nDefaultEnChoiceTest`) (ccd9b281)
- Settings has a Topics row that opens the Topics screen. (`A11ySweep13Test`, `keyboard-nav-more-test.js`) (f00ee9be)
- Setup is three screens instead of four: notifications and the battery exemption share screen 1. (`SetupFlowTest`, `WizardFlowOracleTest`) (26635c33)
- Hide Home Feed works on mobile again: the rules keyed on `ytm-browse[page-subtype]` matched 0 elements and were removed. (`css-sync-test.js`, `header-search-test.js`) (ccd9b281)
- The "Results hidden" page names the filter that hid the results: keyword, topic, or both. (node check removed in 1.53 with the page) (9fd4b997)
- The filter comes back on its own when the app is opened after a process kill. (`AutoStartTest`, `FgsPathsPinTest`) (b0b72411)

## Unreleased (docs and small fixes)
- Fix: MitmFailPolicy remembers at most 256 hosts per table. (f1c9002f)
- Fix: the "setup done" flag is written with apply() instead of commit() on the main thread. (25e93798)
- Home Status is never empty (Certificate row), and a new start clears the last error. (514f7340)
- Toggle names More from YouTube and Channel and Subscribe are shortened; README uses the same names. (f3083aff, bfce199a)
- README and release notes (EN and VI) list the connection, DNS and memory limits. (d3033ee6)

## Unreleased
- Fix: the page script's mutation-observer flush judges each marked node once per round. Before, a removed card marked its parent, so 30 removals meant 30 scans of the whole feed (200-card feed model; jsdom, not a real device). Mutation-storm gate now caps scanCard at 10 calls per mutation (36374cf4, 8e8ec889).
- Fix: on a network change (Wi-Fi to cellular), the netpoll fallback now applies the same socket-reset plan as the connectivity callback. Before, sockets on the old network were never reset (ef709ce6, 344d53ba; unit tests, not compiled on a device).
- Fix: the keywords flush at ON_STOP runs as NonCancellable, so leaving the screen (rotate, language, font or theme change) no longer cancels the save of the latest text (f95ae9bc, 25c5be5b).
- Fix: a watchdog tick that finds the service running no longer cancels a newer restart alarm that a concurrent stop posted (d9702f28; unit tests, not compiled on a device).
- Fix: backupCorrupt no longer keeps a truncated copy of a damaged prefs file when the copy step fails partway; the partial file is deleted and only complete copies are kept (newest 3) (36bd9d98, f6771e0b, 4ddb5b9b; unit tests, not compiled on a device).
- Fix: opening the Settings Topics page drops an orphaned Undo copy left by an earlier session, so Undo cannot restore a topic deleted before the app was killed (e47550fe; the rotation-restart case is pinned as a still-ignored RED pending a product decision).
- Fix: an origin header line with a control character (NUL, C0, DEL) is not forwarded to the browser. (089a5b5d)
- Fix: every Connection line counts (a second line names hop-by-hop headers too); "Connection: keep-alive, close" and an HTTP/1.0 answer without keep-alive close the origin socket instead of pooling it. (50f467a3)

## Unreleased
- Fix: an origin socket whose chunked answer ended with "0" and then EOF is closed, not returned to the connection pool. (9b8cc61d)
## Unreleased
- A request whose conditional headers are dropped for a rewritable page no longer keeps its Range without the If-Range guard, and If-Match / If-Unmodified-Since are no longer dropped from a POST (RFC 9110 13.1). (411093b0)

## Unreleased
- The "filter stopped" and "VPN permission reset" alerts are removed as soon as the user's own Start is accepted, not only after the tunnel is up. Watchdog and boot starts keep them until the filter runs. (5ff10ea3)

## Unreleased
- A CONNECT to "www.youtube.com." (trailing dot) no longer fails the origin handshake: the SNI and the host-name check use the name without the dot, in lower case. (2ab94ecc)

## Unreleased
- Forged leaf certificates now carry basicConstraints CA:false, keyUsage digitalSignature, EKU serverAuth and an authority key id (RFC 5280). A newly generated CA has pathLen 0 and a subject key id; existing CAs are still accepted. The browser-facing TLS socket allows TLS 1.2 and 1.3 only. (9935a934)

## Unreleased
- Origin answers with an invalid Content-Length ("+5", "0x5", empty, overflow, two different values) or a Transfer-Encoding / Content-Length name with whitespace before the colon are refused with 502 and the origin connection is not reused (RFC 9112 6.3, 5.1). The lenient parse used to accept "+5" and to fall back to read-to-close on the rest. (8eb07def)

## Unreleased
- A request header line whose name is not a token (space or tab before the colon, empty name, no colon) is answered 400 and closed (RFC 9112 5.1). It used to be forwarded verbatim next to the relay's own framing. (25da0007)

## Unreleased
- A tearDown that is still joining the tun thread no longer ends a run that a Start opened in the meantime: its stopSelf, stopForeground, isRunning=false and tunThread=null are skipped when startGen moved. (cd9894b0)

## Unreleased
- onRevoke also posts the existing "filter stopped" alert when the tun is already open but isRunning is not yet true (a revoke while the start is opening the tunnel used to end silently). (0cf59593)

## Unreleased
- Timber removed (no tree was ever planted, so its lines went nowhere): proxy messages use ProxyLog, which writes through Dbg (debuggable builds only) and has a test sink. The proxy-thread and tun-thread death logs name the exception class only. LogRestPinTest pins both. (899f9f2a)

## Unreleased
- A failed UDP flow open logs the exception class only (its message or stack could name the remote address). LogPrivacyPinTest pins: no Timber tree, no println/Log.d/Log.v outside Dbg, no host/URL/keyword in a direct Log call. (22db5213)

## Unreleased
- FilterUpdater: the version floor is the highest cached version, not only the one in use. A cached kill-switch list (disabled=true, not applied) no longer lets a stale mirror replay an older signed list over it. (b02b28ac)

## Unreleased
- Fix: the CONNECT tunnel (hosts we do not decrypt) and the plain-HTTP fallback resolve the origin name with a 5 s deadline (boundedAddress / BoundedDns) instead of inside InetSocketAddress. (1a7f0380)

## Unreleased
- Fix: the origin name lookup has a 5 s deadline (it ran inside InetSocketAddress, outside the connect timeout), is cancelled when late, and runs on at most 4 daemon threads. (2f54056c)

## Unreleased
- Fix: the origin answer head (status line, interim answers, headers) has a total deadline (HEAD_TOTAL_MS from its first byte). Before, only each read had a timeout, so an origin sending one byte per read timeout held the relay thread for ever. (f7def14f)

## Unreleased
- Fix: a chunk-size line with leading whitespace is refused; a chunked request body with a huge chunk size gets 413 instead of a silent close. (5d6d37e6)
- Fix: an origin answer whose Transfer-Encoding is not exactly "chunked" ("gzip, chunked", "chunked, gzip", "gzip" + Content-Length) is a clean 502 instead of compressed bytes without Content-Encoding. (2909ccb0)
- Fix: a chunked answer that ends "0" CRLF and then closes is delivered (the body is complete) instead of becoming a 502. (23f780d9)

## Unreleased
- Fix: a request with two Content-Length lines that disagree (or a signed / non-digit value) is refused with 400 before the upload is streamed; before, a first value over 1 MiB took the streamed path, which skipped that check. (e75d8d04)
- Fix: a large POST to /__ytf_canary is answered with Connection: close, so its unread body is not parsed as the next request. (01831b08)

## Unreleased
- Fix: the payload is no longer put before a "</head>" the browser reads as a comment: empty comments (<!-->, <!--->), comments ended by --!>, and bogus comments (<![CDATA[ ... ]]>, <?pi?>, <!x>, </ x>). (2b0b90d9)
## Unreleased
- Fix: a chunked request body is charged to BodyBudget for the bytes received (64 KiB blocks, 2 x each), not for the chunk size in the header. A client that announces a big chunk and stalls no longer holds that budget (or its array) until its read timeout. (d4055d9b)

## 1.39 (versionCode 49; z15 rig build; not released)
Release candidate: merged lanes (JVM/jsdom/lint results in the git log suite line; rig checks pending):
- fault-paths (74d9aad): CA expiry/read errors, MitmFailPolicy, StartGate, CSP scope, TCP bridge idle cutoff, PlainRelay token filter, guarded tunnel.
- ytf-health (04193f1): inject evidence and Home health notes (pages filtered, QUIC, canary).
- unhook-gap (a6bed33): 6 new toggles (default off), see docs/toggle-status.md. filters.json css/version updated, NOT signed.
- hex-tokens, hex-dark, a11y-tb, settings-fs2-gaps: UI tokens, dark mode, accessibility, large-font screens. (d65940b3, 46df3deb, 612b2f78, 8975f1bc)
- ytf-i18n (82f887a), notice-lang (2950c5d): Vietnamese strings and notice language.
- fuzz-ytf (b5a5c24): keyword text safe in the config script ("<" escaped), keyword line limits, relay rejects.
- norm-fold: keyword matching folds German sharp s to "ss" and Greek final sigma to sigma (JsonFilter.norm and injection.js norm); found by ImeViFuzzTest. NormCaseFoldTest, tools/norm-fold-test.js, kw-fuzz fixture rows recomputed (9 of 30000 expectations changed). (1c07f0d7)
- norm-more: curly quotes fold to straight in keyword matching; U+001C..001F at the edge are trimmed in injection.js like in Kotlin (found by a code-point-by-code-point JVM vs Node comparison of norm). NormMoreFoldTest, tools/norm-more-test.js. (8819eddd)
- json-rewrite-fuzz2: a number outside the double range with a 3-digit exponent (1e309 .. 1e999) is neutralised like the longer ones, and an Infinity kept inside an array no longer makes the filtered answer fall back to the unfiltered text (Android org.json). JsonRewriteFuzz2Test. (f9ca5e97)
- lockdown-one (6cd97a21, 3c8a4047, c8ffd5a3): with "Block connections without VPN" on, Home shows why the network is blocked once the filter is off and the watchdog is not retrying; after 3 failed restarts a "Network is blocked" alert opens VPN settings; the lockdown record does not expire while the filter is stopped; "Neither Chrome nor Cromite" under lockdown opens VPN settings. Tests: LockdownEscapeTest, LockdownUxTest, LockdownNoteTest. Not compiled, not run.
- config-flow-safe (922dd52c): a settings-store failure while the filter runs keeps the last good settings (SettingsStore.followConfig, retry pause 250 ms doubling to 30 s); settings unreadable at service start use defaults; each compiled list sent to the page is capped at 256 KiB. Test: ConfigFlowSurvivesRedTest. Not compiled, not run.
- boot-fail (3c8a4047, d8b7f0f8, b56cb649): a start that fails after boot or an app update retries through the watchdog; one alert per episode for a missing CA; its own "no alarm" alert (id 4) ends when an alarm can be set again; a watchdog start after Stop is dropped. Tests: BootFailTest, BootStartTest, BootConsentTest. Not compiled, not run.
- alerts (b56cb649, 3c8a4047): the "Network is blocked" lockdown alert and the "no alarm" notice are separate notifications (ids 5 and 4); the first uses the "YTFocus alerts" channel, the second the "YTFocus notices" channel. Not compiled, not run.
- http1-framing (2909ccb0): the response transfer coding must end in exactly `chunked` over all header lines; chunk sizes with leading zeros are read; trailers are read up to 256 KiB and never cause a 502 (a cut trailer means the socket is not reused); HTML gunzip is capped at the body limit. Not compiled, not run.
- status-notices (095c03a3, 011dfd24): "Pages shown without filtering", "Filtering skipped" and "Secure DNS blocked" are Status rows again (they were mapped to nothing); Home still shows tier 1 and 2 only; no "Nothing to report" line before the certificate scan; ECH and proxy counters reset on every filter run. Tests: StatusNoticesTest, tools/status-notices-test.js (the node test was run; the JVM test was not).
- vpn-plan (76c18216, f22545a4, 31be72b0, 6291e2eb): IPv6 is routed into the tunnel only on a dual-stack network (VpnPlan); an IPv4 change rebuilds the tunnel through one path while the watchdog is armed; an unasked teardown (crash, onDestroy) restarts quickly. Tests: LinkV4Test, LinkChangeDuringStartTest, LifecycleHolesTest. Not compiled, not run.
- parse-sni and udp (15d29b34): a trailing dot in the SNI is the same name; YtIpSet.renew moves an address to the newest end. Tests: TcpUtilTrailingDotTest, VpnUdpDnsTest. Not compiled, not run.
- topics-ids (08f2dfcb): a preset is added by id (unique name, blank name falls back to the id); Topic has an id (older stored JSON still reads); the editor finds a topic by id. Test: TopicIdsTest. Not compiled, not run.
- ime (b54c54fd, 07894bcf): the topic editor dedupes by NFC, a 200 code point cut keeps a letter with its marks, a topic name is cleaned on save, and the pending text is cleared only when no newer text arrived during the write. Tests: ImeVi3Test, ImeRaceTest. Not compiled, not run.
- empty-shelf (b0d042c), ux-review Y1/Y2/Y4 (fc66f57), json-coverage test (9dd68e5).
Merged since the z15 build, one line per area (the commits listed are product changes; checked by tools/changelog-truth.py, not verified on a device):
- Notifications: a tap opens the screen it names (the extra is whitelisted and a broken extra no longer crashes MainActivity); alerts use a HIGH channel (ytfocus_alert2, the old one is deleted), notices use their own channel (ytfocus_info); the running notification alerts once and starts at once on API 31+; a swipe re-posts the note on Home (cc070d17, c004ed7f, 52df43ff, 2bd50f2a, 528af420, f8dd7601, 5ebc3cfc).
- Start, boot and watchdog: boot and app-update starts run at once with the watchdog alarm as fallback, a failed system start is retried, a refused foreground start alerts once, the watchdog backs off 1 to 10 minutes and falls back to an inexact alarm, and a missing alarm permission re-arms it (271a49f0, 5d9a23c2, 0b9865c2, 4acf9f52, c28a454d, 0b8e4a77, 60e98798, 28c361c7, 93fc6bf6).
- Network changes and IPv6: the tunnel carries IPv6 only on a network that also has IPv4; a link change rebuilds the tunnel once (debounced), resets old UDP, TCP and proxy sockets, and a warm connection claimed after a switch is closed (076881ed, 2d45bb76, 7aea5c50, 6eae56ca, f57dfaa4, b6d16529).
- Certificate authority: a key that does not match its certificate is refused, no leaf is forged from an expired CA, a replaced or lost CA reopens setup at the CA step and posts a notice that opens the Certificate page, a failed CA write or export is reported and removes the half-made file, and the Certificate page rescans the store on resume (887ffa26, 3b94a80d, 1dfb4e13, bf138ba7, 25c89551, 4379fc43, 9587a5a1, 135f9371, 6c840930).
- Handshake failures: three failed handshakes for a host in 60 s send that host through a plain tunnel for 5 minutes (repeat trips wait 10, 20, 40, 60 minutes until a good handshake); the table holds at most 256 hosts (bd9190f9, 27a7a0f5, f1c9002f).
- Secure DNS and DNS: well-known DoH names get NXDOMAIN (more names and Quad9 addresses added), the Status page counts blocked attempts, DNS over TCP on port 53 is filtered, replies fit the client EDNS0 size and must echo the question (3e15b995, 39f40924, abc36ec5, 0be38586, 86170092, 404ba5d5).
- Browsers: Chrome Beta, Dev and Canary are filtered, a start with no supported browser is refused with a Get Chrome action and a Cromite hint on the Certificate page (df344762, 0037eb65, 7221ac8f, 305b68a2, 79056add).
- Home and Status: the Home status line says On only when it can filter; Home shows the top two attention rows (tier order) and Status lists all of them; a Wi-Fi proxy, ECH, a stale or rejected filter list, a start error with a tap, and an expired certificate each have a row (aaf03cf6, 0030cb78, e0288e9c, e9b28a37, b474e7f1, 17b62135, 53921a78, 9babc4c4).
- Setup wizard: the done flag migrates, a VPN refusal or a missing consent screen shows a clear line, step 2 shows a failed certificate install and has a Not now exit, step 1 offers Open settings after two refusals, keys move focus to the new primary button (ecd7dd06, 629caf98, 39b1d155, a0c49da7, f8d507f0, a0c49da7).
- Topics: delete is one tap with a 5 s Undo, a topic has an id, a preset is added by id, Add and Presets hide at the 100-topic cap, Undo is not offered at the cap, dedupe uses case, accents-kept, curly quotes and ss/sigma folding, and a keyword box is cut to the compile budget at save (8b4cfe4f, 08f2dfcb, 826a91cc, 474edbd3, 28c18590, 169b8d6a, d83e9a8a, e3e8e57e).
- Reset filters and Undo: Reset keeps a copy and shows Undo for 5 s (never shorter than the system Time to take action), a second tap no longer destroys the copy, a failed delete or copy is reported and leaves no partial copy, and the Undo window survives a rotation (308d5e1c, 4927c95a, 6d7a7b19, 69df6bdb, b9145c8e, 73b9195d).
- Settings storage: a damaged prefs file is kept as ytfocus_prefs.corrupt-<ms> (newest 3), a good copy restores a damaged store, a store failure while the filter runs keeps the last good settings, and an unreadable topics value is never overwritten (7a806f1f, 4dcbc563, 95047433, 0f924acf, b3067b2a, 70ee3fe2, 4ddb5b9b).
- Filter list: the cache is saved atomically with a .prev fallback, a list with no good refresh for 14 days shows on Status, the fetch has a 30 s deadline and must match its Content-Length, the update floor follows a revoking list, and control and bidi characters are refused (fb516190, cc2ac777, 3da603e0, 6172122a, b02b28ac, f0d13a42, a18a7cb7, 9a8140ee).
- Presets: code, study, games, drama and python lists got more words and exclusions to remove false positives (game-dev sits under Programming, drama matches whole words) (335f99fb, ae57c2f1, 43042ef9, 0921402e, 1a329aac, 34377d91, 5b8ced42).
- Keyword matching: sharp s, final sigma, Turkish dotless i, curly quotes, trade marks and Unicode 16/17 marks fold the same in Kotlin and in the page script; title and channel are judged separately; keyword boxes split on all line separators (1c07f0d7, 8819eddd, 38bef8c4, 6cb632ec, 6e8c10ad, eeee0dc0, e46cfd57, ef1b3540).
- JSON filter coverage: playlist panels, end screens, autoplay up-next cards, webPrefetch endpoints, search Mix heroes, Shorts cards, playlist, course and podcast lockups, suggest answers and emptied shelves are judged or dropped (95d0c17f, 80e2f773, 276a12f8, 05bff55f, 65e338a3, 8f8030d0, 68ed31e4, e4e6da6b, b0d042c9).
- Page script toggles: five new toggles (buttons bar, channel bar, description, comment photos, redirect Home to Subscriptions) plus split inappropriate-shelf rules, grid-shelf and desktop playlist cards, hideHeader keeps the search box (177615a9, 0731f474, e8e42b1b, 3248b43d, 5bb7b0d8, a94da9aa, 62d31c21, fdfd1e45).
- Page script speed and cards: mutation bursts are marked and judged once per round, recycled and retitled cards are rejudged, scanNode queries once per call, anyOf uses Aho-Corasick with a bounded memo (36374cf4, 5d22850a, 51221572, 2d7afdb4, 9fb7f471, d8e09bba, 8ab0fa4d, 33e6ab3a, 54fbf4db).
- HTTP relay framing: strict chunk sizes and trailers, response Transfer-Encoding must end in chunked, strict Content-Length, hop-by-hop headers dropped both ways, request header names must be tokens, conditional headers handled for rewritable pages (9da4279e, 2909ccb0, 23f780d9, 8eb07def, 25da0007, b36b73ba, 87496fee, 411093b0, 188857e8).
- Memory and limits: body budgets follow the heap, rewrite caps lowered (JSON 4 MiB, HTML 6 MiB), at most 6 rewrites at once, flow and tunnel caps lowered, flow limit follows the heap (38528b84, 3d5705e7, 669eba06, 115ba1e9, 9c71c350, 5c1a645f, 6066dfb3, 4f6de284).
- Timeouts and stalls: MITM head, origin head, TLS handshake and streamed body have total deadlines, origin DNS is bounded, a stalled upload or write ends its connection (02ef8dbd, 2f54056c, 8d69116f, b995d798, 3690c2a0, 522d2d49, f7def14f).
- TCP bridge, UDP and QUIC: window, RST, SYN and FIN handling follow the RFCs, direct flows end after 300 s idle, QUIC keep-alive follows traffic (fafef50f, c569446f, bedf48f9, 2e4eda06, 3d9d2c89, 309be9ab, 1be1cc16).
- Forged leaf certificates: RFC 5280 extensions, CA pathLen 0, TLS 1.2 and 1.3 only, a bounded leaf cache that forges once per host and renews near expiry, an expired leaf is never served (9935a934, 60f3e998, e75f5b32, 45acbeb2, 022134d7).
- Logging and privacy: host, SNI, IP and package log lines only in debuggable builds, class names only for failures (3b4f65d4, 2f351c01, 22db5213, 899f9f2a, 178bfa28).
- Crash and thread safety: heap OutOfMemoryError and uncaught errors are caught at the thread entries, each tun packet is guarded, a failed thread start refuses one connection (0b6c3043, f22bc8e0, 87a6a7ab, 882de128, 6def25fa, 5a906b34).
- Service lifecycle: teardown runs once per run, a slow teardown does not finish over a newer start, Stop uses the last start id, tunnel and proxy stand or fall together (d8ae784d, b541676c, cf53a23e, cd9894b0, 2c430766, da7b973e, d2205c5f).
- Accessibility: focus after Undo, polite live regions for warnings and status, Space and Esc keys, Step N of M progress, screen-change announcement, radio and switch state, visible focus ring (59b6a446, d8905173, 8975f1bc, 8d67ee15, 40e29c34, 65622fb3, 1af8cd84, 0b1034f0).
- Look and layout: Hex tokens and dark palette, page-coloured navigation bar, 16 sp inputs, the Filtering hint above the bottom nav, keyboard no longer covers the Keywords box at font 2.0 (d65940b3, 46df3deb, 894683e7, e6f3548d, 6042a852).
- Vietnamese and English wording: one term per thing, shorter button and toggle labels, VI notices and setup text, the label and vi-walk decisions applied (a00cba33, b03561aa, 073c71f8, 642691a6, d6bd880a, a28cc76e, 1db13da7, 52186140).
- State across rotation and process death: wizard progress, keyword and topic text, page and scroll position are kept (saved text is bounded at 50000 characters) and the latest text is saved at ON_STOP (3f19f7ab, 678579ec, 82d0786b, 9fb3bdb7, 25c5be5b, 2c15193c).
- Health notes: injected pages, QUIC drops, selector canary, skipped and unfiltered responses are counted and shown on Status (35db5c11, 2be2b864, da592a34, 91f15cbd, bd06553e, f2ad1e67, 467584d1).
- Start-up cost: no CA load or proxy build before startForeground, the CA scan behind setup-done runs off the main thread, the first settings read is bounded to 2 s (1dcf325e, 27e67dc7, 221d17a9, ad0645fb, 02883374).
- Page injection: the payload goes before the element that closes head implicitly, BOM and doctype edge cases, the script removes its own element and runs once per document (729679b0, 489e8709, 25edb0ca, 2b0b90d9, 1a34485e, 21817d23, 88b4002c).
- Gzip: multi-member gzip bodies are decoded with per-member CRC and size checks (d0681fde, 46784d56).
- Removed code and tooling with no user-visible change: unused Kotlin and strings, 78 unused imports (ce476337, 2c5b6196, 810b90ef, c7326730).
Not in this build: ux-review Y3 (SetupFlow.setupDone: the wizard counts as done when notifications, certificate and battery are all in place; kept on lane/ux-y3 until the rig baseline is confirmed). The setup-done changes in this build (apply() instead of commit(), the CA scan off the main thread) are not the Y3 rule. Pending rig baseline.

## 1.38 (versionCode 48)
Verified (JVM, jsdom, lint: see suite line in git log; rig/measurement pending):
- json-shapes5 (0306687): structuredDescriptionVideoLockupRenderer and mediaLockupRenderer are judged by title like videos.
- channel-featured (5833eeb): channelVideoPlayerRenderer (channel featured video) follows the keyword rules; related commits 41cc295, 9812664.
- empty-shell (e4e6da6): an itemSectionRenderer emptied by the filter is dropped (no empty shell).
- Tests: json-robust (9e7953f); data-evidence-test updated (compactChannelRenderer is handled).

Not verified on device yet: all of the above.
## Unreleased
Verified (jsdom only, tools/unhook-gap-test.js; JVM not run yet):
- 6 new toggles, default off: hideInaptShelves, hideActionBar, hideChannelBar, hideDescription, hideCommentAvatars, redirectHomeToSubs (Home to Subscriptions, once per load). TOGGLE_FIELDS 23 to 29. Evidence: action bar and channel bar on the REAL m.youtube watch fixture; description, comment avatars and shelves on SYNTH desktop DOM.
- hideInaptShelves hides the Unhook-style search shelves (jsdom, SYNTH). "Hide unrelated results" (hideInapt) is unchanged: default true, ad slots only.
Release note: filters/filters.json css and version (11 to 12) updated but NOT signed. The key owner must sign and publish it.
Not verified: Kotlin compile and JVM tests, mobile comment-avatar selector (ytm-comment-thread-renderer ytm-profile-icon), on-device behaviour, youtube.com/embed. Hide Thumbnails not done (weak source).
### More in this RC (tests added, not run in this cycle)
Tests added (not run in this RC cycle; rig checks pending):
- well-known DoH host names get NXDOMAIN in the relay (a strict Private DNS host is exempt) and TCP 443 to well-known DoH addresses is reset; DNS over TCP keeps the resolver's answer order. Not verified on device. (3e15b99, 1425caf)
- IPv6 sink only when the underlying network has IPv4; an IPv4 change rebuilds the tunnel via teardown + watchdog, debounced (5 s, once a minute), restart in about 3 s. Not verified on device. (2d45bb7, 7aea5c5)
- setup wizard migrates the done flag, handles VPN refusal, Back returns to Home, step 4 label, one-line bodies. Not verified on device. (65d236d, ecd7dd0)
- opening the app while armed but stopped (after an OEM force-stop) re-arms the watchdog. Not verified on device. (ebd2b79, 75af703, 803ce10)
- show-only preset rows read "Only show:" / "Chỉ hiện:" (defaults unchanged); Home Topics row shows "Only: N"; topic_hint reworded EN+VI; a topic with 0 keywords and 0 channels cannot be turned on and shows "Empty"; the main Keywords page shows at most one lint line (tools/topics-ux-test.js green, on). Not verified on device. (a5805fb)
- Home attention card (max 2 rows, tier order, "Status N more"); Cert page shows the Home state line and a reinstall label; Status lists every tier from real state, also while stopped. Not verified on device. (0030cb7, 911347a, fcb66ca)

Not verified on the rig yet: all of the above.

## 1.37 (versionCode 47)
Tests added (not run in this RC cycle; rig/measurement pending):
- inject-lean (3241375): Http1.streamHtmlInner.flushSafe holds the page from "ytInitialPlayerResponse = null" instead of the real data literal, so the base-js tag is no longer held (target: XHR gap 85-95 ms).
- empty-fast (c16c04b): a dead search ends fast; after 5 fully filtered continuation pages the continuationItemRenderer is dropped (EMPTY_STREAK_MAX).
- Tests only: json-shapes4 (212dea6).

Not verified on device yet: timing gain.

## 1.36 (versionCode 46)
Tests added (not run in this RC cycle; rig checks pending):
- lockupViewModel PLAYLIST/Mix cards, and playlistRenderer/radioRenderer inside richItemRenderer, now follow the Hide playlists / Hide mixes toggles. Visible change: playlist and Mix cards in Search and Home are hidden by those toggles. Desktop channelRenderer/gridChannelRenderer now follow hide-channel and keyword rules (JsonShapesTest). (b5a67a0)
- Search box suggestions that contain a hide keyword are dropped (youtubei search suggestions); videoCardRenderer, movieRenderer, compactRadioRenderer and gridPlaylistRenderer now follow keyword rules (JsonFilterEndpointsTest). Known gaps left on purpose: reel_watch_sequence has no titles, guide sidebar.
- Topic editor: the long syntax note is folded until tapped (topic-hint-fold, TopicSyntaxFoldTest).

- a notice "Hidden by YTFocus filter" (VI "Đã ẩn bởi bộ lọc YTFocus") shows on Watch related and Home/Subscriptions when the filter hid everything. (75630a7)
- compactRadioRenderer follows Hide mixes and gridPlaylistRenderer follows Hide playlists (JsonShapes2Test). Internal: a 6.4 MB youtubei payload costs about 510 ms and +74 MB JVM heap to filter.

Not verified on the rig yet: all of the above.

## 1.35 (versionCode 45)
Verified (JVM 601/0/0, jsdom, lint, numbers as recorded in this document, not re-run in this RC cycle; rig checks pending):
- Keyword box: a help line under the field explains plain word, =word (exact word) and ^word (starts with), EN and VI (KeywordsHelpTest).
- "filtering" hint while the feed fills and a faster first nudge (fill-hint-test, fill-latency-test). (3c139c3)
- Review tests for 1.34: Accept-Encoding edges, OriginPool fresh borrow, Range/206 media, topics JSON.

Not verified on the rig yet: all of the above.

## 1.34 (versionCode 44)
Tests added (not run in this RC cycle; rig checks pending):
- relayed subresources (script, style, image, font, media) keep the browser's Accept-Encoding, so br is no longer stripped; document, iframe and /youtubei still ask the origin for gzip or identity because the proxy rewrites them (UpstreamAcceptEncodingTest). (f60a935)

Not verified on the rig yet: all of the above.

## 1.33 (versionCode 43)
Tests added (not run in this RC cycle; rig checks pending):
- the text boxes in the topic editor (name, keywords, channels) are now at least 48 dp high, with the same look (padding moved inside the field). New Robolectric tests ScreensFs2Test and TopicEditFs2Test render the Vietnamese screens at font scale 1.0 and 2.0, light and dark, and fail on a real ellipsis or a touch target under 48 dp. (72fdc90)

Not verified on the rig yet: all of the above.

## 1.32 (versionCode 42)
Tests added (not run in this RC cycle; rig checks pending):
- synthetic scroll nudges are capped at 20 per page and refilled by a real user gesture; stops the 27-request continuation chain when the filter hides nearly everything (tools/fill-cap-test.js). (02fa369)
- a retry after a dead pooled socket opens a fresh connection and drops the idle siblings, so the old 502 "Broken pipe" case is gone (deterministic test). (a5f2601)
- four more pass-through tests (gzip inflating to 40 MB, unknown br, HEAD, 304). No behavior change. (9e6b014)
- Http1.lastFailure diagnostic (flaky502) and 8 more relay tests (30 MB HTML pass-through x8, client/origin leaving midway). No behavior change. (62c93d7)

Not verified on the rig yet: all of the above.

## 1.31 (versionCode 41)
Tests added (not run in this RC cycle; rig checks pending):
- HEAD_RESERVE 2 MB (scan cap 1 MB), the reserve is released before the body is charged; 6 stalled head-phase pages are rewritten; uploads over 64 MB are accepted. (69d2add, 50840cf)

Not verified on the rig yet: all of the above.

## 1.30 (versionCode 40)
Tests added (not run in this RC cycle; rig checks pending):
- Request streaming (c46c4a6): request bodies over 1 MB are streamed to the origin, not buffered; test with 8x12 MB at -Xmx64m.
- Review fixes (21093af, 17e8dda): BodyBudget is charged before the fallback read, a lone flow is always rewritten, gzip isize sizing, hold.all after head, skip counter, 1 MB growth steps; red-proof tests.

Not verified on the rig yet: all of the above.

## 1.29 (versionCode 39)
Tests added (not run in this RC cycle; rig checks pending):
- ttfb3 (57317f8): subresources the proxy never rewrites (js/css/images/media) stream through; HTML and /youtubei JSON stay buffered with 502 on a cut body.
- Low memory (878c201): BodyBudget cap shared by all flows, single-allocation body reads, windowed UTF-8 validation. Merged with ttfb3: only held bodies are charged to the budget.
- Watch page (4059415, 17a84b4): channel read from the owner-icon aria-label so a blocked channel or out-of-topic video stops on /watch; /live/ and /v/ paths covered (jsdom, real markup).
- Chardata (8ce2900): the card observer also watches characterData, so a recycled card whose title text node is rewritten is re-evaluated (hide and unhide).
- Real-title fuzz (JsonFilterRealFuzzTest) and oracle fix (5104f95); UDP policy tests for IPs shared by Google and YouTube names.

- Memory and uploads: a request with Content-Length over 1 MB is streamed to the origin in 32 KB pieces (8 x 12 MB at -Xmx64m passes). Behaviour change: an upload over 64 MB is now accepted and streamed whole (before, it was refused); chunked request bodies are still buffered up to 64 MB. A streamed upload on a stale pooled socket gets a 502 (no silent retry). BodyBudget is charged before a fallback page is read; a flow that is alone is always served; head phase reserve is 2 MB (head scan cap 1 MB).

Not verified on the rig yet: all of the above.

## 1.28 (versionCode 38)
Tests added (not run in this RC cycle):
- Proxy TTFB (28920dc): the HTML tail before the embedded-JSON script goes out as it arrives; only that script onward is held for the rewrite. Rig numbers from the proxy-latency agent: XHR start ON 828 -> 765 ms (OFF 708), polyfill 460 -> 219 ms.
- Tail budget (0842a69): 16 MB TailBudget cap shared by all proxy flows; parts-based tail (no doubling copy); tee released after first write. Merged with ttfb2: streamed-out cuts give their budget back.
- Shorts flash (4f9842e): wait up to 1.5 s for the reel Next button (player hidden) before the unavailable fallback; tests.
- filters v10 (5d6a420): shorts v2 lockup + data-style=SHORTS markers.
- Autoplay strip (7cada39): ytInitialData autoplay stripped when disableAutoplay is on (JsonFilterAutoplayTest).
- Channel card in JSON (e4bf455): compactChannelRenderer filtered in ytInitialData (JsonFilterChannelCardTest).
- Wizard progress (6b1cc4c): progress bar under the title, no Y jump between steps (SetupWizardTest).

Not verified on the rig yet:
- Shorts-flash timing (Shorts agent re-measures after 1.28 install).
- Private DNS (7272eea): strict Private DNS (hostname mode) lets DoT port 853 through the bridge; Home note (en/vi); tests only.
- ECH watch (0e7227b): counts ECH ClientHellos with non-YouTube outer SNI toward YouTube IPs (observe only); tests only.

## 1.27 (versionCode 37)
Tests added (not run in this RC cycle; rig checks pending):
- filters v7 (74af2fc): comments-panel rule; real evidence tests - 89 real /results cards through the engine with Show-only Programming + hide Games (tools/real-cards-test.js), real ytInitialData fixtures for home/search/subs/shorts (tools/data-evidence-test.js), comments-panel jsdom test.
- filters v8+v9 (f1ce781 + 2b24cef): ytm-compact-channel-renderer and ytm-universal-watch-card-renderer (results hero card) are card containers - Show-only and Hide now also cover channel and hero result cards (tools/channel-card-show-test.js, tools/hero-card-test.js, real markup, red-first).
- Topics summary plurals (ff57b52 + test fix caa9f13): EN shows singular 1 keyword / 1 channel via plurals; VI keeps its own words with the same quantity set; the punctuation-only topic_counts joiner is allowlisted in StringsTranslatedTest.
- Continuation loading (a6cb163): the feed spacer is added only when the filter actually hid a card (no spacer on empty pages); feed kept >=1.5 screens so YouTube loads continuations; bounded scroll nudges (tools/fill-test.js).

## Unreleased (post-1.26, no version bump)
Verified (offline only):
- Selector audit (a9e5a50): 180 selectors checked against real page captures; the 67 live ones are locked by jsdom tests (tools/selector-locks.json + selector-audit.js + selector-live-test.js, docs/SELECTOR-AUDIT.md). Docs and test tooling only, no behaviour change.

## 1.26 (versionCode 36)
Verified (JVM 472 pass, jsdom fixture 15, signed-in 31, endscreen-flags PASS, other tool tests pass; numbers as recorded in this document, not re-run in this RC cycle):
- filters v6 (r2, 6d14a2a): the endscreen and endcards toggles now also hide videowall-still tiles and ce-bottom quad elements (public-list names); each toggle maps to its own html class, verified by tools/endscreen-flags-test.js (endscreen only / endcards only / both off).
Not verified: the new endscreen selectors against real end-of-video playback on the rig (bot-gate blocks this path).

## 1.25 (versionCode 35)
Verified (JVM 472 pass, jsdom fixture 15, signed-in 31, other tool tests pass; rig median time-to-first-byte 600 ms -> 90 ms, no-app baseline 72 ms; numbers as recorded in this document, not re-run in this RC cycle):
- Proxy review: accept loop retries after a failed accept instead of going silent-dead; the plain-HTTP fallback no longer forwards X-YTF-Auth / Proxy-Authorization to origins; the payload splice keeps a leading <!DOCTYPE> first when a page has no </head> (no more quirks mode); MITM keep-alive sockets time out after 120 s idle instead of leaking threads; PageInjector version+payload are one immutable snapshot (stale-config race gone); readRequestHead has a 15 s deadline (slowloris).
- TTFB: median first byte on the rig 600 ms -> 90 ms (no app: 72 ms). HTML is streamed: status+headers (chunked, identity) and everything up to </head> plus the injection payload are sent as soon as the head is through; the origin connection (TCP+TLS) is opened during the browser handshake and pre-warmed for m/www.youtube.com at VPN start; leaf keys are EC P-256; per-phase timing logged as YTF-TTFB.
Behaviour changes:
1. Answers are Transfer-Encoding: chunked (was Content-Length from full buffering); an HTTP/1.0 client or a declared body over 8 MB falls back to the old buffered path.
2. A non-UTF-8 page whose head has no charset now gets its head injected; the tail passes through unfiltered.
3. A page over 8 MB gets its head injected; the rest streams through unfiltered (only the 4 MB tail is kept for ytInitialData filtering).
4. Forged leaf certificates use EC P-256 keys (was RSA).
Not verified: tFirst/t10-after-cards timing on a rig page matching a preset topic (still owed); watch-page blocking under a signed-in session (rig is bot-gated).

## 1.21 (versionCode 31)
Verified (JVM 425 pass, jsdom fixture 15, signed-in 17, other tool tests pass):
- Onboarding: the CA install guide matches the Android 14+ path ("Scroll to More security & privacy"), EN+VI; the exported CA PEM filename carries the CA hash; isCaInstalled logs its store scan (YTF-CA) so rig diagnosis can see which CA the app holds.
- TCP bridge: 10 s keepalive (1d13fdd9).
- docs/BUGS_FIXED.md: 42 real bugs fixed on 2026-12-06 with SHAs (VI).
Not verified: the new CA-guide wording on a real Android 14 device.

## 1.20 (versionCode 30)
Verified (JVM 421 pass, jsdom fixture 15, signed-in 17, other tool tests pass):
- Http1.relay fixes (15 fuzz tests): answers "Expect: 100-continue" instead of hanging the client, unfolds obsolete folded headers, rejects responses with two conflicting Content-Length values (smuggling), and a HEAD answer keeps the origin's Content-Length instead of being zeroed.
- PropKwTest: seeded property test of the keyword engine (5 invariants, 102,100 cases) plus propcompare.js JVM-vs-JS parity; no bug found.
- Relay limits (14 tests): bodies over 8 MB are streamed instead of buffered flat (a 40 MB gzip bomb no longer multiplies heap ~8x), the rewrite cap is 8 MB, and a client that half-closes is answered quietly. ProxyFailureInjectionTest lyingHugeContentLength changed expectation on purpose.
- MITM/TLS hardening (11 tests): 15 s TLS handshake timeout, non-HTTP/1.x request lines (e.g. an h2 preface) get a 400 instead of a hang, TcpBridge CONNECT reply has a timeout, Certs is testable without Android.
- Mutation fuzz harness tools/fuzz/mutants.sh (test-only).
- HTML/JSON injection fixes found by property fuzzing (HtmlPropTest): rewritten embedded JSON now escapes "<" as \u003c, because org.json decodes unicode escapes into raw characters and a raw "</script>" would break out of the script tag; the payload splice point skips "</head>" inside quoted attributes, <title> and <textarea>. adds JsonPropTest + tools/fuzz/jsoncheck.js (3000 docs, 0 bad).
- Non-UTF-8 charsets fail open instead of being rewritten as mojibake (RelayCharsetTest).
- TCP bridge fixes (16 tests): ACK-before-sndNxt race, window backpressure, RST on data after FIN, no fixed 2 s linger, kill closes upstream.
- rewriteVar now processes every assignment of an embedded JSON var, not only the first, and no longer matches a wrong prefix.
Not verified: the relay, TLS and injection fixes against a live origin on the rig.

## 1.19 (versionCode 29)
Verified (JVM 344 pass, jsdom fixture 15, signed-in 17, other tool tests pass):
- Topics: adding a topic then leaving the editor with Back no longer saves an empty "New topic" (no more empty duplicates); 2 tests.
- Notifications: monochrome status-bar icon (was the square launcher icon); notification channel names are localized EN/VI.
- The app now posts a "Turn YTFocus back on" alert (EN/VI, opens the app) when Android forgot the VPN consent after a reboot or process death; before, it only logged and the browser connected unfiltered.
- Tests: CSP and CSP-Report-Only response headers are stripped, so YouTube's nonce CSP cannot block the injected payload (Http1CspTest).
- PageInjector no longer splices the payload at a "</head>" inside a JS string, style or comment; it finds the real closing tag (6 relay tests with real YouTube CSP headers and 646KB gzip/chunked bodies).
- A target page that cannot be rewritten (origin answers br/zstd or corrupt gzip despite Accept-Encoding: gzip, identity) is now logged loudly as "br-skip" instead of passing through silently unfiltered.
Not verified: the consent alert and the status-bar icon on a real device.

## 1.18 (versionCode 28)
Verified (JVM tests): proxied YouTube responses now carry "Alt-Svc: clear" (was: header dropped), so a browser that cached an h3 alternative while the filter was off forgets it. PacketGuard drops fragmented or malformed IPv4 and caps TCP flows at 512.
Not verified: the effect of Alt-Svc clear on the rig; whether the 512-flow cap resets pages with many tabs.

## 1.17 (versionCode 27)
Verified (JVM tests):
- QUIC (UDP 443) is forwarded only to addresses the browser resolved for non-YouTube names. YouTube addresses stay blocked for 6 hours, and unknown addresses are blocked, so the browser cannot reach YouTube over QUIC and skip the filter. Before, an expired YouTube entry (60-300 s) let QUIC through.
Not verified: that this was the cause of the missing filter on the rig for Show-only Topics and direct /shorts/<id>; speed of QUIC to other sites on a device.

## 1.16 (versionCode 26)
Verified (JVM 315 pass, jsdom fixture 15, signed-in 17, other tool tests pass):
- m.youtube.com `ytInitialData` given as a JS string is now filtered (html-literal); `videoWithContextRenderer` is recognised.
- Settings survive a corrupt or truncated preferences file; language, setup, watchdog and always-on writes are committed before a force-stop.
- A blocked Short with a "Next" button is skipped instead of showing the unavailable page.
- Topics editor: the keyword/channel box scrolls inside at 6 lines; On/Delete sit right under the mode.
- Onboarding: certificate steps for Android 11-13, 14+ and Honor, "Install anyway" warning, screen lock note.
- filters.json css in sync with injection.css (version 4).
Not verified: all of the above on a device; Show-only Topics miss seen on the rig.

## 1.15 (versionCode 25)
Superseded by 1.16: its filters.json lacked the Short-skip css rule (a cached test run hid it).

## 1.14 (versionCode 24)
Verified (JVM 294 pass): one leaf RSA key reused per install for forged host certificates (8 certs 403 ms to 9 ms on the JVM); idle origin sockets expire after 30 s and are probed before reuse; MutationObserver marks only new nodes (jsdom 500 cards 1510 to 373 ms, 2000 cards 23368 to 1130 ms).
Not verified: CPU and memory on a device.

## 1.13 (versionCode 23)
Verified (JVM 291 pass): failure handling (502 page on origin errors, no POST retry, garbage status line, body without length, tunnel idle timeout); DNS fallback 8.8.8.8 to 1.1.1.1; QUIC blocked only to YouTube addresses and other UDP forwarded; watch page selectors; Shorts shelf removal in JSON; Topics save no longer overwrites with a stale list; keyword normalisation for non-Latin scripts and quadratic-time fixes; Vietnamese translation fixes; larger touch targets.
From documentation, not from a test: the foreground service type changed from dataSync to systemExempted|specialUse because Android 15 stops dataSync services after 6 h. Dark theme was added but is not JVM-verified (screenshot check in the not-verified line).
Not verified: Android 15 timeout on a real device; dark theme by screenshot; QUIC speed; real phone, Doze, network switch, signed-in Home and Subscriptions.

## 1.12 (versionCode 22)
Baseline release.
