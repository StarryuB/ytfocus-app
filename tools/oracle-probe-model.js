/* Model, not a fix: how much can a page script learn about the keyword list through fake cards? Run from the repo root: JSDOM_PATH=<jsdom> node tools/oracle-probe-model.js
 * The probe reads NO class and NO data-ytf attribute: only getComputedStyle(card).display, which is what a page can always measure on a hidden element
 * (the page CSS is the one rule .ytf-keyword-hidden{display:none}, like injection.css). So hiding the marker class or attribute would not stop it.
 * The probe clones a visible card, puts a word list as its title, and waits for the filter. "hidden" means some keyword occurs in the text (substring mode).
 * A guess list (dictionary) is then narrowed by group testing: about log2(n) probes per keyword found. SYNTHETIC secret; jsdom only, not a browser. */
const fs = require('fs'), path = require('path');
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const INJ = fs.readFileSync(path.join(process.cwd(), 'app/src/main/assets/injection.js'), 'utf8');
const SEL = { containers: ['ytm-video-with-context-renderer'], title: ['.t'], channel: ['.c'] };
const SECRET = 'qzxsecretkw';
const CFG = { keywords: [SECRET], hideChannels: [], showKeywords: [], showChannels: [] };
const DICT = ['minecraft', 'fortnite', 'drama', 'prank', 'asmr', 'react', SECRET, 'unboxing', 'mukbang', 'vlog', 'shorts', 'clickbait', 'tiktok', 'lofi', 'podcast', 'roblox'];
(async () => {
  const card = t => '<ytm-video-with-context-renderer><div class="t">' + t + '</div><div class="c">chan</div></ytm-video-with-context-renderer>';
  const html = '<!DOCTYPE html><html><head><style>.ytf-keyword-hidden{display:none!important}</style><script id="ytf-js">' + INJ.replace('__YTF_SELECTORS__', () => JSON.stringify(SEL)).replace('__YTF_CONFIG__', () => JSON.stringify(CFG)) + '</script></head><body>' + card('hello world') + '</body></html>';
  const dom = new JSDOM(html, { url: 'https://m.youtube.com/results?search_query=x', runScripts: 'dangerously', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  await new Promise(r => setTimeout(r, 300));
  const base = d.querySelector('ytm-video-with-context-renderer');
  let probes = 0;
  async function hidden(words) {
    probes++;
    const c = base.cloneNode(true); c.classList.remove('ytf-keyword-hidden'); c.removeAttribute('data-ytf-kw');
    c.querySelector('.t').textContent = words.join(' ');
    base.parentNode.appendChild(c);
    await new Promise(r => setTimeout(r, 120));
    const h = w.getComputedStyle(c).display === 'none'; c.remove(); return h;
  }
  async function find(words) { if (!(await hidden(words))) return []; if (words.length === 1) return words; const m = words.length >> 1; return (await find(words.slice(0, m))).concat(await find(words.slice(m))); }
  const found = await find(DICT);
  console.log('dictionary size ' + DICT.length + ', probes ' + probes + ', keywords recovered: ' + JSON.stringify(found));
  const ok = found.length === 1 && found[0] === SECRET;
  console.log(ok ? 'MODEL: the oracle works through computed style alone (no class or attribute read). Known design limit.' : 'MODEL: oracle did not recover the keyword (harness problem or the limit is closed): ' + JSON.stringify(found));
  process.exit(ok ? 0 : 1);
})();
