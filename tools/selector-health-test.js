/* Selector health: every sweep counts what each selector group matched and reports a group that fell to zero to /__ytf_health,
   so a YouTube rename is no longer silent. Cases: a real page stays quiet; a renamed card tag is detected and recovered by shape;
   a page whose cards cannot be told apart from a list is reported and NOTHING is hidden; a sample of the page is sent once.
   Real markup: tests/dom-regression/fixtures/m-search.html.gz (43 titles, 32 cards, 57 watch links). */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const SEL = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const cfg = JSON.stringify({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: [], showKeywords: [], showOnChannels: true });
const cfgLofi = JSON.stringify({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: ['lofi'], showKeywords: [], showOnChannels: true });
const sleep = ms => new Promise(r => setTimeout(r, ms));

function realPage(name) {
  const html = zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-regression/fixtures', name + '.html.gz'))).toString('utf8');
  return html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
}
/* every tag a container selector names, renamed: what a YouTube refactor looks like from here */
function renameContainers(html, to) {
  const tags = new Set();
  for (const s of SEL.containers) { const m = /^([a-z][a-z0-9-]*)$/.exec(s); if (m) tags.add(m[1]); }
  let out = html;
  for (const t of tags) out = out.replace(new RegExp('<' + t + '(?=[\\s/>])', 'gi'), '<' + to).replace(new RegExp('</' + t + '>', 'gi'), '</' + to + '>');
  return out;
}
async function run(html, url, config, sweeps) {
  const dom = new JSDOM('<body></body>', { url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.document.body.innerHTML = html;
  const beacons = [];
  dom.window.navigator.sendBeacon = (u, b) => { beacons.push({ u, body: b === undefined ? null : String(b) }); return true; };
  dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(SEL)).replace('__YTF_CONFIG__', config));
  for (let i = 0; i < (sweeps || 4); i++) {
    dom.window.document.body.appendChild(dom.window.document.createElement('i'));
    dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
    await sleep(2100);
  }
  return { dom, beacons, doc: dom.window.document };
}
const healthBeacons = bs => bs.filter(b => b.u.startsWith('/__ytf_health'));
const param = (u, k) => { const m = new RegExp('[?&]' + k + '=(-?[0-9]+|[a-z0-9_-]*)').exec(u); return m ? m[1] : null; };
let pass = 0, fail = 0;
function check(name, cond, detail) { if (cond) { pass++; console.log(' PASS', name); } else { fail++; console.log(' FAIL', name, detail === undefined ? '' : detail); } }

