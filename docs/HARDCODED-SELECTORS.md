# Hardcoded selectors: where a filters.json update is not enough

Audit of the app source for CSS selectors and YouTube tag names written into the code instead of read from
`filters/filters.json` at runtime. Read it before assuming a filter-list update can fix a YouTube rename: it says which surfaces
come from the list and which need a build. The tiers below are the same three as in [KNOWN_LIMITS.md](KNOWN_LIMITS.md).

Line numbers are against `app/src/main/assets/injection.js` at the commit that adds this file, on top of PR #32's head.

Scope: `app/src/main` — 94 Kotlin files, `app/src/main/assets/injection.js` (1,655 lines),
`app/src/main/assets/injection.css` (209 lines). Kotlin does no DOM querying at all: every `matches(` hit in the Kotlin files is a
Kotlin regex, not a CSS selector.

## Totals

| class | what it is | count |
| --- | --- | --- |
| A | read from `filters.json` at runtime | 15 selector groups + the 3 event names + the 4 renderer-key groups |
| B | hardcoded, but not dependent on YouTube's structure | 12 sites |
| C | hardcoded **and** dependent on YouTube's structure | 36 sites in `injection.js`, 21 CSS switch groups keyed on YouTube tags (24 rules, 109 selector lines), 32 renderer/View-model names in the JSON layer |

Two surfaces that were class C are now class A, and this file lists them under Tier 1 instead: the three SPA event names
(`selectors.events`) and the comment body (`selectors.commentText`). The four renderer-key groups are class A too; the names left
in the JSON layer are class C (see C5).

## How severity is read

* **hides wrongly** — a rename could make the filter hide something the user did not ask to hide.
* **fails to hide** — the filter silently stops covering that surface; the user believes it is on.
* **cosmetic** — an empty box, a wrong offset, a missing label.

## Tier 1 — what a filter list fixes without a build

`containers`, `title`, `channel`, `shortsLink`, `shortsTags`, `searchResults`, `watchChannel`, `watchChannelBar`, `shortsChannel`,
`comments`, `autonav`, `guideTitle`, `guideSection`, `commentText` (15 groups), the three SPA event names in `selectors.events`, the
four renderer-key groups in `renderers`, and the whole CSS (every UI switch). `searchCards` is also in the file but the app never
reads it: it is audit metadata for `tools/selector-audit.js` and the selector-lock table, not a fix path.

## C1. injection.js — selector sites (28)

