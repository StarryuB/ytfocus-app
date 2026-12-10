// SYNTHETIC Home / Subscriptions pages (no signed-in capture exists). Built from shapes seen in real fixtures:
//  JSON: videoWithContextRenderer / shortsLockupViewModel / richShelfRenderer as in SignedInJsonTest and m-search ytInitialData.
//  DOM : ytm-rich-item-renderer > ytm-media-item card (layer-parity), ytm-reel-shelf-renderer (watch fixture), ytm-feed-filter-chip-bar-renderer (channel-videos fixture).
// One case table drives BOTH layers: the JSON layer (Kotlin SyntheticHomeParityTest, NOT RUN) and the DOM layer (synthetic-home-test.mjs, run).
export const VIDEOS = [
  ['v1', 'Piano lesson for beginners', 'Music Chan'],
  ['v2', 'Prank gone wrong', 'Fun Chan'],
  ['v3', 'Lofi beats to study', 'Chill Chan'],
  ['v4', 'Cooking pasta', 'Chef'],
];
export const SHORTS = ['s1', 's2'];
export const PLAYLISTS = [['pl1', 'Piano playlist', 'Music Chan']];
// kept ids per config, in document order: both layers must agree with this table
export const CASES = [
  { name: 'no filters', cfg: {}, kept: ['v1', 'v2', 's1', 's2', 'pl1', 'v3', 'v4'] },
  { name: 'hideShorts hides the whole Shorts shelf', cfg: { hideShorts: true }, kept: ['v1', 'v2', 'pl1', 'v3', 'v4'] },
  { name: 'keyword prank', cfg: { keywords: ['prank'] }, kept: ['v1', 's1', 's2', 'pl1', 'v3', 'v4'] },
  { name: 'hideShorts + keyword prank + channel Chef', cfg: { hideShorts: true, keywords: ['prank'], hideChannels: ['Chef'] }, kept: ['v1', 'pl1', 'v3'] },
  { name: 'hidePlaylist hides the compact playlist card', cfg: { hidePlaylist: true }, kept: ['v1', 'v2', 's1', 's2', 'v3', 'v4'] },
];
const run = t => ({ runs: [{ text: t }] });
const vJson = ([id, t, c]) => ({ richItemRenderer: { content: { videoWithContextRenderer: { videoId: id, title: run(t), shortBylineText: run(c) } } } });
const shelfJson = { richSectionRenderer: { content: { richShelfRenderer: { title: run('Shorts'), contents: SHORTS.map(id => ({ richItemRenderer: { content: { shortsLockupViewModel: { entityId: 'shorts-shelf-item-' + id, overlayMetadata: { primaryText: { content: 'a short ' + id } } } } } })) } } } };
const plJson = ([id, t, c]) => ({ richItemRenderer: { content: { compactPlaylistRenderer: { playlistId: id, title: run(t), shortBylineText: run(c) } } } });   /* SYNTHETIC: no fixture holds a real compactPlaylistRenderer instance (watch-initialdata-renderers.json only counts it); fields are the ones JsonFilter reads */
const chipJson = { feedFilterChipBarRenderer: { contents: [{ chipCloudChipRenderer: { text: run('All') } }, { chipCloudChipRenderer: { text: run('Music') } }] } };
const items = [vJson(VIDEOS[0]), vJson(VIDEOS[1]), shelfJson, plJson(PLAYLISTS[0]), vJson(VIDEOS[2]), vJson(VIDEOS[3])];
export const homeJson = () => ({ contents: { singleColumnBrowseResultsRenderer: { tabs: [{ tabRenderer: { content: { richGridRenderer: { header: chipJson, contents: items } } } }] } } });
export const subsJson = () => ({ contents: { singleColumnBrowseResultsRenderer: { tabs: [{ tabRenderer: { content: { sectionListRenderer: { contents: [{ itemSectionRenderer: { contents: items.map(x => x.richItemRenderer ? x.richItemRenderer.content : x) } }] } } } }] } } });
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const card = ([id, t, c]) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${id}"><h3 class="media-item-headline">${esc(t)}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${esc(c)}</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>`;
const plCard = ([id, t, c]) => `<ytm-rich-item-renderer><ytm-compact-playlist-renderer><a href="/playlist?list=${id}"><h3 class="media-item-headline">${esc(t)}</h3></a><span class="yt-core-attributed-string">${esc(c)}</span></ytm-compact-playlist-renderer></ytm-rich-item-renderer>`;   /* SYNTHETIC: no real card markup in any fixture; the tag is real (filters.json containers, PLAYLIST_CARDS in injection.js) */
const shelf = `<ytm-rich-section-renderer><ytm-reel-shelf-renderer><h2>Shorts</h2>${SHORTS.map(id => `<ytm-shorts-lockup-view-model><a href="/shorts/${id}"><span>a short ${id}</span></a></ytm-shorts-lockup-view-model>`).join('')}</ytm-reel-shelf-renderer></ytm-rich-section-renderer>`;
const chips = '<ytm-feed-filter-chip-bar-renderer><span>All</span><span>Music</span></ytm-feed-filter-chip-bar-renderer>';
const body = [card(VIDEOS[0]), card(VIDEOS[1]), shelf, plCard(PLAYLISTS[0]), card(VIDEOS[2]), card(VIDEOS[3])].join('');
export const homeHtml = () => `<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="home"><ytm-single-column-browse-results-renderer>${chips}<ytm-rich-grid-renderer>${body}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`;
export const subsHtml = () => `<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="subscriptions"><ytm-single-column-browse-results-renderer><ytm-section-list-renderer><ytm-item-section-renderer>${body.replace(/ytm-rich-item-renderer/g, 'ytm-rich-item-renderer')}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`;
