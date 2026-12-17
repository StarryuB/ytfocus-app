# Keyword coverage of every title/channel surface (audit 2026-12-08)

Every surface in the REAL captures that shows a video title or channel name, and whether hide/show keywords judge it.
JSON = JsonFilter.kt branch; DOM = tag in filters.json selectors.containers (scanCard keyword path). Capture = which real capture proves the shape.
"synthetic" = only synthetic-corpus evidence. No capture = never seen real: REAL-CAPTURE-GAP row, no rule added.

| Surface | JSON keyword | DOM keyword | Capture | Note |
| --- | --- | --- | --- | --- |
| lockupViewModel (video) | yes (VIDEO_KEYS + own branch) | yes (ytm/yt/ytd-lockup-view-model) | real: desk-watch, real3 next_mix / playlist / search_playlist | list lockups (PL/RD) also flag-judged |
| compactVideoRenderer | yes (VIDEO_KEYS) | yes (ytm/ytd-compact-video-renderer) | real: api-mob-browse-channel, real-mob-mkbhd-videos, channel.html.gz | |
| videoRenderer | yes | yes (ytd-video-renderer) | real: desk-search, real3 search_shorts, api-desk-search | |
| videoWithContextRenderer | yes | yes (ytm-video-with-context-renderer) | real: api-mob-search / api-mob-next | Shorts variant (reelWatchEndpoint) flagged by hideShorts |
| gridVideoRenderer | yes | yes (ytd-grid-video-renderer) | synthetic | |
| reelItemRenderer | yes (SHORTS_KEYS branch) | yes (ytd-reel-item-renderer) | synthetic | real reel shelf DOM: watch captures (ytm-reel-shelf) |
| shortsLockupViewModel | yes (SHORTS_KEYS branch) | yes (ytm-shorts-lockup-view-model + v2) | real: desk-search, api-mob-search, real-ch-MKBHD; DOM: m-search, channel-shorts, watch | |
| playlistVideoRenderer | yes (VIDEO_KEYS) | yes (ytd-playlist-video-renderer) | NO real capture (mobile playlist page) | gap row |
| playlistPanelVideoRenderer (watch queue / Mix panel) | yes (VIDEO_KEYS, 95d0c17f) | yes (ytm-playlist-panel-video-renderer) | real: real3 next_mix, tools/fixtures/watch-mix-dom.html | |
| endScreenVideoRenderer | yes (VIDEO_KEYS) + stripEndScreen | yes (yt-endscreen-video-renderer) | real: desk-watch, api-*-next | |
| channelVideoPlayerRenderer / channelFeaturedVideoRenderer | yes (VIDEO_KEYS) | no container tag (fragment-level chan-featured-test only) | real: real-ch-MKBHD, api-mob-browse-channel | DOM tag never seen in a full-page capture |
| movieRenderer / videoCardRenderer / structuredDescriptionVideoLockupRenderer | yes (VIDEO_KEYS) | no container tag | NO real capture | gap row |
| mediaLockupRenderer | yes (VIDEO_KEYS) | no container tag | real: real3 next_mix | DOM tag never seen |
| compactPlaylistRenderer / playlistRenderer / gridPlaylistRenderer | yes (own branch: flag first, matchesKw always) | yes (ytm/ytd-compact-playlist-renderer) | real: real3 channel_playlists_mob (8 compact), dom-lockup-3b1b (desktop lockups) | playlistRenderer: synthetic only |
| radioRenderer / compactRadioRenderer (Mix) | yes (own branch: hideMixes first, matchesKw always) | yes (ytm/ytd-radio-renderer, ytm-compact-radio-renderer) | real DOM: m-search compact-radio; JSON synthetic | |
| channelRenderer / compactChannelRenderer / gridChannelRenderer | yes (own branch: name judged as title) | yes (ytm/ytd channel renderers) | real: desk-search, real3 search_channel*, api-*, real-ch-3Blue1Brown | |
| universalWatchCardRenderer + watchCard rows/hero | NO (decision 2026-12-08, KNOWN_LIMITS; hideMixes drops only the RD hero) | YES (ytm-universal-watch-card-renderer is a container) | synthetic JSON; real DOM search.html.gz | documented DOM/JSON divergence, revisit with real JSON capture |
| playerOverlayAutoplayRenderer ("Up next") | yes: stripAutoplay judges videoTitle (as title) + byline (as channel); disableAutoplay removes it whole | killAutoplay (autoplay button) | real: desk-watch, api-desk-next | |
| searchSuggestionRenderer | yes: a suggestion holding a hide keyword is dropped | n/a (JSON drops before render) | NO real capture | gap row (DOM/capture) |
| macroMarkersListItemRenderer (chapters) | NO | NO | real: desk-search, real3 search_shorts | by design: chapters belong to the playing video; the /watch page-block covers its title |
| shelfRenderer / reelShelfRenderer titles | NO (flags own shelves: hideShorts / inapt) | NO | real: channel_playlists_mob, real-ch-*, api-desk-next | a shelf title is not a card |
| postRenderer (community posts in channel home shelves) | NO | NO | REAL: real-ch-MKBHD + real-ch-3Blue1Brown (12 posts each: text/image/poll; one MKBHD post embeds a videoId) | NOT a definite bug: posts are not video cards. DECISION FOR KHANG: should a keyword judge post text, and a post with an embedded video? |
| notificationRenderer | NO | NO | NO real capture | gap row |
| miniplayerRenderer | NO | NO | NO real capture | gap row |
| Shorts caption (reel player title) | NO | NO | NO capture of the caption key | hideShorts kills the /shorts page; keyword on the PLAYING Short: no rule, gap row |
| upcomingEventVideoRenderer (upcoming live/premiere) | NO (not in VIDEO_KEYS) | NO | NO real capture (scan 2026-12-08) | gap row |
| backstagePostRenderer (/posts tab) | NO | NO | NO capture of the tab itself | see postRenderer row |

