# Which filters.json selectors were seen on a live m.youtube.com page (2026-12-12)

Written from a live probe, not from the test fixtures. The fixtures are synthetic HTML; these numbers come from
pages YouTube actually served to a signed-out mobile Chrome.

## Method

- Chromium 155 headless through puppeteer-core, mobile UA (Android 14, Pixel 8), viewport 412x915, isMobile, hasTouch.
- Cookies `SOCS=CAI`, `CONSENT=YES+cb`, `PREF=hl=en&gl=US`. Not signed in.
- Each page: `domcontentloaded`, 5-6 s settle, then three scrolls of 1400-1600 px with 1.2-1.5 s between, then count
  every selector string in `filters.json` with `document.querySelectorAll`.
- Eight pages:
  - `home` - https://m.youtube.com/
  - `searchA` - https://m.youtube.com/results?search_query=cooking+pasta
  - `searchB` - https://m.youtube.com/results?search_query=Fireship
  - `channel` - https://m.youtube.com/@Fireship
  - `shorts` - https://m.youtube.com/shorts/4lU7fLs0_co
  - `watch` - https://m.youtube.com/watch?v=dQw4w9WgXcQ
  - `watchMix` - https://m.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk
  - `searchMix` - https://m.youtube.com/results?search_query=lofi+hip+hop+mix

## Result

`filters.json` lists 74 selector entries in 14 groups, and 69 of them are distinct strings: five appear in two groups.
Across the three passes below, 39 of the 69 matched at least one element on a real page and 30 matched nothing. The passes
are in the order they were run, because each one needed a step the one before it did not take: on the eight mobile pages
below, 23 matched.

### Seen (count per page)

| group | selector | home | searchA | searchB | channel | shorts | watch | watchMix | searchMix |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| title | `h3` | 0 | 60 | 71 | 26 | 0 | 12 | 20 | 72 |
| channel | `.ytmBadgeAndBylineRendererItemByline` | 0 | 36 | 117 | 0 | 0 | 24 | 37 | 110 |
| channel | `ytm-badge-and-byline-renderer` | 0 | 17 | 49 | 0 | 0 | 14 | 21 | 47 |
| containers | `ytm-video-with-context-renderer` | 0 | 12 | 39 | 0 | 0 | 12 | 17 | 37 |
| searchCards | `ytm-video-with-context-renderer` | 0 | 12 | 39 | 0 | 0 | 12 | 17 | 37 |
| title | `h3.media-item-headline` | 0 | 12 | 39 | 0 | 0 | 12 | 20 | 40 |
| title | `.media-item-headline` | 0 | 12 | 39 | 0 | 0 | 12 | 20 | 40 |
| containers | `ytm-shorts-lockup-view-model` | 0 | 24 | 16 | 20 | 0 | 0 | 0 | 16 |
| shortsLink | `a[href^="/shorts/"]` | 0 | 51 | 32 | 20 | 0 | 0 | 0 | 32 |
| shortsLink | `ytm-shorts-lockup-view-model` | 0 | 24 | 16 | 20 | 0 | 0 | 0 | 16 |
| shortsTags | `YTM-SHORTS-LOCKUP-VIEW-MODEL` | 0 | 24 | 16 | 20 | 0 | 0 | 0 | 16 |
| searchResults | `ytm-search ytm-section-list-renderer` | 0 | 1 | 1 | 0 | 0 | 0 | 0 | 1 |
| containers | `ytm-compact-channel-renderer` | 0 | 0 | 1 | 2 | 0 | 0 | 0 | 0 |
| containers | `ytm-compact-playlist-renderer` | 0 | 0 | 0 | 0 | 0 | 0 | 3 | 2 |
| searchResults | `ytm-single-column-browse-results-renderer` | 1 | 0 | 0 | 1 | 0 | 0 | 0 | 0 |
| title | `h4` | 0 | 0 | 1 | 11 | 0 | 0 | 0 | 0 |
| watchChannel | `yt-channel-bar-header-view-model` | 0 | 0 | 0 | 0 | 0 | 1 | 1 | 0 |
| watchChannelBar | `yt-channel-bar-header-view-model` | 0 | 0 | 0 | 0 | 0 | 1 | 1 | 0 |
| containers | `ytm-compact-video-renderer` | 0 | 0 | 0 | 9 | 0 | 0 | 0 | 0 |
| containers | `ytm-compact-radio-renderer` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 |
| shortsChannel | `ytm-reel-player-overlay-renderer a[href^="/@"]` | 0 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |
| shortsChannel | `yt-reel-channel-bar-view-model a[href^="/@"]` | 0 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |
| shortsLink | `[data-style="SHORTS"]` | 0 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |

