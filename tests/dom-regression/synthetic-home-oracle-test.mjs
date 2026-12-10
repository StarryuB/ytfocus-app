// Synthetic signed-in Home/Subs through the DOM layer (real injection.js + filters.json, jsdom): kept ids, kept shelf titles (no empty shelf header left), continuation item untouched.
// Table: tests/fixtures/synthetic-home/synthetic-home-oracle.mjs. Evidence notes: docs/SYNTHETIC-SIGNEDIN.md. Run: node synthetic-home-oracle-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
import { CASES, homeOracleJson, subsOracleJson, homeOracleHtml, subsOracleHtml } from '../fixtures/synthetic-home/synthetic-home-oracle.mjs';
const HERE = new URL('./', import.meta.url).pathname;
const FIX = HERE + '../fixtures/synthetic-home/';
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
check('home-oracle-synthetic.json equals builder', readFileSync(FIX + 'home-oracle-synthetic.json', 'utf8') === JSON.stringify(homeOracleJson()));
check('subscriptions-oracle-synthetic.json equals builder', readFileSync(FIX + 'subscriptions-oracle-synthetic.json', 'utf8') === JSON.stringify(subsOracleJson()));
check('oracle cases file equals CASES', readFileSync(FIX + 'home-oracle-cases.json', 'utf8') === JSON.stringify(CASES));
for (const [label, html, url] of [['home', homeOracleHtml(), 'https://m.youtube.com/'], ['subscriptions', subsOracleHtml(), 'https://m.youtube.com/feed/subscriptions']]) {
  for (const c of CASES) {
    const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
    const w = dom.window, d = w.document;
    const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
    w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, c.cfg))));
    await sleep(450);
    const gone = el => { for (let e = el; e && e !== d.documentElement; e = e.parentElement) if (e.classList.contains('ytf-keyword-hidden') || w.getComputedStyle(e).display === 'none') return true; return false; };
    const ids = [...d.querySelectorAll('a[href*="/watch?v="], a[href^="/shorts/"]')].filter(a => !gone(a)).map(a => a.getAttribute('href').replace(/^.*[?=]v=|^\/shorts\//, ''));
    const shelves = [...d.querySelectorAll('ytm-rich-section-renderer')].filter(s => !gone(s)).map(s => s.querySelector('h2').textContent);
    check(`${label}: ${c.name} (ids)`, JSON.stringify(ids) === JSON.stringify(c.domKept), JSON.stringify(ids) + ' want ' + JSON.stringify(c.domKept));
    check(`${label}: ${c.name} (shelf titles)`, JSON.stringify(shelves) === JSON.stringify(c.shelves), JSON.stringify(shelves) + ' want ' + JSON.stringify(c.shelves));
    check(`${label}: ${c.name} (continuation item stays)`, !gone(d.getElementById('cont')));
  }
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`);
process.exit(fail || !pass ? 1 : 0);
