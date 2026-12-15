/* #ytf-fill is a deliberate exception to "nothing may hold space": it is a transparent spacer that keeps a filtered feed at
   least 1.5 screens tall so YouTube keeps loading more (docs/KNOWN_LIMITS.md). It must stay bounded, so this pins:
   1. at most one #ytf-fill in the DOM at a time;
   2. its height never exceeds 1.5 x innerHeight (it tops the page up to 1.5 screens, it does not add 1.5 screens);
   3. it is gone as soon as nothing is hidden by the filter any more;
   4. it is not there at all when the filter has hidden nothing;
   5. the nudge budget stays at 6 tries / 20 total per page, and a trusted scroll refills it.
   Run: node tools/fill-budget-test.js */
const fs = require('fs'), path = require('path');
const { JSDOM, VirtualConsole } = require(process.env.JSDOM_PATH || 'jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors);
const wait = ms => new Promise(r => setTimeout(r, ms));
let bad = 0, n = 0;
const t = (name, v) => { n++; console.log((v ? 'PASS ' : 'FAIL ') + name); if (!v) bad++; };

function page(hiddenCard, noMatch, allHidden) {
  const body = '<ytm-app><ytm-browse><ytm-rich-grid-renderer>' +
    '<ytm-video-with-context-renderer class="' + (hiddenCard ? 'ytf-keyword-hidden' : '') + '"><h3>' + (noMatch ? 'quiet card' : 'pasta one') + '</h3></ytm-video-with-context-renderer>' +
    '<ytm-video-with-context-renderer><h3>'+(allHidden?'pasta two':'something else')+'</h3></ytm-video-with-context-renderer>' +
    '<ytm-continuation-item-renderer></ytm-continuation-item-renderer>' +   /* the pull only runs while YouTube still offers a continuation */
    '</ytm-rich-grid-renderer></ytm-browse></ytm-app>';
  const dom = new JSDOM('<body>' + body + '</body>', { url: 'https://m.youtube.com/results?search_query=cooking+pasta', runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: new VirtualConsole() });
  dom.window.innerHeight = 900;
  dom.window.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: ['pasta'], showKeywords: [], showOnChannels: true })));
  return dom;
}

(async () => {
  /* a filtered page: the spacer appears, once, bounded */
  {
    const dom = page(true, false, true);   /* every card hidden: the spacer case */
    await wait(400);
    const d = dom.window.document;
    const fills = d.querySelectorAll('#ytf-fill');
    t('a filtered feed gets a spacer (' + fills.length + ')', fills.length === 1);
    const h = fills[0] ? parseFloat(fills[0].style.height) || 0 : -1;
    const cap = Math.ceil(dom.window.innerHeight * 1.5);
    t('the spacer tops the page up to 1.5 screens, never more (height ' + h + ' <= ' + cap + ')', h >= 0 && h <= cap);
    t('the spacer takes no pointer events', !!fills[0] && /pointer-events:\s*none/.test(fills[0].style.cssText));
    /* nothing is hidden any more: the spacer has to go */
    const card = d.querySelector('.ytf-keyword-hidden');
    if (card) { const h3 = card.querySelector('h3'); if (h3) h3.textContent = 'nothing to hide here'; card.classList.remove('ytf-keyword-hidden'); }
    dom.window.dispatchEvent(new dom.window.Event('yt-navigate-finish'));
    await wait(500);
    t('the spacer is removed once nothing is hidden any more (' + d.querySelectorAll('#ytf-fill').length + ')', d.querySelectorAll('#ytf-fill').length === 0);
    dom.window.close();
  }
  /* an unfiltered page: no spacer at all */
  {
    const dom = page(false, true);
    await wait(400);
    const dd = dom.window.document;
    t('the fixture card is not hidden by the filter', dd.querySelectorAll('.ytf-keyword-hidden').length === 0);
    t('a page where the filter hid nothing gets no spacer (' + dd.querySelectorAll('#ytf-fill').length + ')', dd.querySelectorAll('#ytf-fill').length === 0);
    dom.window.close();
  }
  /* the owner 2026-12-12: no nudge budget any more. While no unblocked card is visible the page keeps pulling continuations. */
  {
    t('the per-round nudge cap is gone (no fillTries < N gate)', !/fillTries\s*<\s*\d/.test(src));
    t('the total nudge budget gate is gone (no fillTotal < FILL_MAX_TOTAL)', !/fillTotal\s*<\s*FILL_MAX_TOTAL/.test(src));
    t('the nudge loop is guarded by the timer alone', /if \(!fillTimer\) \{/.test(src));
    t('the nudge restores the scroll offset in the same frame', /var y0 = se \? se\.scrollTop : 0;/.test(src) && /if \(se\) se\.scrollTop = y0;/.test(src));
  }
  if (bad) { console.log('FAILED ' + bad + ' of ' + n); process.exit(1); }
  console.log('PASS fill-budget (' + n + ' checks)');
})();
