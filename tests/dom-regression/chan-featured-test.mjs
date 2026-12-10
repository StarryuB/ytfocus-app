// lane/chan-featured-dom: channel home featured video (ytm-channel-featured-video-renderer) must obey Hide keywords.
// Fixtures are the real elements from rig captures (Cromite + YTFocus 1.38, 2026-12-07): @FrenchPod101 and @ASMRMagic channel home.
// Run: node chan-featured-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const OLD = JSON.parse(SELJ); OLD.title = OLD.title.filter(s => !['h3', 'h4', '#title'].includes(s));
const OLDJ = JSON.stringify(OLD);
const FR = readFileSync(HERE + 'fixtures/chan-featured-french.html', 'utf8');
const AS = readFileSync(HERE + 'fixtures/chan-featured-asmr.html', 'utf8');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
function run(fx, path, cfg, selj) {
  const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-browse><div class="chan-header"><h1>Channel</h1></div><div class="chan-home">' + fx + '</div></ytm-browse></ytm-app></body></html>', { url: 'https://m.youtube.com' + path, runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', selj || SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hid = el => el.classList.contains('ytf-keyword-hidden');
const gone = (w, el) => hid(el) && w.getComputedStyle(el).display === 'none';
const KW = ['french', 'asmr', 'prank', 'cooking'];
{
  const w = run(FR, '/@frenchpod101', { keywords: KW }); await sleep(600);
  const f = w.document.querySelector('ytm-channel-featured-video-renderer');
  check('C1 French featured ("125 Must-Know French Words") hidden by keyword french', f && gone(w, f), f && f.className);
  check('C1b channel header untouched', !hid(w.document.querySelector('.chan-header')));
}
{
  const w = run(AS, '/@ASMRMagic', { keywords: KW }); await sleep(600);
  const f = w.document.querySelector('ytm-channel-featured-video-renderer');
  check('C2 ASMR featured hidden by keyword asmr', f && gone(w, f), f && f.className);
}
{
  const w = run(FR, '/@frenchpod101', { keywords: ['asmr', 'prank'] }); await sleep(600);
  const f = w.document.querySelector('ytm-channel-featured-video-renderer');
  check('C3 no matching keyword: featured stays visible', f && !hid(f) && w.getComputedStyle(f).display !== 'none');
}
{
  const w = run(FR, '/@frenchpod101', { keywords: [], showKeywords: ['kotlin'] }); await sleep(600);
  const f = w.document.querySelector('ytm-channel-featured-video-renderer');
  check('C4 channel page: Show-only topics do not hide the featured video (same as other channel cards)', f && !hid(f));
}
{
  const w = run(FR, '/@frenchpod101', { keywords: KW }); await sleep(600);
  const d = w.document, f = d.querySelector('ytm-channel-featured-video-renderer');
  f.querySelector('h3 span').textContent = 'Channel Trailer'; f.querySelector('h3 span').setAttribute('aria-label', 'Channel Trailer by X'); await sleep(900);
  check('C5 re-rendered with a non-matching title: shown again', !hid(f), f.className);
}
{
  const w = run(FR, '/@frenchpod101', { keywords: [], hideChannels: ['frenchpod101'] }); await sleep(600);
  check('C6 sanity: no crash with hideChannels, featured visible (no byline in this card)', !hid(w.document.querySelector('ytm-channel-featured-video-renderer')));
}
{
  const w = run(FR, '/@frenchpod101', { keywords: KW }, OLDJ); await sleep(600);
  check('C7 old filter list (no h3 title selector): French featured still hidden', gone(w, w.document.querySelector('ytm-channel-featured-video-renderer')));
}
console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
