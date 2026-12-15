/* Menu labels are translated; the switches must not depend on them.
   Every real capture in this repository has an English interface, so this test builds a menu whose labels are Vietnamese:
   "Trang chủ", "Shorts", "Kênh đăng ký" (Subscriptions), "Khám phá" (Explore), "Thịnh hành" (Trending). The element names and
   hrefs are copied from the real desktop capture home-desktop.html.gz (2026-12-14: ytd-mini-guide-entry-renderer with an anchor
   whose href is "/", "/shorts/", "/feed/subscriptions", "/feed/you"); only the label text is hand-written. It is built here, in
   the test, and deliberately not shipped as a file under tests/dom-regression/fixtures: the sweeps count every file there as a
   capture, and a synthetic page would move every "N captures" pin for a page that is not a capture.
   Before this change hide-shorts / hide-explore / hide-subscriptions matched a[title="Shorts"|"Explore"|"Trending"|
   "Subscriptions"], which is the English label, so on a translated interface the page was hidden and the menu entry stayed. The
   rules now key on the anchor href, with the English title kept as a second net.
   Usage: NODE_PATH=<jsdom> node tools/menu-labels-test.js */
const fs = require('fs'), path = require('path');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const css = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.css'), 'utf8');
/* SYNTHETIC, NOT A CAPTURE: a menu with Vietnamese labels. Element names and hrefs follow the real desktop capture. */
const html = `<!DOCTYPE html>
<html><head><title>YouTube</title></head><body>
<ytd-app>
  <ytd-mini-guide-renderer>
    <ytd-mini-guide-entry-renderer id="mini-home"><a href="/" title="Trang chủ">Trang chủ</a></ytd-mini-guide-entry-renderer>
    <ytd-mini-guide-entry-renderer id="mini-shorts"><a href="/shorts/" title="Shorts">Shorts</a></ytd-mini-guide-entry-renderer>
    <ytd-mini-guide-entry-renderer id="mini-subs"><a href="/feed/subscriptions" title="Kênh đăng ký">Kênh đăng ký</a></ytd-mini-guide-entry-renderer>
    <ytd-mini-guide-entry-renderer id="mini-explore"><a href="/feed/explore" title="Khám phá">Khám phá</a></ytd-mini-guide-entry-renderer>
    <ytd-mini-guide-entry-renderer id="mini-trending"><a href="/feed/trending" title="Thịnh hành">Thịnh hành</a></ytd-mini-guide-entry-renderer>
    <ytd-mini-guide-entry-renderer id="mini-you"><a href="/feed/you" title="Bạn">Bạn</a></ytd-mini-guide-entry-renderer>
  </ytd-mini-guide-renderer>
  <ytd-guide-renderer>
    <ytd-guide-entry-renderer id="guide-home"><a href="/" title="Trang chủ">Trang chủ</a></ytd-guide-entry-renderer>
    <ytd-guide-entry-renderer id="guide-shorts"><a href="/shorts/" title="Shorts">Shorts</a></ytd-guide-entry-renderer>
    <ytd-guide-entry-renderer id="guide-subs"><a href="/feed/subscriptions" title="Kênh đăng ký">Kênh đăng ký</a></ytd-guide-entry-renderer>
    <ytd-guide-entry-renderer id="guide-explore"><a href="/feed/explore" title="Khám phá">Khám phá</a></ytd-guide-entry-renderer>
    <ytd-guide-entry-renderer id="guide-trending"><a href="/feed/trending" title="Thịnh hành">Thịnh hành</a></ytd-guide-entry-renderer>
  </ytd-guide-renderer>
  <ytd-browse page-subtype="explore"><div id="browse-body">explore body</div></ytd-browse>
</ytd-app>
</body></html>`;
let bad = 0;
const t = (n, v) => { console.log((v ? 'PASS ' : 'FAIL ') + n); if (!v) bad++; };

function load(classes) {
  const d = new JSDOM(html.replace('</head>', '<style>' + css + '</style></head>'), { runScripts: 'outside-only', virtualConsole: new VirtualConsole() });
  const w = d.window, doc = w.document;
  classes.forEach((c) => doc.documentElement.classList.add(c));
  const hidden = (id) => {
    const el = doc.getElementById(id);
    if (!el) return null;
    for (let e = el; e; e = e.parentElement) {
      const s = w.getComputedStyle(e);
      if (s.display === 'none' || s.visibility === 'hidden') return true;
    }
    return false;
  };
  return { w, doc, hidden };
}

const IDS = ['mini-home', 'mini-shorts', 'mini-subs', 'mini-explore', 'mini-trending', 'mini-you',
  'guide-home', 'guide-shorts', 'guide-subs', 'guide-explore', 'guide-trending'];

const base = load([]);
t('the fixture renders every menu entry', IDS.every((id) => base.hidden(id) === false));
t('no translated label in the fixture is English, so a label rule cannot match it', base.doc.querySelectorAll('a[title="Subscriptions"],a[title="Explore"],a[title="Trending"]').length === 0);

const shorts = load(['ytf-hide-shorts']);
t('hide-shorts hides the Shorts menu entry, mini guide and full guide', shorts.hidden('mini-shorts') === true && shorts.hidden('guide-shorts') === true);
t('hide-shorts leaves Home, Subscriptions, Explore, Trending and You alone',
  ['mini-home', 'mini-subs', 'mini-explore', 'mini-trending', 'mini-you', 'guide-home', 'guide-subs', 'guide-explore', 'guide-trending'].every((id) => shorts.hidden(id) === false));

const explore = load(['ytf-hide-explore']);
t('hide-explore hides Explore and Trending in both guides',
  ['mini-explore', 'mini-trending', 'guide-explore', 'guide-trending'].every((id) => explore.hidden(id) === true));
t('hide-explore leaves Home, Shorts, Subscriptions and You alone',
  ['mini-home', 'mini-shorts', 'mini-subs', 'mini-you', 'guide-home', 'guide-shorts', 'guide-subs'].every((id) => explore.hidden(id) === false));
t('hide-explore still hides the Explore page body', explore.doc.querySelector('ytd-browse[page-subtype="explore"]') && explore.hidden('browse-body') === true);

const subs = load(['ytf-hide-subscriptions']);
t('hide-subscriptions hides the Subscriptions entry in both guides', subs.hidden('mini-subs') === true && subs.hidden('guide-subs') === true);
t('hide-subscriptions leaves Home, Shorts, Explore, Trending and You alone',
  ['mini-home', 'mini-shorts', 'mini-explore', 'mini-trending', 'mini-you', 'guide-home', 'guide-shorts', 'guide-explore', 'guide-trending'].every((id) => subs.hidden(id) === false));

console.log(bad ? 'FAIL menu-labels ' + bad : 'PASS menu-labels');
process.exit(bad ? 1 : 0);
