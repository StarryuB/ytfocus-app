# Synthetic signed-in Home / Subscriptions: what is real, what is not

No capture of a signed-in Home or Subscriptions page exists in the repo (tools/capture-signedin.mjs can take one; see tools/capture-home.md). Until then these fixtures stand in. Files are in `tests/fixtures/synthetic-home/` and all say `synthetic` in their name.

| File | Used by |
| --- | --- |
| synthetic-home.mjs, home-synthetic.json, subscriptions-synthetic.json, synthetic-cases.json | synthetic-home-test.mjs (DOM), SyntheticHomeParityTest.kt (JSON) |
| synthetic-subs-shelves.mjs, subscriptions-shelves-synthetic.json, subs-shelves-cases.json | synthetic-subs-shelves-test.mjs, SyntheticSubsShelvesTest.kt |
| synthetic-home-oracle.mjs, home-oracle-synthetic.json, subscriptions-oracle-synthetic.json, home-oracle-cases.json | synthetic-home-oracle-test.mjs, SyntheticHomeOracleTest.kt |

Each case table is one expectation for both layers. The JSON files are generated from the .mjs builder; the node tests fail if a committed file differs from the builder.

## Evidence per shape

| Shape | Evidence |
| --- | --- |
| videoWithContextRenderer title/shortBylineText, shortsLockupViewModel, richShelfRenderer, richSectionRenderer | videoWithContextRenderer and shortsLockupViewModel are real in m.youtube.com search/watch captures; richShelfRenderer has no instance in any real capture; richSectionRenderer is real as the search-bar section of the anonymous home.html.gz, not in search/watch. All four are inline in SignedInJsonTest.kt. In a signed-in Home/Subs feed only synthetic. |
| lockupViewModel as a video in a feed | Real in watch, channel and playlist captures (99 video lockups in real-ch-MKBHD alone; also 3Blue1Brown, chv/desk MKBHD, playlist-m pages, api-desk-next). No /results capture has one. The field layout here (title.content, metadataRows) is a reduction. The DOM side has NO markup for it: the lockup row is JSON-only. |
| continuationItemRenderer | Real shape (Search captures); the token is "x". DOM: ytm-continuation-item-renderer exists in m-search.html.gz. |
| ytm-rich-item-renderer > ytm-media-item card | Real card markup (layer-parity, containers tests). |
| ytm-rich-section-renderer + ytm-reel-shelf-renderer | Section tag is real (home.html.gz, empty anonymous Home); the reel shelf tag is real in watch.html.gz. A section header `<h2>` inside the section is a guess. |
| ytm-feed-filter-chip-bar-renderer | Real in channel-videos fixtures; on Home only by the css rule. |
| Posts (backstagePostThreadRenderer, ytm-backstage-post-thread-renderer) | Synthetic only. No fixture has it. |
| Live now, Continue watching, Members only shelves | Synthetic titles on ordinary videos. No fixture has them. |
| ytm-compact-playlist-renderer in a feed | Tag is real (filters.json containers, PLAYLIST_CARDS in injection.js). The card markup and JSON here are SYNTHETIC: no Home or Subscriptions feed fixture has a card (real compactPlaylistRenderer instances exist only in the mob-channel and m-search captures, 8 and 7), and watch-initialdata-renderers.json only COUNTS compactPlaylistRenderer (4), no instance. Fields are a reduction of what JsonFilter reads. |
| ytm-playlist-renderer, grid playlist, playlist lockup | No fixture has the DOM markup (0 ytm-playlist-renderer or grid playlist tags): not covered in the DOM layer (no invented selectors). The gridPlaylistRenderer JSON key is real in the real-ch-3Blue1Brown channel capture. |
| data-style="SHORTS" overlay inside a /watch link | Synthetic (from public filter lists); no fixture. |

## Layer facts these tables pin

- A shelf whose cards the filter all hid disappears with its title in both layers (JSON: isEmptiedSection; DOM: scanEmptied). A shelf that was empty to begin with stays.
- The wrapper of a hidden playlist card is hidden too (firstItemIsPlaylist), like the Shorts wrapper.
- There is no hidePosts option; Posts are never hidden or keyword-judged.
- The Home filter row is hidden by css only (JSON has no rule).
- JSON expectations come from reading JsonFilter; they are now run on rig-a through kotlinc (no gradle): SyntheticHomeParityTest green, 2/2 at 442ff033.
