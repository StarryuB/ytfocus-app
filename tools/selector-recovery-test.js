/* Selector recovery, measured: what each fallback finds on the committed captures, and what happens when YouTube renames the
   markup in five different ways. Prints two tables and asserts them.

   Table A (real captures): for every group with a fallback, how many elements the group's own selectors match (P), how many the
   fallback matches (F), how many are the same element (same), how many the fallback adds (extra) and how many it misses (miss).

   Table B (five renames of the real m-search capture, keyword "lofi"): does the app recover, how many cards does it hide that do
   carry the keyword (correct), how many it hides that do not (wrong), and how many elements it hides at all. A style the app cannot
   recover is printed as NOT RECOVERED and must hide nothing: detection is allowed to fail, hiding the wrong thing is not.

   Run: NODE_PATH=<jsdom> node tools/selector-recovery-test.js */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const SEL = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const CFG = JSON.stringify({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: ['lofi'], showKeywords: [], showOnChannels: true });
const FB = {
  title: 'h3, h4, [role="heading"]',
  searchCards: 'ytm-video-with-context-renderer, ytd-video-renderer, ytd-compact-video-renderer, #contents > *',
  shortsLink: 'a[href*="/shorts/"]',
  comments: '#comments, ytm-comments-section, ytd-comments, [id*="comment"]',
  watchChannel: '#owner a[href^="/@"], ytm-slim-owner-renderer a[href^="/@"], ytd-watch-metadata a[href^="/@"]',
  channel: 'ytm-badge-and-byline-renderer span, [class*="byline"] span'
};
const sleep = ms => new Promise(r => setTimeout(r, ms));
const page = name => zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-regression/fixtures', name + '.html.gz'))).toString('utf8')
  .replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
const containerTags = () => { const t = new Set(); for (const s of SEL.containers) { const m = /^([a-z][a-z0-9-]*)$/.exec(s); if (m) t.add(m[1]); } return [...t]; };
function renameTags(html, to) { let o = html; for (const t of containerTags()) o = o.replace(new RegExp('<' + t + '(?=[\\s/>])', 'gi'), '<' + to).replace(new RegExp('</' + t + '>', 'gi'), '</' + to + '>'); return o; }

let pass = 0, fail = 0;
const check = (n, c, d) => { if (c) { pass++; console.log(' PASS ' + n); } else { fail++; console.log(' FAIL ' + n + ' ' + (d === undefined ? '' : d)); } };

