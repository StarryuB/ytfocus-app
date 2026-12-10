// Failure-injection for assets/injection.js under jsdom: hostile config, hostile selector lists, hostile DOM.
// Run: NODE_PATH=<dir with jsdom>/node_modules node tools/fi-injection-test.js
const fs = require('fs'), path = require('path');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src0 = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const filters = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8'));
const GOOD = filters.selectors;
const BASE = { hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: [] };
const card = (t, c) => `<ytm-video-with-context-renderer><a class="media-item-headline"><span>${t}</span></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${c || 'chan'}</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>`;
const PAGE = (n, extra) => `<!doctype html><html lang="en"><head></head><body>${Array.from({ length: n }, (_, i) => card(i % 2 ? 'lofi beats ' + i : 'cooking ' + i)).join('')}${extra || ''}</body></html>`;

let fails = 0, total = 0;
function report(name, ok, detail) { total++; if (!ok) fails++; console.log((ok ? 'PASS ' : 'FAIL ') + name + (detail ? '  ' + detail : '')); }

async function run(name, { cfg, sel, html, wait = 600, url = 'https://m.youtube.com/results?search_query=x' }) {
  const errors = [];
  const vc = new VirtualConsole(); vc.on('jsdomError', e => errors.push('jsdomError: ' + (e.detail && e.detail.message || e.message)));
  const dom = new JSDOM(html || PAGE(10), { url, runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: vc });
  dom.window.addEventListener('error', e => errors.push('error: ' + e.message));
  const code = src0.replace('__YTF_SELECTORS__', () => JSON.stringify(sel === undefined ? GOOD : sel)).replace('__YTF_CONFIG__', () => (typeof cfg === 'function' ? cfg() : JSON.stringify(cfg === undefined ? BASE : cfg)));
  const t0 = Date.now();
  try { dom.window.eval(code); } catch (e) { errors.push('throw: ' + e.message); }
  await new Promise(r => setTimeout(r, wait));
  const d = dom.window.document;
  const cards = d.querySelectorAll('ytm-video-with-context-renderer');
  const hidden = d.querySelectorAll('ytm-video-with-context-renderer.ytf-keyword-hidden');
  const out = { errors, cards: cards.length, hidden: hidden.length, ms: Date.now() - t0, dom };
  dom.window.close();
  return out;
}

(async () => {
  // A. hostile config values: never throw, and a sane keyword next to garbage still works
  const cfgs = {
    'cfg null': 'null', 'cfg string': '"str"', 'cfg number': '5', 'cfg array': '[]',
    'keywords null': JSON.stringify({ keywords: null }),
    'keywords is a string': JSON.stringify({ keywords: 'lofi' }),
    'keywords with non-strings': JSON.stringify({ keywords: [null, 5, {}, [], true, 'lofi'] }),
    'regex-special keywords': JSON.stringify({ keywords: ['(', '[', '*', '\\', 'a{2,', '^$', '.*', ' ', '', 'lofi'] }),
    'hideChannels garbage': JSON.stringify({ hideChannels: [null, 5, {}], showKeywords: 7, showChannels: 'x', keywords: ['lofi'] }),
  };
  for (const [name, c] of Object.entries(cfgs)) {
    const r = await run(name, { cfg: () => c });
    const mustHide = /non-strings|regex-special|garbage|is a string/.test(name);
    report('A ' + name + ': no error', r.errors.length === 0, r.errors.join(' | ').slice(0, 160));
    if (mustHide && !/is a string/.test(name)) report('A ' + name + ': the sane keyword still hides lofi cards', r.hidden === 5, `hidden=${r.hidden}/5`);
  }
  { const r = await run('20000 keywords', { cfg: () => JSON.stringify({ keywords: Array.from({ length: 20000 }, (_, i) => 'zzword' + i).concat(['lofi']) }), wait: 1500 });
    report('A 20000 keywords: no error, lofi hidden, settles', r.errors.length === 0 && r.hidden === 5, `hidden=${r.hidden}/5 ${r.ms} ms ${r.errors[0] || ''}`); }
  { const r = await run('1 MB keyword', { cfg: () => JSON.stringify({ keywords: ['x'.repeat(1e6), 'lofi'] }), wait: 1500 });
    report('A 1 MB keyword: no error, lofi hidden', r.errors.length === 0 && r.hidden === 5, `hidden=${r.hidden}/5 ${r.ms} ms ${r.errors[0] || ''}`); }

  // B. hostile selector lists (a bad remote filter update must not switch the filter off)
  const bad = ['::bad(', '[', 'a[', ':not(', '>>', '{}', ''];
  const sels = {
    'sel null': null, 'sel empty object': {}, 'sel arrays of junk': Object.fromEntries(Object.keys(GOOD).map(k => [k, ['', null, 5, {}]])),
    'sel title group = junk + valid': Object.assign({}, GOOD, { title: bad.concat(GOOD.title) }),
    'sel containers = junk + valid': Object.assign({}, GOOD, { containers: bad.concat(GOOD.containers) }),
    'sel channel group = junk + valid': Object.assign({}, GOOD, { channel: bad.concat(GOOD.channel) }),
  };
  for (const [name, s] of Object.entries(sels)) {
    const r = await run(name, { cfg: { keywords: ['lofi'] }, sel: s });
    report('B ' + name + ': no error', r.errors.length === 0, r.errors.join(' | ').slice(0, 160));
    if (/junk \+ valid/.test(name)) report('B ' + name + ': valid selectors still filter (lofi hidden)', r.hidden === 5, `hidden=${r.hidden}/5`);
  }

  // C. hostile DOM / size
  { const r = await run('no body', { cfg: { keywords: ['lofi'] }, html: '<!doctype html><html></html>' }); report('C no body: no error', r.errors.length === 0, r.errors[0]); }
  { const r = await run('empty doc', { cfg: { keywords: ['lofi'] }, html: '' }); report('C empty document: no error', r.errors.length === 0, r.errors[0]); }
  { const deep = '<div>'.repeat(3000) + card('lofi deep') + '</div>'.repeat(3000);
    const r = await run('deep', { cfg: { keywords: ['lofi'] }, html: PAGE(2, deep), wait: 1200 }); report('C 3000-deep nesting: no error, deep lofi card hidden', r.errors.length === 0 && r.hidden >= 2, `hidden=${r.hidden} ${r.errors[0] || ''}`); }
  { const r = await run('20k cards', { cfg: { keywords: ['lofi'] }, html: PAGE(20000), wait: 4000 });
    report('C 20000 cards: no error, all 10000 lofi hidden', r.errors.length === 0 && r.hidden === 10000, `hidden=${r.hidden}/10000 ${r.ms} ms ${r.errors[0] || ''}`); }
  { const huge = card('x'.repeat(5e6)); const r = await run('5 MB title', { cfg: { keywords: ['lofi'] }, html: PAGE(2, huge), wait: 1500 }); report('C 5 MB title: no error', r.errors.length === 0, `${r.ms} ms ${r.errors[0] || ''}`); }

  console.log(`\n${total - fails}/${total} passed`);
  process.exit(fails ? 1 : 0);
})();
