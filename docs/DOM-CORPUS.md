# DOM corpus

A corpus of real m.youtube.com / music.youtube.com pages, and the checks that run
against it: a property test, a seeded DOM fuzz, and a selector gate that turns CI red
when a selector the app ships stops matching real pages.

- `capture.mjs` - captures pages with a real Chromium (puppeteer-core) over CDP
- `pages/<type>/*.html.gz` - one committed page per file, plus `manifest.jsonl`
- `lib/corpus.js` - read the manifest and load a page as a jsdom document
- `lib/harness.js` - the rule table, the card model, the protected elements, the checks
- `property.js` - the four properties, over a sample or the whole corpus
- `fuzz.js` - seeded mutations of real pages, same checks
- `selector-gate.js` - pin what matches today (`--write`), fail when it stops (`--check`)
- `report.js` - writes `docs/DOM-CORPUS-REPORT.md` from the manifest and a run's JSON

## Why a browser is required

The server HTML of every page type is a shell. Captured with curl, the mobile home
page is 366 KB of bytes that serializes to about 9 KB of markup with no cards at all:
the feed arrives as `ytInitialData` and YouTube's own scripts build the DOM. So a
fixture that a selector can be matched against has to be captured after hydration, in
a browser. `capture.mjs` waits for the page-type card selector, then serializes the
live DOM.

## What a stored page keeps, and what it drops

Kept: every element, `id`, `class`, `aria-*`, `data-*`, `role`, `href` (path and query
only, no origin), `title`, and the first 120 characters of each text node. Those are
what a CSS selector or the keyword matcher reads.

Dropped: `<script>` bodies (including `ytInitialData`), `<style>`, `<link>`, `<meta>`,
image and media payloads, inline `style`, `srcset`, event-handler attributes, and
attribute values over 200 characters. A dropped `<script>` also means the stored pages
carry no `visitorData`, `rolloutToken`, `deviceExperimentId`, `DATASYNC_ID` or capture
machine address, which is why the scrub rule in `docs/FIXTURE_HISTORY.md` is satisfied
by construction; the capture script greps for those before writing.

Nothing is hand-written. `manifest.jsonl` keeps the URL, page type, card count, byte
sizes and a hash for every page, and every skipped capture says why (bot check, no
cards, error) so a thin page type is visible instead of hidden.

## Adding pages

```
npm i --no-save jsdom@31.0.1 puppeteer-core@23      # capture deps, never committed
node tests/dom-corpus/capture.mjs --out tests/dom-corpus/pages --state /tmp/corpus-state.json --target 200
node tests/dom-corpus/selector-gate.js --write       # re-pin the baseline
node tests/dom-corpus/report.js                      # refresh the report
```

`capture.mjs` is resumable: pages already in the state file are skipped, so an
interrupted crawl continues where it stopped. Stop it with SIGTERM (Ctrl-C), never
SIGKILL: a killed run leaves a detached node and Chrome children that saturate a small
box and make every later page take ten times longer.

The crawl grows itself: every page's `ytInitialData` and links are mined for video,
channel, playlist and Shorts ids, which are queued as the next round of pages.

## The properties

Each one is checked on real pages, not on fixtures written to pass:

| property | what it forbids |
|---|---|
| P1 scope | a toggle that belongs to another page type hiding anything here (`INERT_ON` in `lib/harness.js`) |
| P2 protect | hiding the player, search box, header, app root or bottom bar, or hiding an ancestor of one (the blank-page bug class) |
| P3 cards | a toggle that is not about cards removing a result card; `hideShorts`/`hideMixes`/`hidePlaylist` removing a card of another kind |
| P4 keywords | removing a card whose own title and channel do not contain the keyword, missing one that does, hiding anything outside a card or a section, or hiding the search box |

The keyword oracle is computed in the harness from the page text, not read from the
app's own matcher, so a matcher that is wrong in the same way twice cannot agree with
itself. `lib/harness.js` reads the toggle table out of `injection.js` and the rules out
of `injection.css`, so a new toggle or rule is covered without editing the harness.

## Selector group coverage

`group-coverage.js` answers the other question: for each named selector group in
`filters.json`, on how many real pages of each type does it match nothing, and which
groups are dead on which page type.

```
node tests/dom-corpus/group-coverage.js --table --md docs/SELECTOR-GROUP-COVERAGE.md
sh tests/dom-corpus/run-group-check.sh          # full corpus, red on a dead group
node tools/dom-corpus-groups-test.js            # CI sample
```

The matrix is pinned in `tests/dom-corpus/group-baseline.json`. A group that matched
cards on a page type and now matches none of them is red, and the message names a page
that used to match and one that does not. Groups that only ever matched a few pages of
a type (Shorts links on search, `shortsChannel` on watch) are reported as `INFO sparse`
rather than red when a sample misses them, because a sample cannot tell that apart from
drift; the full run can.

`docs/SELECTOR-GROUP-COVERAGE.md` is generated from the baseline and lists, per group,
the page types where it is solid, sparse or absent.

## The gate

`selector-gate.js --write` pins, for a deterministic sample of pages, every selector
that matched and how many elements each toggle hid. `--check` re-evaluates only those
pinned pairs, which is why it runs in seconds:

- a pinned selector that matches nothing now: red (drift, the failure this exists for)
- a toggle that hid elements on pinned pages and now hides nothing: red (lost effect)
- a selector in `filters.json` with no baseline row: red (new selector, needs `--write`
  and a review of the diff)
- a baseline row for a selector `filters.json` no longer ships: red (stale baseline)

## Limits

- Anonymous pages only: no signed-in home feed, no account menu.
- Watch pages get YouTube's bot check from a datacenter IP, so the player is a shell
  there; player-only selectors are exercised by the existing fixtures instead.
- The checks run in jsdom, not Chromium: selector matching for the selectors in use
  agrees, layout and `:has()` performance do not. jsdom evaluates `:has()` by scanning
  every descendant of every candidate, which is minutes per page on a real capture, so
  `matchSel()` in `lib/harness.js` rewrites the simple `:has(X)` / `:not(:has(X))`
  forms into a post-filter. Any other `:has()` form would be matched by jsdom itself.
- jsdom parses a real page in about 3 s on one CPU, so the CI entries sample pages
  (`YTF_CORPUS_PER_TYPE`, default 3 per type) and the full-corpus run is a separate,
  longer job.