Definite bugs found on real-capture surfaces: NONE. One decision item (postRenderer, above).

## Channel text: the name, not the stats line (2026-12-17)

A keyword is matched against a card's title and its CHANNEL NAME. Until 2026-12-17 the channel text of a mobile
card was the merged byline ("Name - 12K views - 3 months ago"), so a keyword that looked like stats hid card after
card. STATS_CH already treats a stats line as "not a channel name" (it is applied to the channel value), so the
merged byline was the one place that rule could not reach. The channel group is now read in priority order and
yields the name alone: a keyword matches the channel name, never "12K views".

Measured on the committed captures, keyword -> cards hidden, before -> after:

| capture | keyword | before | after |
| --- | --- | --- | --- |
| m-search.html.gz | views | 14/32 | 0/32 |
| m-search.html.gz | watching | 4/32 | 0/32 |
| search.html.gz | views | 16/27 | 1/27 (a card whose TITLE carries the word) |
| search.html.gz | watching | 2/27 | 0/27 |
| search.html.gz | 1.8m | 1/27 | 0/27 |
| search-results-mobile.html.gz | views | 37/57 | 0/57 |

Hiding by channel name is unchanged: "lofi girl" stays 11/32 on m-search and 5/27 on search, and "nau an ngon tv"
stays 11/57 on search-results. Guarded by tools/channel-text-metadata-test.js (the stats rows are red before the
change, the channel-name rows are green either way).

Exclusions are read by two matchers: `parseKw()`/`exclOk()` for the lines as the user wrote them, and
`canonicalRule()`/`rsExcl()` for the canonical lines the app sends with `kwp=1`. They must give the same answer for
the same list - a keyword plus its exclusions has one meaning, not two. They did not: `canonicalRule()` kept the
space after `!=`, so `lofi != lofi girl` excluded nothing on the app's own path while the same line worked on the
other one. Fixed 2026-12-17; `tools/exclusion-parity-test.js` runs in the node suite and holds the invariant. Add any
new keyword syntax to BOTH matchers, and to that test.
