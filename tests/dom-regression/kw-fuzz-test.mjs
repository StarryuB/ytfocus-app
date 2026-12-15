// lane/fuzz-ytf: keyword compiler fuzz on the real injection.js (jsdom, SYNTHETIC titles). Run: node kw-fuzz-test.mjs
// Covers T10 (=game vs Gamer, fold nhac/nhạc, 2000-line list, regex-like lines) plus markers, zero-width, Unicode, very long lines.
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const out = [];
const log = s => { out.push(s); console.log(s); };
const check = (n, c, d) => { c ? pass++ : fail++; log((c ? ' PASS ' : ' FAIL ') + n + (c ? '' : '  ' + (d || ''))); };
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const card = (i, t, ch = 'Kênh X') => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=v${i}"><h3 class="media-item-headline">${esc(t)}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${esc(ch)}</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>`;
function mk(titles, cfg, chans) {
  const body = titles.map((t, i) => card(i, t, chans ? chans[i] : undefined)).join('');
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-browse class="YtmBrowseHost"><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>${body}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  const t0 = Date.now();
  let err = null;
  try { w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg)))); } catch (e) { err = e; }
  return { w, d, err, t0 };
}
async function hidden(titles, cfg, wait = 500, chans) {
  const r = mk(titles, cfg, chans);
  await sleep(wait);
  const cs = [...r.d.querySelectorAll('ytm-rich-item-renderer')];
  return { hid: cs.map(c => c.classList.contains('ytf-keyword-hidden')), err: r.err, ms: Date.now() - r.t0 };
}
const SAFE = ['Cooking pasta at home', 'hello world', 'Cách nấu ăn ngon', 'Python in 100 Seconds', 'x'];