| line | hardcoded | purpose | if YouTube renames it | severity |
| --- | --- | --- | --- | --- |
| 363-368 | `EXTRA_CONT`: ytd-ad-slot-renderer, ytm-ad-slot-renderer, ytm-channel-featured-video-renderer, ytm-search-refinement-card-renderer, ytm-reel-item-renderer, ytm-video-card-renderer, ytm-compact-movie-renderer, ytm-grid-video-renderer, ytm-compact-autoplay-renderer, ytd-compact-autoplay-renderer | extra card types added to the scanned containers (ads, featured video, refinement cards, 6 defensive ones) | those card types are never judged | fails to hide |
| 370 | `EXTRA_TITLE`: `h3.YtmChannelFeaturedVideoRendererTitle`, `h4.simple-card-title`, `.ytwFeedAdMetadataViewModelHostTextsStyleCompactHeadline` | titles for the cards above | keyword match on those cards reads an empty title | fails to hide |
| 374 | `EXTRA_CHANNEL`: `.ytLockupMetadataViewModelMetadata …Text` | channel name for desktop lockup cards in lists | channel read empty, so a channel block or Show-only misses, or judges the wrong card | fails to hide / hides wrongly |
| 383-385 | `MUSIC_CONT`, `MUSIC_TITLE`, `MUSIC_CHANNEL`: ytmusic-responsive-list-item-renderer, ytmusic-two-row-item-renderer, ytmusic-player-queue-item, `yt-formatted-string.title`, `.title-column …`, `.secondary-flex-columns …` | all of the music.youtube.com support | music.youtube.com silently stops being filtered | fails to hide |
| 420 | `ytm-channel-header-renderer h1, [class*="PageHeaderViewModel"] h1, yt-page-header-view-model h1, ytm-channel-name a, #channel-name a` | channel name on a channel page, used by channel blocks and Show-only | channel name read wrong or empty, so a block can hide the wrong card or miss | hides wrongly |
| 484 | `SEC`: `ytm-rich-section-renderer, ytd-rich-section-renderer` | hide a section whose cards are all hidden | empty header stays on screen | cosmetic |
| 509, 533 | `[class*="content-id-"]` | read the playlist or mix id off the lockup host class | playlist/mix kind unknown, so those cards are not hidden | fails to hide |
| 530 | `LOCKUP_LIST_RE`, `LOCKUP_MIX_RE`: `content-id-PL…`, `content-id-RD…` | desktop lockup kind (playlist vs mix) | same as above | fails to hide |
| 540 | `MIXHERO_SEL`: `ytm-watch-card-hero-video-renderer` | drop the mix hero the JSON layer drops | hero stays while the rest of the card is hidden | cosmetic |
| 550 | `CHAN_CARD_TAGS`: YTM-COMPACT-CHANNEL-RENDERER, YTD-CHANNEL-RENDERER, YTD-GRID-CHANNEL-RENDERER | channel cards in search, for Show-only channel rules | channel cards are never judged | fails to hide |
| 576, 579 | `CELL_RE` `/GridShelfItem/`, `CELL_PARENTS` `grid-shelf-view-model` | hide a Shorts grid cell whose only card was hidden | empty cell left in the grid | cosmetic |
| 666 | `EMPTIABLE`: ytm/ytd-rich-section-renderer, grid-shelf-view-model, ytm/ytd-reel-shelf-renderer | hide a shelf that lost every card | empty shelf and header left | cosmetic |
| 814, 854 | `SENTINEL_SEL`: `ytm-continuation-item-renderer, ytd-continuation-item-renderer` | "is there more to load" for the fill/pull loop | the fill loop stops pulling, or never stops | functional |
| 850 | `ytm-message-renderer, ytd-message-renderer` | end-of-results message | fill keeps pulling a finished list, or stops early | functional |
| 932 | `CHROME_SEL`: ytm-mobile-topbar-renderer, ytm-pivot-bar-renderer, ytd-masthead, #masthead, ytm-home-logo | offsets the notice under the top bar | notice overlaps the page chrome | cosmetic |
| 1062 | `a.slim-video-owner-icon[aria-label]` | owner name on mobile watch | owner unknown, so channel blocks miss on the watch page | fails to hide |
| 1109, 1113 | `SHORTS_TITLE_DEFAULT`: `yt-shorts-video-title-view-model h1`, `h1.ytShortsVideoTitleViewModelShortsVideoTitle`; `SHORTS_TITLE_FALLBACK` adds `ytm-reel-player-overlay-renderer h1` | read the short's title | keyword filtering of Shorts stops | fails to hide |
| 1242, 1247 | `shorts-carousel .ytShortsCarouselCarouselItems`, `.ytShortsCarouselCarouselItem` | auto-advance the Shorts carousel while skipping | skip-shorts stalls on that surface | functional |
| 1252 | `#reels, shorts-page, ytm-shorts-player, #player-shorts-container` | is this a Shorts page (skip-shorts, and the guard that stops a blocked Short from playing) | a blocked Short can play | fails to hide |
| 1337 | `INAPT_ITEM` (18 card kinds: ytd-video-renderer, ytd-compact-video-renderer, ytd-grid-video-renderer, ytd-rich-item-renderer, ytd-channel-renderer, ytd-playlist-renderer, ytd-reel-item-renderer, ytm-video-with-context-renderer, …) | decide an "inapt" shelf holds nothing useful | inapt shelves stay | cosmetic |
| 1352 | shelves: ytd-shelf-renderer, ytd-horizontal-card-list-renderer, ytd-vertical-list-renderer, ytd-reel-shelf-renderer, ytm-shelf-renderer, ytm-horizontal-card-list-renderer, grid-shelf-view-model | find shelves to empty-check | shelf stays with its title | cosmetic |
| 1357 | heads: `#title, #title-container, h2, h3, .ytm-rich-list-header-title, .shelf-title, .horizontal-card-list-header, ytm-rich-list-header-renderer, #subtitle, .subtitle, [class*="subtitle"]` | the title of a shelf being emptied | title left behind | cosmetic |
| 1370 | `INAPT_NUDGE`: `ytm-feed-nudge-renderer, ytd-feed-nudge-renderer` | feed nudge | nudge stays | cosmetic |

