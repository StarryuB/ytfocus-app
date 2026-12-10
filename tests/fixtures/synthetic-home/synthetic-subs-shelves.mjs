// SYNTHETIC Subscriptions page with the shelf variants: Shorts, Posts, Latest posts, Live now, Continue watching, Members only, playlist.
// No capture of a signed-in Subscriptions page exists; shapes follow synthetic-home.mjs (see there). One case table drives both layers:
// JSON layer: SyntheticSubsShelvesTest.kt (NOT RUN). DOM layer: tests/dom-regression/synthetic-subs-shelves-test.mjs.
// There is NO hidePosts option and no rule for Posts / Live now / Continue watching / Members only in either layer (see KNOWN below):
// the table pins what the code does today, so a later rule shows up as a changed row instead of passing silently.
const run = t => ({ runs: [{ text: t }] });
const vid = ([id, t, c]) => ({ richItemRenderer: { content: { videoWithContextRenderer: { videoId: id, title: run(t), shortBylineText: run(c) } } } });
const post = ([id, t]) => ({ richItemRenderer: { content: { backstagePostThreadRenderer: { post: { backstagePostRenderer: { postId: id, contentText: run(t) } } } } } });
const pl = ([id, t]) => ({ richItemRenderer: { content: { compactPlaylistRenderer: { playlistId: id, title: run(t) } } } });
const short = id => ({ richItemRenderer: { content: { shortsLockupViewModel: { entityId: 'shorts-shelf-item-' + id, overlayMetadata: { primaryText: { content: 'a short ' + id } } } } } });
const section = (title, kind, items) => ({ richSectionRenderer: { content: { richShelfRenderer: { title: run(title), contents: items } } }, _kind: kind });
export const SHELVES = [
  { title: 'Continue watching', kind: 'video', items: [['c1', 'Piano part two', 'Music Chan']] },
  { title: 'Live now', kind: 'video', items: [['l1', 'Live prank stream', 'Fun Chan']] },
  { title: 'Posts', kind: 'post', items: [['p1', 'Prank announcement from the channel']] },
  { title: 'Latest posts', kind: 'post', items: [['p2', 'Weekend update']] },
  { title: 'Members only', kind: 'video', items: [['m1', 'Members lesson', 'Chill Chan']] },
  { title: 'Playlists', kind: 'playlist', items: [['pl1', 'Study playlist']] },
  { title: 'Shorts', kind: 'short', items: ['s1'] },
];
// kept = ids in document order, same for both layers (keptDom may override if a layer ever differs; see KNOWN).
const ALL = ['c1', 'l1', 'p1', 'p2', 'm1', 'pl1', 's1'];
export const CASES = [
  { name: 'nothing hidden', cfg: { hideShorts: false, hidePlaylist: false }, kept: ALL },
  { name: 'hideShorts removes the Shorts shelf only', cfg: { hideShorts: true, hidePlaylist: false }, kept: ALL.filter(x => x !== 's1') },
  { name: 'hidePlaylist removes the playlist item', cfg: { hideShorts: false, hidePlaylist: true }, kept: ALL.filter(x => x !== 'pl1') },
  { name: 'keyword prank hides the live video, NOT the post that says prank', cfg: { hideShorts: false, hidePlaylist: false, keywords: ['prank'] }, kept: ALL.filter(x => x !== 'l1') },
  { name: 'all three', cfg: { hideShorts: true, hidePlaylist: true, keywords: ['prank'] }, kept: ['c1', 'p1', 'p2', 'm1'] },
];
export const KNOWN = [
  'hidePlaylist: JSON removes compactPlaylistRenderer; the DOM layer hides ytm/ytd-compact-playlist-renderer cards (injection.js scanCard) except on Library pages (LIB_RE) and a watch opened from Library, same exemption as the JSON side. Playlist lockups (yt-lockup-view-model) and ytm-playlist-renderer are NOT covered in the DOM: no real fixture has them.',
  'No hidePosts option: Posts and Latest posts are never hidden (JSON: no rule; DOM: ytm-backstage-post-thread-renderer is not a container). Keyword never judges a post.',
  'No rule for Live now, Continue watching, Members only shelves: their videos are ordinary videos (keyword and channel rules apply, nothing else).',
  'hideInaptShelves (off by default) matches by title; none of these English titles is in its list.',
];
const items = () => SHELVES.flatMap(s => s.items.map(i => s.kind === 'video' ? vid(i) : s.kind === 'post' ? post(i) : s.kind === 'playlist' ? pl(i) : short(i)));
export const subsShelvesJson = () => ({ contents: { singleColumnBrowseResultsRenderer: { tabs: [{ tabRenderer: { content: { richGridRenderer: { contents: SHELVES.map(s => section(s.title, s.kind, s.items.map(i => s.kind === 'video' ? vid(i) : s.kind === 'post' ? post(i) : s.kind === 'playlist' ? pl(i) : short(i)))).map(x => { delete x._kind; return x; }) } } } }] } } });
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const dom = (kind, i) => kind === 'video' ? `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${i[0]}"><h3 class="media-item-headline">${esc(i[1])}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${esc(i[2])}</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>`
  : kind === 'post' ? `<ytm-backstage-post-thread-renderer><a href="/post/${i[0]}"><span>${esc(i[1])}</span></a></ytm-backstage-post-thread-renderer>`
  : kind === 'playlist' ? `<ytm-rich-item-renderer><ytm-compact-playlist-renderer><a href="/playlist?list=${i[0]}"><h3 class="media-item-headline">${esc(i[1])}</h3></a></ytm-compact-playlist-renderer></ytm-rich-item-renderer>`
  : `<ytm-shorts-lockup-view-model><a href="/shorts/${i}"><span>a short ${i}</span></a></ytm-shorts-lockup-view-model>`;
export const subsShelvesHtml = () => `<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="subscriptions"><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>${SHELVES.map(s => `<ytm-rich-section-renderer><div class="shelf-header"><h2>${esc(s.title)}</h2></div>${s.kind === 'short' ? '<ytm-reel-shelf-renderer>' : ''}${s.items.map(i => dom(s.kind, i)).join('')}${s.kind === 'short' ? '</ytm-reel-shelf-renderer>' : ''}</ytm-rich-section-renderer>`).join('')}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`;
