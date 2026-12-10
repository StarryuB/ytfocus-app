# Scrub plan: real captures that hold session identifiers

Status: applied in this public import. In the 12 files below, every identifier value is replaced by `X` repeated to the same length before this tree was committed, so the public tree holds no real visitorData, rolloutToken, deviceExperimentId or DATASYNC_ID value; the fixtures that were already scrubbed keep their `SCRUBBED` placeholder untouched, because the tests pin it. The table keeps the original byte sizes and value lengths because they are what the measurement produced. Plan and measurement first written on z17 (3289ac0c100346d26631392c0b6c3ea329da6d30), 2026-12-08.

## 1. The 12 files

Real captures (not placeholders) holding `visitorData`, `rolloutToken`, `deviceExperimentId` and `DATASYNC_ID`. Found by decompressing every tracked `.gz`/`.html`/`.json` and matching the four keys. Values are NOT written here, only lengths and how many times the same value occurs in the file.

| file | gz bytes | visitorData | rolloutToken | deviceExperimentId | DATASYNC_ID |
|---|---|---|---|---|---|
| `app/src/test/resources/real-search-m.html.gz` | 130390 | 452 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/channel-shorts.html.gz` | 186638 | 444 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/channel-videos-real.html.gz` | 172079 | 478 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/channel-videos.html.gz` | 172079 | 478 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/channel.html.gz` | 189023 | 444 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/home.html.gz` | 139113 | 444 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/m-search.html.gz` | 175057 | 456 chars x6 | 42 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/search.html.gz` | 164888 | 444 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/shorts.html.gz` | 277843 | 444 chars x8 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/subscriptions.html.gz` | 134540 | 444 chars x6 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/watch-playlist-hydrated.html.gz` | 259397 | 478 chars x5 | 44 chars x1 | 56 chars x1 | 11 chars x5 |
| `tests/dom-regression/fixtures/watch.html.gz` | 176336 | 444 chars x7 | 44 chars x1 | 56 chars x1 | 11 chars x5 |

Identical files: `tests/dom-regression/fixtures/channel-videos-real.html.gz`, `tests/dom-regression/fixtures/channel-videos.html.gz` (same content, same identifiers).

Already scrubbed (value is the 8-character placeholder): `tests/dom-regression/fixtures/wire/*.html.gz` (6) and `tests/fixtures/json-corpus/*.json.gz` (11). Plain `.html` fixtures hold none of the four keys.

## 2. What depends on each file (grep of the file name, text files only)

This is a name match: it includes false hits (for example `m-search` and `subscriptions` also occur in CSS and filter text). Use section 3 for what actually changes.

- `real-search-m.html.gz`: `app/src/test/java/com/ytfocus/app/inject/DocRewriteRealTest.kt`, `app/src/test/java/com/ytfocus/app/inject/RewriteCorpusTest.kt`, `app/src/test/java/com/ytfocus/app/inject/TitleShapesTest.kt`, `app/src/test/java/com/ytfocus/app/proxy/RelayLimitsTest.kt`, `app/src/test/java/com/ytfocus/app/proxy/TtfbStreamTest.kt`, `docs/TESTED-LOG.md`
- `channel-shorts.html.gz`: `docs/SELECTOR-AUDIT.md`, `tests/dom-regression/baseline.json`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/selector-locks.json`
- `channel-videos-real.html.gz`: `tools/dom-fuzz-seeded.js`, `tools/inject-perf-test.js`, `tools/mo-attr-bench.js`, `tools/sweep-real-test.js`
- `channel-videos.html.gz`: `docs/SELECTOR-AUDIT.md`, `tools/channel-videos-allflags-test.js`, `tools/inject-perf-test.js`
- `channel.html.gz`: `app/src/test/java/com/ytfocus/app/inject/RealRendererCoverageTest.kt`, `docs/SELECTOR-AUDIT.md`, `tests/dom-regression/baseline.json`, `tests/dom-regression/wire-capture-test.mjs`, `tools/channel-card-show-test.js`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/selector-locks.json`
- `home.html.gz`: `docs/SELECTOR-AUDIT.md`, `docs/SYNTHETIC-SIGNEDIN.md`, `tests/dom-regression/baseline.json`, `tests/dom-regression/signedin-test.mjs`, `tests/dom-regression/wire-capture-test.mjs`, `tools/home-gate-test.js`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/selector-locks.json`
- `m-search.html.gz`: `app/src/test/java/com/ytfocus/app/inject/GridShelfInaptTest.kt`, `app/src/test/java/com/ytfocus/app/inject/SubsFeedShapesTest.kt`, `app/src/test/keyword-exposure-dom-test.js`, `app/src/test/topics-dom-test.js`, `docs/SYNTHETIC-SIGNEDIN.md`, `tests/dom-regression/grid-shelf-inapt-test.mjs`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/sel-empty-test.js`
- `search.html.gz`: `app/src/test/java/com/ytfocus/app/inject/EmbeddedJsonTest.kt`, `app/src/test/java/com/ytfocus/app/inject/GridShelfInaptTest.kt`, `app/src/test/java/com/ytfocus/app/inject/SearchMixHeroTest.kt`, `app/src/test/java/com/ytfocus/app/inject/SubsFeedShapesTest.kt`, `app/src/test/keyword-exposure-dom-test.js`, `app/src/test/topics-dom-test.js`, `docs/SELECTOR-AUDIT.md`, `docs/SYNTHETIC-SIGNEDIN.md`, `tests/dom-regression/baseline.json`, `tests/dom-regression/containers-audit-test.mjs`, `tests/dom-regression/grid-shelf-inapt-test.mjs`, `tests/dom-regression/wire-capture-test.mjs`, `tools/canary-fixture-test.js`, `tools/channel-card-show-test.js`, `tools/hero-card-test.js`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/sel-empty-test.js`, `tools/selector-locks.json`, `tools/unhook-gap-test.js`
- `shorts.html.gz`: `docs/SELECTOR-AUDIT.md`, `tests/dom-regression/baseline.json`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/selector-locks.json`
- `subscriptions.html.gz`: `docs/SELECTOR-AUDIT.md`, `tests/dom-regression/baseline.json`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/selector-locks.json`
- `watch-playlist-hydrated.html.gz`: `docs/TESTED-LOG.md`, `tools/ad-avatar-hydrated-test.js`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`
- `watch.html.gz`: `app/src/test/java/com/ytfocus/app/inject/EndScreenInitialDataTest.kt`, `app/src/test/java/com/ytfocus/app/inject/RealRendererCoverageTest.kt`, `docs/SELECTOR-AUDIT.md`, `docs/SELECTORS_HOWTO.md`, `docs/SYNTHETIC-SIGNEDIN.md`, `tests/dom-regression/baseline.json`, `tests/dom-regression/player-measure.mjs`, `tests/dom-regression/wire-capture-test.mjs`, `tools/canary-fixture-test.js`, `tools/inject-perf-test.js`, `tools/page-gates-test.js`, `tools/sel-empty-test.js`, `tools/selector-locks.json`, `tools/unhook-gap-test.js`

