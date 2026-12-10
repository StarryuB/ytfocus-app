// Same recycle / re-render / class-wipe scenarios as inject-timing-robust-test.mjs, but on REAL card markup cut from the captures
// (mobile: m-search, channel-videos-real, watch related; desktop: yt-lockup-view-model from dom-lockup-3b1b-playlists). 5 cards per capture.
// No real signed-in home/subscriptions card and no desktop ytd-video-renderer exists in any capture (home/subscriptions are anonymous, desktop pages are hydrated client-side): those stay synthetic in the timing test.
// Keyword = a word of the real title of card 0 that is in no other of the 5 titles. Run: node inject-home-real-fixtures-test.mjs
import { readFileSync } from 'node:fs'; import { gunzipSync } from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SEL = JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors; const SELJ = JSON.stringify(SEL);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
const SETS = [
  { name: 'm-search (mobile, real)', file: 'm-search.html.gz', url: 'https://m.youtube.com/feed/subscriptions', pick: d => [...d.querySelectorAll('ytm-video-with-context-renderer')] },
  { name: 'channel-videos-real (mobile, real)', noChannelText: 'a channel own Videos tab does not print the channel name on its cards', file: 'channel-videos-real.html.gz', url: 'https://m.youtube.com/feed/subscriptions', pick: d => [...d.querySelectorAll('ytm-rich-item-renderer')] },
  { name: 'watch related (mobile, real)', file: 'watch.html.gz', url: 'https://m.youtube.com/feed/subscriptions', pick: d => [...d.querySelectorAll('ytm-video-with-context-renderer')] },
  { name: 'dom-lockup 3b1b (desktop, real playlist lockups)', noChannelText: 'the real playlist lockups carry no channel text', file: 'dom-lockup-3b1b-playlists.html.gz', url: 'https://www.youtube.com/feed/subscriptions', pick: d => [...d.querySelectorAll('yt-lockup-view-model')] },
];
const J = a => a.join(',');
const txt = e => (e.textContent || '').replace(/\s+/g, ' ').trim();
for (const S of SETS) {
  const src = new JSDOM(gunzipSync(readFileSync(HERE + 'fixtures/' + S.file)).toString('utf8'), { url: S.url }).window.document;
  let cards = S.pick(src).filter(c => { const t = c.querySelector(J(SEL.title)); return t && txt(t).length > 8; }).slice(0, 5);
  const T = (n, ok, x) => check(S.name + ': ' + n, ok, x);
  if (cards.length < 5) { T('found 5 real cards with a title (got ' + cards.length + ')', false); continue; }
  cards.forEach((c, i) => c.setAttribute('data-tid', i));
  const wordsOf = (ts, k) => ts[k].toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(w => w.length >= 4 && !ts.some((t, j) => j !== k && t.toLowerCase().includes(w)));
  { const ts0 = cards.map(c => txt(c.querySelector(J(SEL.title)))); const k = [0, 1, 2, 3, 4].find(i => wordsOf(ts0, i).length); if (k === undefined) { T('a card with a unique title word', false, JSON.stringify(ts0)); continue; }
    if (k) { const [c] = cards.splice(k, 1); cards.unshift(c); } cards.forEach((c, i) => c.setAttribute('data-tid', i)); }
  const html = cards.map(c => c.outerHTML); const titles = cards.map(c => txt(c.querySelector(J(SEL.title))));
  const words = wordsOf(titles, 0);
  const KW = words[0];
  const channelOf = c => c.querySelector(J(SEL.channel)); const chText = cards.map(c => channelOf(c) ? txt(channelOf(c)) : '');
  const tagApp = S.url.includes('m.youtube') ? 'ytm-app' : 'ytd-app';
  const mk = async (hs, cfg = {}) => { const dom = new JSDOM(`<!doctype html><html><head></head><body><${tagApp}><div id="feed">${hs.join('')}</div></${tagApp}></body></html>`, { url: S.url, runScripts: 'outside-only', pretendToBeVisual: true });
    dom.window.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ keywords: [KW], hideChannels: [], showKeywords: [], showChannels: [] }, cfg)))); await sleep(400); return dom.window; };
  const card = (w, i) => w.document.querySelector('[data-tid="' + i + '"]'); const hid = (w, i) => { const e = card(w, i); return !!e && e.classList.contains('ytf-keyword-hidden'); };
  const tEl = (w, i) => card(w, i).querySelector(J(SEL.title)); const W = 700;
  console.log('--', S.name, 'keyword', JSON.stringify(KW), 'title0', JSON.stringify(titles[0].slice(0, 50)), 'channel0', JSON.stringify(chText[0].slice(0, 30)));
  let w = await mk(html);
  T('initial: card 0 hidden, cards 1-4 visible', hid(w, 0) && [1, 2, 3, 4].every(i => !hid(w, i)), JSON.stringify([0, 1, 2, 3, 4].map(i => hid(w, i))));
  tEl(w, 0).textContent = 'something fine now'; await sleep(W); T('hidden card recycled to a fine title (textContent) -> shown', !hid(w, 0));
  tEl(w, 0).textContent = 'back with ' + KW; await sleep(W); T('... recycled back to blocked -> hidden', hid(w, 0));
  tEl(w, 2).textContent = 'new ' + KW + ' title'; await sleep(W); T('visible card recycled to blocked -> hidden', hid(w, 2));
  w.close();
  w = await mk(html);
  { const h = tEl(w, 0); const n = h.cloneNode(false); n.textContent = 'fine child'; h.replaceWith(n); await sleep(W); T('title element replaced with a fine one -> shown', !hid(w, 0)); w.close(); }
  w = await mk(html);
  { const h = tEl(w, 0); const walker = w.document.createTreeWalker(h, 4); const tn = walker.nextNode(); if (tn) { tn.data = 'in place fine'; for (let n; (n = walker.nextNode());) n.data = ''; } await sleep(W); T('text nodes rewritten in place -> shown', !hid(w, 0)); w.close(); }
  w = await mk(html);
  w.document.getElementById('feed').innerHTML = html.join(''); await sleep(W); T('feed rebuilt (innerHTML) with the same real cards: card 0 hidden, others visible', hid(w, 0) && [1, 2, 3, 4].every(i => !hid(w, i)), JSON.stringify([0, 1, 2, 3, 4].map(i => hid(w, i))));
  w.document.getElementById('feed').innerHTML = [html[1], html[0], html[3]].join(''); await sleep(W); T('feed rebuilt with a different order/subset: only card 0 hidden', hid(w, 0) && !hid(w, 1) && !hid(w, 3), JSON.stringify([0, 1, 3].map(i => hid(w, i)))); w.close();
  w = await mk(html);
  { const c = card(w, 0), orig = c.getAttribute('class'); c.setAttribute('class', ''); await sleep(1000); T('framework wiped class of blocked card -> hidden again', hid(w, 0));
    card(w, 0).classList.remove('ytf-keyword-hidden'); await sleep(1000); T('framework removed only our class -> hidden again', hid(w, 0));
    card(w, 0).className = orig || 'style-scope'; await sleep(1000); T('framework restored its original class string -> hidden again', hid(w, 0)); w.close(); }
  w = await mk(html);
  { const old = card(w, 0); const t = w.document.createElement('template'); t.innerHTML = html[1].replace('data-tid="1"', 'data-tid="9"'); old.replaceWith(t.content.firstElementChild); await sleep(W); T('blocked card element replaced by a fine real card -> new visible', !hid(w, 9));
    const t2 = w.document.createElement('template'); t2.innerHTML = html[0].replace('data-tid="0"', 'data-tid="8"'); w.document.getElementById('feed').appendChild(t2.content.firstElementChild); await sleep(W); T('blocked real card appended later -> hidden', hid(w, 8)); w.close(); }
  const CI = [2, 1, 3, 4, 0].find(i => chText[i] && chText.filter(x => x === chText[i]).length === 1);
  if (CI !== undefined) {
    w = await mk(html, { keywords: [], hideChannels: [chText[CI]] });
    T('hideChannels: channel of card ' + CI + ' -> card ' + CI + ' hidden, others visible', hid(w, CI) && [0, 1, 2, 3, 4].filter(i => i !== CI).every(i => !hid(w, i)), JSON.stringify([0, 1, 2, 3, 4].map(i => hid(w, i))));
    const ce = channelOf(card(w, CI)); ce.textContent = 'Some Other Channel'; await sleep(W); T('channel recycled to another channel -> shown', !hid(w, CI));
    ce.textContent = chText[CI]; await sleep(W); T('channel recycled back -> hidden', hid(w, CI));
    ce.textContent = chText[CI]; w.close();
  } else if (S.noChannelText) T('hideChannels not covered here BY DESIGN (' + S.noChannelText + '): pinned, so channel text appearing in the capture fails this and turns the cases on', chText.every(x => !x), JSON.stringify(chText));
  else T('hideChannels coverage: one of the 5 real cards has a non-empty, unique channel (else the hideChannels cases would vanish silently)', false, JSON.stringify(chText));
  w = await mk(html, { keywords: [], showKeywords: [KW] });
  T('showKeywords: only card 0 visible', !hid(w, 0) && [1, 2, 3, 4].every(i => hid(w, i)), JSON.stringify([0, 1, 2, 3, 4].map(i => hid(w, i))));
  tEl(w, 0).textContent = 'nothing'; tEl(w, 1).textContent = 'with ' + KW; await sleep(W); T('showKeywords recycled: flipped', hid(w, 0) && !hid(w, 1), JSON.stringify([hid(w, 0), hid(w, 1)])); w.close();
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
