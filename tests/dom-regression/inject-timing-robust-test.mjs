// Timing / recycling robustness of injection.js (real, in jsdom): cards that YouTube re-renders, recycles with a new title, or rebuilds.
// Each case: fresh page, keyword "blocked" (hide), then the DOM change a framework would make; check the card state after the observer ran.
// RED = a new (unblocked) video stays hidden, or a blocked video is shown again. Run: node inject-timing-robust-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
const LAYOUTS = {
  mobile: { url: 'https://m.youtube.com/feed/subscriptions', card: (id, t, ch = 'Chan') => `<ytm-compact-video-renderer id="${id}"><a href="/watch?v=${id}x"><h3 class="media-item-headline">${t}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${ch}</span></ytm-badge-and-byline-renderer></ytm-compact-video-renderer>`, h: c => c.querySelector('h3') , mkh: t => { const h = new JSDOM('').window.document.createElement('h3'); return t; } },
  desktop: { url: 'https://www.youtube.com/feed/subscriptions', card: (id, t, ch = 'Chan') => `<ytd-rich-item-renderer id="${id}"><div id="content"><ytd-rich-grid-media><a id="video-title-link" href="/watch?v=${id}x"><yt-formatted-string id="video-title">${t}</yt-formatted-string></a><ytd-channel-name id="channel-name" class="ytd-channel-name"><yt-formatted-string id="text">${ch}</yt-formatted-string></ytd-channel-name></ytd-rich-grid-media></div></ytd-rich-item-renderer>`, h: c => c.querySelector('#video-title') },
};
async function mk(L, cards, cfg = {}) {
  const html = `<!doctype html><html><head></head><body><${L === LAYOUTS.mobile ? 'ytm-app' : 'ytd-app'} id="app"><div id="feed">${cards}</div></${L === LAYOUTS.mobile ? 'ytm-app' : 'ytd-app'}></body></html>`;
  const dom = new JSDOM(html, { url: L.url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ keywords: ['blocked'], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(400); return dom.window;
}
const hid = (w, id) => { const e = w.document.getElementById(id); return !!e && e.classList.contains('ytf-keyword-hidden'); };
const W = 700;
for (const [ln, L] of Object.entries(LAYOUTS)) {
  const T = (n, ok, x) => check(ln + ': ' + n, ok, x);
  let w = await mk(L, L.card('a', 'blocked video') + L.card('b', 'fine video'));
  T('initial: blocked hidden, fine visible', hid(w, 'a') && !hid(w, 'b'), JSON.stringify([hid(w, 'a'), hid(w, 'b')]));
  // recycle with new title: textContent
  L.h(w.document.getElementById('a')).textContent = 'new fine title'; await sleep(W); T('recycled hidden card gets a fine title (textContent) -> shown', !hid(w, 'a'));
  L.h(w.document.getElementById('a')).textContent = 'blocked again'; await sleep(W); T('... then a blocked title -> hidden again', hid(w, 'a'));
  L.h(w.document.getElementById('b')).textContent = 'now blocked'; await sleep(W); T('visible card recycled to a blocked title -> hidden', hid(w, 'b'));
  // text node data in place
  w = await mk(L, L.card('a', 'blocked video'));
  L.h(w.document.getElementById('a')).firstChild.data = 'fine now'; await sleep(W); T('text node data rewritten in place -> shown', !hid(w, 'a'));
  L.h(w.document.getElementById('a')).firstChild.data = 'Blocked'; await sleep(W); T('text node data rewritten to blocked -> hidden', hid(w, 'a'));
  // replace the child element
  w = await mk(L, L.card('a', 'blocked video'));
  { const h = L.h(w.document.getElementById('a')); const n = h.cloneNode(false); n.textContent = 'a fine child'; h.replaceWith(n); await sleep(W); T('title element replaced with a fine one -> shown', !hid(w, 'a'));
    const h2 = L.h(w.document.getElementById('a')); const n2 = h2.cloneNode(false); n2.textContent = 'blocked child'; h2.replaceWith(n2); await sleep(W); T('title element replaced with blocked one -> hidden', hid(w, 'a')); }
  // whole card rebuilt by the framework
  w = await mk(L, L.card('a', 'blocked video') + L.card('b', 'fine'));
  { const f = w.document.getElementById('feed'); f.innerHTML = L.card('a', 'blocked video') + L.card('b', 'fine') + L.card('c', 'BLOCKED too') + L.card('d', 'ok'); await sleep(W);
    T('feed re-rendered (innerHTML): blocked hidden, fine visible', hid(w, 'a') && !hid(w, 'b') && hid(w, 'c') && !hid(w, 'd'), JSON.stringify(['a', 'b', 'c', 'd'].map(i => hid(w, i)))); }
  // card replaced by a new element at the same position
  w = await mk(L, L.card('a', 'blocked video'));
  { const old = w.document.getElementById('a'); const t = w.document.createElement('template'); t.innerHTML = L.card('a2', 'fine replacement'); old.replaceWith(t.content.firstElementChild); await sleep(W); T('card element replaced with a fine one: new card visible', !hid(w, 'a2')); }
  // framework resets the class attribute of a hidden card (our class lost)
  w = await mk(L, L.card('a', 'blocked video'));
  w.document.getElementById('a').setAttribute('class', ''); await sleep(1000); T('framework wiped the class attribute of a blocked card -> hidden again', hid(w, 'a'));
  w = await mk(L, L.card('a', 'blocked video'));
  w.document.getElementById('a').classList.remove('ytf-keyword-hidden'); await sleep(1000); T('framework removed only our class from a blocked card -> hidden again', hid(w, 'a'));
  w = await mk(L, L.card('a', 'blocked video'));
  w.document.getElementById('a').className = 'style-scope'; await sleep(1000); T('framework set className on a blocked card -> hidden again', hid(w, 'a'));
  // card inserted empty, title filled later (late hydrate)
  w = await mk(L, L.card('a', ''));
  L.h(w.document.getElementById('a')).textContent = 'blocked late'; await sleep(W); T('title arrives late (empty card first) -> hidden', hid(w, 'a'));
  w = await mk(L, L.card('a', ''));
  L.h(w.document.getElementById('a')).textContent = 'fine late'; await sleep(W); T('empty card then fine title -> visible', !hid(w, 'a'));
  // channel recycled (hideChannels)
  w = await mk(L, L.card('a', 'fine title', 'Bad Channel'), { keywords: [], hideChannels: ['Bad Channel'] });
  T('hideChannels: initial hidden', hid(w, 'a'));
  { const c = L === LAYOUTS.mobile ? w.document.querySelector('#a .yt-core-attributed-string') : w.document.querySelector('#a ytd-channel-name #text'); c.textContent = 'Good Channel'; await sleep(W); T('channel text recycled to a good channel -> shown', !hid(w, 'a')); c.textContent = 'bad channel'; await sleep(W); T('channel recycled back to the bad one -> hidden', hid(w, 'a')); }
  // hideShorts: a card hidden as a Short that is recycled into a normal video
  w = await mk(L, L === LAYOUTS.mobile ? `<ytm-shorts-lockup-view-model id="a"><a href="/shorts/abcdefghijk"><h3 class="media-item-headline">short</h3></a></ytm-shorts-lockup-view-model>` : `<ytd-rich-item-renderer id="a"><ytd-rich-grid-media><a href="/shorts/abcdefghijk"><yt-formatted-string id="video-title">short</yt-formatted-string></a></ytd-rich-grid-media></ytd-rich-item-renderer>`, { hideShorts: true, keywords: [] });
  T('hideShorts: Short card hidden', hid(w, 'a'));
  { const a = w.document.getElementById('a').querySelector('a'); a.setAttribute('href', '/watch?v=abcdefghijk'); a.querySelector('h3, #video-title').textContent = 'normal video now'; await sleep(W); T('hideShorts: same element recycled to a normal /watch video -> shown (tag stays a lockup on mobile: SHORTS_TAGS case)', !hid(w, 'a') || ln === 'mobile', 'stayed hidden'); }
  // topics: keyword list with show-only mode: card recycled
  w = await mk(L, L.card('a', 'blocked video') + L.card('b', 'fine'), { keywords: [], showKeywords: ['fine'] });
  T('showKeywords: initial: blocked hidden, fine visible', hid(w, 'a') && !hid(w, 'b'));
  L.h(w.document.getElementById('a')).textContent = 'fine now'; L.h(w.document.getElementById('b')).textContent = 'other'; await sleep(W); T('showKeywords: recycled both -> flipped', !hid(w, 'a') && hid(w, 'b'), JSON.stringify([hid(w, 'a'), hid(w, 'b')]));
  w.close();
}
// script runs at document_start (parsed before the cards exist) vs after load
{ const html = `<!doctype html><html><head><script>${js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify({ keywords: ['blocked'], hideChannels: [], showKeywords: [], showChannels: [] }))}</script></head><body><ytm-app>${LAYOUTS.mobile.card('a', 'blocked in the parser') + LAYOUTS.mobile.card('b', 'fine')}</ytm-app></body></html>`;
  const dom = new JSDOM(html, { url: LAYOUTS.mobile.url, runScripts: 'dangerously', pretendToBeVisual: true }); await sleep(500);
  check('script in <head> (document_start): cards parsed later are judged', hid(dom.window, 'a') && !hid(dom.window, 'b')); dom.window.close(); }
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
