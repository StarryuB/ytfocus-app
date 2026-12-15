# Keyword filter on the 6 real surfaces (measured 2026-12-14, lane kw6)

Pages: the committed real captures in `tests/dom-regression/fixtures/` (m.youtube.com, signed out) and the real API answers in
`tests/fixtures/json-corpus/`. DOM numbers come from the real `app/src/main/assets/injection.js` + `filters/filters.json` run in jsdom;
JSON numbers from the real `JsonFilter.kt` compiled and run over the captures (harness, not gradle).

| Surface | Capture | Items | Keyword set | Hidden before | Hidden after | Leaks before | Leaks after |
|---|---|---|---|---|---|---|---|
| Search | m-search.html.gz (`/results?search_query=lofi`) | 32 | chillhop, japanese, rain, sleep, cafe | 11 | 11 | 0 | 0 |
| Search (2nd) | search.html.gz | 27 | one keyword per card | 27 | 27 | 0 | 0 |
| Watch related | watch.html.gz | 12 | comedy, animation, siberia, kabarett | 3 | 3 | 0 | 0 |
| Watch playing video | watch.html.gz | 1 page | keyword in the title ("bunny") | page blocked | page blocked | 0 | 0 |
| Channel /videos | channel-videos.html.gz (`/@BlenderOfficial/videos`) | 30 | blender (channel name) | 7 | **30** | **23** | **0** |
| Channel /shorts | channel-shorts.html.gz | 36 | blender | 28 | **36** | **8** | **0** |
| Channel home | channel.html.gz (`/@BlenderOfficial`) | 24 | blender | 17 | **24** | **7** | **0** |
| Playlist | playlist-m-PLFgquLn.html.gz | 20 | music, official, lyric | 11 | 11 | 0 | 0 |
| Playlist continuation | playlist-m-cont-s0.html.gz | 20 | one keyword per card | 20 | 20 | 0 | 0 |
| Shorts player | shorts.html.gz (`/shorts/ljj8nhLYt6A`) | 1 | fundraiser (title) / cartesiancaramel (channel) | page blocked | page blocked | 0 | 0 |
| Home | home.html.gz | 0 | - | - | - | - | - |

"One keyword per card" = a distinctive slice of each card's own title, all in one run: every card must then be hidden; any survivor means the
filter cannot see that card's title (0 survivors on every captured surface).

## Channel tabs and desktop search (live pages, cloud browser, 2026-12-14)

