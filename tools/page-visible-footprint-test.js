/* What can a page script of youtube.com see of YTFocus? Run from the repo root: JSDOM_PATH=<jsdom> node tools/page-visible-footprint-test.js
 * Synthetic page (a few cards), SYNTHETIC secrets, selectors reduced to the three groups the card scan needs.
 * Two parts: LEAKS (asserted, must be clean: no keyword text reachable) and FOOTPRINT (the census of what identifies YTFocus; pinned so a new
 * global, attribute or event name shows up in review). Detecting YTFocus is possible and by design; reading the keywords must not be.
 * Not an on-device check: jsdom does not do the parser's microtask checkpoint, so the "earlier observer" case is only what jsdom does. */
const fs = require('fs'), path = require('path');
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const INJ = fs.readFileSync(path.join(process.cwd(), 'app/src/main/assets/injection.js'), 'utf8');
const SEL = { containers: ['ytm-video-with-context-renderer'], title: ['.t'], channel: ['.c'] };
const KW = 'qzxsecretkw', CH = 'qzxsecretch';
const CFG = { hideHome: true, hideShorts: true, keywords: [KW, 'lofi'], hideChannels: [CH, 'qzxnotonpage'], showKeywords: [], showChannels: [] };
const SECRETS = [KW, CH];
const SPY = `(function(){window.__seen=[];window.__before=Object.getOwnPropertyNames(window).concat(Object.getOwnPropertySymbols(window).map(String));
 window.__ev=[];['ytf-locchange'].forEach(function(n){window.addEventListener(n,function(){window.__ev.push(n)})});
 new MutationObserver(function(ms){ms.forEach(function(m){[].forEach.call(m.addedNodes,function(n){window.__seen.push(n.textContent||'')});[].forEach.call(m.removedNodes,function(n){window.__seen.push(n.textContent||'')})})}).observe(document,{childList:true,subtree:true,characterData:true});})();`;
const card = (t, c) => '<ytm-video-with-context-renderer><div class="t">' + t + '</div><div class="c">' + c + '</div></ytm-video-with-context-renderer>';
(async () => {
  const inj = '<script>' + SPY + '</script><script id="ytf-js">' + INJ.replace('__YTF_SELECTORS__', () => JSON.stringify(SEL)).replace('__YTF_CONFIG__', () => JSON.stringify(CFG)) + '</script>';
  const html = '<!DOCTYPE html><html><head>' + inj + '</head><body>' + card('lofi mix', 'A') + card('cats', 'B') + card('news', 'D') + '</body></html>';
  const dom = new JSDOM(html, { url: 'https://m.youtube.com/results?search_query=x', runScripts: 'dangerously', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  for (let t = 0; t < 50 && !d.querySelector('.ytf-keyword-hidden'); t++) await new Promise(r => setTimeout(r, 100));
  await new Promise(r => setTimeout(r, 300));
  let fail = 0; const ok = (n, c, why) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (c ? '' : ' -> ' + why)); if (!c) fail++; };
  const has = s => SECRETS.filter(k => s.includes(k));
  ok('sanity: the filter ran (1 of 3 cards hidden)', d.querySelectorAll('.ytf-keyword-hidden').length === 1, 'hidden=' + d.querySelectorAll('.ytf-keyword-hidden').length);
  /* LEAKS */
  const clean = d.documentElement.outerHTML;
  ok('L1 no keyword or channel in the markup after the run', has(clean).length === 0, has(clean).join());
  ok('L2 an observer registered earlier sees no keyword in added or removed nodes', has(w.__seen.join('\n')).length === 0, has(w.__seen.join('\n')).join());
  ok('L3 the script element is gone', !d.getElementById('ytf-js') && ![...d.scripts].some(s => has(s.textContent).length), 'still there');
  const names = Object.getOwnPropertyNames(w).filter(k => !w.__before.includes(k) && !['__before', '__ev', '__seen'].includes(k)).concat(Object.getOwnPropertySymbols(w).map(String).filter(k => !w.__before.includes(k)));
  const vals = names.map(k => { try { return String(w[k]); } catch (e) { return ''; } }).join('|');
  ok('L4 no new window name or value carries a keyword', has(names.join(',') + vals).length === 0, has(names.join(',') + vals).join());
  ok('L5 storage holds no keyword', has(JSON.stringify([...Object.entries(w.sessionStorage), ...Object.entries(w.localStorage)])).length === 0, 'storage');
  /* FOOTPRINT: what identifies YTFocus (pinned) */
  const symbols = Object.getOwnPropertySymbols(w).map(String).filter(k => !k.includes('webidl2js'));
  console.log('   footprint symbols on window: ' + symbols.join(', '));
  ok('F1 window symbol footprint is exactly Symbol(ytf.injected)', symbols.join() === 'Symbol(ytf.injected)', symbols.join());
  const newNames = Object.getOwnPropertyNames(w).filter(k => !w.__before.includes(k) && !['__before', '__ev', '__seen'].includes(k));
  ok('F2 no new string-named window property', newNames.length === 0, newNames.join());
  const cls = [...d.documentElement.classList].sort();
  console.log('   html classes: ' + cls.join(' '));
  ok('F3 html classes are only ytf-* (toggle flags readable by the page)', cls.length > 0 && cls.every(c => c.startsWith('ytf-')), cls.join());
  const attrs = new Set(); d.querySelectorAll('*').forEach(e => [...e.attributes].forEach(a => { if (a.name.startsWith('data-ytf')) attrs.add(a.name); }));
  console.log('   data-ytf-* attributes: ' + [...attrs].sort().join(', '));
  ok('F4 data-ytf-* attributes are the known set', [...attrs].sort().join() === 'data-ytf-kw,data-ytf-page', [...attrs].sort().join());
  ok('F5 the hidden cards carry data-ytf-kw=1 (a page can tell WHICH cards a rule matched, not the word)', d.querySelectorAll('[data-ytf-kw="1"]').length === 1, 'n=' + d.querySelectorAll('[data-ytf-kw="1"]').length);
  console.log(fail ? 'SOME FAIL' : 'ALL PASS'); process.exit(fail ? 1 : 0);
})();