### C2. injection.js — YouTube URL shapes (8 sites)

`a[href*="/watch?v="]`, `a[href*="/shorts/"]`, `a[href*="/playlist?list="]`, `a[href^="/@"]`, `a[href*="/channel/"]` at the sites
that decide what kind of card it is (`CARD_LINK` at line 1340 and its uses), feed the Short/playlist/mix rules, and count links for
the canary. A changed path shape misreads card kinds — mixes and Shorts would be mishandled. Medium: URL paths have been stable for
years, but they are structure all the same.

### C3. injection.js — the event names are Tier 1 now

The three SPA events are read from `filters.json` (`selectors.events`) with the built-in names as the fallback, at lines 149, 1220,
1223, 1224, 1636 and 1641. A list without the key, or with only some of the keys, keeps the built-in name for what it does not
name, so this is no longer a build-only surface. `tools/events-config-test.js` pins all four cases.

## C4. injection.css — 21 switch groups keyed on YouTube tags (24 rules, 109 selector lines)

Every UI switch is implemented as CSS keyed on YouTube tags, and the CSS comes from the filter list (Tier 1), so a rename here is
fixable remotely. Two switches need no YouTube tag at all (hide-endscreen and disable-annotations act on player classes only). The
tags per group:

| group | tags it keys on |
| --- | --- |
| ytf-hide-home | ytm-browse, ytm-rich-grid-renderer, ytm-rich-section-renderer, ytm-feed-filter-chip-bar-renderer, ytm-feed-nudge-renderer, ytd-browse, ytd-rich-grid-renderer, ytd-rich-section-renderer, #contents |
| ytf-hide-sidebar | ytd-watch-next-secondary-results-renderer, ytm-single-column-watch-next-results-renderer, #secondary, #related |
| ytf-hide-recommended | same two renderers, `[section-identifier="related-items"]`, #items |
| ytf-hide-chat | ytd-live-chat-frame, ytm-live-chat-renderer, ytm/ytd-engagement-panel-section-list-renderer[target-identifier="live-chat"], #chat, #chat-container |
| ytf-hide-playlist | ytd-playlist-panel-renderer, ytm-playlist-panel-renderer, `ytm-app panel-container` |
| ytf-hide-fundraiser | ytd-fundraiser-renderer, ytm-fundraiser-renderer, #donation-shelf |
| ytf-hide-shorts | ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, ytm-reel-item-renderer, ytm-pivot-bar-item-renderer:has(.pivot-shorts), grid-shelf-view-model:has(a[href^="/shorts/"]), ytd-reel-shelf-renderer, ytd-rich-shelf-renderer[is-shorts], ytd-reel-item-renderer, yt-lockup-view-model:has(a[href^="/shorts/"]), ytd-guide-entry-renderer:has(a[title="Shorts"]), ytd-mini-guide-entry-renderer:has(a[title="Shorts"]), yt-tab-shape[tab-title="Shorts"] |
| ytf-hide-comments | ytd-comments, ytm-comments-entry-point-header-renderer, ytm-comment-section-header-renderer, yt-comment-teaser-carousel-item-view-model, ytm-comment-thread-renderer, yt-video-metadata-carousel-view-model:has(comments-entry-point-teaser-view-model), ytm/ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-comments-section"], #comments |
| ytf-hide-mixes | ytd-radio-renderer, ytd-compact-radio-renderer, ytm-radio-renderer, ytm-compact-radio-renderer, ytm/ytd-playlist-panel-renderer |
| ytf-hide-merch | ytd-merch-shelf-renderer, ytd-ticket-shelf-renderer, ytd-ticket-event-renderer, ytd-offer-module-renderer, ytm-merch-shelf-renderer, `[target-id^="shopping_panel"]`, #offer-module |
| ytf-hide-videoinfo | ytd-video-primary-info-renderer, ytd-watch-metadata, ytd-structured-description-content-renderer, ytm-slim-video-metadata-section-renderer, `[target-id="engagement-panel-structured-description"]`, #info-contents |
| ytf-hide-header | ytm-mobile-topbar-renderer (+ .mobile-topbar-title, .mobile-topbar-header-sign-in-button:has(a[href*="mweb_c3_open_app"])), ytm-home-logo, ytd-masthead |
| ytf-hide-notifications | ytd-notification-topbar-button-renderer, ytm-notification-topbar-button-renderer |
| ytf-hide-inapt | ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer, ytm-ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytm-promoted-sparkles-web-renderer, ytm/ytd-search-pyv-renderer, ytm-companion-slot, ytd-ads-engagement-panel-content-renderer, `[target-id="engagement-panel-ads"]` |
| ytf-hide-explore | ytd-browse[page-subtype="explore"/"trending"], ytd-guide-entry-renderer:has(a[title="Explore"/"Trending"]), ytd-mini-guide-entry-renderer |
| ytf-hide-subscriptions | ytd-browse[page-subtype="subscriptions"], ytm-browse[page-subtype="subscriptions"], ytd-guide-entry-renderer:has(a[title="Subscriptions"]), ytm-pivot-bar-item-renderer:has(.pivot-subscriptions) |
| ytf-hide-actionbar | yt-compactify-video-action-bar-view-model, ytm-slim-video-action-bar-renderer, ytd-watch-metadata #actions |
| ytf-hide-channelbar | yt-compact-channel-bar-view-model, yt-subscribe-button-view-model, ytm-slim-owner-renderer, ytd-watch-metadata #owner |
| ytf-hide-description | ytd-watch-metadata #description, ytd-text-inline-expander, ytm-crawler-description, ytm-expandable-video-description-body-renderer |
| ytf-hide-comment-avatars | ytd-comment-view-model #author-thumbnail, ytd-comment-thread-renderer #author-thumbnail, ytm-comment-thread-renderer ytm-profile-icon |
| ytf-skipping | shorts-page, ytm-shorts-player, #player-shorts-container |

