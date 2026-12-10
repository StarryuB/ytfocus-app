// flushDirty work bound, real injection.js in jsdom, deterministic work counter (scanCard calls, hooked at the function head; load-independent).
// A feed of 200 cards; in ONE task 30 x (remove the first card + append a new one). Every removal marks the feed dirty (a removed-only record has no added element, so the observer marks the record's target), and flushDirty used to run scanNode(feed) once PER marked entry: ~60 x 200 card judgments for 60 mutations. Same target twice in one flush gives the same result, so it must be judged once.
// RED = scanCard calls over the frame exceed 6 x (cards + mutations). Also checked: final state right (blocked card hidden, others shown), a card recycled after the storm still rejudged. Run: node flush-dedupe-work-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js0 = readFileSync(process.env.INJ || HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
const HOOK = 'function scanCard(el) {'; if (!js0.includes(HOOK)) { console.log('FAIL hook not found: ' + HOOK); process.exit(1); }
const js = js0.replace(HOOK, HOOK + ' window.__SC=(window.__SC||0)+1;');
const card = (i, t) => `<ytm-compact-video-renderer id="c${i}"><a href="/watch?v=v${String(i).padStart(9, '0')}0"><h3 class="media-item-headline">${t}</h3></a></ytm-compact-video-renderer>`;
const N = 200; let cards = ''; for (let i = 0; i < N; i++) cards += card(i, i % 10 === 0 ? 'blocked ' + i : 'fine ' + i);
const dom = new JSDOM(`<!doctype html><body><ytm-app><div id="feed">${cards}</div></ytm-app></body>`, { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
const w = dom.window, d = w.document;
w.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify({ keywords: ['blocked'], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: true })));
await sleep(500);
const feed = d.getElementById('feed'); const hid = id => d.getElementById(id).classList.contains('ytf-keyword-hidden');
check('initial: blocked hidden, fine shown', hid('c0') && hid('c10') && !hid('c1'), JSON.stringify([hid('c0'), hid('c1')]));
const s0 = w.__SC || 0; let nid = N; const M = 30;
for (let k = 0; k < M; k++) { feed.removeChild(feed.firstElementChild); const x = d.createElement('div'); x.innerHTML = card(nid, nid % 10 === 0 ? 'blocked ' + nid : 'fine ' + nid); feed.appendChild(x.firstElementChild); nid++; }
await sleep(700);
const calls = (w.__SC || 0) - s0, limit = 6 * (N + 2 * M);
check(`scanCard calls for ${2 * M} mutations in one frame: ${calls} (limit ${limit})`, calls <= limit, `${calls} > ${limit}: flushDirty judged the same container once per marked entry`);
check('after the storm: new blocked cards hidden, new fine cards shown, old blocked card gone', hid('c200') && hid('c210') && hid('c220') && !hid('c205') && !hid('c229'), JSON.stringify([hid('c200'), hid('c210'), hid('c220'), hid('c205'), hid('c229')]));
/* recycle after the storm still works */
const c = d.getElementById('c100'); c.querySelector('h3').textContent = 'blocked now'; await sleep(300); check('a card recycled to a blocked title after the storm is hidden', hid('c100'));
c.querySelector('h3').textContent = 'fine again'; await sleep(300); check('and shown again when recycled back', !hid('c100'));
console.log(`\nran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
