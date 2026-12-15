/* A card that a keyword hides must be hidden inside the MutationObserver callback, before the browser can paint it.
   Measured on m-search 2026-12-12: routing the in-card scan through the rAF batch (markDirty) left a 1-frame gap (2-35 ms,
   100% of hidden cards) between the card entering the DOM and being hidden - the owner's "no flicker" rule. With the scan done
   in the callback: every hidden card was hidden in the frame it entered the DOM (0 of them one frame later).
   The lock is timing, not a class name: the hide must land without a new animation frame running first. */
const fs = require('fs'), path = require('path');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(root + '/app/src/main/assets/injection.js', 'utf8');
const F = JSON.parse(fs.readFileSync(root + '/filters/filters.json', 'utf8'));
const SEL = JSON.stringify(F.selectors);
const KW = 'asmr';
const CARD = '<ytm-video-with-context-renderer><ytm-media-item><div class="media-item-details"><h3 class="media-item-headline"></h3></div></ytm-media-item></ytm-video-with-context-renderer>';
const HID = 'ytf-keyword-hidden';
const sleep = ms => new Promise(r => setTimeout(r, ms));

function mk() {
  const dom = new JSDOM('<html><body><ytm-search><lazy-list id="c"></lazy-list></ytm-search></body></html>',
    { url: 'https://m.youtube.com/results?search_query=x', runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: new VirtualConsole() });
  const w = dom.window;
  /* count the animation frames, and record any card that is still visible when one runs: that is the frame it could be painted in */
  const st = { raf: 0, flashes: 0, watching: [] };
  const rafOrig = w.requestAnimationFrame.bind(w);
  w.requestAnimationFrame = cb => rafOrig(t => {
    st.raf++;
    for (let i = 0; i < st.watching.length; i++) {
      const e = st.watching[i];
      if (e.isConnected && !e.classList.contains(HID)) st.flashes++;
    }
    cb(t);
  });
  const cfg = { hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: [KW], showKeywords: [], showOnChannels: false };
  w.eval(src.replace('__YTF_SELECTORS__', SEL).replace('__YTF_CONFIG__', JSON.stringify(cfg)));
  return { w, d: w.document, st };
}

/* build a card without putting it in the page yet */
function card(d, title) {
  const tmp = d.createElement('div');
  tmp.innerHTML = CARD;
  const el = tmp.firstElementChild;
  if (title) el.querySelector('h3').textContent = title;
  return el;
}

(async () => {
  let bad = 0;
  const chk = (c, m) => { if (!c) { bad++; console.log('FAIL', m); } else console.log('ok  ', m); };

  /* 1. the card enters the DOM with no title, the title arrives in a later mutation: hidden in that callback, no frame in between */
  let t = mk();
  let el = card(t.d, '');
  t.st.watching.push(el);
  t.d.getElementById('c').appendChild(el);
  await sleep(120);
  chk(!el.classList.contains(HID), 'a card with no title yet is not judged (not hidden, not shown as a verdict)');
  let rafAt = t.st.raf;
  t.st.flashes = 0;   /* only frames from here on can show the blocked title: before it, the card is an untitled skeleton */
  el.querySelector('h3').textContent = 'rain sounds ' + KW + ' mix';
  await new Promise(r => setTimeout(r, 0));
  chk(el.classList.contains(HID), 'late title: the card is hidden in the same callback, before any new frame');
  chk(t.st.raf === rafAt, 'late title: no animation frame ran first (frames ' + rafAt + ' -> ' + t.st.raf + ')');
  await sleep(80);
  chk(t.st.flashes === 0, 'late title: no frame ever saw the card visible (' + t.st.flashes + ')');

  /* 2. the card enters the DOM with its title already: hidden in the insertion callback, no frame in between */
  t = mk();
  el = card(t.d, 'best ' + KW + ' 2026');
  t.st.watching.push(el);
  rafAt = t.st.raf;
  t.st.flashes = 0;
  t.d.getElementById('c').appendChild(el);
  await new Promise(r => setTimeout(r, 0));
  chk(el.classList.contains(HID), 'title at insertion: hidden in the same callback');
  chk(t.st.raf === rafAt, 'title at insertion: no animation frame ran first (frames ' + rafAt + ' -> ' + t.st.raf + ')');
  await sleep(80);
  chk(t.st.flashes === 0, 'title at insertion: no frame ever saw the card visible (' + t.st.flashes + ')');

  /* 3. YT recycles the element and rewrites the title text node in place (characterData): same rule */
  t = mk();
  el = card(t.d, 'calm piano');
  t.st.watching.push(el);
  t.d.getElementById('c').appendChild(el);
  await sleep(120);
  chk(!el.classList.contains(HID), 'recycled card: an allowed title stays visible');
  const tn = el.querySelector('h3').firstChild;
  rafAt = t.st.raf;
  t.st.flashes = 0;
  tn.data = 'deep ' + KW + ' triggers';
  await new Promise(r => setTimeout(r, 0));
  chk(el.classList.contains(HID), 'recycled card: the rewrite hides it in the same callback');
  chk(t.st.raf === rafAt, 'recycled card: no animation frame ran first (frames ' + rafAt + ' -> ' + t.st.raf + ')');
  await sleep(80);
  chk(t.st.flashes === 0, 'recycled card: no frame ever saw it visible with the blocked title (' + t.st.flashes + ')');

  /* 4. control: a card whose title never matches is never hidden, and its late title does not hide it either */
  t = mk();
  el = card(t.d, '');
  t.d.getElementById('c').appendChild(el);
  await sleep(60);
  el.querySelector('h3').textContent = 'python tutorial for beginners';
  await sleep(150);
  chk(!el.classList.contains(HID), 'control: an allowed late title is left visible');

  console.log(bad ? 'FAIL kw-hide-before-paint ' + bad : 'PASS kw-hide-before-paint');
  process.exit(bad ? 1 : 0);
})();