Channel @BlenderOfficial, keyword "blender" (the channel's own name), cards counted after render:

| Tab | Before | After |
|---|---|---|
| /playlists | 24 of 30 hidden (6 leaks) | 37 of 37 hidden |
| /streams (Live) | 116 of 120 hidden (4 leaks) | 270 of 270 hidden |
| /videos | - | 297 of 297 hidden |
| /shorts | - | 0 lockup cards on that tab; the Shorts grid capture measures 36 of 36 |

Two causes, both fixed: a card's channel selector read a badge as the channel ("Playlist", "10 videos", "19K"), and the page's channel name
(header / og:title) arrives after the first cards are judged. `STATS_CH` now refuses counts and type badges, `pageChannel()` re-sweeps at most
6 times, 800 ms apart, channel pages only, and a card judged with no channel keeps `data-ytf-nochan` so the next sweep judges it again.

Desktop search with a blocked query (`/results?search_query=blender+tutorial`, keyword "blender"): before, the sweep died on
`icon.innerHTML` under Trusted Types ("This document requires 'TrustedHTML' assignment") and 0 of 24 results were hidden. After the icon is
built with `createElementNS`: 24 of 24 hidden and the "Results hidden" notice is shown.

## In-feed search ad (real capture 2026-12-14)

Live page: youtube.com/results?search_query=vay+tien+nhanh (guest, VN), 16 video results + 1 in-feed ad
(`ytd-ad-slot-renderer` > `ytd-in-feed-ad-layout-renderer`, headline "Upgrade on your terms", advertiser AT&T). The slot is saved as
`tests/dom-regression/fixtures/search-ad-slot.html`.

| Config | Videos hidden | Ad hidden |
|---|---|---|
| default (hideInapt on, no keywords) | 0 / 16 | 1 / 1 |
| hideInapt off, keyword "best buy" (only in the ad description) | 0 / 16 | 0 / 1 |
| hideInapt off, keyword "spark" (old ad headline) | 0 / 16 | 0 / 1 - LEAK: the ad renderer was not a container |
| hideInapt off, keyword "upgrade" (the ad headline), after the fix | 0 / 16 | 1 / 1 |

Fix: `ytd-ad-slot-renderer` / `ytm-ad-slot-renderer` are containers and `.ytwFeedAdMetadataViewModelHostTextsStyleCompactHeadline` is a
title selector, so a keyword judges an ad like any other card. Test: `tools/search-ad-keyword-test.js` (hideInapt on hides it; hideInapt off
+ matching keyword hides it; unrelated keyword leaves it).

## The leak that was fixed

A channel page's cards carry no byline: the subhead is views + age only (`YtmCompactMediaItemSubhead`), and the lockup metadata row 0 is
`["2,7 Tr lượt xem", "13 giờ trước"]`. So a channel keyword matched nothing there. In the JSON layer the stats text was even read AS the
channel: keyword "tr" removed 28 of 30 cards (over-block) while "marques" removed 2 (leak).

- `injection.js`: `ariaChannel()` reads "<title> by <channel> <views>" from the card's aria-label; `pageChannel()` reads the channel page's own
  name (header h1 / og:title) and stands in for cards with no byline; `STATS_CH` refuses a stats row read as a channel.
- A stats guard must not be too broad: clearing any channel text that mentions views/age broke a watch Show-only case
  (`tools/watch-rel-real-test.js`: 18/24 hidden, expected 17) because a related card's byline can carry the stats too. Both guards now
  match only a row that STARTS with the stats (digits + views/age), and the JSON one compares the normalised text (the capture stores the
  Vietnamese words decomposed, so the literal forms never matched raw).
- `JsonFilter.kt`: `channelPageName()` reads `header.pageHeaderRenderer.pageTitle` (or `c4TabbedHeaderRenderer`), `Blocker.pageChannel`
  stands in when a card has no channel, and `lockupVideoChannel()` no longer returns a stats row as the channel.
- Not used on purpose: `metadata.channelMetadataRenderer` names the playing video's channel on a watch answer and must not reach its related cards.

Real API answers (`tests/fixtures/json-corpus/`), real `JsonFilter`:

| Capture | Keyword | Removed before | Removed after |
|---|---|---|---|
| real-chv-MKBHD (channel /videos, 30) | marques (channel name) | 2 | 30 |
| real-chv-MKBHD | tr (stats text) | 28 (over-block) | 4 (titles) |
| real-ch-MKBHD (channel home) | marques | 105 | 141 |
| real-ch-3Blue1Brown | 3blue1brown | 79 | 91 |
| api-mob-search / api-mob-next | marques | 0 | 0 |

## Tests

- `tools/channel-page-channel-kw-test.js` (node, real fixtures): 30/30, 36/36, 24/24, plus a keyword that matches nothing (0), a title-only
  keyword (2), and no page fallback outside a channel page (search, 0).
- `app/src/test/java/com/ytfocus/app/inject/JsonFilterChannelPageTest.kt` (JVM, synthetic channel-page shape): page channel hides all,
  hideChannels/showChannels use it, the stats row is never a channel, no header means no fallback, watch metadata is not a page channel.

## Open

- Home: the committed home capture holds 0 feed items (signed-out empty grid); a fresh signed-out capture today also returned 0 cards
  (496,593 bytes, `ytm-rich-grid-renderer` with no items). The guest browse API was tried directly (2026-12-14): POST
  `/youtubei/v1/browse` `FEwhat_to_watch` with `SOCS=CAI` + `CONSENT=YES+cb`, visitorData from the home page and `X-Goog-Visitor-Id`,
  WEB and MWEB clients, hl/gl vi-VN and en-US: every answer is 200 with `contents.twoColumnBrowseResultsRenderer` (or
  `singleColumnBrowseResultsRenderer`) and 0 video renderers (15,721 / 14,392 / 13,178 bytes). From the cloud browser's own page context
  (real Chrome, consent cookies, `ytcfg.INNERTUBE_CONTEXT`): 200, 15,505 bytes, 0 renderers, signedOut true. ANDROID and IOS clients are
  rejected with 400. FEtrending and FEexplore (WEB, with/without params "6gQJRkVleHBsb3Jl", with originalUrl) answer 400 "Request
  contains an invalid argument", and /feed/trending + /feed/explore HTML carry no ytInitialData at all. So a guest home/trending grid is
  not obtainable here; the closest real grid is a channel home (channel.html.gz, 24 cards, measured 24/24 after the fix) and search
  (32 cards, 0 leaks), which run the same rich-grid/lockup code.
- The gradle suite was not run in this lane; the JSON numbers above come from compiling `JsonFilter.kt` + `FilterConfig.kt` with kotlinc and
  running them over the captures.

## Keyword forms the user types (real captures, 2026-12-14, signed out, m.youtube.com)

Captures: `kw6-vi-hoc.html.gz` (/results?search_query=học, 28 cards), `kw6-ja-pet.html.gz` (ペット, 42),
`kw6-zh-gequ.html.gz` (歌曲, 20), `kw6-ko-dongmul.html.gz` (동물, 26), `kw6-vi-toan.html.gz` (toán, 43),
`kw6-watch-vi-toan.html.gz` (/watch?v=uM-N7fOvTPk, 11 recommended; playing channel "Đồn Như Lời", title holds "Toán").
Measured with `node tools/kw6-keyword-forms.js` (independent reference matcher) and pinned by
`node tools/kw6-keyword-forms-test.js` (21 checks).

| Form | Page | Cards hidden before | after | Leaks before | after |
|---|---|---|---|---|---|
| `toán` (diacritics) | vi-hoc | 1 of 28 | 1 | 0 | 0 |
| `toan` (no diacritics) | vi-hoc | 1 | 1 | 0 | 0 |
| `TOÁN` (upper case) | vi-hoc | 1 | 1 | 0 | 0 |
| `tiếng anh` (two words) | vi-hoc | 2 | 2 | 0 | 0 |
| `học tập` (two words, tone mark) | vi-hoc | 4 | 4 | 0 | 0 |
| `=toán` | vi-hoc | 1 | 1 | 0 | 0 |
| `^làm` | vi-hoc | 2 | 2 | 0 | 0 |
| `猫` | ja-pet | 5 of 42 | 5 | 0 | 0 |
| `=猫` | ja-pet | **0** | **5** | **5** | **0** |
| `^猫` | ja-pet | 1 | 1 | 0 | 0 |
| `ねこ` (kana for the same animal) | ja-pet | 0 | 0 | 0 | 0 |
| `音乐` | zh-gequ | 12 of 20 | 12 | 0 | 0 |
| `=音乐` | zh-gequ | **0** | **12** | **12** | **0** |
| `^音乐` | zh-gequ | 11 | 11 | 0 | 0 |
| `고양이` | ko-dongmul | 3 of 26 | 3 | 0 | 0 |
| `=고양이` | ko-dongmul | 2 | 2 | 0 | 0 |
| `^고양이` | ko-dongmul | 0 | 0 | 0 | 0 |

`=word` in Chinese and Japanese hides 0 on these pages: a run of Han or kana is ONE word, so 音乐 inside 音乐盒 and 猫 inside
犬と猫の親バカ日記 are not the exact word. That is the operator working as specified ("matches that exact word only",
strings.xml keywords_help) and it is the same rule the shared channel vectors pin (hideChannels ["東京"] keeps "東京都",
tests/fixtures/channel-match-vectors.json). A user who wants those hits types the plain keyword, which hides 12 and 5.
An earlier change in this lane made `=word` a substring match for Han/kana to "fix" the 0; that broke the channel vectors
(東京/東京都), HostileKwTest's astral boundary cases and the fuzz reference, so it was reverted on both sides (injection.js and
JsonFilter.kt). The table above keeps both readings for the record: 0 is correct.