/* ---- Table A ---- */
function tableA() {
  console.log('\nTABLE A: fallback against the group it replaces, on the committed captures');
  console.log('  capture              group         P     F   same  extra  miss');
  for (const name of ['m-search', 'watch', 'channel-videos-real', 'channel-shorts']) {
    const d = new JSDOM(page(name), { url: 'https://m.youtube.com/' }).window.document;
    for (const k of Object.keys(FB)) {
      let P = [], F = [];
      try { P = [...d.querySelectorAll((SEL[k] || []).join(','))]; } catch (e) { P = []; }
      try { F = [...d.querySelectorAll(FB[k])]; } catch (e) { F = []; }
      const same = F.filter(e => P.indexOf(e) >= 0).length;
      console.log('  ' + name.padEnd(20) + ' ' + k.padEnd(12) + String(P.length).padStart(4) + String(F.length).padStart(6) +
        String(same).padStart(6) + String(F.length - same).padStart(6) + String(P.length - same).padStart(6));
    }
  }
}
/* ---- Table B: five renames of the real search capture ---- */
function styleTag(h) { return renameTags(h, 'ytm-feed-item-renderer'); }
function styleTagAndClass(h) { return renameTags(h, 'ytm-feed-item-renderer').replace(/class="item\b/g, 'class="cell').replace(/item adaptive-feed-item/g, 'cell adaptive-cell'); }
function styleInnerWrapper(h) { return renameTags(h, 'ytm-feed-item-renderer').replace(/<ytm-feed-item-renderer([^>]*)>/gi, '<ytm-feed-item-renderer$1><div class="cell-wrap">').replace(/<\/ytm-feed-item-renderer>/gi, '</div></ytm-feed-item-renderer>'); }
function styleHeadingElement(h) { return renameTags(h, 'ytm-feed-item-renderer').replace(/<h3(\s|>)/gi, '<div role="heading"$1').replace(/<\/h3>/gi, '</div>'); }
function styleShadow(h, win) {
  /* the cards move inside a shadow root: querySelectorAll on the document cannot see them, and neither can the filter */
  const doc = win.document;
  doc.body.innerHTML = h;
  const host = doc.createElement('div');
  doc.body.appendChild(host);
  const sr = host.attachShadow({ mode: 'open' });
  /* every card the container selectors find moves inside the shadow root: the light DOM then has no card at all */
  for (const c of [...doc.querySelectorAll(SEL.containers.join(','))]) sr.appendChild(c);
  return doc.body.innerHTML;
}
async function run(html, url, { shadow = false } = {}) {
  const dom = new JSDOM('<body></body>', { url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.navigator.sendBeacon = () => true;
  dom.window.document.body.innerHTML = shadow ? styleShadow(html, dom.window) : html;
  const beacons = [];
  dom.window.navigator.sendBeacon = (u, b) => { if (u.startsWith('/__ytf_health')) beacons.push(u); return true; };
  dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(SEL)).replace('__YTF_CONFIG__', CFG));
  for (let i = 0; i < 4; i++) { dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await sleep(2100); }
  const doc = dom.window.document;
  const hidden = [...doc.querySelectorAll('.ytf-keyword-hidden')];
  /* only a CARD judgement can be wrong here: a section or a blocked-query container the filter emptied is marked as such and hides
     nothing of its own. A judged card is wrong when the keyword is not in it, or when it holds more than one card. */
  const judged = hidden.filter(el => el.getAttribute('data-ytf-kw') === '1' || el.getAttribute('data-ytf-auto') === '1');
  const wrong = judged.filter(el => !/lofi/i.test(el.textContent || '') || el.querySelectorAll('h3, [role="heading"]').length > 1);
  const recovered = beacons.some(u => /[?&]g=(containers|title)&/.test(u) && +new RegExp('[?&]c=([0-9]+)').exec(u)[1] > 0);
  const zero = beacons.some(u => /[?&]g=containers&/.test(u) && /[?&]p=0(&|$)/.test(u));
  return { hidden: judged.length, correct: judged.length - wrong.length, wrong: wrong.length, recovered, zero, beacons };
}
(async () => {
  tableA();
  console.log('\nTABLE B: five renames of the real search capture (keyword "lofi", 4 sweeps)');
  console.log('  style                 recovered  hidden  correct  wrong');
  const rows = [];
  const styles = [
    ['1 tag renamed', styleTag, false, true],
    ['2 tag+class renamed', styleTagAndClass, false, true],
    ['3 wrapper inside card', styleInnerWrapper, false, true],
    ['4 heading is a div', styleHeadingElement, false, true],
    ['5 title is a plain span', h => renameTags(h, 'ytm-feed-item-renderer').replace(/<h3(\s|>)/gi, '<span class="ytLockupMetadataViewModelTitle"$1').replace(/<\/h3>/gi, '</span>'), false, false],
    ['6 cards in shadow DOM', h => h, true, false]
  ];
  const search = page('m-search');
  for (const [name, fn, shadow, shouldRecover] of styles) {
    const html = shadow ? search : fn(search);
    const r = await run(html, 'https://m.youtube.com/results?search_query=chill', { shadow });
    rows.push([name, r]);
    console.log('  ' + name.padEnd(22) + (r.recovered ? 'yes' : 'NO ').padEnd(11) + String(r.hidden).padStart(5) +
      String(r.correct).padStart(9) + String(r.wrong).padStart(7) + (r.recovered ? '' : '   NOT RECOVERED'));
    check('style "' + name + '": nothing hidden that no rule asked for', r.wrong === 0, 'wrong=' + r.wrong);
    if (shouldRecover) {
      check('style "' + name + '": recovered', r.recovered, JSON.stringify(r.beacons));
      check('style "' + name + '": still hides the matching cards', r.correct > 0, 'correct=' + r.correct);
    } else {
      check('style "' + name + '": reported as dead, not silently recovered', r.zero && !r.recovered, JSON.stringify(r.beacons));
      check('style "' + name + '": hides nothing when it cannot see the cards', r.hidden === 0, 'hidden=' + r.hidden);
    }
  }
  console.log('\n' + (fail === 0 ? 'OK ' : 'FAIL ') + pass + ' passed, ' + fail + ' failed');
  process.exit(fail === 0 ? 0 : 1);
})();
