/* The three YouTube SPA event names come from filters.json (selectors.events) and fall back to the built-in list.
   Two things must hold, and this test is the reason the change cannot leave the app deaf to navigation:
     1. a filters.json WITHOUT the key: the script still listens to the built-in names and still reacts to them;
     2. a filters.json WITH the key: the script listens to the names it is given, and reacts to those.
   Real fixture tests/dom-regression/fixtures/m-search.html.gz; the selectors object is filters.json's own, with the
   events group removed or replaced for the two cases.
   Usage: NODE_PATH=<jsdom> node tools/events-config-test.js */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const full = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors;
const html = zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-regression/fixtures/m-search.html.gz'))).toString('utf8');
const CFG = { keywords: ['roblox'], showKeywords: [], showOnChannels: false, hideShorts: true };
const BUILT_IN = { navigateFinish: 'yt-navigate-finish', pageDataUpdated: 'yt-page-data-updated', navigationStart: 'yt-navigation-start' };
let bad = 0;
const t = (n, v) => { console.log((v ? 'PASS ' : 'FAIL ') + n); if (!v) bad++; };

function load(selectors) {
  const dom = new JSDOM(html, { url: 'https://m.youtube.com/results?search_query=test', runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: new VirtualConsole() });
  const w = dom.window, d = w.document;
  const names = [];
  const orig = w.addEventListener.bind(w);
  w.addEventListener = function (type) { names.push(String(type)); return orig.apply(null, arguments); };
  w.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(selectors)).replace('__YTF_CONFIG__', JSON.stringify(CFG)));
  w.addEventListener = orig;
  const reacts = (name) => {
    d.documentElement.removeAttribute('data-ytf-page');
    try { w.dispatchEvent(new w.Event(name)); } catch (e) { return false; }
    return d.documentElement.getAttribute('data-ytf-page') !== null;
  };
  return { w, d, names, reacts };
}

/* 1. no events key: an older list, which must not be able to stop the filter from following navigation */
const noKey = Object.assign({}, full); delete noKey.events;
const a = load(noKey);
t('no events key: listens to the built-in navigate-finish', a.names.indexOf(BUILT_IN.navigateFinish) !== -1);
t('no events key: listens to the built-in page-data-updated', a.names.indexOf(BUILT_IN.pageDataUpdated) !== -1);
t('no events key: listens to the built-in navigation-start', a.names.indexOf(BUILT_IN.navigationStart) !== -1);
t('no events key: still reacts to the built-in navigate-finish', a.reacts(BUILT_IN.navigateFinish));
t('no events key: still filters on the page it loaded', a.d.querySelectorAll('.ytf-keyword-hidden').length > 0 || a.d.querySelectorAll('[data-ytf-auto="1"]').length > 0);

/* 2. the shipped key: the script uses exactly what the list names */
const shipped = load(full);
t('shipped filters.json carries the three event names', !!full.events && full.events.navigateFinish === BUILT_IN.navigateFinish && full.events.pageDataUpdated === BUILT_IN.pageDataUpdated && full.events.navigationStart === BUILT_IN.navigationStart);
t('shipped key: listens to the configured names', [full.events.navigateFinish, full.events.pageDataUpdated, full.events.navigationStart].every((n) => shipped.names.indexOf(n) !== -1));

/* 3. a renamed set: a filter list can move the script onto new event names without an APK */
const renamed = Object.assign({}, full, { events: { navigateFinish: 'ytf-test-nav-finish', pageDataUpdated: 'ytf-test-data-updated', navigationStart: 'ytf-test-nav-start' } });
const b = load(renamed);
t('renamed: listens to the new names', ['ytf-test-nav-finish', 'ytf-test-data-updated', 'ytf-test-nav-start'].every((n) => b.names.indexOf(n) !== -1));
t('renamed: no longer listens to the old navigate-finish', b.names.indexOf(BUILT_IN.navigateFinish) === -1);
t('renamed: reacts to the new navigate-finish', b.reacts('ytf-test-nav-finish'));

/* 4. a half-filled group: the missing entry falls back, the given one is used */
const half = Object.assign({}, full, { events: { navigateFinish: 'ytf-test-only-this' } });
const c = load(half);
t('half-filled: uses the given name', c.names.indexOf('ytf-test-only-this') !== -1);
t('half-filled: falls back for page-data-updated', c.names.indexOf(BUILT_IN.pageDataUpdated) !== -1);
t('half-filled: falls back for navigation-start', c.names.indexOf(BUILT_IN.navigationStart) !== -1);

console.log(bad ? 'FAIL events-config ' + bad : 'PASS events-config');
process.exit(bad ? 1 : 0);
