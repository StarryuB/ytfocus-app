// SYNTHETIC signed-in Home / Subscriptions "oracle": one case table for the JSON layer (SyntheticHomeOracleTest.kt, NOT RUN) and the DOM layer (synthetic-home-oracle-test.mjs).
// Shapes follow real captures: richItemRenderer + videoWithContextRenderer/lockupViewModel, richSectionRenderer > richShelfRenderer, shortsLockupViewModel, continuationItemRenderer.
// What is real and what is only synthetic: docs/SYNTHETIC-SIGNEDIN.md.
const run = t => ({ runs: [{ text: t }] });
const vid = ([id, t, c]) => ({ richItemRenderer: { content: { videoWithContextRenderer: { videoId: id, title: run(t), shortBylineText: run(c) } } } });
const lockup = ([id, t, c]) => ({ richItemRenderer: { content: { lockupViewModel: { contentId: id, contentType: 'LOCKUP_CONTENT_TYPE_VIDEO', metadata: { lockupMetadataViewModel: { title: { content: t }, metadata: { contentMetadataViewModel: { metadataRows: [{ metadataParts: [{ text: { content: c } }] }] } } } } } } } });
const short = id => ({ richItemRenderer: { content: { shortsLockupViewModel: { entityId: 'shorts-shelf-item-' + id, overlayMetadata: { primaryText: { content: 'a short ' + id } } } } } });
const shelf = (title, items) => ({ richSectionRenderer: { content: { richShelfRenderer: { title: run(title), contents: items } } } });
const cont = { continuationItemRenderer: { trigger: 'CONTINUATION_TRIGGER_ON_ITEM_SHOWN', continuationEndpoint: { continuationCommand: { token: 'x' } } } };
// [kind, id, title, channel]  kind: v video, k lockup (JSON only), s short
export const PAGE = [
  { shelf: null, items: [['v', 'v1', 'Piano lesson', 'Music Chan']] },
  { shelf: 'Prank compilations', items: [['v', 'v2', 'Prank one', 'Fun Chan'], ['v', 'v3', 'Prank two', 'Fun Chan']] },
  { shelf: 'Shorts', items: [['s', 's1'], ['s', 's2']] },
  { shelf: null, items: [['v', 'v4', 'Cooking pasta', 'Chef'], ['k', 'k1', 'Prank lockup', 'Lock Chan']] },
];
const ALL = ['v1', 'v2', 'v3', 's1', 's2', 'v4', 'k1'];
const DOM_ALL = ALL.filter(x => x !== 'k1');   // the lockup has no DOM markup here (see doc)
export const CASES = [
  { name: 'no filters', cfg: { hideShorts: false }, kept: ALL, domKept: DOM_ALL, shelves: ['Prank compilations', 'Shorts'] },
  { name: 'keyword prank: the Prank shelf is emptied and disappears with its title', cfg: { hideShorts: false, keywords: ['prank'] }, kept: ['v1', 's1', 's2', 'v4'], domKept: ['v1', 's1', 's2', 'v4'], shelves: ['Shorts'] },
  { name: 'channel Chef', cfg: { hideShorts: false, hideChannels: ['Chef'] }, kept: ['v1', 'v2', 'v3', 's1', 's2', 'k1'], domKept: ['v1', 'v2', 'v3', 's1', 's2'], shelves: ['Prank compilations', 'Shorts'] },
  { name: 'hideShorts removes the Shorts shelf and its title', cfg: { hideShorts: true }, kept: ['v1', 'v2', 'v3', 'v4', 'k1'], domKept: ['v1', 'v2', 'v3', 'v4'], shelves: ['Prank compilations'] },
  { name: 'everything', cfg: { hideShorts: true, keywords: ['prank'], hideChannels: ['Chef'] }, kept: ['v1'], domKept: ['v1'], shelves: [] },
];
const jItem = i => i[0] === 'v' ? vid(i.slice(1)) : i[0] === 'k' ? lockup(i.slice(1)) : short(i[1]);
const body = () => PAGE.flatMap(g => g.shelf ? [shelf(g.shelf, g.items.map(jItem))] : g.items.map(jItem)).concat([cont]);
export const homeOracleJson = () => ({ contents: { singleColumnBrowseResultsRenderer: { tabs: [{ tabRenderer: { content: { richGridRenderer: { contents: body() } } } }] } } });
export const subsOracleJson = () => ({ contents: { singleColumnBrowseResultsRenderer: { tabs: [{ tabRenderer: { content: { sectionListRenderer: { contents: [{ itemSectionRenderer: { contents: body() } }] } } } }] } } });
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const dItem = i => i[0] === 'v' ? `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=${i[1]}"><h3 class="media-item-headline">${esc(i[2])}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${esc(i[3])}</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>`
  : i[0] === 's' ? `<ytm-shorts-lockup-view-model><a href="/shorts/${i[1]}"><span>a short ${i[1]}</span></a></ytm-shorts-lockup-view-model>` : '';
const dBody = () => PAGE.map(g => g.shelf ? `<ytm-rich-section-renderer><div class="shelf-header"><h2>${esc(g.shelf)}</h2></div>${g.items.map(dItem).join('')}</ytm-rich-section-renderer>` : g.items.map(dItem).join('')).join('') + '<ytm-continuation-item-renderer id="cont"></ytm-continuation-item-renderer>';
export const homeOracleHtml = () => `<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="home"><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>${dBody()}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`;
export const subsOracleHtml = () => `<!doctype html><html><head></head><body><ytm-app><ytm-browse page-subtype="subscriptions"><ytm-single-column-browse-results-renderer><ytm-section-list-renderer><ytm-item-section-renderer>${dBody()}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`;