(async () => {
  const search = realPage('m-search');
  const jobs = [];
  /* 1. a healthy real page: counts fine, no report at all */
  jobs.push((async () => {
    const { beacons, doc } = await run(search, 'https://m.youtube.com/results?search_query=lofi', cfg);
    check('healthy page sends no health report', healthBeacons(beacons).length === 0, JSON.stringify(beacons.map(b => b.u)));
    check('healthy page hides no card without a rule', doc.querySelectorAll('.ytf-keyword-hidden').length === 0);
  })());
  /* 2. the card tag is renamed: detected, recovered by shape, nothing hidden that no rule asked for */
  jobs.push((async () => {
    const { beacons, doc } = await run(renameContainers(search, 'ytm-feed-item-renderer'), 'https://m.youtube.com/results?search_query=lofi', cfg);
    const hb = healthBeacons(beacons);
    const one = hb[0];
    check('renamed card tag: one containers report', hb.filter(b => param(b.u, 'g') === 'containers').length === 1, JSON.stringify(beacons.map(b => b.u)));
    check('renamed card tag: reported as zero', !!one && param(one.u, 'g') === 'containers' && param(one.u, 'p') === '0', one && one.u);
    const c = one ? +param(one.u, 'c') : 0;
    check('renamed card tag: recovered by shape (c >= 25)', c >= 25, 'c=' + c);
    check('renamed card tag: no sample while recovery worked', !!one && param(one.u, 'h') === null, one && one.u);
    check('renamed card tag: nothing hidden without a rule', doc.querySelectorAll('.ytf-keyword-hidden').length === 0);
  })());
  /* 3. same rename with a keyword: only the matching cards go, the shape walk never takes a list */
  jobs.push((async () => {
    /* the query itself is clean ("chill"): a blocked query would hide the whole results container by design, which is not a card */
    const { doc, beacons } = await run(renameContainers(search, 'ytm-feed-item-renderer'), 'https://m.youtube.com/results?search_query=chill', cfgLofi);
    const hidden = [...doc.querySelectorAll('.ytf-keyword-hidden')];
    const lofi = [...doc.querySelectorAll('h3')].filter(h => /lofi/i.test(h.textContent || ''));
    check('renamed card tag + keyword: cards hidden', hidden.length >= 5, 'hidden=' + hidden.length);
    check('renamed card tag + keyword: every hidden card carries the keyword', hidden.every(el => /lofi/i.test(el.textContent || '')), hidden.map(el => (el.textContent || '').slice(0, 40)));
    /* a section that the filter emptied on purpose keeps its own mark (data-ytf-sec); a CARD we judged never covers two titles */
    const cards = hidden.filter(el => el.getAttribute('data-ytf-sec') !== '1' && el.getAttribute('data-ytf-qb') !== '1');
    check('renamed card tag + keyword: a list is never hidden as a card (no judged card holds 2+ titles)',
      cards.every(el => el.querySelectorAll('h3').length <= 1), cards.filter(el => el.querySelectorAll('h3').length > 1).map(el => el.tagName + ':' + el.querySelectorAll('h3').length));
    check('renamed card tag + keyword: a container hide is marked (section or blocked query), never a bare class',
      hidden.length === cards.length || hidden.every(el => el.getAttribute('data-ytf-sec') === '1' || el.getAttribute('data-ytf-qb') === '1'), hidden.map(el => el.tagName + ':' + (el.getAttribute('data-ytf-sec') || el.getAttribute('data-ytf-qb') || 'bare')));
    check('renamed card tag + keyword: the matching titles are the ones hidden', hidden.length >= Math.min(5, lofi.length));
    check('renamed card tag + keyword: one containers report', healthBeacons(beacons).filter(b => param(b.u, 'g') === 'containers').length === 1);
  })());
  /* 4. cards that cannot be told apart from a list (two titles in one wrapper): reported, sample sent, nothing hidden */
  jobs.push((async () => {
    const wrap = '<div id="contents"><div class="wrap"><h3>lofi one</h3><a href="/watch?v=a1">x</a><h3>lofi two</h3><a href="/watch?v=a2">x</a></div></div>'
      + Array.from({ length: 8 }, (_, i) => '<a href="/watch?v=z' + i + '">z' + i + '</a>').join('');
    const { doc, beacons } = await run(wrap, 'https://m.youtube.com/results?search_query=chill', cfgLofi);
    const one = healthBeacons(beacons)[0];
    check('unreadable cards: containers reported at zero', !!one && param(one.u, 'g') === 'containers' && param(one.u, 'p') === '0', one && one.u);
    check('unreadable cards: nothing recovered (c=0)', !!one && param(one.u, 'c') === '0', one && param(one.u, 'c'));
    check('unreadable cards: nothing hidden', doc.querySelectorAll('.ytf-keyword-hidden').length === 0, doc.querySelectorAll('.ytf-keyword-hidden').length);
    check('unreadable cards: a sample is attached', !!one && one.body !== null && one.body.length > 0);
    check('unreadable cards: the sample carries a hash and its size', !!one && /[?&]h=[0-9a-f]{8}/.test(one.u) && +param(one.u, 'n') === one.body.length, one && one.u);
    check('unreadable cards: the sample has no script', !!one && one.body !== null && !/<script/i.test(one.body));
  })());
  /* 5. the markup comes back: the report is withdrawn with a p>0 report for the same group */
  jobs.push((async () => {
    const dom = new JSDOM('<body>' + renameContainers(search, 'ytm-feed-item-renderer') + '</body>', { url: 'https://m.youtube.com/results?search_query=lofi', runScripts: 'outside-only', pretendToBeVisual: true });
    const beacons = [];
    dom.window.navigator.sendBeacon = (u, b) => { beacons.push({ u, body: b === undefined ? null : String(b) }); return true; };
    dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(SEL)).replace('__YTF_CONFIG__', cfg));
    for (let i = 0; i < 4; i++) { dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await sleep(2100); }
    dom.window.document.body.insertAdjacentHTML('beforeend', '<ytm-video-with-context-renderer><h3>a video</h3><a href="/watch?v=back1">x</a></ytm-video-with-context-renderer>');
    for (let i = 0; i < 2; i++) { dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await sleep(2100); }
    const hb = healthBeacons(beacons).filter(b => param(b.u, 'g') === 'containers');
    check('recovered: a zero report then a p>0 report', hb.length === 2 && param(hb[0].u, 'p') === '0' && +param(hb[1].u, 'p') > 0, JSON.stringify(hb.map(b => b.u)));
  })());
  await Promise.all(jobs);
  console.log((fail === 0 ? 'OK ' : 'FAIL ') + pass + ' passed, ' + fail + ' failed');
  process.exit(fail === 0 ? 0 : 1);
})();