JSON layer on the real mobile search body (ytInitialData of /results?search_query=歌曲, 20 `videoWithContextRenderer` cards,
`app/src/test/resources/real-search-zh.json`, pinned by `JsonSearchVideoWithContextTest`): "音乐" removes 12, "抖音" 9, the channel
name "音乐盒" 11, "cooking" 0. `videoWithContextRenderer` was already a judged renderer (title `headline`, channel
`shortBylineText`); an earlier reading of 0 removed for every keyword came from passing the CJK keyword as a JVM command-line
argument, which the platform charset destroys before matching. The harness now reads keywords from a UTF-8 file.

Watch page (item 3): a keyword equal to the PLAYING video's channel (`đồn như lời`) blanks the whole page with "Video
unavailable" - 1 of 1 page, before and after. That is the documented rule ("a plain word matches anywhere in a title or channel
name", strings.xml `keywords_help`, and a blocked video shows "Video unavailable"), not a card leak: the same keyword hides that
channel's cards in the feed. A keyword equal to a RECOMMENDED card's channel (`văn vở`) hides only that card (1 of 11) and keeps
the page. A keyword in the playing title (`năng khiếu`) blanks the page, as before.

Search page whose QUERY holds the keyword (`toán` keyword on the `toán` search): the whole result list is hidden by the
query-block feature, before and after, and it fires for the unaccented spelling `toan` too. That is a separate, intended
behaviour: the card-level rows above all use pages whose query does not contain the keyword.