## 3. Scratch experiment

Scratch copy of z17. In each of the 12 files, every occurrence of each identifier value was replaced by `X` repeated to the same length, then re-gzipped. Uncompressed length is unchanged; gz size changes (real-search-m.html.gz 130390 -> 129871 bytes).

Run: 86 node files (every `tools/*-test.js`, `app/src/test/*-test.js`, `tests/dom-regression/*.mjs`, `tests/acceptance/*/*.mjs` whose source names a fixture, `fixtures`, `manifest.mjs` or `selector-locks`), each on the original tree and on the scrubbed tree, exit code and the ok/FAIL/PASS lines compared.

Result: **no test changed result.** 81 files exit 0 on both trees. 5 files fail identically on both trees, so the scrub does not cause them:
- `tests/dom-regression/compare-aria.mjs`: TypeError, a path argument is undefined (needs arguments).
- `tests/dom-regression/corpus.mjs`, `run.mjs`: need a Chrome DevTools endpoint (port 9223 / 9222). Not available on this host.
- `tests/dom-regression/splice-diff-test.mjs`: JavaScript heap out of memory (exit 134).
- `tests/dom-regression/wire-capture-test.mjs`: 5 problems, the 2 desktop wire captures (desk-search, desk-watch) are not in the measured table and the set count is 6, not 4.
`tools/inject-perf-test.js` passes on both; only timing numbers differ (load noise).

## 4. Not measured

- Kotlin tests that read `real-search-m.html.gz`: `DocRewriteRealTest`, `RewriteCorpusTest`, `TitleShapesTest`, `RelayLimitsTest`, `TtfbStreamTest` (also `RealContinuationTest`, `RealRendererCoverageTest`, `EndScreenInitialDataTest`, `EmbeddedJsonTest`, `SearchMixHeroTest` read the dom-regression/other fixtures by name). Gradle was paused. They read the decompressed text, whose length is unchanged. `RelayLimitsTest` also uses the gz byte size, which shrinks about 0.4%; it was not run.
- `tests/dom-regression/baseline.json`: produced by `run.mjs` from a live browser (`ts` 2026-12-05). It holds probe results (counts, selectors), no hash or size of a fixture. A scrub that keeps the DOM unchanged should not change it, but `run.mjs` could not run here, so this is NOT confirmed.
- `corpus.mjs` / `tests/dom-regression/corpus/corpus.json`: same, needs a browser.
- The scrub replaced every occurrence of each value, not only the keyed one (visitorData occurs 6 or 8 times per file, DATASYNC_ID 5 times). A match elsewhere in the page that is not an identifier would also be replaced; DATASYNC_ID is 11 characters, so check that its replacement did not hit a numeric id.

## 5. Plan

1. Write one script (tests/dom-regression/scrub-wire.mjs already does the wire files) that, for the 12 files, replaces the four values and all their other occurrences with same-length `X`, and fails if any original value is still present.
2. Rerun the 81 passing node files above and the Kotlin tests in section 4 with Gradle, and `run.mjs` with a browser, before committing.
3. Committing the scrubbed files does not remove the identifiers from git history. Removing them from history needs a rewrite and a force-push: not part of this plan and not done.
4. The 4 keys are the only ones checked. Other capture-machine data (public IP in `remoteHost` and `ip=`) is tracked in docs/FIXTURE_HISTORY.md.