Three of these key on the English UI label (`a[title="Shorts"|"Explore"|"Trending"|"Subscriptions"]`). On a translated interface
those do not match, which is why the menu-entry half of hide-shorts, hide-explore and hide-subscriptions is being moved to the
endpoint (`a[href^="/shorts"]`, `a[href="/feed/explore"]`, `a[href^="/feed/trending"]`, `a[href^="/feed/subscriptions"]`) in a
separate change, pinned by a test over a hand-written Vietnamese-label fixture. The CSS is Tier 1 either way, so that fix needs no
APK.

## C5. JSON layer — 32 renderer/View-model names still in Kotlin

The four key groups (shorts, plainVideo, shortsLeaf, video) are Tier 1 (`renderers` in filters.json, applied through
`RendererKeys`). What remains in `app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt` is the branch structure: 32 distinct
renderer/View-model names are matched by name in code, 16 of them as `when` branch labels (richSectionRenderer, richShelfRenderer,
gridShelfViewModel, shelfRenderer, radioRenderer, universalWatchCardRenderer, playlistRenderer, compactPlaylistRenderer,
compactRadioRenderer, gridPlaylistRenderer, richItemRenderer, channelRenderer, compactChannelRenderer, gridChannelRenderer,
searchSuggestionRenderer, lockupViewModel), the rest in checks such as `content.has("…")` and
`optJSONObject("pageHeaderRenderer")`. A renamed key stops the JSON layer from removing that content before it paints; the DOM layer
still hides it a moment later, so the visible cost is a flash, not a leak. Tier 3: needs a build.

## B — hardcoded but not YouTube structure (no action)

Own furniture and generic selectors: `[data-ytf-qb="1"]`, `data-ytf-kw`, `data-ytf-auto`, `data-ytf-cell`, `data-ytf-sec(s)`,
`html.ytf-*` state classes, `#ytf-unavailable`, the `ytf-` prefixed ids, `[aria-label]` (two sites), `button[aria-label]`,
`a[href]`, `meta[property="og:title"]`, the `/__ytf_*` endpoints, and the `EVERYTHING` guard regex in `FilterList.kt:54` (it names
ytd-app/ytm-app to refuse a selector that would hide the whole page; a rename only makes that guard slightly less protective).

## If something is to be done about the rest of C, the order that buys the most

1. The Shorts-page detection (1252): the guard that stops a blocked Short from playing depends on it.
2. The whole-surface reads: Shorts title (1109/1113), YouTube Music (383-385), owner name (1062), channel-page name (420).
3. The JSON layer's branch structure (C5), which is the last place a renamed key costs a flash rather than a clean hide.
4. The cosmetic reads, whenever a capture shows they broke.
