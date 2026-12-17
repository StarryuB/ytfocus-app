/* Channel-page gate: on a FIXED sample of real channel pages, the channel rule must keep every
   card of the page's own channel when that channel is whitelisted, and the measurement must be
   shown to catch a wrong block (the control run below).
 *
 * The oracle is independent of the app: the page's channel comes from document.title (cross-
 * checked against og:title), and a card's channel comes from the /@handle in its channel link.
 * A card with no link inherits the page's channel, which is what a channel page means.
 *
 * TRAP: reading the name from the TEXT of a /@ link names a card on 38 of 28,950 cards in the
 * corpus - the name lives in a sibling node and the link is usually empty. An oracle that reads
 * link text reports "0 cards covered", which reads like "0 errors". Use the href.
 *
 * The sample is fixed and includes channel-BrightSideMystery-videos: its cards' aria-labels carry
 * the word "by" inside the TITLE, which is the shape that made the app read "james webb by bright
 * side mystery" as a channel name. A sample without that shape would not have caught it.
 */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const root = path.join(__dirname, '..');
const sel = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const CONT = sel.containers.join(',');
const MUST = 'channel/channel-BrightSideMystery-videos-3a681a98.html.gz';
const SAMPLE = Number(process.env.CHAN_SAMPLE || 24);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const norm = (s) => String(s || '').normalize('NFKC').replace(/\s+/g, ' ').trim();
const rows = fs.readFileSync(path.join(root, 'tests/dom-corpus/manifest.jsonl'), 'utf8').trim().split('\n')
  .map((l) => JSON.parse(l)).filter((r) => r.type === 'channel' && r.file);
rows.sort((a, b) => (a.file < b.file ? -1 : 1));
const pick = rows.slice(0, SAMPLE);
if (!pick.some((r) => r.file === MUST)) pick.push(rows.find((r) => r.file === MUST));
let fails = 0;
const check = (n, ok, x) => { console.log((ok ? 'ok   ' : 'FAIL ') + n + (x ? ' ' + x : '')); if (!ok) fails++; };
function pageName(d) {
  const t = norm(String(d.title || '')).replace(/\s*-\s*YouTube\s*$/i, '');
  const og = d.querySelector('meta[property="og:title"]');
  const o = norm(og ? og.getAttribute('content') : '').replace(/\s*-\s*YouTube\s*$/i, '');
  return t && o && t !== o ? '' : (t || o);
}
async function run(row, wrong) {
  const html = zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-corpus/pages', row.file))).toString('utf8');
  const dom = new JSDOM(html, { url: row.url || 'https://m.youtube.com/@x', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const pn = pageName(d);
  if (!pn) { dom.window.close(); return null; }
  const white = wrong ? pn + ' ZZZ-no-such-channel' : pn;
  w.eval(src.split('__YTF_SELECTORS__').join(JSON.stringify(sel)).split('__YTF_CONFIG__').join(JSON.stringify({ keywords: [], hideChannels: [], whitelist: [white], whitelistOn: true, hideShorts: false })));
  await sleep(400);
  const cards = Array.from(d.querySelectorAll(CONT));
  let falseHide = 0, missedHide = 0;
  for (const c of cards) {
    const a = c.querySelector('a[href^="/@"], a[href*="youtube.com/@"]');
    const m = a ? /\/@([^/?#]+)/.exec(a.getAttribute('href') || '') : null;
    const cc = m ? norm(decodeURIComponent(m[1])) : pn;
    const hidden = c.classList.contains('ytf-keyword-hidden');
    const same = cc.toLowerCase() === pn.toLowerCase();
    if (same && hidden) falseHide++;
    if (!same && !hidden) missedHide++;
  }
  dom.window.close();
  return { cards: cards.length, falseHide, missedHide };
}
(async () => {
  let tot = { pages: 0, cards: 0, falseHide: 0, missedHide: 0 }, ctl = { falseHide: 0, cards: 0 };
  for (const row of pick) {
    const r = await run(row, false);
    if (!r) continue;
    tot.pages++; tot.cards += r.cards; tot.falseHide += r.falseHide; tot.missedHide += r.missedHide;
    if (r.falseHide || r.missedHide) console.log('     ' + row.file + ' cards=' + r.cards + ' falseHide=' + r.falseHide + ' missedHide=' + r.missedHide);
    const c = await run(row, true);
    if (c) { ctl.cards += c.cards; ctl.falseHide += c.falseHide; }
  }
  console.log('sample pages=' + tot.pages + ' cards=' + tot.cards + ' falseHide=' + tot.falseHide + ' missedHide=' + tot.missedHide);
  console.log('control cards=' + ctl.cards + ' falseHide=' + ctl.falseHide);
  check('whitelisting the page channel hides none of its own cards', tot.falseHide === 0, 'falseHide=' + tot.falseHide);
  check('no card of another channel is kept', tot.missedHide === 0, 'missedHide=' + tot.missedHide);
  check('the measurement still catches a deliberately wrong whitelist', ctl.cards > 0 && ctl.falseHide >= Math.floor(ctl.cards * 0.9), 'control ' + ctl.falseHide + '/' + ctl.cards);
  console.log(fails ? 'FAIL channel-oracle' : 'PASS channel-oracle');
  process.exit(fails ? 1 : 0);
})();
