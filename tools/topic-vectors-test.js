// JS side of the shared topic vectors (tests/fixtures/topic-vectors.json). Kotlin: TopicVectorsTest reads the same file.
// (1) norm vectors on the real injection.js norm; (2) each scenario: topics compiled the way Topics.compile does (enabled hide topics -> keywords + hideChannels,
// enabled show-only topics -> showKeywords + showChannels), the REAL injection.js in jsdom hides cards; the hidden set must equal the file's.
// Run: NODE_PATH=... node tools/topic-vectors-test.js
const fs = require('fs'), path = require('path');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors);
const V = JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures/topic-vectors.json'), 'utf8'));
let fail = 0;
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {norm};')();
for (const v of V.norm) { const got = E.norm(v.in); if (got !== v.out) { fail++; console.log('FAIL norm ' + JSON.stringify(v.in) + ' got=' + JSON.stringify(got) + ' want=' + JSON.stringify(v.out)); } }
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const html = '<body><ytm-section-list-renderer><ytm-item-section-renderer>' + V.cards.map((c, i) => `<ytm-video-with-context-renderer class="item adaptive-feed-item" id="c${i}"><ytm-media-item><div class="media-item-details"><div class="media-item-info"><div class="media-item-metadata"><a href="/watch?v=x${i}"><h3 class="media-item-headline"><span role="text">${esc(c.title)}</span></h3><div><ytm-badge-and-byline-renderer><span class="ytmBadgeAndBylineRendererItemByline"><span>${esc(c.channel)}</span></span></ytm-badge-and-byline-renderer></div></a></div></div></div></ytm-media-item></ytm-video-with-context-renderer>`).join('') + '</ytm-item-section-renderer></ytm-section-list-renderer></body>';
const compile = topics => {
  const on = topics.filter(t => t.enabled), hide = on.filter(t => !t.show), show = on.filter(t => t.show);
  const fl = l => [].concat.apply([], l);
  return { keywords: fl(hide.map(t => t.keywords)), hideChannels: fl(hide.map(t => t.channels)), showKeywords: fl(show.map(t => t.keywords)), showChannels: fl(show.map(t => t.channels)) };
};
async function run(cfg, url) {
  const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(src.replace('__YTF_SELECTORS__', () => sel).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ showOnChannels: false, hideShorts: false }, cfg))));
  await new Promise(r => setTimeout(r, 500));
  const h = V.cards.map((c, i) => dom.window.document.getElementById('c' + i).classList.contains('ytf-keyword-hidden'));
  dom.window.close();
  return h.map((x, i) => x ? i : -1).filter(i => i >= 0);
}
(async () => {
  for (const s of V.scenarios) {
    const got = await run(compile(s.topics), s.exempt ? 'https://m.youtube.com/feed/library' : 'https://m.youtube.com/results?search_query=x');
    if (JSON.stringify(got) !== JSON.stringify(s.hidden)) { fail++; console.log('FAIL scenario "' + s.name + '" JS hides ' + JSON.stringify(got) + ' want ' + JSON.stringify(s.hidden)); }
  }
  console.log('topic-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.norm.length + ' norm, ' + V.scenarios.length + ' scenarios)');
  process.exit(fail ? 1 : 0);
})();
