// Pins for the row kinds that exist in the REAL captures (see home-shelf-survey.mjs for the full table): which kinds each flag hides and which it must keep.
// Cell = [hidden, total] of elements of that tag (self or ancestor carries ytf-keyword-hidden / ytf-inapt-hidden). Real capture of a signed-in Home / Subscriptions / Trending / Library / History does not exist:
// home and subscriptions are anonymous, Trending / Library / History have no capture, so those pages are NOT covered here (see report). Run: node home-shelf-pins-test.mjs
import { readFileSync } from 'node:fs'; import { gunzipSync } from 'node:zlib';
import { PAGES, survey } from './home-shelf-survey.mjs';
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
const P = Object.fromEntries(PAGES.map(([n, f, u]) => [n, [f, u]])); const cache = {};
const get = async (page, cn, cfg) => cache[page + cn] || (cache[page + cn] = await survey(P[page][0], P[page][1], cfg));
const ALL = { hideShorts: true, hideMixes: true, hidePlaylist: true, hideInaptShelves: true };
const PINS = [
  // [page, config name, config, tag, hidden, total, why]
  ['home', 'all', ALL, 'ytm-rich-section-renderer', 0, 2, 'Home search-entry + nudge sections are kept under every flag'],
  ['home', 'all', ALL, 'ytm-feed-nudge-renderer', 0, 1, '"Try searching to get started" nudge is kept'],
  ['home', 'all', ALL, 'ytm-search-bar-entry-point-view-model', 0, 1, 'search bar entry kept'],
  ['m-search', 'off', {}, 'ytm-shorts-lockup-view-model', 0, 12, 'no flag: Shorts stay'],
  ['m-search', 'shorts', { hideShorts: true }, 'ytm-shorts-lockup-view-model', 12, 12, 'hideShorts hides every Shorts lockup'],
  ['m-search', 'shorts', { hideShorts: true }, 'yt-shelf-header-layout', 1, 1, 'hideShorts: the header "Latest from ..." of an emptied Shorts shelf goes too (no orphan title)'],
  ['m-search', 'shorts', { hideShorts: true }, 'ytm-compact-radio-renderer', 0, 1, 'hideShorts keeps the Mix card'],
  ['m-search', 'shorts', { hideShorts: true }, 'ytm-media-item', 0, 19, 'hideShorts keeps video cards'],
  ['m-search', 'mixes', { hideMixes: true }, 'ytm-compact-radio-renderer', 1, 1, 'hideMixes hides the Mix card'],
  ['m-search', 'mixes', { hideMixes: true }, 'ytm-shorts-lockup-view-model', 0, 12, 'hideMixes keeps Shorts'],
  ['m-search', 'mixes', { hideMixes: true }, 'ytm-media-item', 1, 19, 'hideMixes hides only the Mix wrapper item (1 of 19)'],
  ['m-search', 'playlist', { hidePlaylist: true }, 'ytm-compact-radio-renderer', 0, 1, 'hidePlaylist does not hide a Mix'],
  ['m-search', 'inapt', { hideInaptShelves: true }, 'yt-shelf-header-layout', 1, 1, '"Latest from <channel>" shelf is an inapt shelf: header hidden'],
  ['m-search', 'inapt', { hideInaptShelves: true }, 'ytm-shorts-lockup-view-model', 4, 12, 'inapt hides the 4 Shorts inside that shelf only'],
  ['m-search', 'all', ALL, 'ytm-media-item', 1, 19, 'all flags: only the Mix item is hidden among video cards'],
  ['search', 'shorts', { hideShorts: true }, 'ytm-shorts-lockup-view-model', 8, 8, 'hideShorts: all 8 Shorts lockups'],
  ['search', 'all', ALL, 'ytm-media-item', 0, 18, 'all flags keep every video card'],
  ['search', 'all', ALL, 'ytm-universal-watch-card-renderer', 0, 1, 'watch card kept under every flag (only its Mix hero goes, as JsonFilter drops only the callToAction hero)'],
  ['search', 'all', ALL, 'ytm-watch-card-hero-video-renderer', 1, 1, 'hideMixes hides the Mix hero of the watch card (RD id in its link, the same hero JsonFilter drops)'],
  ['search', 'mixes', { hideMixes: true }, 'ytm-watch-card-hero-video-renderer', 1, 1, 'hideMixes alone hides the Mix hero'],
  ['search', 'shorts', { hideShorts: true }, 'ytm-watch-card-hero-video-renderer', 0, 1, 'hideShorts keeps the Mix hero'],
  ['search', 'off', {}, 'ytm-watch-card-hero-video-renderer', 0, 1, 'no flag: the Mix hero stays'],
  ['search', 'all', ALL, 'ytm-horizontal-card-list-renderer', 0, 1, '"Albums" card list is not an inapt shelf: kept'],
  ['search', 'all', ALL, 'ytm-search-refinement-card-renderer', 0, 2, 'refinement cards kept without a keyword'],
  ['watch', 'all', ALL, 'ytm-media-item', 0, 12, 'related videos kept under every flag'],
  ['watch', 'all', ALL, 'ytm-companion-slot', 0, 1, 'companion (ad) slot: no JS rule, kept'],
  ['watch', 'all', ALL, 'ytm-item-section-renderer', 0, 2, 'item sections kept'],
  ['channel-videos', 'all', ALL, 'ytm-rich-item-renderer', 0, 30, 'channel videos grid: all kept under every flag'],
  ['channel-shorts', 'shorts', { hideShorts: true }, 'ytm-rich-item-renderer', 36, 36, 'channel Shorts tab: every item hidden by hideShorts'],
  ['channel-shorts', 'mixes', { hideMixes: true }, 'ytm-rich-item-renderer', 0, 36, 'hideMixes keeps channel Shorts'],
  ['desktop-lockups', 'playlist', { hidePlaylist: true }, 'yt-lockup-view-model', 26, 26, 'desktop playlist lockups hidden by hidePlaylist'],
  ['desktop-lockups', 'mixes', { hideMixes: true }, 'yt-lockup-view-model', 0, 26, 'hideMixes keeps playlist lockups'],
  ['desktop-lockups', 'shorts', { hideShorts: true }, 'yt-lockup-view-model', 0, 26, 'hideShorts keeps playlist lockups'],
  ['desktop-lockups', 'inapt', { hideInaptShelves: true }, 'yt-lockup-view-model', 0, 26, 'inapt keeps playlist lockups'],
  // Watch / Shorts / channel sweep (lane/watch-and-shorts-real-markup-sweep): every full-page REAL capture. NO capture exists for the channel
  // Live tab, the Community tab, or a mobile Playlists tab; the wire/*.html.gz captures are pre-JS payloads (content in ytInitialData, no rendered rows).
  ['watch-mix-mobile', 'off', {}, 'ytm-shorts-lockup-view-model', 0, 6, 'no flag: Shorts of the watch reel shelf stay'],
  ['watch-mix-mobile', 'shorts', { hideShorts: true }, 'ytm-shorts-lockup-view-model', 6, 6, 'hideShorts hides the Shorts of the watch reel shelf'],
  ['watch-mix-mobile', 'shorts', { hideShorts: true }, 'ytm-reel-shelf-renderer', 1, 1, 'hideShorts: the emptied watch reel shelf goes with its cards (JsonFilter drops reelShelfRenderer whole)'],
  ['watch-mix-mobile', 'shorts', { hideShorts: true }, 'ytm-media-item', 0, 12, 'hideShorts keeps related videos on a Mix watch'],
  ['watch-mix-mobile', 'mixes', { hideMixes: true }, 'ytm-media-item', 0, 12, 'hideMixes keeps the Mix watch page and its related videos'],
  ['watch-mix-mobile', 'all', ALL, 'ytm-reel-shelf-renderer', 1, 1, 'all: reel shelf hidden (its Shorts are)'],
  ['watch-live-mobile', 'all', ALL, 'ytm-media-item', 0, 6, 'live watch: related videos kept under every flag'],
  ['watch-playlist', 'playlist', { hidePlaylist: true }, 'ytm-media-item', 0, 1, 'watch opened from a playlist: hidePlaylist keeps it (watch context)'],
  ['watch-playlist', 'all', ALL, 'ytm-engagement-panel-section-list-renderer', 0, 1, 'playlist panel kept under every flag'],
  ['watch-mix-desktop', 'all', ALL, 'yt-lockup-view-model', 0, 4, 'desktop Mix watch: the 4 related lockups are videos, kept'],
  ['watch-live-desktop', 'all', ALL, 'ytd-merch-shelf-renderer', 0, 1, 'merch shelf: not one of the 7 sweep flags, kept'],
  ['watch-player-desktop', 'shorts', { hideShorts: true }, 'ytm-shorts-lockup-view-model', 5, 5, 'desktop watch Shorts shelf: v1 lockups hidden'],
  ['watch-player-desktop', 'shorts', { hideShorts: true }, 'ytm-shorts-lockup-view-model-v2', 5, 5, 'desktop watch Shorts shelf: v2 lockups hidden'],
  ['watch-player-desktop', 'shorts', { hideShorts: true }, 'ytd-reel-shelf-renderer', 1, 1, 'desktop watch: emptied reel shelf goes with its Shorts (JSON parity)'],
  ['watch-player-desktop', 'all', ALL, 'yt-lockup-view-model', 0, 20, 'desktop watch related lockups are videos, kept'],
  ['shorts', 'all', ALL, 'ytm-reel-player-overlay-renderer', 0, 1, 'Shorts page: the playing Short UI is never hidden'],
  ['shorts', 'all', ALL, 'yt-reel-player-overlay-view-model', 0, 1, 'Shorts page overlay kept under every flag'],
  ['channel', 'all', ALL, 'ytm-shelf-renderer', 0, 9, 'channel home: the 9 shelves kept under every flag (anonymous capture, no Shorts shelf)'],
  ['channel-videos2', 'all', ALL, 'ytm-rich-item-renderer', 0, 30, 'channel Videos tab: all kept under every flag'],
  ['channel-videos2', 'kw', { keywords: ['lofi', 'blender', 'the'] }, 'ytm-rich-item-renderer', 12, 30, 'keywords hide the 12 title matches (a channel own tab does not print the channel name on its cards)'],
];
for (const [page, cn, cfg, tag, h, t, why] of PINS) { const r = (await get(page, cn, cfg))[tag] || [0, 0]; check(`${page} [${cn}] ${tag} ${h}/${t}: ${why}`, r[0] === h && r[1] === t, `got ${r[0]}/${r[1]}`); }
// subscriptions real capture is anonymous: nothing to hide, nothing may be hidden
{ /* the pin is vacuous on an empty result, so pin the capture's own claim first: a real, parsed page shell (pivot bar) and no feed rows at all */
  const raw = readFileSync(new URL('./fixtures/' + P.subscriptions[0], import.meta.url)); const html = (raw[0] === 0x1f && raw[1] === 0x8b ? gunzipSync(raw) : raw).toString('utf8');
  check('subscriptions capture is a parsed page shell (>100 KB, ytm-pivot-bar-renderer)', html.length > 100000 && html.includes('<ytm-pivot-bar-renderer'), String(html.length));
  const ROWS = /<(?:ytm-(?:rich-item|video-with-context|compact-video)-renderer|ytm-media-item|yt-lockup-view-model|ytm-shorts-lockup-view-model)[\s>]/g;   // element opens only: CSS text such as "lazy-list ytm-media-item{" (85 times in home.html.gz) is not a row
  const seen = f => { const b = readFileSync(new URL('./fixtures/' + f, import.meta.url)); return ((b[0] === 0x1f && b[1] === 0x8b ? gunzipSync(b) : b).toString('utf8').match(ROWS) || []).length; };
  check('row detector is not blind: it finds rows in a real capture that has them (channel-videos-real.html.gz)', seen('channel-videos-real.html.gz') > 10, String(seen('channel-videos-real.html.gz')));
  check('subscriptions capture really has no rows (rich-item, video-with-context, compact-video, media-item, lockup elements): the nothing-hidden pin below is not vacuous by accident', (html.match(ROWS) || []).length === 0, String((html.match(ROWS) || []).length));
  const r = await get('subscriptions', 'all', ALL); check('subscriptions (anonymous capture, no rows): nothing hidden under every flag', Object.values(r).every(v => v[0] === 0), JSON.stringify(r)); }
console.log(`ran ${pass + fail} pins: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
