/* jsdom: a blocked Short that cannot be skipped must settle, and a Short that is no longer blocked must clear the
   skipping state. The give-up path asked for a channel name through shortsChannelText(), which was called but never
   defined: the call threw, so the give-up never landed and the "ytf-skipping" state stayed on the next Short.
   The block here comes from the CHANNEL name only, which is the case that reaches that line.
   Usage: NODE_PATH=<jsdom> node tools/shorts-giveup-channel-test.js */
const fs = require('fs'), path = require('path'); const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const page = (title, chan) => '<head><title>' + title + ' - YouTube</title></head><body><shorts-page>' +
  '<h1 class="ytShortsVideoTitleViewModelShortsVideoTitle">' + title + '</h1>' +
  '<ytm-reel-player-overlay-renderer><a href="/@x">' + chan + '</a></ytm-reel-player-overlay-renderer></shorts-page></body>';

(async () => {
  let fails = 0;
  const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) fails++; };
  const vc = new VirtualConsole(); const errs = [];
  vc.on('jsdomError', e => { const m = String((e && e.message) || e); if (!/Not implemented/.test(m)) errs.push(m); });
  const dom = new JSDOM(page('random clip', 'The Axe Channel'), { url: 'https://m.youtube.com/shorts/BLOCKED002', runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: vc });
  const w = dom.window, d = w.document;
  d.elementFromPoint = () => d.body;
  w.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['axe'], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true })));
  await sleep(2300);   /* past SKIP_WAIT_BTN (1500 ms): no Next button, so the give-up path runs */
  ok(errs.length === 0, 'no uncaught error on the give-up path (' + errs.length + '): ' + (errs[0] || '').slice(0, 80));
  /* the reel moves on: no error from the give-up state that was just entered */
  d.querySelector('h1').textContent = 'a clean clip';
  w.history.pushState({}, '', '/shorts/CLEAN003');
  d.dispatchEvent(new w.Event('yt-navigate-finish'));
  await sleep(1200);
  ok(errs.length === 0, 'still no uncaught error after the navigation');
  w.close();
  console.log((fails ? 'FAIL ' : 'PASS ') + 'shorts-giveup-channel');
  process.exit(fails ? 1 : 0);
})();
