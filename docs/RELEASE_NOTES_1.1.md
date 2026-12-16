# YTFocus 1.1 (versionCode 79)

This build makes the filter easier to set up and steadier on the pages people actually use. It adds a backup file for your settings, a picker for which installed browsers are filtered, a channel allowlist, and a filter list that can be corrected without a new app update; it fixes the certificate install on Android 13 and the setup guide in languages other than English, and it makes the app noticeably smaller. If you are on 1.0, install this over it: it is signed with the same certificate, so Android accepts the update and your settings, keywords and certificate stay.

## New

- **Settings backup and restore.** Save every setting to a JSON file and restore it on another phone. The file carries a format version and is migrated when it is older; a corrupt or truncated file is refused instead of being half-applied.
- **Pick which browsers the filter covers.** The Chrome family, Cromite, Brave, Edge, Vivaldi, Samsung Internet, Opera and Firefox are listed with what is installed on the phone, and the ones you tick are filtered.
- **Channel allowlist.** Next to blocking by keyword, a channel can be named to be let through. It works with no keyword set, and the JSON filter layer counts it as an active rule.
- **More of the filter comes from the filter list.** SPA event names, JSON renderer-key groups and the comment selector are read from the downloaded filter list, so those can be corrected without a new app build.
- **Selector health.** The app learns each page type, reports a selector group that falls to zero matches, recovers the page by its structure, and notices a downloaded selector that stopped matching.
- **Filters v2.** music.youtube.com is filtered, an embedded player of a blocked video is blocked with it, a hidden Shorts lockup takes its empty grid cell with it, and one container query per pass replaces the per-pass work when nothing changed.

## Fixes

- **Android 13 certificate install.** The setup step walks to the deepest Settings page the device answers and names "More security settings", which Android 13 to 16 need, not only 14 and up. The removal line names Android 13+ too.
- **The setup guide is found in any language.** Shorts, Explore and Subscriptions are matched by their link instead of their English label, so the guide no longer stalls on a translated menu.
- **Playlist pages.** The playlist description is hidden, and the four surfaces a page can be (watch, playlist, channel, feed) are each measured on real captures instead of assumed.
- **Connections on a phone with little memory.** Two TCP window constants were wrong: the receive window reopened against the wrong advertised value, and the reset path used a fixed 64 KiB window. Connections no longer stall or reset there.

## Performance

- **The release APK is 16.9% smaller than 1.0:** 3,393,089 to 2,820,326 bytes. The font is subset to the characters the app draws, launcher PNGs Android 11+ can never use are gone, only the en/vi/es locale configs are kept, and library files the app never reads are dropped.
- **Keyword lists cost less.** The block list is parsed once per page instead of once per card, travels packed instead of as one object per line, and the scan uses a bucket index instead of a trie.
- **Fewer wake-ups.** The watchdog writes its episode flag only when the value changes, and the idle stall sweep is parked when no guard exists.
- **Filter speed has budgets and a CI gate,** so a change that makes filtering slower is caught before a release instead of after it.

## Build

| field | value |
|---|---|
| versionName | 1.1 |
| versionCode | 79 |
| commit | `6c0de33453bd47c16f1ce53f774dc4b51f75cd09` |
| APK | `ytfocus-1.1-vc79.apk` (2820326 bytes) |
| sha256 | `72956d2f99c04ce56a2511a23415e63f2129563da00bedfbba5aeec4e80bea07` |
| signing | the release keystore |
| certificate SHA-256 | `ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818` |
| built | 2026-12-16T02:36:02+00:00 |
| runner | Linux-7.0.0-1020-azure-x86_64-with-glibc2.43 |
| run | https://github.com/StarryuB/ytfocus-app/actions/runs/49696315151 |

Certificate: the automated continuity gate reported SKIP for this release, because no certificate pin was recorded when it was built. Continuity was checked separately instead, by comparing the certificate of the published 1.1 APK (downloaded from this release) with the 1.0 APK's certificate: they match, SHA-256 `ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818`, which is why this build updates over 1.0. That pin is now recorded in `tools/release/cert-pin.txt` (merged as PR #56), so the gate runs for real from the next release on.

## Gates

| gate | result | seconds | detail |
|---|---|---|---|
| preflight | PASS | 0 | every tool this script calls is present |
| version-sync | PASS | 0 | VERSION-SYNC OK 1.1 vc79 in all 7 places |
| version-sync-js | PASS | 0 | ALL GREEN |
| release-english | PASS | 0 | ENGLISH-ONLY OK: 1 file(s), no Vietnamese characters |
| filters-bundled | PASS | 0 | filters.json version 17, 15756 css bytes |
| node-checks | PASS | 1630 | OK 377 |
| jvm-unit-tests | PASS | 977 | 27 actionable tasks: 22 executed, 5 from cache |
| apk-signature | PASS | 0 | V3.0 Signer: certificate MD5 digest: 7f3204be203acd7f3124c98835cbe854 |
| apk-version | PASS | 1 | package: name='com.ytfocus.app' versionCode='79' versionName='1.1' platformBuildVersionName='16' platformBuildVersionCode='36' compileSdkVersion='36' compileSdkVersionCodename='16' |
| apk-sha256 | PASS | 0 | sha256 72956d2f99c04ce56a2511a23415e63f2129563da00bedfbba5aeec4e80bea07 (expected 72956d2f99c04ce56a2511a23415e63f2129563da00bedfbba5aeec4e80bea07) |
| apk-cert-continuity | SKIP | 0 | no certificate pin recorded yet |

