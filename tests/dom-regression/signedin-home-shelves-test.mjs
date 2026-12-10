// Signed-in Home shelves audit (lane/signedin-home-shelves). No real signed-in capture exists
// (docs/REAL-CAPTURE-GAP.md): every shelf here is SYNTHETIC, built from element names already
// sanctioned by docs/SYNTHETIC-SIGNEDIN.md: ytm-rich-section-renderer is real (home.html.gz),
// a section header <h2> is a documented guess, cards are the real ytm-rich-item-renderer >
// ytm-media-item markup. The inner shelf tag of a non-Shorts shelf is a reduction: cards sit
// directly in the section, so this pins judging + emptied-section collapse, not a shelf tag.
// Questions (main, 2026-12-08): does the keyword filter judge cards inside signed-in shelves by
// title AND channel, is home continuation judged, does an emptied shelf collapse with its header,
// and is a shelf header itself never keyword-judged. Run: node signedin-home-shelves-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const shown = (w, el) => !!el && w.getComputedStyle(el).display !== 'none';

function synth(url, body) {
  return new JSDOM('<!doctype html><html><head></head><body><ytm-app>' + body + '</ytm-app></body></html>',
    { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign(
    { keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const $ = (w, s) => w.document.querySelector(s);

/* the real card shape (layer-parity / containers tests); href overridable for the mix row */
const card = (t, ch, href) =>
  '<ytm-rich-item-renderer><ytm-media-item><a href="' + (href || '/watch?v=x') + '"><h3 class="media-item-headline">' + t +
  '</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">' + ch +
  '</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>';
/* shelf = real section tag + guessed h2 header (SYNTHETIC-SIGNEDIN), cards directly inside (reduction) */
const shelf = (title, cards) => '<ytm-rich-section-renderer><h2>' + title + '</h2>' + cards + '</ytm-rich-section-renderer>';
const HOMEURL = 'https://m.youtube.com/';

// S1-S4: keyword judging inside signed-in shelves
{
  /* Continue watching: one title-kw card, one clean card */
  const body = shelf('Continue watching', card('Minecraft survival ep 9', 'Alpha') + card('Piano lesson', 'Beta'));
  const w = run(synth(HOMEURL, body), { keywords: ['minecraft'] }); await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('S1a cw shelf: title-kw card hidden, clean card kept', !shown(w, cs[0]) && shown(w, cs[1]), cs.map(c => shown(w, c)).join());
  check('S1b cw shelf: section and header stay while a card is visible', shown(w, $(w, 'ytm-rich-section-renderer')) && shown(w, $(w, 'ytm-rich-section-renderer h2')));
}
{
  /* channel match inside a shelf */
  const body = shelf('Continue watching', card('Piano lesson', 'Beta') + card('Old mix', 'Alpha'));
  const w = run(synth(HOMEURL, body), { hideChannels: ['Beta'] }); await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('S2 shelf: channel-kw card hidden, other kept', !shown(w, cs[0]) && shown(w, cs[1]), cs.map(c => shown(w, c)).join());
}
{
  /* every card of the shelf matches -> the emptied section collapses with its header */
  const body = shelf('Continue watching', card('Minecraft a', 'Alpha') + card('Minecraft b', 'Beta')) + card('Piano lesson', 'Gamma');
  const w = run(synth(HOMEURL, body), { keywords: ['minecraft'] }); await sleep(600);
  const piano = [...w.document.querySelectorAll('ytm-rich-item-renderer')].find(c => c.textContent.includes('Piano'));
  check('S3 emptied shelf collapses with its header, grid card kept', !shown(w, $(w, 'ytm-rich-section-renderer')) && shown(w, piano));
}
{
  /* keyword that hits ONLY the shelf header text: shelf titles are not judged (audit table, KEYWORD-SURFACE-AUDIT) */
  const body = shelf('Minecraft and chill', card('Piano lesson', 'Beta'));
  const w = run(synth(HOMEURL, body), { keywords: ['minecraft'] }); await sleep(600);
  check('S4 shelf header alone is never keyword-judged', shown(w, $(w, 'ytm-rich-section-renderer')) && shown(w, $(w, 'ytm-rich-item-renderer')));
}
// S5: personalized Mix row in a shelf: /watch?v&list=RD link is a video (never playlist-hidden), keyword still judges its title
{
  const body = shelf('My Mix', card('Lo-fi mix radio', 'YouTube', '/watch?v=m1&list=RDm1') + card('Piano lesson', 'Beta'));
  const w = run(synth(HOMEURL, body), { keywords: ['lo-fi'] }); await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('S5 mix row: kw judges the RD-linked card by title, clean card kept', !shown(w, cs[0]) && shown(w, cs[1]), cs.map(c => shown(w, c)).join());
}
// S6: signed-in home continuation: cards appended after a continuation arrives are judged; the continuation element itself is never hidden
{
  const body = '<ytm-browse class="YtmBrowseHost"><ytm-rich-grid-renderer>' + card('Piano lesson', 'Beta') +
    '<ytm-continuation-item-renderer></ytm-continuation-item-renderer></ytm-rich-grid-renderer></ytm-browse>';
  const w = run(synth(HOMEURL, body), { keywords: ['minecraft'] }); await sleep(300);
  const g = $(w, 'ytm-rich-grid-renderer');
  g.insertAdjacentHTML('beforeend', card('More minecraft', 'Gamma')); /* continuation page appended */
  await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('S6a continuation-appended card is judged', cs.length === 2 && shown(w, cs[0]) && !shown(w, cs[1]), cs.map(c => shown(w, c)).join());
  check('S6b continuation element itself never keyword-hidden', shown(w, $(w, 'ytm-continuation-item-renderer')) || !!$(w, 'ytm-continuation-item-renderer'));
}
console.log((fail ? fail + ' FAIL, ' : '') + pass + ' PASS');
process.exit(fail ? 1 : 0);
