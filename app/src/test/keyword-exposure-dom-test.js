/* Where can YouTube's own page JS still learn the user's keywords / channels?
 * Place: app/src/test/keyword-exposure-dom-test.js (next to topics-dom-test.js; same fixture path and JSDOM_PATH convention).
 * Run:   JSDOM_PATH=<path to jsdom> node app/src/test/keyword-exposure-dom-test.js
 * NOT RUN by the author (no jsdom run). Predictions come from reading injection.js at 0cca076, marked [PRED].
 * SYNTHETIC secrets (SECRET_*). The page is the real fixture m-search.html.gz with page scripts added by this test.
 * The test plays "a page script that ran before ours" (YouTube's head scripts), which is the attacker model of T15.
 */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const INJ = fs.readFileSync(path.join(__dirname, '../main/assets/injection.js'), 'utf8');
const SEL = JSON.parse(fs.readFileSync(path.join(__dirname, '../../../filters/filters.json'), 'utf8')).selectors;
const FIX = zlib.gunzipSync(fs.readFileSync(path.join(__dirname, '../../../tests/dom-regression/fixtures/m-search.html.gz'))).toString('utf8');

const SECRET_KW = 'qzxsecretkw', SECRET_HAZ = 'a"b\\c</script><!--', SECRET_CH = 'Zq Secret Channel', SECRET_SHOW = 'qzxshowkw';
const CFG = { hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: [SECRET_KW, SECRET_HAZ, 'lofi'], hideChannels: [SECRET_CH], showKeywords: [], showChannels: [] };
const SECRETS = [SECRET_KW, SECRET_CH, 'qzxshowkw', 'a"b'];

/* A page script that ran first: records everything a MutationObserver sees, then keeps globals/console/error baselines. */
const SPY = `
(function(){
  var all = window.__seen = [];
  var oldSeen = window.__old = [];   /* characterDataOldValue: reported apart, see the README limit */
  var seen = { push: function(x){ if (new RegExp(['qzx'+'secretkw','Zq Secret '+'Channel','qzx'+'showkw','a"'+'b'].join('|')).test(x) && all.length < 200) all.push(x); } };   /* only what carries a secret is kept: the page adds a lot of nodes */
  function dump(n, d){ if(!n||d>6) return; if(n.data!=null) seen.push('data:'+n.data); if(n.textContent) seen.push('text:'+n.textContent);
    if(n.attributes) for(var i=0;i<n.attributes.length;i++) seen.push('attr:'+n.attributes[i].name+'='+n.attributes[i].value);
    for(var c=n.firstChild;c;c=c.nextSibling) dump(c,d+1); }
  new MutationObserver(function(ms){ ms.forEach(function(m){
    seen.push('target:'+(m.target.id||m.target.nodeName)); if(m.oldValue) oldSeen.push('old:'+m.oldValue);
    if(m.attributeName) seen.push('attrchg:'+m.attributeName+'='+(m.target.getAttribute&&m.target.getAttribute(m.attributeName)));
    [].forEach.call(m.addedNodes,function(n){dump(n,0)}); [].forEach.call(m.removedNodes,function(n){dump(n,0)}); }); })
    .observe(document,{childList:true,subtree:true,attributes:true,attributeOldValue:true,characterData:true,characterDataOldValue:true});
  window.__globalsBefore = Object.getOwnPropertyNames(window);
  window.__errors = []; window.addEventListener('error', function(e){ window.__errors.push(String(e.message)+'|'+String(e.error&&e.error.stack)); });
  window.__console = []; ['log','info','warn','error','debug'].forEach(function(k){ var o=console[k]; console[k]=function(){ window.__console.push([].slice.call(arguments).map(String).join(' ')); return o&&o.apply(console,arguments); }; });
})();`;

async function load(cfg) {
  const injected = '<script>' + SPY + '</script><script id="ytf-js">' + INJ.replace('__YTF_SELECTORS__', () => JSON.stringify(SEL)).replace('__YTF_CONFIG__', () => JSON.stringify(cfg).replace(/</g, '\\u003c')) + '</script>';
  /* ^ the </script> escape is my assumption of what the Kotlin injector does; the real escaping is NOT tested here (see the .kt side). */
  /* the fixture's own scripts are dropped (they fail in jsdom and are not the subject): the only page script that runs first is SPY */
  const html = FIX.replace(/<script\b[\s\S]*?<\/script>/gi, '').replace(/<head[^>]*>/i, m => m + injected);
  const dom = new JSDOM(html, { url: 'https://m.youtube.com/results?search_query=x', runScripts: 'dangerously', pretendToBeVisual: true });
  /* wait for the filter to act (up to 8 s: a loaded machine made a fixed 700 ms flaky), then a little longer so later mutations settle */
  for (let t = 0; t < 80 && !dom.window.document.querySelector('.ytf-keyword-hidden'); t++) await new Promise(r => setTimeout(r, 100));
  await new Promise(r => setTimeout(r, 300));
  return dom;
}
const hit = s => SECRETS.filter(k => s.includes(k));
const results = [];
function check(name, pass, why) { results.push(pass); console.log((pass ? 'PASS ' : 'FAIL ') + name + (pass ? '' : '  -> ' + why)); }

