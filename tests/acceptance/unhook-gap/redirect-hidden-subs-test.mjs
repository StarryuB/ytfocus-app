// ACCEPTANCE test for lane/unhook-gap (critic review by lane/fuzz-ytf): redirectHomeToSubs + default hideSubscriptions must not
// leave the user on an invisible page. Run against a lane's assets: YTF_ASSETS=/path/to/app/src/main/assets node redirect-hidden-subs-test.mjs
// SYNTHETIC DOM. Not part of the app build.
import { readFileSync } from 'node:fs'; import { createRequire } from 'node:module';
const require = createRequire(import.meta.url); const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const HERE = new URL('./', import.meta.url).pathname;
const A = process.env.YTF_ASSETS || HERE + '../../../app/src/main/assets';
const FILT = process.env.YTF_FILTERS || HERE + '../../../filters/filters.json';
const js = readFileSync(A + '/injection.js', 'utf8'), css = readFileSync(A + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(FILT, 'utf8')).selectors);
async function subsVisible(cfg) {
  const dom = new JSDOM('<!doctype html><html><body><ytd-browse page-subtype="subscriptions"><div id="x">Subscriptions feed</div></ytd-browse></body></html>', { url: 'https://www.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window; const st = w.document.createElement('style'); st.textContent = css; w.document.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await new Promise(r => setTimeout(r, 400));
  return w.getComputedStyle(w.document.querySelector('ytd-browse')).display !== 'none';
}
let fail = 0; const t = (n, ok) => { if (!ok) fail++; console.log(ok ? 'PASS' : 'FAIL', n); };
t('control: hideSubscriptions alone hides the subscriptions page (by design)', !(await subsVisible({ hideSubscriptions: true })));
t('control: neither toggle: page visible', await subsVisible({ hideSubscriptions: false }));
t('redirectHomeToSubs + hideSubscriptions (default on): the page it redirects to must be visible', await subsVisible({ hideSubscriptions: true, redirectHomeToSubs: true }));
process.exit(fail ? 1 : 0);
