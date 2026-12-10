// critic #25: DOM layer expectations for the same cases as LayerParityTest.kt (jsdom, injection.js real). SYNTHETIC.
import { readFileSync } from 'node:fs'; import { createRequire } from 'node:module';
const require = createRequire(import.meta.url); const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const HERE = new URL('./', import.meta.url).pathname, A = HERE + '../../app/src/main/assets';
const js = readFileSync(A + '/injection.js', 'utf8'), css = readFileSync(A + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const card = (t, c) => `<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=1"><h3 class="media-item-headline">${t}</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${c}</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>`;
async function kept(cfg, t, c) {
  const dom = new JSDOM(`<!doctype html><body><ytm-app><ytm-browse><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>${card(t, c)}</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window; const st = w.document.createElement('style'); st.textContent = css; w.document.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await new Promise(r => setTimeout(r, 400));
  return !w.document.querySelector('ytm-rich-item-renderer').classList.contains('ytf-keyword-hidden');
}
let fail = 0;
const cases = JSON.parse(readFileSync(HERE + '../fixtures/layer-parity.json', 'utf8'));
for (const c of cases) { const got = await kept(c.cfg, c.title, c.channel); const ok = got === c.kept; if (!ok) fail++; console.log(ok ? 'PASS' : 'FAIL', c.name, 'kept=' + got); }
console.log(fail ? 'layer-parity FAIL' : 'layer-parity all pass'); process.exit(fail ? 1 : 0);
