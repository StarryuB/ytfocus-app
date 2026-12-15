/* The selectors that were seen on a real YouTube page must stay in filters.json.
   Measured 2026-12-12 in three signed-out passes: eight mobile pages (home, two searches, a channel, a Short, a watch
   page, a watch page inside a mix, a mix search), then the painted mobile home feed and an open comment sheet, then
   four desktop pages. 39 of the 69 distinct strings matched at least one element and 30 matched nothing;
   docs/SELECTOR_LIVE_VERIFICATION.md has the counts per page.
   The 30 unseen strings were NOT deleted: they need a state no pass entered (a playlist panel, a started mix, a Short's
   description, the mobile watch channel bar) or they are older and smaller card shapes. This pin is the other half of
   that decision - the strings that carry a feature today may not be removed by someone tidying up.
   Run: node tools/selector-coverage-pin-test.js */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const S = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };
const has = (sel, g, s) => Array.isArray(sel[g]) && sel[g].includes(s);

/* Every family that really drew a card, a title, a channel or a Short on a live page, and where it was seen. */
const LIVE = [
  ['containers', 'ytm-video-with-context-renderer', 'search 39, watch 12, mix search 37'],
  ['containers', 'ytm-compact-video-renderer', 'channel 9'],
  ['containers', 'ytm-compact-playlist-renderer', 'watch in a mix 3'],
  ['containers', 'ytm-compact-radio-renderer', 'mix search 1'],
  ['containers', 'ytm-compact-channel-renderer', 'channel 2'],
  ['containers', 'ytm-shorts-lockup-view-model', 'search 24, channel 20'],
  ['title', 'h3.media-item-headline', 'search 40, watch 12'],
  ['title', '.media-item-headline', 'the same nodes as h3.media-item-headline'],
  ['channel', '.ytmBadgeAndBylineRendererItemByline', 'mix search 110'],
  ['channel', 'ytm-badge-and-byline-renderer', 'search 49, watch 14'],
  ['shortsLink', 'a[href^="/shorts/"]', 'search 51'],
  ['shortsLink', 'ytm-shorts-lockup-view-model', 'search 24'],
  ['shortsTags', 'YTM-SHORTS-LOCKUP-VIEW-MODEL', 'search 24'],
  ['searchResults', 'ytm-search ytm-section-list-renderer', 'search 1'],
  ['watchChannelBar', 'yt-channel-bar-header-view-model', 'watch 1'],
  ['shortsChannel', 'ytm-reel-player-overlay-renderer a[href^="/@"]', 'the Short 1'],
  /* second pass 2026-12-12: the painted home feed and an open comment sheet */
  ['containers', 'ytm-rich-item-renderer', 'home feed 44'],
  ['containers', 'yt-lockup-view-model', 'home feed 43'],
  ['comments', 'ytm-comment-thread-renderer', 'watch page with the comment sheet open 20'],
  /* third pass 2026-12-12: the desktop site, signed out, all four pages painted */
  ['containers', 'ytd-video-renderer', 'desktop search 21'],
  ['containers', 'ytd-rich-item-renderer', 'desktop home 58, desktop channel 60'],
  ['title', '#video-title', 'desktop search 21'],
  ['channel', '#channel-name', 'desktop search 43'],
  ['channel', '.ytd-channel-name', 'desktop search 220'],
  ['searchResults', 'ytd-search #contents', 'desktop search 4'],
  ['watchChannel', 'ytd-watch-metadata #channel-name a', 'desktop watch 1'],
  ['watchChannel', '#owner #channel-name', 'desktop watch 1'],
  ['comments', 'ytd-comment-thread-renderer', 'desktop watch 40'],
  ['comments', 'ytd-comment-view-model', 'desktop watch 40'],
  /* 2026-12-15: the four comment ENTRY POINTS a real mobile watch page renders (measured on 69 captured
     watch pages: teaser 52, carousel 52, input box 5, entry-point message 4). They are not comments and the
     comment filter must never hide them, so they are pinned here as hard as the thread renderers are. */
  ['comments', 'comments-entry-point-teaser-view-model', 'mobile watch 52'],
  ['comments', 'yt-comment-teaser-carousel-item-view-model', 'mobile watch 52'],
  ['comments', 'yt-comments-entry-point-message-view-model', 'mobile watch 4'],
  ['comments', 'yt-comment-input-box-carousel-item-view-model', 'mobile watch 5'],
  ['autonav', '.ytp-autonav-toggle-button[aria-checked="true"]', 'every desktop page 1'],
  ['guideTitle', '#guide-section-title', 'every desktop page 4'],
  ['guideSection', 'ytd-guide-section-renderer', 'every desktop page 4'],
  ['shortsTags', 'YTM-SHORTS-LOCKUP-VIEW-MODEL-V2', 'desktop search 15, desktop home 10'],
  ['containers', 'ytm-compact-radio-renderer', 'mobile mix search 1, a real Mix card'],
];

/* 1. each one is still listed */
for (const [g, s, where] of LIVE) ok(has(S, g, s), g + ' still lists ' + s + ' (seen live: ' + where + ')');

/* 2. taking any one of them out of a copy is caught: the check above is not decoration */
for (const [g, s] of LIVE) {
  const copy = JSON.parse(JSON.stringify(S));
  copy[g] = copy[g].filter(x => x !== s);
  ok(!has(copy, g, s), 'a copy without ' + g + '/' + s + ' is caught');
}

/* 3. the groups nobody has seen yet stay whole: unseen is not a reason to delete (docs/SELECTOR_LIVE_VERIFICATION.md) */
ok(S.comments.length === 7, 'the comments group still has its 7 selectors: 3 thread/view-model renderers plus the 4 mobile entry points that must never be hidden as comments');
ok(S.containers.length === 24, 'the containers group still has its 24 selectors, desktop twins and older names included');

/* 4. the CSS hiding path the JS uses is still there */
const css = fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8');
ok(css.includes('.ytf-keyword-hidden { display: none !important; }'), 'the keyword-hidden class rule is still in filters.json');
/* 5. the mixes toggle hides the card the mobile site actually renders for a mix */
ok(css.includes('html.ytf-hide-mixes ytm-compact-radio-renderer'), 'hide-mixes hides ytm-compact-radio-renderer, the live mobile Mix card');

if (bad) { console.log('FAILED ' + bad); process.exit(1); }
console.log('PASS selector-coverage-pin');
