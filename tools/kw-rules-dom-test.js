// Keyword rules on a SAVED REAL DOM: the m.youtube.com watch page captured on the rig (tests/dom-regression/fixtures/watch-kotlin-live.html,
// 5 real related cards from 3 channels), with the real injection.js applied to it in jsdom.
// Covers the whole-word option, regex lines, per-channel scopes and the parse limits end to end, not only in the matcher slice.
// Run: NODE_PATH=<node_modules with jsdom> node tools/kw-rules-dom-test.js
const fs = require('fs'), path = require('path');
const { JSDOM } = require('jsdom');
const HERE = __dirname;
const ASSETS = path.join(HERE, '../app/src/main/assets');
const js = fs.readFileSync(ASSETS + '/injection.js', 'utf8');
const css = fs.readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(fs.readFileSync(path.join(HERE, '../filters/filters.json'), 'utf8')).selectors);
const FX = fs.readFileSync(path.join(HERE, '../tests/dom-regression/fixtures/watch-kotlin-live.html'), 'utf8');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, ok, extra) => { ok ? pass++ : fail++; if (!ok) console.log(' FAIL', n, extra === undefined ? '' : JSON.stringify(extra)); };

function load(extraTitles) {
  const errs = [];
  const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-watch>' + FX + '</ytm-watch></ytm-app></body></html>',
    { url: 'https://m.youtube.com/watch?v=dzUc9vrsldM', runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.addEventListener('error', e => errs.push(String(e && e.message || e)));
  dom.__errs = errs;
  if (extraTitles && extraTitles.length) {
    const d = dom.window.document, list = d.querySelector('[section-identifier="related-items"] ytm-video-with-context-renderer');
    if (list) for (const [i, t] of extraTitles.entries()) {
      const c = list.cloneNode(true);
      c.querySelector('.media-item-headline').textContent = t;
      c.querySelectorAll('a[href*="/watch"]').forEach(a => a.setAttribute('href', '/watch?v=extra' + i));
      list.parentNode.appendChild(c);
    }
  }
  return dom;
}
function run(cfg, extraTitles) {
  const dom = load(extraTitles), w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  const full = Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], kw: { word: false, regex: true, viIy: false } }, cfg);
  try { w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(full))); } catch (e) { dom.__errs.push('eval: ' + e.message); }
  return dom;
}
const related = d => [...d.querySelectorAll('[section-identifier="related-items"] ytm-video-with-context-renderer')];
const hid = el => el.classList.contains('ytf-keyword-hidden');
const titleOf = el => ((el.querySelector('.media-item-headline') || {}).textContent || '').trim();
async function hiddenTitles(cfg, wait, extraTitles) {
  const dom = run(cfg, extraTitles); await sleep(wait || 500);
  const d = dom.window.document;
  const out = { hidden: related(d).filter(hid).map(titleOf), total: related(d).length, errs: dom.__errs, marked: related(d).filter(hid).every(c => c.getAttribute('data-ytf-kw') === '1') };
  dom.window.close();
  return out;
}