### Not seen on any of the eight pages, by group

First pass only, kept as it was measured. The later passes move several of these into the seen column; the list of what is
still unseen after all three passes is at the end.

- **containers** (18): `ytm-rich-item-renderer`, `ytm-playlist-panel-video-renderer`, `ytm-shorts-lockup-view-model-v2`, `ytm-lockup-view-model`, `ytm-radio-renderer`, `ytm-channel-renderer`, `ytm-universal-watch-card-renderer`, `ytd-video-renderer`, `ytd-grid-video-renderer`, `ytd-rich-item-renderer`, `ytd-compact-video-renderer`, `ytd-playlist-video-renderer`, `ytd-reel-item-renderer`, `ytd-radio-renderer`, `ytd-lockup-view-model`, `yt-lockup-view-model`, `yt-endscreen-video-renderer`, `ytd-compact-playlist-renderer`
- **title** (5): `#video-title`, `.yt-lockup-metadata-view-model-wiz__title`, `.yt-lockup-metadata-view-model__title`, `.shortsLockupViewModelHostTitle`, `#title`
- **channel** (7): `.media-item-byline`, `.byline`, `.compact-media-item-byline`, `#channel-name`, `.ytd-channel-name`, `.yt-lockup-metadata-view-model-wiz__metadata`, `#byline`
- **shortsLink** (1): `ytm-shorts-lockup-view-model-v2`
- **shortsTags** (2): `YTD-REEL-ITEM-RENDERER`, `YTM-SHORTS-LOCKUP-VIEW-MODEL-V2`
- **searchResults** (1): `ytd-search #contents`
- **searchCards** (1): `ytd-video-renderer`
- **watchChannel** (5): `.slim-owner-browse`, `.slim-video-metadata-owner`, `ytm-slim-video-metadata-section-renderer a[href^="/@"]`, `ytd-watch-metadata #channel-name a`, `#owner #channel-name`
- **shortsChannel** (3): `ytm-crawler-description a[href^="/@"]`, `.reel-player-overlay-renderer a[href^="/@"]`, `ytm-reel-player-renderer a[href^="/channel/"]`
- **comments** (3): `ytm-comment-thread-renderer`, `ytd-comment-thread-renderer`, `ytd-comment-view-model`
- **autonav** (3): `.ytp-autonav-toggle-button[aria-checked="true"]`, `.ytm-autonav-toggle-button[aria-checked="true"]`, `.autonav-toggle[aria-checked="true"]`
- **guideTitle** (1): `#guide-section-title`
- **guideSection** (1): `ytd-guide-section-renderer`

## Why nothing was deleted

A string that matched nothing is not proof it is dead, and the audit found no case where one was the only path to a
feature. Each family below already has a selector that matched on a real page:

- Cards: `ytm-video-with-context-renderer` (search, watch, mix), `ytm-compact-video-renderer` (channel),
  `ytm-compact-playlist-renderer` (watch inside a mix), `ytm-compact-radio-renderer` (mix in results),
  `ytm-compact-channel-renderer` (channel result), `ytm-shorts-lockup-view-model` (Shorts in search and channel).
- Card title: `h3.media-item-headline` and `.media-item-headline`, the same nodes.
- Card channel: `.ytmBadgeAndBylineRendererItemByline` and `ytm-badge-and-byline-renderer`.
- Shorts: `a[href^="/shorts/"]` and the `YTM-SHORTS-LOCKUP-VIEW-MODEL` tag.
- Watch channel bar: `yt-channel-bar-header-view-model`.