## Full change list

Generated from the commit log between `v1.0` and `6c0de33`. Nothing in this list is a verification claim.

- New: a whitelist hide names itself in ytfRemovedCause (`b6a48dd`)
- Fix: FilterConfig imports JSONArray again for the whitelist list (`0d9e159`)
- Fix: the JSON Blocker counts the whitelist as an active rule (`cd70766`)
- Fix: needsJsonFilter counts the whitelist, so the JSON layer runs when it is the only rule (`ef82073`)
- Fix: the whitelist runs with no keywords set, and a real-feed count proves the two hides stay apart (`d44818e`)
- Fix: the RST window is the flow's own window, not the 64 KiB constant (`f57b495`)
- Fix: the receive window reopens against the window the flow really advertises (`32940a1`)
- Fix: no new config name for the keyword count (`e338b9a`)
- Fix: the Shorts pre-hide reads the keyword count without the raw list (`18f3b38`)
- Fix: green the two node checks that PR #24 was red on (`c67b259`)
- Performance: a kwp marker, not an extra array element, says the lists are canonical (`19bfb47`)
- Performance: the parsed list keeps the JSONArray shape, marked by its first element (`d005545`)
- Performance: the page takes canonical lines, so the config keeps its size (`e8c3192`)
- Performance: the lists travel parsed in the same field, not as a second copy (`7928bdf`)
- Performance: the app sends the keyword list already parsed (`a39edb5`)
- Performance: drop the raw keyword lines after they are packed (`37916bc`)
- Performance: bucket index for the keyword scan instead of a trie (`fbd5c37`)
- Performance: pack the keyword list instead of one object per line (`4e1b54e`)
- Performance: measurement harness, budgets and CI gate (no change to the app) (`e5a50b6`)
- Tests: the window backpressure case is decided by protocol state, not by the clock (`ba159a8`)
- Tests: every count pin that a thirtieth toggle and a third text box move (`bfc5426`)
- Tests: the needsJsonFilter pin turns every other reason off first (`6184eac`)
- Tests: the store-vector fixture and count know whitelistOn, and the page's whitelist name (`428b5dc`)
- Tests: whitelist matcher (name rule, decision, empty list, off, hide rules, separate count) (`89dd851`)
- Tests: the synthetic client retransmits from snd.una like a real stack (`423c64e`)
- Tests: warm the JIT before timing the 1M-character keyword (`e8b840b`)
- Tests: a keyword line that normalises to nothing is dropped by the packer, not corrupted (`90e3a13`)
- Tests: settings-store-vectors knows the parsed list names the page reads (`c00b4db`)
- Tests: the topicActive source pin follows the packed list (`47e795b`)
- Tests: retransmit the SYN like a real stack, and record the pool limit it exposes (`821f1b3`)
- Docs: README section for the channel whitelist (rule, suffixes, unknown channel) (`33d683b`)
- Docs: the periodic wake-ups, and the battery model after the two fixes (`f0c0c61`)
- Docs: the flow window is upWindow(), and what the two 65535 bugs did (`d543049`)
- Docs: the four bugs this change hit, each with its symptom and how to avoid it (`7cedb36`)
- Docs: the three-column memory table, the target that was missed, the two bucket-index bugs, and the one-core gate note (`c0a8d25`)
- Docs: the automaton is the memory cost, not the rule list (corrected), and what packing measured (`3236621`)
- Docs: what a keyword list costs in memory on the launch tree, and the packed list that would fix it (`20416b7`)
- Docs: the two TcpBridgeCoreTest cases that need Gradle, not a direct JUnit run (`01b42c3`)
- Docs: drop the script that built the removed demo image (`e033efd`)
- Docs: new README hero image (`4ea6a38`)
- Docs: English prose in the tested log (`64dada8`)
- Docs: English evidence log and strings audit (`0674393`)
- Build: run both suites in shards, with a coverage job that proves nothing dropped (`08fa78d`)
- Build: perf gate workflow (`d9bdebc`)
- Build: ride out Maven outages — three attempts with a pause, and cache the Robolectric jars (`e599138`)
- Build: retry the unit test task once when Maven drops the Robolectric jar (`e7a6b76`)
- Chore: drop the JSONArray import FilterConfig no longer uses (`41aa2b4`)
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