(async () => {
  // the fixture itself: 5 real cards, 3 channels
  {
    const d = load().window.document;
    check('F0 the saved DOM still has 5 related cards', related(d).length === 5, related(d).length);
  }
  // R0 no rules: nothing is hidden
  {
    const r = await hiddenTitles({});
    check('R0 no keyword hides nothing', r.total === 5 && r.hidden.length === 0 && r.errs.length === 0, r);
  }
  // R1 contains (the default): every title with "Kotlin" goes
  {
    const r = await hiddenTitles({ keywords: ['kotlin'] });
    check('R1 contains hides the 4 Kotlin cards, keeps the Laravel/Rust one', r.hidden.length === 4 && !r.hidden.some(t => /Laravel/.test(t)), r.hidden);
    check('R1b hidden cards carry the keyword mark', r.marked, r.hidden);
    check('R1c no page error', r.errs.length === 0, r.errs);
  }
  // R2 the whole-word option on the same list
  {
    const r = await hiddenTitles({ keywords: ['kotlin'], kw: { word: true, regex: true, viIy: false } });
    check('R2 word mode still hides the 4 cards (Kotlin is a whole word in each)', r.hidden.length === 4, r.hidden);
  }
  // R3 a prefix that is not a word: contains hides it, word mode does not
  {
    const on = await hiddenTitles({ keywords: ['kot'] });
    const off = await hiddenTitles({ keywords: ['kot'], kw: { word: true, regex: true, viIy: false } });
    check('R3a contains: "kot" hides all 4', on.hidden.length === 4, on.hidden);
    check('R3b word mode: "kot" is not a word, nothing hides', off.hidden.length === 0, off.hidden);
  }
  // R3c ~ is the escape back to a substring rule inside a whole-word box
  {
    const r = await hiddenTitles({ keywords: ['~kot'], kw: { word: true, regex: true, viIy: false } });
    check('R3c "~kot" in a whole-word box hides all 4 again', r.hidden.length === 4, r.hidden);
  }
  // R4 a regex line, on the normalised text
  {
    const r = await hiddenTitles({ keywords: ['re:^coroutines'] });
    check('R4 regex ^coroutines hides exactly the Coroutines card', r.hidden.length === 1 && /^Coroutines/.test(r.hidden[0]), r.hidden);
  }
  // R4b an invalid or unsafe pattern is dropped: the page keeps working and hides nothing
  {
    const bad = await hiddenTitles({ keywords: ['re:[', 're:(a+)+$'] });
    check('R4b an invalid and an unsafe pattern hide nothing and throw nothing', bad.hidden.length === 0 && bad.errs.length === 0, bad);
  }
  // R5 a channel scope: only the named channel's Kotlin cards go, Dave Leeds' Kotlin card stays
  {
    const r = await hiddenTitles({ keywords: ['#@Philipp Lackner', 'kotlin'] });
    check('R5 a scoped rule hides only its channel (3 of the 4 Kotlin cards)', r.hidden.length === 3 && !r.hidden.some(t => /Coroutines/.test(t)), r.hidden);
  }
  // R5b "#@" puts the lines after it back on every channel
  {
    const r = await hiddenTitles({ keywords: ['#@Philipp Lackner', 'kotlin', '#@', 'coroutines'] });
    check('R5b after a bare #@ the next line is global again', r.hidden.length === 4 && r.hidden.some(t => /Coroutines/.test(t)), r.hidden);
  }
  // R5c a scoped regex line
  {
    const r = await hiddenTitles({ keywords: ['#@Dave Leeds', 're:^coroutines'] });
    const other = await hiddenTitles({ keywords: ['#@Philipp Lackner', 're:^coroutines'] });
    check('R5c a scoped regex hides its channel only', r.hidden.length === 1 && other.hidden.length === 0, { dave: r.hidden, philipp: other.hidden });
  }
  // R6 the page still filters after a bad line sat in front of a good one
  {
    const r = await hiddenTitles({ keywords: ['re:[', '#@Philipp Lackner', 'kotlin', 're:(a+)+'] });
    check('R6 a good scoped rule still works next to refused lines', r.hidden.length === 3, r.hidden);
  }
  // R7 "ch:" blocks the whole channel: the Laravel card goes although its title holds no keyword
  {
    const r = await hiddenTitles({ keywords: ['ch:ForrestKnight'] });
    check('R7 a "ch:" line blocks its channel whatever the title says', r.hidden.length === 1 && /Laravel/.test(r.hidden[0]), r.hidden);
  }
  // R8 a pattern over the time budget switches itself off, says so on the page, and stops judging later cards
  {
    const dom = run({ keywords: ['re:^abc'], kw: { word: false, regex: true, viIy: false, reBudgetMs: 0.000001 } }, ['abc one', 'abc two']);
    await sleep(500);
    const d = dom.window.document, cards = related(d);
    const marked = d.documentElement.getAttribute('data-ytf-re-off');
    const tail = cards.slice(-2).map(hid);
    check('R8 a pattern over the budget is reported on the page', marked === '1', marked);
    /* the first judgement may hide its card; every later pass judges with the pattern off, so at rest neither card is hidden */
    check('R8b once the pattern is off no card it would match stays hidden', tail[0] === false && tail[1] === false, tail);
    dom.window.close();
  }
  console.log(fail ? `FAIL ${fail} of ${pass + fail} checks` : `OK ${pass} checks`);
  process.exit(fail ? 1 : 0);
})();
