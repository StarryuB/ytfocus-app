/* Two gaps the audit listed as "unmeasured" in injection.js's mutation path, pinned here so they stay measured:
   1. a big batch: every record up to 3000 is marked one by one (the old cap of 300 left the rest unjudged for good), and a
      batch over 3000 falls back to one full-page pass. Both must end with every added card judged.
   2. a hidden tab: requestAnimationFrame does not fire while the tab is hidden. A card judged in the observer callback is
      hidden there and then, with no frame needed at all; a card past the 300-mark cap of one callback is only marked for the
      batch, so the 400 ms setTimeout backstop has to do it (it exists for exactly that).
      backstop. With rAF stubbed out, an added blocked card must still be hidden.
   Run: node tools/observer-batch-test.js */
const fs = require('fs'), path = require('path');
const { JSDOM, VirtualConsole } = require(process.env.JSDOM_PATH || 'jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors);
const CFG = { hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: ['pasta'], showKeywords: [], showOnChannels: true };
const wait = ms => new Promise(r => setTimeout(r, ms));
let bad = 0, n = 0;
const t = (name, v) => { n++; console.log((v ? 'PASS ' : 'FAIL ') + name); if (!v) bad++; };

function page(noRaf) {
  const dom = new JSDOM('<body><ytm-app><ytm-browse><ytm-rich-grid-renderer id="grid"></ytm-rich-grid-renderer></ytm-browse></ytm-app></body>',
    { url: 'https://m.youtube.com/results?search_query=cooking+pasta', runScripts: 'outside-only', pretendToBeVisual: !noRaf, virtualConsole: new VirtualConsole() });
  if (noRaf) dom.window.requestAnimationFrame = function () { return 0; };   /* the tab is hidden: rAF never fires */
  dom.window.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify(CFG)));
  return dom;
}
function addCards(d, n, blockedAt) {
  const grid = d.getElementById('grid');
  for (let i = 0; i < n; i++) {
    const el = d.createElement('ytm-video-with-context-renderer');
    const h = d.createElement('h3');
    h.textContent = (blockedAt && blockedAt.indexOf(i) >= 0) ? 'pasta number ' + i : 'quiet card ' + i;
    el.appendChild(h);
    grid.appendChild(el);   /* one record per append: n records in one callback */
  }
}
const judged = d => [...d.querySelectorAll('ytm-video-with-context-renderer')].filter(c => c._ytfEp !== undefined).length;
const hidden = d => [...d.querySelectorAll('ytm-video-with-context-renderer')].filter(c => c.classList.contains('ytf-keyword-hidden')).length;

(async () => {
  /* 1. 400 records in one callback: every one judged, the blocked ones hidden */
  {
    const dom = page(false), d = dom.window.document;
    await wait(150);
    addCards(d, 400, [7, 199, 399]);
    await wait(700);
    const j = judged(d), h = hidden(d);
    t('400 records in one callback: every card judged (' + j + '/400)', j === 400);
    t('400 records: exactly the 3 blocked cards are hidden (' + h + ')', h === 3);
    dom.window.close();
  }
  /* 2. over 3000 records: the full-page fallback still judges everything */
  {
    const dom = page(false), d = dom.window.document;
    await wait(150);
    addCards(d, 3200, [0, 3199]);
    await wait(1200);
    const j = judged(d), h = hidden(d);
    t('3200 records: every card judged (' + j + '/3200)', j === 3200);
    t('3200 records: exactly the 2 blocked cards are hidden (' + h + ')', h === 2);
    dom.window.close();
  }
  /* 3. hidden tab, one card: judged and hidden in the observer callback, before the backstop and with no frame at all */
  {
    const dom = page(true), d = dom.window.document;
    await wait(150);
    addCards(d, 1, [0]);
    await wait(50);
    const early = hidden(d);
    await wait(700);
    const late = hidden(d);
    t('hidden tab: the blocked card is hidden at once, without a frame (' + early + ' at 50 ms)', early === 1);
    t('hidden tab: still hidden after the backstop window (' + late + ' after 750 ms)', late === 1);
    dom.window.close();
  }
  /* 4. hidden tab, past the 300-mark cap: the card is only marked for the batch, rAF is dead, so the 400 ms backstop must
        judge and hide it. This is the case the backstop exists for. */
  {
    const dom = page(true), d = dom.window.document;
    await wait(150);
    addCards(d, 400, [399]);
    await wait(300);
    const early = hidden(d);
    await wait(600);
    const late = hidden(d), j = judged(d);
    t('hidden tab, past the cap: not hidden before the backstop could run (' + early + ' at 300 ms)', early === 0);
    t('hidden tab, past the cap: the backstop judges and hides it (' + late + ' hidden, ' + j + '/400 judged after 900 ms)', late === 1 && j === 400);
    dom.window.close();
  }
  if (bad) { console.log('FAILED ' + bad + ' of ' + n); process.exit(1); }
  console.log('PASS observer-batch (' + n + ' checks)');
})();
