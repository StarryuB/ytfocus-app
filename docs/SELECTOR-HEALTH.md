# Selector health: noticing a YouTube rename from inside the page

A selector that stops matching hides nothing. The filter keeps running, the page keeps loading, and every card goes through: a
YouTube rename is silent. This is the in-app detector for that, next to the offline tools (`tools/selector-audit.js` against the
committed captures, `tests/dom-regression/run.mjs` against live pages on the rig).

## What runs in the page

`injection.js`, once per sweep (at most every 2 s, the same gate the canary uses):

1. Counts what each selector group matched: `containers`, `title`, `channel`, `shortsLink`, `searchCards`, `comments`,
   `watchChannel`. A group is only judged on a page that can carry it (cards are only expected on `/`, `/feed/*` and `/results`;
   `comments` only where a comments host exists; `watchChannel` only on a watch page).
2. Keeps the previous count, so the report carries the change between two loads (`dp`), not only the current number.
3. A group at 0 for 3 sweeps in a row, on a page that should have it, is reported once per page load to `POST /__ytf_health`
   (at most 6 reports per page load, one per group per transition).

The report is a beacon to the proxy, which answers it itself: nothing about the user's page leaves the device, and the beacon is
accepted only from a POST whose Referer is a YouTube page we inject (same rule as the canary).

## Recovery: a structural property, not a YouTube tag

Each group has one fallback that is a structural fact rather than a tag: a title is a heading (`h3, h4, [role="heading"]`), a card is
the element that owns exactly one heading and a video link, a Shorts link is an `/shorts/` link, the comments block is the one that
says comments, the owner of a watch page is the `/@` link inside it. When a group's own selectors match nothing, the fallback is
counted; if it matches, it is adopted for the rest of that page load (every query the filter already makes through `selJoin(k)`
picks it up), and the report says `RECOVERED`.