The unseen strings are the `ytd-*` desktop twins (this probe is mobile only), older names YouTube has already replaced
(`ytm-channel-renderer` against the live `ytm-compact-channel-renderer`, `ytm-radio-renderer` against
`ytm-compact-radio-renderer`, `ytm-playlist-panel-video-renderer` against `ytm-compact-playlist-renderer`), and the
comment nodes, which live inside a bottom sheet this probe never opened. Deleting them would cost the fallback for the
day YouTube renames a tag, and would claim knowledge this probe does not have. Nothing was deleted.

## Second pass: the home feed and the comment sheet

The first pass could not see either of these. Both needed a step the first pass did not take, and both changed the answer.

**The home feed.** `https://m.youtube.com/` renders an empty grid in a fresh browser: `ytm-rich-grid-renderer` 1, every item
renderer 0, on two attempts. Visiting a watch page first and then the home page, then scrolling eight times (13065 px of a
15593 px document), paints 44 cards:

- `ytm-rich-item-renderer` 44 and `yt-lockup-view-model` 43, plus `ytm-shorts-lockup-view-model` 8 for the Shorts shelf.
- Title: `h3` 52, of which `h3.media-item-headline` is 1. The bare `h3` entry in the title list is what reads a home card.
- Channel: the list's own channel selectors match 1 node on the whole page (`ytm-badge-and-byline-renderer` 1). The camelCase
  chain injection.js already carries as a fallback (`.ytLockupMetadataViewModelMetadata` and the first metadata row's text)
  matches 126 nodes and returned the right channel name on 4 of 5 sampled cards: cameron barnett, Cozy Christmas Vibes,
  Tears For Fears, Spoke. The fifth card was a promoted card with a byline instead, and the byline fallback read that.
- So the home feed is covered: container `ytm-rich-item-renderer`, title `h3`, channel through the fallback that is already
  in the script. `yt-lockup-view-model` is in the containers list and is alive; the first pass only missed it because the grid
  was empty.

`/feed/trending` redirects to the home page when signed out, and `/feed/subscriptions` comes back as an empty 915 px page.

**The comment sheet.** The watch page loads no comment nodes; the comments sit behind a teaser. Clicking the teaser
(`comments-entry-point-teaser-view-model`) opens the sheet and then the page carries `ytm-comment-thread-renderer` 20,
`ytm-comment-renderer` 20, `ytm-comment-replies-renderer` 20, `ytm-comments-header-renderer` 1 and
`ytm-comment-simplebox-renderer` 1. The comments group's `ytm-comment-thread-renderer` is therefore alive on mobile; its two
`ytd-*` twins are desktop. The teaser itself is already covered by the CSS rule for `comments-entry-point-teaser-view-model`.

## Third pass: the desktop site

Same harness with a desktop UA (X11 Chrome 131) at 1366x900, signed out, four pages. All four painted, including the home
page: `https://www.youtube.com/` served 58 cards, so the note in the first pass that desktop home was a sign-in wall was
wrong for this browser.

| page | url | what it carried |
| --- | --- | --- |
| dsearch | `https://www.youtube.com/results?search_query=Fireship` | `ytd-video-renderer` 21, `#video-title` 21, `ytd-search #contents` 4, `#channel-name` 43, `.ytd-channel-name` 220 |
| dwatch | `https://www.youtube.com/watch?v=dQw4w9WgXcQ` | `ytd-comment-thread-renderer` 40, `ytd-comment-view-model` 40, `yt-lockup-view-model` 40, `ytd-watch-metadata #channel-name a` 1, `#owner #channel-name` 1 |
| dchannel | `https://www.youtube.com/@Fireship/videos` | `ytd-rich-item-renderer` 60, `yt-lockup-view-model` 60 |
| dhome | `https://www.youtube.com/` | `ytd-rich-item-renderer` 58, `yt-lockup-view-model` 50, `ytm-shorts-lockup-view-model` 10, `ytm-shorts-lockup-view-model-v2` 10 |

- The guide is real on desktop: `#guide-section-title` 4 and `ytd-guide-section-renderer` 4 on every page.
- Autoplay: `.ytp-autonav-toggle-button[aria-checked="true"]` 1 on every page.
- `ytm-shorts-lockup-view-model-v2` and its tag `YTM-SHORTS-LOCKUP-VIEW-MODEL-V2` were unseen on mobile and are alive here,
  so that pair is not a leftover after all.

### Still not seen after all three passes (30 of 69)

These need a state none of the passes entered, not a deletion:

- **containers** (13): `ytm-playlist-panel-video-renderer`, `ytm-lockup-view-model`, `ytm-radio-renderer`,
  `ytm-channel-renderer`, `ytm-universal-watch-card-renderer`, `ytd-grid-video-renderer`, `ytd-compact-video-renderer`,
  `ytd-playlist-video-renderer`, `ytd-reel-item-renderer`, `ytd-radio-renderer`, `ytd-lockup-view-model`,
  `yt-endscreen-video-renderer`, `ytd-compact-playlist-renderer`
- **title** (3): `.yt-lockup-metadata-view-model-wiz__title`, `.yt-lockup-metadata-view-model__title`,
  `.shortsLockupViewModelHostTitle`
- **channel** (5): `.media-item-byline`, `.byline`, `.compact-media-item-byline`,
  `.yt-lockup-metadata-view-model-wiz__metadata`, `#byline`
- **shortsTags** (1): `YTD-REEL-ITEM-RENDERER`
- **watchChannel** (3): `.slim-owner-browse`, `.slim-video-metadata-owner`,
  `ytm-slim-video-metadata-section-renderer a[href^="/@"]`
- **shortsChannel** (3): `ytm-crawler-description a[href^="/@"]`, `.reel-player-overlay-renderer a[href^="/@"]`,
  `ytm-reel-player-renderer a[href^="/channel/"]`
- **autonav** (2): `.ytm-autonav-toggle-button[aria-checked="true"]`, `.autonav-toggle[aria-checked="true"]`

The playlist panel and the radio list are the two biggest groups there: they need a playlist opened and a mix started,
which none of the passes did. The rest are older or smaller card shapes that no page rendered.

## A gap the passes found: hide-mixes did not hide the mobile mix card

The audit was read-only until this turned up. On a signed-out mobile results page for a mix query the Mix card is
`ytm-compact-radio-renderer`: 1 element, card text "50+ Mix - lofi hip hop radio", three links carrying `list=RD`, and
`ytm-radio-renderer` 0. The Mixes rule in the stylesheet hid `ytd-radio-renderer`, `ytd-compact-radio-renderer` and
`ytm-radio-renderer`, so the toggle hid nothing on that page while the card stayed visible.

Fixed in `filters/filters.json` (the css field) and `app/src/main/assets/injection.css`, kept byte for byte identical:
the rule now also names `ytm-compact-radio-renderer`. `tools/radio-test.js` still passes (keyword blocking of that card
is unchanged), and `tools/selector-coverage-pin-test.js` now fails if that selector leaves either list.

## What this probe could not settle

- **Anything signed in.** A signed-in home feed and a signed-in watch page are the two states the app actually runs in, and
  every pass here is signed out. The signed-out mobile home feed also took two attempts and a visit to a watch page before it
  painted at all, so the signed-in one may well differ again.
- **States behind a click.** The playlist panel, a started mix, a Short's description, the mobile watch channel bar. Those
  selectors stay unmeasured rather than condemned.

## How to re-run

The probe scripts and their JSON output are not in the repo (they need a browser and the network). The shape is:
launch Chromium with the mobile UA, visit each page, scroll, and count every string in
`Object.values(filters.selectors)` with `document.querySelectorAll`. The selectors that must stay are pinned by
`tools/selector-coverage-pin-test.js`, which fails if one of the seen selectors is removed from `filters.json`.