// ---- T10a: =game vs Gamer
{
  const T = ['Game', 'game', 'Gamer', 'Games', 'GAME!', 'game-play', 'a game b', 'mygame', 'game2', 'gamé', 'Gaming', 'the Game Awards'];
  const want = [1, 1, 0, 0, 1, 1, 1, 0, 0, 1, 0, 1];
  const r = await hidden(T, { keywords: ['=game'] });
  check('T10a =game hides word "game" only (not Gamer/Games/mygame/game2/Gaming)', r.hid.map(Number).join() === want.join(), 'got ' + r.hid.map(Number).join() + ' want ' + want.join());
  const r2 = await hidden(T, { keywords: ['game'] });
  check('T10a plain "game" hides every title containing game', r2.hid.map(Number).join() === [1,1,1,1,1,1,1,1,1,1,0,1].join(), r2.hid.map(Number).join());  /* Gaming has no 'game' */
  const r3 = await hidden(T, { keywords: ['^game'] });
  check('T10a ^game hides titles that start with game', r3.hid.map(Number).join() === [1,1,1,1,1,1,0,0,1,1,0,0].join(), r3.hid.map(Number).join());
  const r4 = await hidden(T, { keywords: ['=game !awards'] });
  check('T10a exclusions: "=game !awards" spares the Game Awards title', !r4.hid[11] && r4.hid[0], r4.hid.map(Number).join());
}
// ---- T10b: fold
{
  const r = await hidden(['Nhạc trẻ 2026', 'nhac thieu nhi', 'NHẠC', 'Nhạc'.normalize('NFD'), 'nhàc', 'Học piano'], { keywords: ['nhạc'] });
  check('T10b keyword "nhạc" matches nhac / Nhạc / NFD / NHẠC', r.hid.slice(0, 4).every(Boolean) && !r.hid[5], r.hid.map(Number).join());
  const r2 = await hidden(['Nhạc trẻ 2026', 'nhac thieu nhi', 'Học piano'], { keywords: ['nhac'] });
  check('T10b keyword "nhac" (no accent) matches Nhạc', r2.hid[0] && r2.hid[1] && !r2.hid[2], r2.hid.map(Number).join());
}
// ---- T10c: 2000 lines
{
  const kws = []; let x = 12345; const rnd = () => (x = (x * 1103515245 + 12345) & 0x7fffffff);
  for (let i = 0; i < 2000; i++) kws.push(['', '=', '^'][rnd() % 3] + 'zq' + rnd().toString(36) + (i % 7 ? '' : ' !nope'));
  kws.push('=pasta');
  const titles = [...SAFE, ...Array.from({ length: 195 }, (_, i) => 'Video number ' + i + ' about things')];
  const r = await hidden(titles, { keywords: kws }, 1500);
  check('T10c 2000 keyword lines: no throw', !r.err, String(r.err));
  check('T10c 2000 lines: "=pasta" hides only the pasta title, none of the 195 filler titles', r.hid[0] && r.hid.filter(Boolean).length === 1, 'hidden ' + r.hid.filter(Boolean).length);
  log(`  T10c time to load+filter 200 cards with 2001 lines: ${r.ms} ms (jsdom, node, includes 1.5 s wait)`);
}
// ---- T10d: regex-like and marker-only lines must never match everything
{
  const lines = ['(', ')', '[', ']', '.*', '.', 'a|b', '\\', '?', '+', '$', '^', '=', '!', '!=', '= ', '=^', '^=', '==', '^^', '*', '{', '}', '(?i)', '[a-z]+', '\\d', '|', '', ' ', '\u200b', '=\u200b', '!x', '! x', '=!', '^!'];
  const bad = [];
  for (const l of lines) {
    const r = await hidden(SAFE, { keywords: [l] }, 350);
    if (r.err) bad.push(JSON.stringify(l) + ' threw ' + r.err);
    else if (r.hid.every(Boolean)) bad.push(JSON.stringify(l) + ' hides EVERYTHING');
    else if (r.hid.some(Boolean)) log('  info: ' + JSON.stringify(l) + ' hides ' + r.hid.map((h, i) => h ? JSON.stringify(SAFE[i]) : '').filter(Boolean).join(','));
  }
  check('T10d regex-like / marker-only lines: no throw, none match-all', bad.length === 0, bad.join(' | '));
  const r = await hidden(['Use .* in grep', 'a.*b', 'plain text', 'f(x) = 1', 'arr[0]'], { keywords: ['.*', '(', '['] }, 400);
  check('T10d ".*" "(" "[" match literally: only titles that contain them', r.hid.map(Number).join() === '1,1,0,1,1', r.hid.map(Number).join());
}
// ---- markers, zero-width, Unicode
{
  const T = ['Game night', 'game', 'Gameover', 'games'];
  const cases = [
    ['zero-width inside keyword "ga\\u200bme"', 'ga\u200bme', [1, 1, 1, 1]],
    ['zero-width after "="', '=\u200bgame', [1, 1, 0, 0]],
    ['zero-width joiner/BOM "=\\uFEFFgame"', '=\uFEFFgame', [1, 1, 0, 0]],
    ['full-width "ＧＡＭＥ"', 'ＧＡＭＥ', [1, 1, 1, 1]],
    ['full-width marker "＝game"', '＝game', [1, 1, 0, 0]],
    ['full-width exclusion "game ！night"', 'game ！night', [0, 1, 1, 1]],
    ['glued bang is literal "game!night"', 'game!night', [0, 0, 0, 0]],
    ['double marker "==game" is literal', '==game', [0, 0, 0, 0]],
    ['leading spaces "   =game  "', '   =game  ', [1, 1, 0, 0]],
    ['tab before bang "game\\t!night"', 'game\t!night', [0, 1, 1, 1]],
    ['uppercase marker word "=GAME"', '=GAME', [1, 1, 0, 0]],
  ];
  for (const [n, kw, want] of cases) {
    const r = await hidden(T, { keywords: [kw] }, 400);
    check('syntax: ' + n, r.hid.map(Number).join() === want.join(), 'got ' + r.hid.map(Number).join() + ' want ' + want.join());
  }
  // Unicode
  const U = [['emoji keyword "🎮"', '🎮', ['🎮 time', 'no emoji', '🎮'], [1, 0, 1]], ['CJK "ゲーム"', 'ゲーム', ['ゲーム実況', 'ゲ', 'game'], [1, 0, 0]], ['Thai', 'เกม', ['เกมใหม่', 'เก'], [1, 0]], ['Turkish dotted İ vs i', 'istanbul', ['İstanbul trip', 'ISTANBUL'], [1, 1]], ['German ß (folds to ss, as JsonFilter.norm)', 'strasse', ['Große Straße', 'STRASSE'], [1, 1]], ['đ/Đ fold: =dien matches Điện/dien/điện, not Diễn-viên-less word', '=dien', ['Điện thoại', 'dien', 'điện máy', 'dienthoai'], [1, 1, 1, 0]]];
  for (const [n, kw, T2, want] of U) {
    const r = await hidden(T2, { keywords: [kw] }, 400);
    check('unicode: ' + n, r.hid.map(Number).join() === want.join(), 'got ' + r.hid.map(Number).join() + ' want ' + want.join());
  }
}
// ---- very long lines / hostile sizes
{
  for (const [n, kw, wait] of [['100k-char keyword', 'a'.repeat(100000), 1000], ['100k-char exact keyword', '=' + 'ab'.repeat(50000), 1000], ['10k exclusions', 'game ' + Array.from({ length: 10000 }, (_, i) => '!x' + i).join(' '), 1500], ['100k combining marks', 'e' + '\u0301'.repeat(100000), 1500], ['50k "!"', '!'.repeat(50000), 1000]]) {
    const t0 = Date.now(); const r = await hidden(['Game', 'e', 'aaa'], { keywords: [kw] }, wait);
    const ms = Date.now() - t0;
    check(`long: ${n}: no throw, finishes (${ms} ms incl ${wait} ms wait)`, !r.err && ms < wait + 6000, String(r.err) + ' ' + ms);
  }
  const titleHuge = 'game ' + 'x'.repeat(2_000_000);
  const t0 = Date.now(); const r = await hidden([titleHuge, 'ok'], { keywords: ['=game'] }, 1500);
  check(`long: 2 MB title with "=game": hidden, ${Date.now() - t0} ms`, r.hid[0] && !r.hid[1], r.hid.join());
  const many = 'ab '.repeat(300000) + 'game'; const t1 = Date.now();
  const r2 = await hidden([many], { keywords: ['=game'] }, 1500);
  check(`long: 900 KB title word search: ${Date.now() - t1} ms`, r2.hid[0], r2.hid.join());
}
// ---- hideChannels / show-only with weird entries
{
  const r = await hidden(SAFE, { hideChannels: ['=', '^', '.*', '(', ''], keywords: [] }, 400, SAFE.map(() => 'Chan plain'));
  check('channels: marker-only / regex-like channel entries do not hide everything', !r.err && !r.hid.every(Boolean), r.hid.map(Number).join());
  const r2 = await hidden(SAFE, { showKeywords: ['', '=', '!x'], keywords: [] }, 400);
  log('  info: show-only with only empty/marker lines hides ' + r2.hid.map(Number).join(''));
  check('show-only with only empty lines: no throw', !r2.err);
}
log(`kw-fuzz: ${pass} pass, ${fail} fail`);
import { writeFileSync, mkdirSync } from 'node:fs';
try { mkdirSync('/work/shared/ytf-critic', { recursive: true }); writeFileSync('/work/shared/ytf-critic/T10.txt', out.join('\n') + '\n'); } catch (e) { console.log('could not write T10.txt', e.message); }
process.exit(fail ? 1 : 0);
