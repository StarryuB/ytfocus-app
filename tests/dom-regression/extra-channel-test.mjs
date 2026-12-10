// EXTRA_CHANNEL (injection.js): the channel selector the app adds for yt-lockup-view-model cards. dom-fuzz-real-cards reads it from the same
// file to build its oracle, so a wrong or deleted value would move the oracle with the app. This test does not: the expected channel name is a
// literal from the real capture, and the check is behavioural (hideChannels on that name must hide the lockups, another name must not).
// Run: node extra-channel-test.mjs   (INJ=<other injection.js> runs it against a mutant)
import { readFileSync } from 'node:fs'; import { gunzipSync } from 'node:zlib';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const src = readFileSync(process.env.INJ || HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELO = JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors; const SELJ = JSON.stringify(SELO);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const CHANNEL = 'CodeWithHarry';   // the channel of the real playlist-m-cont-s* capture
const raw = readFileSync(HERE + 'fixtures/playlist-m-cont-s1.html.gz'); const html = (raw[0] === 0x1f && raw[1] === 0x8b ? gunzipSync(raw) : raw).toString('utf8');
const doc = new JSDOM(html).window.document;
const lockups = [...doc.querySelectorAll('yt-lockup-view-model')].filter(el => !(el.parentElement && el.parentElement.closest('yt-lockup-view-model')));
check('capture has real lockups (>= 20 top-level yt-lockup-view-model)', lockups.length >= 20, String(lockups.length));
// 1. the selector the app declares must read the real channel text from those cards
const m = /var EXTRA_CHANNEL = (\[[^\]]*\]);/.exec(src);
check('EXTRA_CHANNEL is declared in injection.js and is a non-empty array of strings', !!m && (() => { try { const a = (new Function('return ' + m[1]))(); return Array.isArray(a) && a.length > 0 && a.every(x => typeof x === 'string' && x.length > 5); } catch (e) { return false; } })());
const extra = m ? (new Function('return ' + m[1]))() : [];
const names = lockups.map(el => { const c = extra.length ? el.querySelector(extra.join(',')) : null; return c ? c.textContent.trim() : ''; });
const hit = names.filter(n => n === CHANNEL).length;
check('EXTRA_CHANNEL reads the channel name "' + CHANNEL + '" on most real lockups (>= 80%)', hit >= lockups.length * 0.8, hit + '/' + lockups.length + ' ' + JSON.stringify([...new Set(names)].slice(0, 5)));
// 2. the app must use it: hideChannels judged on lockups
async function hidden(cfg) {
  const dom = new JSDOM('<!doctype html><body><div id="h"></div></body>', { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document, h = d.getElementById('h');
  const picks = lockups.filter((el, i) => names[i] === CHANNEL).slice(0, 6);
  for (const p of picks) { const t = d.createElement('div'); t.innerHTML = p.outerHTML; h.appendChild(t.firstElementChild); }
  w.eval(src.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true }, cfg))));
  await sleep(700);
  const cs = [...d.querySelectorAll('yt-lockup-view-model')];
  return { n: cs.length, hid: cs.filter(c => c.classList.contains('ytf-keyword-hidden')).length };
}
const a = await hidden({ hideChannels: [CHANNEL] });
check('hideChannels "' + CHANNEL + '" hides every lockup of that channel (the channel comes from EXTRA_CHANNEL)', a.n >= 3 && a.hid === a.n, JSON.stringify(a));
const b = await hidden({ hideChannels: ['SomeoneElseEntirely'] });
check('control: hideChannels of another channel hides none of them', b.n >= 3 && b.hid === 0, JSON.stringify(b));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
