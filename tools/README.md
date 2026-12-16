# tools

Index of the scripts and data in tools/. One line per file. Generated from the file headers and a grep of who uses each data file; the first comment of a file is its description, so a description is only as good as that comment.

Columns: **Needs** = what a run requires (inferred from the file text: jsdom, adb, gradle). **Runner** = whether run-node-tests.sh, run-parity.sh, run-full-tests.sh or run-rc.sh names the file. It does not say a run happened or passed. Files marked "rig only" need the Android rig and are not run on a build machine. Nothing here was run to write this index. Gradle, cargo and kotlin runs are paused, so nothing in this table that needs gradle has been run.

tools/doc_consistency.py checks that every file in tools/ appears below, either by its path or under a listed directory.

## Scripts

| File | Does | Needs | Runner |
|---|---|---|---|
| `tools/CaFileFlow.java` | Replica of the FILE flow of Certs.kt loadOrGenerateCaReport/generateCa (real java.io.File operations; the CA content is irrelevant here). | JDK | no runner lists it |
| `tools/CrashLoopSim.java` | Replica of the Watchdog down counter and WatchdogBackoff.delayMs (same formulas as Watchdog.kt) for a service that starts fine and crashes within the first minute, every time. | JDK | no runner lists it |
| `tools/MitmSelfCheck.java` | Replica with the REAL BouncyCastle + JDK PKIX of Certs.kt (no name-constraint section: the JDK validator ignores a trust anchor's constraints unless TrustAnchor is given them): generateCa/forgeLeaf (s | JDK, gradle | no runner lists it |
| `tools/a11y-measure.js` | a11y-real-measure: prints the real WCAG numbers read from res/values*/colors.xml and the sizes read from the Compose source. No device. Run: node tools/a11y-measure.js | node | no runner lists it |
| `tools/ad-avatar-hydrated-test.js` | REAL hydrated watch DOM (rig 2026-12-07, signed out, player unavailable): tests/dom-regression/fixtures/watch-playlist-hydrated.html.gz. | node + jsdom | no runner lists it |
| `tools/add-test-timeout.py` | adds the per-test deadline rule to every JVM test class that lacks it (--check changes nothing) | python3 | no runner lists it |
| `tools/anyof-perf-test.js` | anyOf timing at 20 000 corpus-word keywords. Node (V8) on the build box, NOT a phone. Budgets: dom-perf-test.js (500 cards x 20 000 keywords, first pass incl. index build < 60 ms) | node | no runner lists it |
| `tools/aria-text-test.js` | jsdom: keyword matching must read the visible title text, not aria-label (real desktop aria = "<title> <duration>"). | node + jsdom | no runner lists it |
| `tools/attn-live-key-test.js` | attn-live-key: each Attention row (Home card and Status page) is keyed by its Attn item, so when a row appears or goes away the rows that only shift position keep their identity and their polite live  | node, gradle | no runner lists it |
| `tools/attr-observer-test.js` | Attribute observer (aria-label/title) on the page script. Real rig count (VPN agent, search "lofi"): 240 mutations, 151 attributes, only 1 of them aria-label/title. | node + jsdom | no runner lists it |
| `tools/blocker-fuzz-test.js` | Differential fuzz, JS side: runs the real cardBlocked from injection.js on tests/fixtures/blocker-fuzz.json. | node | no runner lists it |
| `tools/calib.js` | Machine speed for the jsdom timing tests, measured in the same run. A fixed jsdom workload (500 nodes: build, 40 x querySelectorAll + classList toggles + textContent reads), best of 7. | node + jsdom | no runner lists it |
| `tools/canary-fixture-test.js` | CONT_ALL against the real m.youtube.com fixtures: on every page with watch links the container selectors must match something | node + jsdom | no runner lists it |
| `tools/canary-test.js` | Canary: feed with watch links but no container match, 5 sweeps in a row (>=2 s apart) -> one beacon to /__ytf_canary. A page whose cards match, or with too few links, sends none. | node + jsdom | no runner lists it |
| `tools/selector-health-test.js` | Selector health: a real page reports nothing; a renamed card tag is reported at 0 and recovered by shape; a page whose cards cannot be told from a list is reported with a sample and hides nothing; the markup coming back withdraws the report. | node + jsdom | no runner lists it |
| `tools/selector-recovery-test.js` | Recovery measured: table A (each fallback against the group it replaces, on the committed captures) and table B (five renames of the real search capture: recovered or reported dead, correct hides, wrong hides). | node + jsdom | no runner lists it |
| `tools/selector-health-corpus-test.js` | The three corpus pages that look like selector drift and are not: a watch page whose related shelf has no text yet (not hydrated) and two search pages with only playlist cards. Neither may be reported as drift. | node + jsdom | no runner lists it |
| `tools/capture-sanitize.js` | Pure sanitizer for a signed-in ytInitialData capture (used by tools/capture-signedin.mjs). No I/O. | node | no runner lists it |
| `tools/capture-signedin-test.js` | capture-sanitize: identity/session fields are gone, shape stays; the capture script never reads cookies. Pure node. | node | no runner lists it |
| `tools/capture-signedin.mjs` | Capture a SIGNED-IN ytInitialData (Home, Subscriptions, Shorts) from a Chromium-based browser over DevTools, strip identity, save as fixtures. | node | no runner lists it |
| `tools/channel-card-show-test.js` | Search results can contain a channel card (ytm-compact-channel-renderer, real markup from channel.html.gz). | node + jsdom | no runner lists it |
| `tools/channel-match-vectors-test.js` | JS side of tests/fixtures/channel-match-vectors.json. Kotlin: ChannelMatchVectorsTest reads the same file. Run: node tools/channel-match-vectors-test.js | node | no runner lists it |
| `tools/channel-test.js` | jsdom test of injection.js on a small hand-built channel page | node + jsdom | no runner lists it |
| `tools/channel-videos-allflags-test.js` | REAL fixture tests/dom-regression/fixtures/channel-videos.html.gz: m.youtube.com/@BlenderOfficial/videos, signed out, 60 video cards, | node + jsdom | no runner lists it |
| `tools/chardata-test.js` | Show-only: YT recycles a card and rewrites its title text node in place (characterData). Must re-evaluate. | node + jsdom | no runner lists it |
| `tools/check-gates-test.py` | Test for the vacuous-green guards of the static gates: run each check on an EMPTY app tree and expect a failure, not "ok". Prints "ran N cases". | python3, gradle | listed in run-parity.sh |
| `tools/check-gradle-test-config.py` | text check that app/build.gradle.kts and gradle.properties keep the test settings (heap, fork, reports); nothing compiled | python3, gradle | listed in run-parity.sh |
| `tools/check-node-asserts.py` | text scan: every node test file named by the run-parity globs can fail and states what it checks; nothing run | python3 | listed in run-parity.sh |
| `tools/check-r8-reflection.py` | scans app/src/main for patterns R8 breaks (finding app code by name); fails on any hit not in its allow list | python3 | listed in run-parity.sh |
| `tools/check-robolectric-offline.py` | checks every Robolectric SDK the tests ask for is in the local Maven repo (no network); not in run-parity | python3, gradle | no runner lists it |
| `tools/check-src-pins-test.py` | Test for tools/check-src-pins.py: builds a throw-away repo and runs the script on it. Prints "ran N cases" and FAIL lines (tools/run-parity.sh rules). | python3 | listed in run-parity.sh |
| `tools/check-src-pins.py` | Source-pin check. Tests that pin main source text (contains/indexOf/startsWith/between/after literals, Regex(...) patterns, marker lists) | python3 | listed in run-parity.sh |
| `tools/check-test-skips.py` | static check of app/src/test for new silent skips (assume, Ignore, Disabled) and wall-clock bounds | python3 | listed in run-parity.sh |
| `tools/skips-documented-test.py` | every skip site (Kotlin assume/Ignore, script SKIP / ENV-SKIP lines) is listed in docs/GATE-SKIPS.md with a class and a reason; a stale whitelist entry fails | python3 | listed in run-parity.sh |
| `tools/chgrid-test.js` | Channel grid cards (ytm-rich-item-renderer) without h3/known title class: title comes from the video link. | node + jsdom | no runner lists it |
| `tools/comments-panel-test.js` | Real mobile watch ytInitialData (tools/fixtures/watch-initialdata-renderers.json) carries the comments engagement panel | node + jsdom | no runner lists it |
| `tools/comments-sweep-test.js` | comments-sweep: pins hideComments on the 12 committed watch captures (33 comment elements, all hidden, control shows them again). | node + jsdom | no runner lists it |
| `tools/comments-sweep.js` | hideComments over the committed watch captures: independent detector counts the comment section per page, what the rules hide and what stays visible, plus the toggle-off control. | node + jsdom | no runner lists it |
| `tools/config-roundtrip-test.js` | config-roundtrip: every Config toggle has ONE name along the whole path Config -> TOGGLE_FIELDS -> valueOf/with -> toJson -> injection.js CFG, and every toggle has a reader. | node | no runner lists it |
| `tools/containers-sweep-test.js` | RED: every selector behind hideMixes/hidePlaylist/hideMerch must have its committed-fixture verdict in docs/SELECTOR-AUDIT.md. | node | no runner lists it |
| `tools/containers-sweep.js` | Sweep of the CSS selectors behind hideMixes, hidePlaylist, hideMerch against COMMITTED fixtures only. | node + jsdom | no runner lists it |
| `tools/contrast-scan-test.js` | contrast-scan: every colour pair the app draws meets its WCAG minimum in the light and the night theme (tools/contrast-scan.py --check; text 4.5:1, non-text parts 3:1). | node | no runner lists it |
| `tools/contrast-scan.py` | WCAG contrast of every colour pair in app/src/main/res colors.xml (--check exits 1 under the minimum) | python3 | no runner lists it |
| `tools/corpus/corpus.js` | [title, [labels], lang]  labels = presets a human would say the video belongs to (semantic, not keyword-derived) | node | no runner lists it |
| `tools/corpus/gen-kotlin.js` | Generates app/src/test/java/.../PresetCorpusLargeTest.kt from corpus.js using the real Presets + Kotlin matcher. | node | no runner lists it |
| `tools/corpus/heldout.js` | held-out keyword titles (en, vi) grouped by topic, data for run-heldout.js | node | no runner lists it |
| `tools/corpus/real.js` | real video titles captured on the rig, labelled by topic; data for real-titles-test.js | node | no runner lists it |
| `tools/corpus/run-heldout.js` | runs norm and anyKw cut out of injection.js over the held-out titles | node | no runner lists it |
| `tools/corpus/run.js` | runs norm and anyKw cut out of injection.js over the main corpus | node | no runner lists it |
| `tools/critic15-ui-test.js` | critic15-ui: (7) Status never renders an empty page when the cert scan stays unknown; | node, gradle | no runner lists it |
| `tools/css-sync-test.js` | filters.json (bundled) css must equal injection.css byte for byte; the bundled copy is parsed, not signature-checked. | node | no runner lists it |
| `tools/csscheck.js` | page-side script: adds a CSS text to the page and checks how each selector matches | node | no runner lists it |
| `tools/dark-mode-switch-test.js` | a11y-dark-mode-switch: the system flips light/night while the app is open. The activity handles no config change itself, so it is recreated (same path as rotation): everything the user typed or chose  | node | no runner lists it |
| `tools/data-evidence-test.js` | Real ytInitialData (fixture) vs filters.json: every container-type renderer found in real data must map to a container selector, | node | no runner lists it |
| `tools/dead-code-test.js` | dead-code: alwaysOnNote() and the strings nobody uses are gone; README quotes the text the app really shows; every string is referenced from main (or is on the known-unused list). | node | no runner lists it |
| `tools/dead-kotlin-test.js` | dead-kotlin: private members of main that nothing calls (grep over main, tests, res, tools) stay deleted. | node | no runner lists it |
| `tools/default-matrix-test.js` | (helpers copied from toggle-effect-test.js) Effect pins for the toggles: config -> <html> class (injection.js) -> display:none (injection.css), and the JS-only toggles. | node + jsdom | no runner lists it |
| `tools/doc_consistency.py` | cross-checks numbers and rules in docs and READMEs against constants in app/src/main; read-only, exit 1 on a mismatch | python3, Android rig (adb or CDP) | rig only, not run here | 
| `tools/dom-census.js` | dom-census.js: list candidate selectors for toggles whose selectors are not measured yet. | node + jsdom | no runner lists it |
| `tools/dom-fuzz-seeded.js` | Seeded random fuzz of injection.js on the real channel-videos DOM (60 cards). Between sweeps a seeded PRNG removes, clones, moves nodes, rewrites attributes | node + jsdom | no runner lists it |
| `tools/dom-fuzz-test.js` | Malformed-DOM fuzz of injection.js (jsdom). For every case: no exception (eval, window 'error' events), sweep+flush stay under 50 ms per 500 nodes, | node + jsdom | no runner lists it |
| `tools/dom-perf-test.js` | Node timing test of injection.js keyword matching at 20 000 keywords (ratios, not phone numbers) | node | listed in run-parity.sh, run-rc.sh |
| `tools/dry-run-release-test.js` | Offline check of tools/filters/dry-run-release.sh: bash -n always; the run itself when a ytfocus-filters clone is found (else SKIP, still exit 0). | node | listed in run-rc.sh |
| `tools/endscreen-flags-test.js` | hideEndscreen/hideEndcards pref -> html class (injection.js) -> display:none (injection.css); defaults in FilterConfig.kt are true. Synthetic DOM, not live YouTube. | node + jsdom | no runner lists it |
| `tools/endscreen-sweep-test.js` | endscreen-sweep: pins hideEndscreen/hideEndcards on every committed capture (82 + 14 elements, all matched and hidden, control sees them again). | node + jsdom | no runner lists it |
| `tools/endscreen-sweep.js` | hideEndscreen and hideEndcards over the committed captures: independent detector for the real end-of-video elements, what the rule matches, what stays visible, plus the toggle-off control. | node + jsdom | no runner lists it |
| `tools/eq-matrix-test.js` | "=" (word-boundary) operator matrix on the real injection.js matcher. Boundary = any char that is not a Unicode letter or digit, after norm (accents stripped, lowercase). | node | no runner lists it |
| `tools/fi-injection-test.js` | Failure-injection for assets/injection.js under jsdom: hostile config, hostile selector lists, hostile DOM. | node + jsdom | no runner lists it |
| `tools/fill-cap-test.js` | Fill budget: at most 20 synthetic scroll nudges (= continuation requests) per page while every continuation adds only hidden cards. | node + jsdom | no runner lists it |
| `tools/fill-latency-test.js` | Time to the first visible card for a hide-heavy feed. Model from the rig trace (ml4.log, 1.34, 20 programming/games queries): | node + jsdom | no runner lists it |
| `tools/fill-refill-test.js` | Refill: after the 20-nudge budget is spent, a real user gesture (wheel/touch/key) refills it. | node + jsdom | no runner lists it |
| `tools/fill-test.js` | Continuation starvation: after hiding cards the feed is too short, YouTube never loads more. | node + jsdom | no runner lists it |
| `tools/filterconfig-writers-test.js` | filterconfig-writers: FilterConfig.current has ONE writer that may loosen nothing: the service (a one-shot lenient read at start, then the STRICT follower that keeps the last good Config on a read err | node | no runner lists it |
| `tools/filters/build-css.js` | Writes app/src/main/assets/injection.css from filters/filters.json (the css field is the source of truth). | node | no runner lists it |
| `tools/filters/dry-run-release.sh` | Dry run of RELEASING.md section 2 (steps 1-4) in a temp dir, with a THROWAWAY key. Never uses the real key, never pushes, no network. | bash | no runner lists it |
| `tools/filters/extract.js` | One-time/maintenance: builds filters/filters.json from the current css + selector lists + Presets.kt. | node | no runner lists it |
| `tools/filters/precheck.py` | pre-sign check of filters.json that mirrors what FilterList.parse and FilterVerifier accept (stdlib only) | python3 | no runner lists it |
| `tools/filters/precheck_test.py` | unittest for precheck.py (good and bad filter lists) | python3 | no runner lists it |
| `tools/fixture-oracle-test.js` | jsdom test on real captured pages: a keyword filter hides exactly the cards whose normalized title or channel contains the word | node + jsdom | no runner lists it |
| `tools/fundraiser-sweep-test.js` | fundraiser-sweep: pins hideFundraiser on every committed capture (7 shelves, all matched and hidden, control sees them again). | node + jsdom | no runner lists it |
| `tools/fundraiser-sweep.js` | hideFundraiser over the committed captures: independent detector for the fundraiser shelf, what the rule matches, what stays visible, plus the toggle-off control. | node + jsdom | no runner lists it |
| `tools/font-scale-measure.js` | font-scale-measure: reads the Compose source for text that can be cut or overlap when the system font is 1.3x / 1.5x / 2.0x or the display size is large. No device. Run: node tools/font-scale-measure. | node | no runner lists it |
| `tools/fuzz/KeywordInputFuzz.java` | Seeded fuzz of KeywordText (replica, see notes) with noisy pastes. Replica of app/src/main/java/com/ytfocus/app/inject/KeywordText.kt: | JDK | no runner lists it |
| `tools/fuzz/NormReplica.java` | Java replica of JsonFilter.norm on the JVM, for comparing with the JS norm | JDK | no runner lists it |
| `tools/fuzz/TopicsFuzz.java` | seeded fuzz of a Java replica of Topics.parse, toJson, mergeText and compile (org.json differs from Android) | JDK | no runner lists it |
| `tools/fuzz/WatchPathReplica.java` | Replica of proxy/ProxyServer.kt parseAuthority (+ parseAuthorityRaw, validAuthorityHost) and inject/FilterConfig.kt isTarget, run on cases made by watch-path-fuzz.py. | JDK | no runner lists it |
| `tools/fuzz/anyof-fuzz.js` | Seeded: injection.js anyOf (Aho-Corasick index) vs list.some(kwMatches) on the same corpus. node tools/fuzz/anyof-fuzz.js <repo> [seed] [trials] [lines.json] | node | no runner lists it |
| `tools/fuzz/chromium-dom.sh` | copies gen.py and ref.py to /tmp/fzdom for a DOM fuzz run in Chromium; fixed paths on an old host | bash | no runner lists it |
| `tools/fuzz/cmp.py` | compares the fuzz cases file with the JS results using ref.match | python3 | no runner lists it |
| `tools/fuzz/gen.py` | generates seeded random keyword and title cases (vi and en words) | python3 | no runner lists it |
| `tools/fuzz/ime-vi-compare.js` | Kotlin / JS parity for the Vietnamese keyword fuzz: replays the files ImeViFuzzTest writes (app/build/ime-vi-corpus.json, app/build/ime-vi-norm.json) | node | no runner lists it |
| `tools/fuzz/imenorm.js` | Replays app/build/ime-norm-corpus.json (written by ImeNormFuzzTest) through injection.js norm() and compares with the Kotlin result. | node | no runner lists it |
| `tools/fuzz/jsoncheck.js` | Independent check of JsonPropTest output: every filtered output must JSON.parse, matching cards gone, other cards present. | node | no runner lists it |
| `tools/fuzz/kw-input-stage2-cmp.py` | compares keyword-input stage 2 results with the ref.py normalisation | python3 | no runner lists it |
| `tools/fuzz/kw-input-stage2.js` | Stage 2: stored lines (from KeywordInputFuzz) -> injection.js parseKw/norm/kwMatches. Prints JSON {line, kw, selfMatch, nfdMatch, ms}. No oracle here; kw-input-stage2-cmp.py does. | node | no runner lists it |
| `tools/fuzz/kwfuzz.js` | Fuzz of the injection.js keyword engine (norm / parseKw / kwMatches / wordRe) with hostile, huge and Unicode input. | node | no runner lists it |
| `tools/fuzz/make-fixture.py` | usage: python3 gen.py 7 && python3 make-fixture.py  (writes kw-fuzz.tsv.gz; copy to app/src/test/resources/) | python3 | no runner lists it |
| `tools/fuzz/mutants.sh` | mutation run on a copy of JsonFilter.kt in the fixed path /work/ytf-fuzz/repo; needs that checkout | bash | no runner lists it |
| `tools/fuzz/norm-unicode-fuzz.js` | Seeded: injection.js norm() (JS, node/V8) vs NormReplica.java (Java replica of Kotlin JsonFilter.norm, JVM). Unicode specials: Kelvin, dotted I, sharp s, ligatures, combining, RTL, ZWJ, controls. | node | no runner lists it |
| `tools/fuzz/propcompare.js` | Invariant 6: replay the corpus dumped by PropKwTest (app/build/prop-corpus.json) through injection.js; JVM and JS must agree. | node | no runner lists it |
| `tools/fuzz/ref.py` | Independent reference, written from the written spec (not from matcher code). | python3 | no runner lists it |
| `tools/fuzz/run.js` | runs norm, parseKw and kwMatches cut from injection.js over the fuzz cases | node | no runner lists it |
| `tools/fuzz/stat.py` | statistics over a fuzz cases file using ref.py | python3 | no runner lists it |
| `tools/fuzz/watch-path-fuzz.py` | oracle for the MITM host choice (CONNECT authority to isTarget): gen and cmp modes around WatchPathReplica | python3 | no runner lists it |
| `tools/gap-docs-final-test.js` | gap-docs-final: README.md list exactly the toggles and screens the app has, and the final behavior (browsers, Attention card, Reset filter list Undo, keyboard). | node, gradle | no runner lists it |
| `tools/gap-docs-final2-test.js` | gap-docs-final2: README Build section and the boot / watchdog / alert sentences match the code. Source-text test (gradle paused on rig-a). | node, gradle | no runner lists it |
| `tools/gap-docs-test.js` | gap-docs: README.md match the app and each other. Source-text test (gradle paused on rig-a). | node, gradle | no runner lists it |
| `tools/gap-privacy-test.js` | gap-privacy: no network host other than the known ones, no analytics/crash libs, backup off, logs free of keywords, README "Privacy" in EN and VI. | node, gradle | no runner lists it |
| `tools/gap-ui-test.js` | gap-ui: Blocks screen. (1) toggle labels exist in EN and VI and the Toggle wraps them (no title line cap) instead of a one-line character budget; the fit at fontScale 2.0 is measured by LinesAtLargeFo | node, gradle | no runner lists it |
| `tools/gen-blocker-fuzz.py` | writes fixed-seed cases for cardBlocked vs Blocker.blocks into tests/fixtures/blocker-fuzz.json without answers | python3 | no runner lists it |
| `tools/gen-channel-match-vectors.py` | writes the channel-match test vectors (channel list, channel name, expected) | python3 | no runner lists it |
| `tools/gen-filterlist-vectors.py` | writes the shared spec for FilterList.parse and FilterUpdater.update (mutations of the shipped filters.json) | python3 | no runner lists it |
| `tools/gen-ime-vi-vectors.py` | writes the Vietnamese diacritic keyword vectors | python3 | no runner lists it |
| `tools/gen-keyword-box-vectors.py` | writes the shared vectors for the keyword box limits (lines, 2000-line and 200-code-point caps) | python3 | no runner lists it |
| `tools/gen-kw-modes-vectors.py` | writes the keyword mode vectors (exact "=" mode and others) | python3 | no runner lists it |
| `tools/gen-settings-store-vectors.py` | writes the hand-written spec for SettingsStore and Config prefs (29 toggle keys, wrong-type values) | python3 | no runner lists it |
| `tools/gen-show-channel-vectors.py` | writes the show-channel (allow list) vectors | python3 | no runner lists it |
| `tools/gen-topic-vectors.py` | writes the topic normalisation vectors | node + jsdom, python3 | no runner lists it |
| `tools/gen-topics-store-vectors.py` | writes the hand-written spec for the Topics store (pure functions on the stored JSON) | python3 | no runner lists it |
| `tools/header-real-test.js` | header-real: what the 2 hideHeader selectors really match in the committed captures (jsdom; Kotlin not run). | node + jsdom | no runner lists it |
| `tools/header-search-test.js` | header-search: with hideHeader on, the search box and the search button of the real mobile pages must stay usable (jsdom, committed captures; Kotlin not run). | node + jsdom | no runner lists it |
| `tools/heap-probe-parse.js` | parses dumpsys meminfo and heap probe JSONL into JSON or a markdown table; written, not run on a device | node | no runner lists it |
| `tools/heap-probe-test.js` | Parser test for heap-probe-parse.js on SYNTHETIC text shaped like `dumpsys meminfo` (written from memory, not captured from a device). | node | no runner lists it |
| `tools/heap-probe.sh` | rig heap probe: measures the app while N browser tabs load through the VPN; needs one adb device; written, not run on a device | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/heap-sample.sh` | YTFocus heap sampler for the rig. WRITTEN, NOT RUN on any device. Needs: adb with ONE device, node on the host. | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/hero-card-test.js` | The /results hero card (ytm-universal-watch-card-renderer: "Lo-Fi Beats", a YouTube Mix with its own title/channel) | node + jsdom | no runner lists it |
| `tools/home-gate-test.js` | Live gate for the home CSS: injection.js (real, unmodified) on a home capture at path "/" must set data-ytf-page="home" on <html>, and the | node + jsdom | no runner lists it |
| `tools/page-surface-sweep.js` | Per page type (watch, playlist, channel, feed) and per Unhook-style toggle: the elements the toggle is meant to act on in the COMMITTED real captures, how many its own rule hides, how many YouTube hides, and what leaks; plus a keyword run per page scored against an independent title/channel oracle. | node + jsdom | no runner lists it |
| `tools/page-surface-test.js` | Pins the page-surface matrix: per capture, per toggle, in-scope / hidden / hidden-by-YouTube, zero leaks, zero elements hidden only by a different toggle, and zero keyword misses or false hides. | node + jsdom | no runner lists it |
| `tools/pagegate-sweep.js` | hideHome and hideSubscriptions, page by page: the app's real injection.js + filters.json CSS on the real captures (home, subscriptions), each with two controls (toggle off; the same markup at a path that is not that page). Exports run() for `pagegate-sweep-test.js`. | node + jsdom |
| `tools/pagegate-sweep-test.js` | Pins the pagegate sweep: home capture 4 real elements 4/4 hidden, subscriptions capture 1/1, both controls clean. | node + jsdom |
| `tools/header-sweep.js` | hideHeader over every committed capture through filters.json CSS: mobile logo / page title / Open App button hidden while the search input stays visible, desktop masthead hidden. Exports run(). | node + jsdom |
| `tools/header-sweep-test.js` | Pins the header sweep: 19 pages, 26 pieces, 26/26 hidden, search visible on all 19, control clean on 15 pages. | node + jsdom |
| `tools/explore-sweep.js` | hideExplore on the real Trending capture (trending-desktop.html.gz): the browse rule hides the page, and the guide rules are shown to have no entry to match signed out. Exports run(). | node + jsdom |
| `tools/explore-sweep-test.js` | Pins the explore sweep: trending browse 1/1 hidden, control clean, no guide entry titled Explore or Trending, the Explore children present instead. | node + jsdom |
| `tools/merch-sweep.js` | hideMerch on the real tickets-shelf capture (watch-tickets-desktop.html.gz): the filled ticket shelf is hidden, the player and metadata are not. Exports run(). | node + jsdom |
| `tools/merch-sweep-test.js` | Pins the merch sweep: ticket shelf 1/1 hidden, player and metadata visible, control clean, and the capture has no merch shelf so nothing is claimed about it. | node + jsdom |

| `tools/home-state-matrix-test.js` | home-state-matrix: one start-error line on Home and Status. Holes found by reading Home/Status on the state matrix (see Kotlin StateMatrixTest): | node, gradle | no runner lists it |
| `tools/home-status-honest-test.js` | home-status-honest: while the filter runs and a Wi-Fi proxy was detected (YouTube not filtered), the status line is the existing "On, nothing filtered yet" (ON_IDLE), not "Filter is on". Source-text t | node, gradle | no runner lists it |
| `tools/ime-vi-vectors-test.js` | JS side of tests/fixtures/ime-vi-vectors.json ("match" section). Kotlin: ImeViVectorsTest reads the same file. Run: node tools/ime-vi-vectors-test.js | node | no runner lists it |
| `tools/icon/make-icon.py` | YTFocus launcher icon: one geometry definition -> Android vector drawables + PNG densities. | python3 | no runner lists it |
| `tools/inapt-header-test.js` | hideInaptShelves reads the shelf header only: a card of a renderer INAPT_ITEM does not list (yt-lockup-view-model, ytd-radio-renderer, | node + jsdom | no runner lists it |
| `tools/inapt-shelves-real-test.js` | inapt-shelves-real: hideInaptShelves on the REAL mobile search captures, by running the shipped injection.js in jsdom (Kotlin not run). | node + jsdom | no runner lists it |
| `tools/inapt-sweep-test.js` | inapt-sweep: pins the hideInapt numbers over the committed captures (37 pages, 15 elements in scope, 11 ad containers hidden, 4 feed nudges left on purpose, 0 collateral, 0 with the toggle off). | node + jsdom | no runner lists it |
| `tools/inapt-sweep.js` | hideInapt scope over the committed captures: ad containers, Ad/Sponsored labels, ad click links, junk in feed and sidebar; per page what exists, what the shipped rules hide, what leaks, and whether anything outside the scope is matched. | node + jsdom | no runner lists it |
| `tools/index-add.py` | lists files in tools/ that this README does not index yet and prints a suggested row for each (description from the first comment); changes nothing, exit 1 when something is missing | python3 | no runner lists it |
| `tools/inject-perf-test.js` | Per-capture cost of the page script in jsdom (numbers rank and compare; Chrome is faster). For each capture in tests/dom-regression/fixtures, REPS fresh loads | node + jsdom | no runner lists it |
| `tools/injection-i18n-test.js` | Every in-page user-visible string in injection.js is an EN/VI pair, and the pair table below is complete. | node | no runner lists it |
| `tools/jsmatch.js` | runs the keyword matcher cut from the injection.js path given as argument | node | no runner lists it |
| `tools/keyword-box-vectors-test.js` | JS side of tests/fixtures/keyword-box-vectors.json. The keyword box and its limits are Kotlin (KeywordText); JS checks what it can: | node | no runner lists it |
| `tools/keyword-layers-diff-test.js` | DOM layer vs the Kotlin JSON layer for keyword syntax (=word, ^prefix, !exclude, !=exclude). | node + jsdom | no runner lists it |
| `tools/keyword-limit-parity-test.js` | source check: the keywords page, the topic keywords box and the topic channels box show the kw_truncated note (with MAX_LINES and MAX_LINE_CHARS) before the cut, clamp and overLimit use the same limits, both languages keep both placeholders; Compose not compiled or run | node | listed in run-parity.sh (glob tools/*-test.js) |
| `tools/kw-boundary-test.js` | jsdom: keyword boundaries with emoji, ZWJ, variation selectors, punctuation. Cases are (kw, title, expectHidden). | node + jsdom | no runner lists it |
| `tools/kw-modes-vectors-test.js` | JS side of tests/fixtures/kw-modes-vectors.json. Kotlin: KwModesVectorsTest reads the same file. A keyword is plain text: nothing a user types may throw or act as a pattern. | node | no runner lists it |
| `tools/kw-script-test.js` | jsdom: accent folding is limited to Latin/Greek/Cyrillic (parity with JsonFilter.norm). Cases are (kw, title, expectHidden). | node + jsdom | no runner lists it |
| `tools/kwadv-test.js` | test of advanced keyword syntax (norm, parseKw) cut from injection.js | node | no runner lists it |
| `tools/lap11d-test.js` | lap11d: Watchdog.isArmed is read only in the ON_RESUME observers (never in composition); the stopped alert is cleared right after isRunning = true; StatusSkippedTest matches homeLineNotice. | node | no runner lists it |
| `tools/live-regions-test.js` | a11y-live-regions: (1) the Status page start-error line is a polite live region like the same line on Home; (2) rows whose text is a counter or a clock ("N more", "N min ago") are not live regions on  | node | no runner lists it |
| `tools/lockdown-note-test.js` | lockdown-one: the lockdown message is shown once (Attention row LOCKDOWN_OFF). No inline note under the Always-on row, no always_on_lockdown_* strings, no AlwaysOn.warnsLockdown. | node | no runner lists it |
| `tools/matcher-stress.js` | Matcher stress: 500 keywords x 10k titles, per-title hide/show decision time (norm + all keywords), real injection.js code. | node | no runner lists it |
| `tools/memo-bound-test.js` | anyOf memo memory bound. The memo keeps its KEY strings alive: 4096 entries x long text = GBs. Budget: total key chars <= 1 Mi per list. | node | no runner lists it |
| `tools/mo-attr-bench.js` | Cost and effect of observing attribute changes (aria-label, title) in the page script, on the real channel-videos DOM cloned to 500 cards. | node + jsdom | no runner lists it |
| `tools/mo-budget.js` | MutationObserver budget: a feed that scrolls for SECS seconds (default 60). Every 100 ms: 2 cards appended and one title text rewritten | node + jsdom | no runner lists it |
| `tools/mobile-evidence-test.js` | RED: SELECTOR-AUDIT must carry the per-toggle mobile-evidence table and the capture list. | node | no runner lists it |
| `tools/mobile-evidence.js` | Per-toggle mobile evidence from COMMITTED fixtures only. mobile = fixture name without "desktop". | node + jsdom | no runner lists it |
| `tools/norm-fold-test.js` | JS side of NormCaseFoldTest: injection.js norm folds sharp s -> "ss" and final sigma -> sigma. Run: node tools/norm-fold-test.js | node | no runner lists it |
| `tools/norm-more-test.js` | JS side of NormMoreFoldTest (Kotlin norm == injection.js norm). Run: node tools/norm-more-test.js | node | no runner lists it |
| `tools/novpnui-test.js` | VPN started without MainActivity: selectors may be "{}" or have an empty group. injection.js must never die before the keyword scan. | node + jsdom | no runner lists it |
| `tools/orientation-test.js` | a11y-orientation: landscape on a 320 dp-high screen. (1) no orientation lock and no configChanges (rotation recreates the activity, so user-visible state must survive it); (2) every page is one vertic | node | no runner lists it |
| `tools/own-watch-related-test.js` | jsdom test: chanKw trims before stripping the leading = or ^, and related cards on a watch page of the own list are not hidden by Show-only | node + jsdom | no runner lists it |
| `tools/page-gates-test.js` | Live gate, all captured page types: real injection.js on each committed capture in tests/dom-regression/fixtures at its URL, every hide flag on. | node + jsdom | no runner lists it |
| `tools/parity-real-cards.js` | Generates tests/fixtures/real-card-parity.json: the DOM layer (injection.js in jsdom) decides hidden/kept for each of the 89 REAL /results cards | node + jsdom | no runner lists it |
| `tools/perf-scan-test.js` | injection scan cost: appending to a long feed must not rescan the cards already there (O(N^2) on infinite scroll) | node + jsdom | no runner lists it |
| `tools/preset-combo-test.js` | test of preset combinations from filters/filters.json with injection.js matching | node | no runner lists it |
| `tools/preset-excl-test.js` | Every "!" exclusion of the code/games/drama/study presets has a row: the keyword hits okTitle, and each excluded title (carrying one exclusion token) does NOT hit. | node | no runner lists it |
| `tools/preset-fp-test.js` | Preset false positives (critic #26): real injection.js matcher on the keyword lists in Presets.kt. [preset, title, expectedHidden] | node | no runner lists it |
| `tools/playlistmerch-sweep-test.js` | playlistmerch-sweep: pins hidePlaylist/hideMerch/hideMixes on the 12 committed watch captures (4 + 4 elements hidden, hideMixes still has none). | node + jsdom | no runner lists it |
| `tools/playlistmerch-sweep.js` | hidePlaylist, hideMerch and hideMixes over the committed watch captures: independent detector per toggle, what stays visible, plus the toggle-off control. | node + jsdom | no runner lists it |
| `tools/preset-matrix.js` | Preset false-positive matrix: every keyword of every preset (filters.json) against labeled corpus titles, | node | no runner lists it |
| `tools/privacy-sweep-test.js` | privacy-sweep: what leaves the app or its private storage. Pins found by reading the source (no hole was found, so these pass at once). Source-text test (gradle paused). | node, gradle | no runner lists it |
| `tools/process-death-state-test.js` | process-death-state: text typed on the Keywords page and the topic editor is also saved when the app stops (Home, recents swipe), not only on Back and after the 300 ms debounce: a word the IME still c | node, gradle | no runner lists it |
| `tools/process-death-test.js` | a11y-process-death: text a user types is saved twice, in the store (flushed on ON_STOP) and in the saved-instance Bundle. The Bundle is one binder transaction (about 1 MB for the whole app, text is UT | node | no runner lists it |
| `tools/radio-test.js` | jsdom test of Mix (radio) card hiding on a hand-built DOM | node + jsdom | no runner lists it |
| `tools/raf-stall-test.js` | jsdom test for a hidden tab where requestAnimationFrame never runs | node + jsdom | no runner lists it |
| `tools/raf-test.js` | jsdom test of the requestAnimationFrame path of injection.js | node + jsdom | no runner lists it |
| `tools/real-cards-test.js` | Real /results cards (titles+channels from ytInitialData, tools/fixtures/results-cards.json) rendered as the real mobile card DOM, | node + jsdom | no runner lists it |
| `tools/real-titles-test.js` | jsdom regression on real YouTube titles captured on the rig (2026-12-05, mweb): Show-only Programming + Study presets. | node + jsdom | no runner lists it |
| `tools/refresh-announce-test.js` | a11y-refresh-announce: after "Try again" on the Status filter-list row, a good refresh is spoken once ("Filter list was updated") with announceForAccessibility; no row, no visible text. Not spoken when the pa | node | no runner lists it |
| `tools/rich-item-test.js` | Real mobile channel /videos card (captured on the rig 2026-12-05): ytm-rich-item-renderer > ytm-compact-video-renderer, h4.YtmCompactMediaItemHeadline. | node + jsdom | no runner lists it |
| `tools/rig-ca-flow-parse-test.py` | test of rig-ca-flow-parse.py on synthetic logcat lines | python3 | no runner lists it |
| `tools/rig-ca-flow-parse.py` | parses adb logcat of a debuggable build after the CA flow checklist into PASS, FAIL or N/V per check | python3, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-ca-flow.sh` | Device checklist for the CA flow with a real Chrome. Needs adb, a USB-debugging device, and a DEBUGGABLE YTFocus build (release builds log no hosts: the parser then says N/V). | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-cdp.js` | usage: [CDP_PORT=9341] node rig-cdp.js explore q1 q2 ... | node, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-dump3.py` | rig-dump3.py: same harness as /work/vpnres/hydr2.py (crit.begin/Tab/finish), signed out, m.youtube.com. | python3 | no runner lists it |
| `tools/rig-exclusion.js` | rig script through rig-cdp.js (conn, nav, ev): exclusion check on a live page with injection.css and injection.js | node | no runner lists it |
| `tools/rig-extra.sh` | YTFocus extra rig checks R1..R7 (docs/RIG_EXTRA_CHECKS.md). UNRUN: written without a device; every command is a first try. | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-forge-stats.sh` | Median and p95 of the leaf-forge time ("TTFB forge <host> <ms>ms") from a DEBUGGABLE build's logcat. | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-qa/lap8.py` | rig UI probe through adb (device 127.0.0.1:5555); prints RES lines | python3, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-qa/probe_lint.py` | lints the rig probes against the app strings and DOM ids; host only, no device | python3, Android rig (adb or CDP), gradle | listed in run-parity.sh |
| `tools/rig-qa/qa136.py` | rig page probe through CDP (port 9341) using cdphelper; prints a RESULT line per page | python3, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-qa/qa136.sh` | QA 1.36: E1,E2x5,N8,E3x3,E6. ~14 min. Output /tmp/fin/qa136.txt. flock inside; run with bash. Needs tun0. | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-qa/qa_lap9.sh` | QA lap 9 on APK z15 (vc49, 1.39). Order: version gate -> lap8.py (UI) -> qa136.py (pages, fd sampling) -> logcat counts -> state_check. | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig-vpn-consent.sh` | Accept the VPN consent for YTFocus without a person. Usage: tools/rig-vpn-consent.sh [adb-serial] [mode]   mode: appops (default) or tap | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig/cdp-common.sh` | Shared CDP helper. source it: . /tmp/cdp-common.sh | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig/cdphelper.py` | minimal websocket CDP client, function cdp(); port from CDP_PORT, default 9341 | python3, Android rig (adb or CDP) | rig only, not run here |
| `tools/rig/test_youtube_hosts.py` | unittest for youtube-hosts.py | python3 | no runner lists it |
| `tools/rig/youtube-hosts.py` | builds the host table of one rig scenario from debug logcat "tcp flow" lines (modes run and parse) | python3, Android rig (adb or CDP) | rig only, not run here |
| `tools/row-uncapped-test.js` | row-uncapped: Entry and Toggle rows wrap title and note without a line cap (HexAtoms RowTitle: Label lines = Int.MAX_VALUE, so no ellipsis at font scale 2.0); one reviewed exception: the topics list caps a typed topic name at 2 lines via Entry's titleLines (full name on the topic edit page). Fails if a cap or noteLines comes back anywhere else. Source-text test (gradle paused) | node, gradle | no runner lists it |
| `tools/run-full-tests.sh` | Full YTFocus test gate: JVM unit tests + all jsdom filter tests. | node + jsdom, bash, gradle | listed in run-full-tests.sh |
| `tools/run-node-tests.sh` | Runs node tests with jsdom resolvable. Usage: tools/run-node-tests.sh tools/foo-test.js [args]   (several files: tools/run-node-tests.sh --all runs every tools/*-test.js and prints a PASS/FAIL count) | node + jsdom, bash | listed in run-node-tests.sh |
| `tools/run-parity.sh` | Runs every node test: tools/*-test.js, tests/dom-regression/*-test.mjs, app/src/test/*-test.js, tests/acceptance/*/*-test.mjs. | node + jsdom, bash, gradle | listed in run-parity.sh, run-full-tests.sh, run-rc.sh |
| `tools/run-rc.sh` | Release-candidate node gate: needs the real captured pages (RealDataPresenceTest fails without them), then every node test, then the timing probe alone. | node + jsdom, bash | listed in run-parity.sh, run-rc.sh |
| `tools/runcss.py` | old emulator helper: forwards 9222 on emulator-5554 and runs CSS on pages; execs /tmp/cdphelper.py, which is not in the repo | python3, Android rig (adb or CDP) | rig only, not run here |
| `tools/scripts-live-scenarios.sh` | RIG SCENARIOS (not yet run): filter toggle and keyword change mid-session. Run on rig-b when emulator-5554 is free. | bash, Android rig (adb or CDP) | rig only, not run here |
| `tools/sel-empty-test.js` | jsdom test: injection.js with an empty or reduced SEL on real saved pages must not throw, hang or over-hide | node + jsdom | no runner lists it |
| `tools/selector-audit.js` | generates docs/SELECTOR-AUDIT.md from the captures (needs jsdom) | node + jsdom | no runner lists it |
| `tools/selector-live-test.js` | data-ytf-page is set by injection.js at runtime, so captured HTML never has it: the match check drops that gate (ATTR-GATED rows in docs/SELECTOR-AUDIT.md). | node + jsdom | no runner lists it |
| `tools/service-first-read-test.js` | service-first-read: order and strictness of the service's first config apply (Kotlin is not run: scan of YtVpnService.kt). | node | no runner lists it |
| `tools/settings-guards-test.js` | settings-guards: source-scanning JVM tests must not pass on an empty scan. (1) No raw-string regex with doubled backslashes (matches nothing or does not compile). | node | no runner lists it |
| `tools/settings-order-test.js` | text test: Home rows, Language page rows, toggle sections and toggle names in HomeScreen.kt, SettingsScreen.kt and strings.xml match README.md letter for letter and in order; Compose not compiled | node | listed in run-parity.sh (glob tools/*-test.js) |
| `tools/settings-store-model.js` | node port of the DataStore handling in Settings.kt (corruption handler, good copy, guarded edits, topic edits refused on unreadable text) over an in-memory disk; read from the Kotlin, not run against it | node | used by settings-store-model-test.js |
| `tools/settings-store-model-test.js` | runs every settings-file situation through the model and fails if docs/SETTINGS_STORE_PATHS.md differs from the output (--write-doc rewrites its table); Kotlin not compiled or run | node | listed in run-parity.sh (glob tools/*-test.js) |
| `tools/filters-remote-model.js` | node port of FilterStore, FilterUpdater.update and the refresh gate over an in-memory file system that can crash before any file step; read from the Kotlin, not run against it | node | used by filters-remote-model-test.js |
| `tools/filters-remote-model-test.js` | runs every remote-list situation, crash point, failed write and two-writer overlap through the model and fails if docs/FILTER_REMOTE_PATHS.md differs from the output (--write-doc rewrites its tables); Kotlin not compiled or run | node | listed in run-parity.sh (glob tools/*-test.js) |
| `tools/settings-state-matrix-test.js` | settings-state-matrix: on the wizard's VPN step a refusal or failed start the user just saw wins over an older service error (no two contradictory lines). Source-text test (gradle paused). | node, gradle | no runner lists it |
| `tools/settings-store-vectors-test.js` | JS side of tests/fixtures/settings-store-vectors.json: Config.toJson puts every stored toggle into CFG; a name that injection.js reads from CFG but that is not a stored key | node | no runner lists it |
| `tools/setup-denied-clear-test.js` | setup-denied-clear: the wizard's "denied" line goes away while the filter runs and when a new attempt starts. Source-text test (gradle paused). | node, gradle | no runner lists it |
| `tools/setup-focus-test.js` | setup-focus: (1) the Setup wizard hands keyboard focus to the new step's first button when the step was changed from the keyboard (touch users get no ring); (2) Space only activates a row that saw the | node, gradle | no runner lists it |
| `tools/setup-node-modules.sh` | Makes jsdom resolvable for tests/dom-regression/*.mjs and the node tests. No network unless JSDOM_DIR is unset and jsdom is missing. | node + jsdom, bash | listed in run-node-tests.sh, run-parity.sh |
| `tools/shorts-flash-test.js` | Blocked Short must never be visible: /shorts/ pages start hidden when keywords are set, are revealed once the overlay title is allowed, and the last-Short fallback works. | node + jsdom | no runner lists it |
| `tools/shorts-overlay-test.js` | Real mobile Shorts overlay (captured on the rig 2026-12-05): title only in yt-shorts-video-title-view-model h1; document.title is "YouTube". | node + jsdom | no runner lists it |
| `tools/shorts-skip-test.js` | Blocked Short with a reel "next" button is skipped (button pressed, player hidden), not replaced by the unavailable page. | node + jsdom | no runner lists it |
| `tools/shortsredir.js` | extracts the channel-shorts regexp from injection.js and checks it | node | no runner lists it |
| `tools/show-channel-vectors-test.js` | JS side of tests/fixtures/show-channel-vectors.json (hideKeywords/hideChannels/showKeywords/showChannels). Kotlin: ShowChannelVectorsTest. Run: node tools/show-channel-vectors-test.js | node | no runner lists it |
| `tools/shorts-sweep-test.js` | shorts-sweep: pins hideShorts on every committed capture (96 Shorts surfaces on 16 pages, all hidden, control restores them). | node + jsdom | no runner lists it |
| `tools/shorts-sweep.js` | hideShorts over the committed captures: independent detector for the Shorts shelves, lockups, tab and pivot entry, what the rule hides, what stays visible, plus the toggle-off control. | node + jsdom | no runner lists it |
| `tools/start-excl-matrix-test.js` | "^" (starts-with) and exclusion ("!word", "!=word") matrices on the real injection.js matcher. | node | no runner lists it |
| `tools/static-kotlin-check-test.js` | Pins tools/static-kotlin-check.py (no gradle, no kotlinc). Source-text tool: heuristic, not a compiler. | node, gradle | listed in run-parity.sh and run-node-checks.sh (glob tools/*-test.js) |
| `tools/static-kotlin-check.py` | heuristic Kotlin checker (scope tree over every .kt file), not a compiler; no gradle or kotlinc | python3, gradle | no runner lists it |
| `tools/status-notices-test.js` | status-notices: "Pages shown without filtering", "Filtering skipped" and "Secure DNS blocked" are Attention items of tier 3 (Status page only, never on Home). | node, gradle | no runner lists it |
| `tools/status-audit-test.js` | pins what each Status number counts, where it is read, how often, and the row order (source text) | node | run-parity.sh |
| `tools/status-stale-when-stopped-test.js` | the ECH and proxy rows are built only while the filter runs, and the minutes-ago line is floored at 0 (source text; Kotlin twin StatusStaleRowsTest) | node | run-parity.sh |
| `tools/strcheck.py` | static strings.xml parity check over a res directory, no gradle | python3, gradle | no runner lists it |
| `tools/strings-audit-test.js` | strings-audit: EN and VI strings.xml agree on keys, placeholders, plural forms and escaping. Soft findings (identical text, length ratio) are printed, never failed. | node | no runner lists it |
| `tools/sweep-bench.js` | Time of one injection.js sweep (cold: N new cards; warm: same cards again) for 0/4/200 keywords and 200/2000 cards. | node + jsdom | no runner lists it |
| `tools/sweep-budget-test.js` | Budget fence for the page script (jsdom, so numbers rank and compare; Chrome is faster). | node + jsdom | no runner lists it |
| `tools/sweep-real-test.js` | Real channel-videos DOM (60 cards, @BlenderOfficial/videos, m.youtube.com 1.38): cold sweep time, and per-function time of the 120 ms batch | node + jsdom | no runner lists it |
| `tools/synthetic-gates-test.js` | SYNTHETIC fixture, not a real capture. For flags no committed capture covers, one element per css selector is generated from filters.json itself | node + jsdom | no runner lists it |
| `tools/target36-audit-test.js` | target36-behavior-audit: source-text pins for the Android 14/15/16 behavior changes that matter to this VPN app (targetSdk 36). No device, gradle paused. Run: node tools/target36-audit-test.js | node, gradle | no runner lists it |
| `tools/third-party-notices-test.js` | license-notices: the APK carries the licenses of the libraries it ships (BouncyCastle, SLF4J, AndroidX/Compose/Kotlin under Apache-2.0), next to the Hex and Inter notices. Source-text test (gradle pau | node, gradle | no runner lists it |
| `tools/toggle-effect-test.js` | Effect pins for the toggles: config -> <html> class (injection.js) -> display:none (injection.css), and the JS-only toggles. | node + jsdom | no runner lists it |
| `tools/toggle-evidence-test.js` | toggle-evidence-test: the Evidence column of docs/toggle-status.md == what tools/toggle-evidence.js counts in the committed real captures, | node + jsdom | no runner lists it |
| `tools/toggle-evidence.js` | toggle-evidence: per toggle, how many elements the rule really targets in the COMMITTED real captures. Static + jsdom (no Kotlin). | node + jsdom | no runner lists it |
| `tools/toggle-lines-test.js` | toggle-lines: a Toggle title wraps without a line cap (large system font), and the tests that pin it say so. | node | no runner lists it |
| `tools/toggle-status-test.js` | toggle-status: docs/toggle-status.md agrees with the code, row by row, and the toggle counts in both READMEs agree with Config. | node + jsdom | no runner lists it |
| `tools/toggle-wrap-measure.py` | lines each toggle title needs at a font scale and column width, measured with the app Inter font (needs Pillow with raqm) | python3 | no runner lists it |
| `tools/topic-vectors-test.js` | JS side of the shared topic vectors (tests/fixtures/topic-vectors.json). Kotlin: TopicVectorsTest reads the same file. | node + jsdom | no runner lists it |
| `tools/topics-dom-test.js` | Topic keyword matching in the real injection.js on a jsdom page: Unicode normalization, case, whole word, regex metacharacters, scale. | node + jsdom | no runner lists it |
| `tools/topics-store-vectors-test.js` | JS side of tests/fixtures/topics-store-vectors.json. JS never sees topics, only the 4 compiled lists: this feeds the expected compiled lists and cards of each scenario | node | no runner lists it |
| `tools/topics-ux-test.js` | UX round 8 (topics-ux): preset show-only labels, topic_hint, empty-topic guard, KeywordsPage lint. | node, gradle | no runner lists it |
| `tools/topics-add-at-limit-red.js` | RED by design: at 100 topics the add-topic tap and the preset plus must show and announce a note (string topics_full, polite live region); fails until the note exists; not named *-test.js so run-parity does not run it; proposed strings in docs/vi-proposals.md section O | node | no runner lists it |
| `tools/touch-targets-test.js` | a11y-touch-targets: every interactive element in app/ui is at least 48 x 48 dp. Source model, not a layout run. Scans ALL ui/*.kt (the older Kotlin scan lists 7 files), also selectable/combinedClickab | node | no runner lists it |
| `tools/ui-pins-test.js` | ui-pins: the status line, start-error lines and wizard notes must be unbounded (lines = Int.MAX_VALUE): at 200% font a finite cap ellipsizes them. Source scan that knows Label( calls (balanced parenth | node, gradle | no runner lists it |
| `tools/unhook-gap-test.js` | jsdom test of behaviours another extension offers, with an evidence level per check (REAL captured page or synthetic) | node + jsdom | no runner lists it |
| `tools/vi-kw-test.js` | jsdom: Vietnamese keyword matching. Rows: [keyword line, title, expectHidden, category]. | node + jsdom | no runner lists it |
| `tools/entry-value-slack.py` | lines used by each Settings Entry value at font scale 2.0 on 320 dp, with 0 to 10 percent width error, to show how close any value is to the 2-line ellipsis cap (needs Pillow with raqm) | python3 | no runner lists it |
| `tools/vi-largefont-measure.py` | line counts of the app strings at font scale 1.0, 1.3 and 2.0 on 360 dp and 320 dp screens (needs Pillow with raqm) | python3 | no runner lists it |
| `tools/vi-length-risk.py` | top-N Vietnamese strings by risk of not fitting at font scale 2.0, using the vi-largefont-measure.py wrap model | python3 | no runner lists it |
| `tools/watch-blocked-test.js` | Blocked direct link on real watch DOM (mobile + desktop): a title or channel keyword must replace the page with "Video unavailable"; | node + jsdom | no runner lists it |
| `tools/watch-dom-test.js` | jsdom test of the watch page DOM: blank page when title or channel matches a Hide keyword, Show-only edges | node + jsdom | no runner lists it |
| `tools/watch-mix-real-test.js` | Real mobile /watch DOM of a YouTube Mix (captured on a signed-in device 2026-12-06: ytm-playlist-panel-renderer with 25 | node + jsdom | no runner lists it |
| `tools/watch-paths-test.js` | watch served under other paths: m.youtube.com/live/ID and /v/ID return the watch page in place (HTTP 200, no redirect, | node + jsdom | no runner lists it |
| `tools/watch-player-test.js` | Desktop watch player (real captured DOM, tools/fixtures/watch-player-desktop.html.gz): | node + jsdom | no runner lists it |
| `tools/watch-rel-real-test.js` | Real mobile /watch DOM of a normal video (captured on a signed-in device 2026-12-07, no filter active: 24 related | node + jsdom | no runner lists it |
| `tools/watch-related-test.js` | watch with keyword blocking, indirect evidence: the 12 real related cards (videoWithContextRenderer titles/channels from | node + jsdom | no runner lists it |
| `tools/watch-review-test.js` | Watch-page review tests (jsdom, real captured DOM). Run: NODE_PATH=tests/dom-regression/node_modules node tools/watch-review-test.js | node + jsdom | no runner lists it |
| `tools/watch-selectors-test.js` | Watch page selector test: real captured watch DOM (mobile + desktop, live + mix, tools/fixtures/watch-*.html.gz). | node + jsdom | no runner lists it |
| `tools/watchbar-sweep-test.js` | watchbar-sweep: pins hideActionBar/hideChannelBar on the 12 committed watch captures (10 + 9 elements, all hidden, control shows them again). | node + jsdom | no runner lists it |
| `tools/watchbar-sweep.js` | hideActionBar and hideChannelBar over the committed watch captures: independent detector per toggle, what the rules hide, what stays visible, plus the toggle-off control. | node + jsdom | no runner lists it |
| `tools/watchcap/cap.js` | node cap.js PORT URL OUT [UA] ; captures rendered DOM + selector counts. own tab only. | node | no runner lists it |
| `tools/watchcap/lt.js` | node lt.js FIXTURE.html[.gz] CSSFILE [desktop/mobile]  (headless chromium CDP on 9555) | node | no runner lists it |
| `tools/watchcap/strip.js` | strips script, style and link tags from an HTML file and gzips it (node strip.js in out) | node | no runner lists it |
| `tools/watchdog-safeprefs-test.js` | watchdog-safeprefs: every counter read in Watchdog.kt goes through SafePrefs (a wrong-typed value must not throw ClassCastException in a receiver). | node | no runner lists it |
| `tools/worst-case-bench.js` | Worst cases for injection.js (jsdom). (1) 2000 keywords x 500 cards, mixed contains / =word / ^start and exclusions, cold and warm sweep; limit 50 ms (jsdom is slower than Chrome). | node + jsdom | no runner lists it |

## Data and notes

| File | Named by |
|---|---|
| `tools/capture-home.md` | capture-signedin.mjs |
| `tools/corpus/README.md` | dead-code-test.js, doc_consistency.py, gap-docs-final-test.js, gap-docs-final2-test.js |
| `tools/corpus/captured.json` | no tool names it |
| `tools/corpus/neutral.json` | preset-matrix.js |
| `tools/filters/README.md` | dead-code-test.js, doc_consistency.py, gap-docs-final-test.js, gap-docs-final2-test.js |
| `tools/fuzz/WEBVIEW.txt` | no tool names it |
| `tools/fuzz/wv.html` | no tool names it |
| `tools/node-noassert-allow.txt` | check-gates-test.py, check-node-asserts.py |
| `tools/parity/kotlin-results.json` | no tool names it |
| `tools/preset-combo-rows.json` | preset-combo-test.js |
| `tools/real-cards-known.json` | real-cards-test.js |
| `tools/rig-qa/EXPECTATIONS.md` | no tool names it |
| `tools/rig/sample-logcat.txt` | test_youtube_hosts.py |
| `tools/selector-dead-verdicts.json` | Verdict for every DEAD selector in docs/SELECTOR-AUDIT.md: (a) removed by YouTube (deleted from filters.json), (b) signed-in only, (c) page or state not captured yet, each with the reason and the capture that would let us measure it again. Read by tools/selector-audit.js when it writes the audit. | data |
| `tools/selector-dead-verdicts-test.js` | Guards the list: every DEAD selector has a verdict, every (a) selector is gone from filters.json, every kept verdict carries a reason. | node |
| `tools/mixpage-test.js` | Guards hideMixes: injection.js must put ytf-mix-page on <html> for a list=RD URL (and not for a plain watch URL), and the CSS rule must still require both classes. Header records the real-page proof (panel flex -> none -> flex). | node + jsdom |
| `tools/selector-locks.json` | home-gate-test.js, selector-audit.js, selector-live-test.js |
| `tools/src-pins-allow.txt` | check-src-pins-test.py, check-src-pins.py |
| `tools/static-kotlin-check.allow` | static-kotlin-check-test.js, static-kotlin-check.py |

## Directories

| Directory | Contents |
|---|---|
| `tools/fixtures/` | 31 captured pages, JSON samples and tiny Kotlin trees (`tools/fixtures/static-kotlin/`) that the tools tests read; no scripts |