Measured on the committed captures (`tools/selector-recovery-test.js`, table A: P = the group's own selectors, F = the fallback,
same/extra/miss = elements the two agree on, the fallback adds, the group's selectors alone found):

| group | captures | P | F | same | extra | miss | verdict |
|---|---|---|---|---|---|---|---|
| title | m-search, watch, channel-videos, channel-shorts | 122 | 122 | 122 | 0 | 0 | exact |
| searchCards | m-search, watch | 30 | 30 | 30 | 0 | 0 | exact |
| shortsLink | m-search, channel-shorts | 108 | 60 | 60 | 0 | 48 | partial (56%), never a wrong element |
| channel | m-search, watch | 112 | 202 | 75 | 127 | 37 | element-level over-match: adopted only as a second text source inside a card a container match already found |
| watchChannel | watch | 1 | 0 | 0 | 0 | 1 | nothing found on the capture: reported, not recovered |
| comments | none of the captures has comments | 0 | 0 | 0 | 0 | 0 | unmeasured; reported, never adopted |

`comments` is deliberately never adopted: its fallback can match a block that holds several comments, and hiding that would take real
comments away. A group that cannot be recovered is reported as dead and the filter keeps working without it.

No watch capture in the committed corpus contains `ytm-comment-thread-renderer`, so the comment-hiding path is proven only by the synthetic fixture and never by a real page; the code reports such a group as `UNVERIFIED`, not dead.

## The corpus pages that look like drift and are not

Three real pages from the 1118-page corpus were checked file by file, and each is now a test (`tools/selector-health-corpus-test.js`,
fixtures under `tests/dom-regression/fixtures/corpus/`):

- `watch-unhydrated.html.gz` (watch page): 4 related-video lockup cards, every one with **empty text** and no heading at all: the
  shelf was serialized before it hydrated. The container selectors match, so the page is healthy, and the app no longer reports the
  title as dead there. It is not a recovery case either: there is nothing to recover, the page has not been rendered.
- `search-playlists-only-a/b.html.gz`: search pages whose cards are all `ytm-compact-playlist-renderer`, with no video card. The
  video-card selector matching nothing is correct, so `searchCards` is only judged when the page actually has a card with a
  `/watch` link.

Two things the 1118-page corpus settled, and the code now follows:

- `comments` matched 0 on every page because comments load lazily, not because they went away: the log verdict for a comments report
  at 0 is `UNVERIFIED`, and it never raises the Home line.
- `channel` is absent on channel pages (399 of 399) and playlist pages (55 of 55) by design, so the channel group is not judged
  there and its fallback is never adopted there.

## Five renames, measured

`tools/selector-recovery-test.js` renames the real `m-search` capture five ways and counts what the app does with keyword `lofi`:

| rename | recovered | cards hidden | correct | wrong |
|---|---|---|---|---|
| 1. card tag renamed | yes | 28 | 28 | 0 |
| 2. tag and class renamed | yes | 28 | 28 | 0 |
| 3. wrapper element inside each card | yes | 28 | 28 | 0 |
| 4. title element is a `div role=heading` instead of `h3` | yes | 28 | 28 | 0 |
| 5. title is a plain `span class="…Title"` instead of a heading | **no** | 0 | 0 | 0 |
| 6. cards moved into a shadow root | **no** | 0 | 0 | 0 |

Styles 5 and 6 are the honest limits, printed as `NOT RECOVERED` rather than passed quietly:

- A lockup-style page (the title is a `span class="ytLockupMetadataViewModelTitle"`, not a heading) is not recovered. Adding a
  class-name title to the fallback was measured and rejected for now: it adds 2 elements on m-search and 6 on watch, and on the
  shadow-DOM case it reported a recovery on section headers. A real corpus page looks like this (`watch/watch-832cc642.html.gz`:
  cards present, `title` and `channel` both match 0) and needs a measured design with that page in hand.
- `querySelectorAll` cannot see into a shadow root, so the app reports the group dead, saves nothing, and hides nothing.

## What the app keeps

- A ledger of the newest report per group (in memory, 30 minutes), which is what the Home "YouTube may have changed its layout"
  line reads: any group at 0 raises it, not only the containers.
- `filesDir/selector-health/<group>-<hash>.html`: the page sample the script sent (scripts, styles, inline handlers and `data:`
  URIs stripped, 24 KiB cap), one file per page, the newest 8 kept. Its **first line is the evidence**, as an HTML comment, so the
  file explains itself:

  ```
  <!-- ytf selector health: 2026-12-15T05:10:03Z  containers   RECOVERED primary=0 recovered=31 hidden=12 page=search -->
  ```

  The verdict is `OK` (the group matched), `RECOVERED` (its fallback matched and is now in use), `DEAD` (nothing matched: the page
  went through unfiltered for that group) or `UNVERIFIED` (comments, which load lazily and no capture has rendered). `hidden=` is how
  many elements the filter has hidden at that moment, so a recovery that hides something is visible next to it.

  The same line goes to logcat under the `YTF-HEALTH` tag. Nothing else is written: no log file, no history, no keyword text, and
  the samples never leave the app.

## Tests

- `tools/selector-health-test.js` (node + jsdom, real `m-search` capture): healthy page quiet; renamed card tag detected and
  recovered; renamed tag plus a keyword hides exactly the matching cards and never a list; cards that cannot be told from a list
  are reported with a sample and hide nothing; the markup coming back withdraws the report.
- `tools/selector-recovery-test.js`: the two tables above, with the five styles asserted: recovered or reported dead, never a wrong hide.
- `app/src/test/.../SelectorHealthTest.kt`: the beacon query is parsed strictly (schema, known group, known page, clamped counts,
  the recovered and hidden counts), the evidence line reads correctly for all four verdicts, the store keeps one file per page and
  the newest 8, writes nothing but samples, and writes nothing at all without a directory.
- `selAudit()` has no test. It runs once per page, 2.5 s after load, turns the selector table into a hit bitmap and posts it to
  `/__ytf_selaudit` with `navigator.sendBeacon`; it draws nothing and hides nothing, so a test here would only assert the beacon
  payload. To test it: call it with a fake `SEL` table and a stubbed `navigator.sendBeacon`, which pins the bitmap packing and the
  `SA_MIN` floor, not whether any selector is right.
