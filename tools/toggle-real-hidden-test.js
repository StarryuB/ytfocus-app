/* The toggles that hid nothing on the mobile site now hide the element the page really ships, counted before and after
   on committed captures (tests/dom-regression/fixtures), not on a selector match.
   Why this test exists: tools/toggle-effect-test.js builds its element FROM the toggle's own first selector, so it stays
   green when YouTube renames a tag and the rule stops matching anything. That is how hideMixes, hideSidebar,
   hideDescription and hidePlaylist were all green while hiding nothing on m.youtube.com (measured 2026-12-12).
   Each case below loads a real capture, counts the elements the rule should hide while the page is visible, adds the
   toggle's html class, and counts again. "Visible" is getComputedStyle().display !== 'none', so the CSS has to do the work.
   Run: node tools/toggle-real-hidden-test.js */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM, VirtualConsole } = require(process.env.JSDOM_PATH || 'jsdom');
const root = path.join(__dirname, '..');
const css = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.css'), 'utf8');

function load(rel) {
  let b = fs.readFileSync(path.join(root, rel));
  if (rel.endsWith('.gz')) b = zlib.gunzipSync(b);
  const dom = new JSDOM(b.toString(), { pretendToBeVisual: true, virtualConsole: new VirtualConsole() });
  const d = dom.window.document;
  /* The capture carries YouTube's own stylesheets, and they hide two of the nodes this test is about: the SSR
     ytm-crawler-description computes to none, and on the playlist capture ytm-app itself computes to none. This test asks
     whether OUR rule hides the element, so the page's own <style> and <link rel=stylesheet> come out first. Inline style
     attributes stay as captured. */
  for (const el of [...d.querySelectorAll('style, link[rel="stylesheet"]')]) el.remove();
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  const visible = sel => { let n = 0; for (const el of d.querySelectorAll(sel)) if (dom.window.getComputedStyle(el).display !== 'none') n++; return n; };
  return { d, visible };
}
let bad = 0, n = 0;
const t = (name, v) => { n++; console.log((v ? 'PASS ' : 'FAIL ') + name); if (!v) bad++; };

const WATCH = 'tests/dom-regression/fixtures/watch.html.gz';
const COL = 'ytm-single-column-watch-next-results-renderer';
const LIST = 'ytm-single-column-watch-next-results-renderer [section-identifier="related-items"]';
const DESC = 'ytm-crawler-description';
const PANEL = 'ytm-app > panel-container';

/* 1. hideSidebar hides the whole mobile column, and nothing else on the page */
{
  const p = load(WATCH);
  const col = p.visible(COL), desc = p.visible(DESC);
  t('watch capture: the mobile column is visible before the toggle (' + col + ')', col > 0);
  t('watch capture: the description host is visible before the toggle (' + desc + ')', desc > 0);
  p.d.documentElement.classList.add('ytf-hide-sidebar');
  const colAfter = p.visible(COL), descAfter = p.visible(DESC);
  t('hideSidebar hides the whole column (' + col + ' -> ' + colAfter + ')', colAfter === 0);
  t('hideSidebar leaves the description host alone (' + desc + ' -> ' + descAfter + ')', descAfter === desc);
}

/* 2. hideRecommended hides only the list inside the column, so the two toggles no longer cover the same element */
{
  const p = load(WATCH);
  const list = p.visible(LIST), col = p.visible(COL);
  p.d.documentElement.classList.add('ytf-hide-recommended');
  const listAfter = p.visible(LIST), colAfter = p.visible(COL);
  t('hideRecommended hides the list inside the column (' + list + ' -> ' + listAfter + ')', list > 0 && listAfter === 0);
  t('hideRecommended leaves the column itself visible (' + col + ' -> ' + colAfter + ')', col > 0 && colAfter === col);
}

/* 3. hideDescription hides the description host the mobile page uses */
{
  const p = load(WATCH);
  const desc = p.visible(DESC), col = p.visible(COL);
  p.d.documentElement.classList.add('ytf-hide-description');
  const descAfter = p.visible(DESC), colAfter = p.visible(COL);
  t('hideDescription hides ytm-crawler-description (' + desc + ' -> ' + descAfter + ')', desc > 0 && descAfter === 0);
  t('hideDescription leaves the column visible (' + col + ' -> ' + colAfter + ')', col > 0 && colAfter === col);
}

/* 4. hidePlaylist hides the panel host. Both captures carry the host, but on watch-playlist-hydrated the whole column
   sits inside a div the page itself gives display:none, so the counts there are the page's, not the toggle's; the plain
   watch capture is the one where the host is visible. The panel's contents stay unmeasured: it is empty until opened. */
{
  const p = load(WATCH);
  const panel = p.visible(PANEL), col = p.visible(COL);
  t('watch capture: the panel host is visible before the toggle (' + panel + ')', panel > 0);
  p.d.documentElement.classList.add('ytf-hide-playlist');
  const panelAfter = p.visible(PANEL), colAfter = p.visible(COL);
  t('hidePlaylist hides panel-container (' + panel + ' -> ' + panelAfter + ')', panelAfter === 0);
  t('hidePlaylist leaves the column visible (' + col + ' -> ' + colAfter + ')', col > 0 && colAfter === col);
}

/* 5. with no toggle class the same elements are all visible: the counts above are the CSS, not the fixture */
{
  const p = load(WATCH);
  t('no toggle on: column, list and description are all visible', p.visible(COL) > 0 && p.visible(LIST) > 0 && p.visible(DESC) > 0);
}

if (bad) { console.log('FAILED ' + bad + ' of ' + n); process.exit(1); }
console.log('PASS toggle-real-hidden (' + n + ' checks)');