(async () => {
  const dom = await load(CFG); const w = dom.window, d = w.document;
  check('sanity: the filter ran (a card is hidden by "lofi")', d.querySelectorAll('.ytf-keyword-hidden').length > 0, 'no hidden card: harness is wrong, the rest means nothing');

  /* 1 [PRED RED] me.textContent='' queues a childList record whose removedNodes holds the Text node that still carries the config JSON. */
  const seen = w.__seen.join('\n');
  check('1 an earlier MutationObserver never sees the keywords in added/removed nodes or attribute values', hit(seen).length === 0, 'leaked via observer: ' + hit(seen).join(', ') + ' (Text node removed by textContent="" keeps its data)');

  console.log('   info 1b (known limit, not asserted): an observer with characterDataOldValue registered earlier ' + (w.__old.some(x => hit(x).length) ? 'DOES' : 'does not') + ' see the old config text');

  /* 2 [PRED PASS] whole DOM after the run: markup, attributes, classes, inline styles, titles. */
  const html = d.documentElement.outerHTML;
  check('2 the DOM after the run has no keyword or channel anywhere in its markup', hit(html).length === 0, 'found in outerHTML: ' + hit(html).join(', '));

  /* 3 [PRED PASS] globals, storage, console, errors. */
  const newGlobals = Object.getOwnPropertyNames(w).filter(k => !w.__globalsBefore.includes(k));
  const store = JSON.stringify([...Object.entries(w.sessionStorage), ...Object.entries(w.localStorage)]);
  const side = newGlobals.join(',') + '|' + store + '|' + w.__console.join('|') + '|' + w.__errors.join('|');
  check('3 no new window globals, storage, console output or error events carry a keyword', hit(side).length === 0, 'found: ' + hit(side).join(', ') + ' in ' + side.slice(0, 300));
  console.log('   info: new globals = [' + newGlobals.join(', ') + ']  (reported, not asserted: jsdom adds some itself)');

  /* 4 [PRED PASS] the script element is gone for later readers. */
  check('4 document.getElementById("ytf-js") and document.scripts expose no config later', !d.getElementById('ytf-js') && ![...d.scripts].some(s => hit(s.textContent).length), 'script element or text still reachable');

  /* 5 [DESIGN LIMIT, informational] oracle: a page can probe the filter with a fake card and read ytf-keyword-hidden. Pins that the leak exists; it cannot be
   *   closed without changing how hiding is shown, so the honest fix is a README line, not a code change. */
  const cards = [...d.querySelectorAll('ytm-video-with-context-renderer')].filter(c => !c.classList.contains('ytf-keyword-hidden'));
  let probed = null;
  if (cards.length) {
    async function probe(word) {
      const c = cards[0].cloneNode(true); c.classList.remove('ytf-keyword-hidden'); c.removeAttribute('data-ytf-kw');
      const leaves = [...c.querySelectorAll('*')].filter(e => e.children.length === 0 && (e.textContent || '').trim().length > 0).sort((a, b) => b.textContent.length - a.textContent.length);
      if (!leaves.length) return null; leaves[0].textContent = word;
      cards[0].parentNode.appendChild(c); await new Promise(r => setTimeout(r, 300));
      return c.classList.contains('ytf-keyword-hidden');
    }
    probed = [await probe('lofi'), await probe('zzzqnotakeyword')];
  }
  console.log('   info 5 (known design limit, not asserted): a page script can probe the filter with a fake card and read its class. ' + (probed === null ? 'no card in fixture' : 'oracle: "lofi" hidden=' + probed[0] + ', unrelated word hidden=' + probed[1]));

  console.log(results.every(Boolean) ? 'ALL PASS' : 'SOME FAIL');
  process.exit(results.every(Boolean) ? 0 : 1);
})();
