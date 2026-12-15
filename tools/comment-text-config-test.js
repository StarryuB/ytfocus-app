/* The comment body selector comes from filters.json (selectors.commentText), with the built-in pair as the fallback.
   Before this, injection.js read '#content-text, .comment-text' directly and filters.json's commentText entry was never
   consulted: editing it changed nothing. Three cases on the real comments capture
   (tests/dom-regression/fixtures/watch-comments-desktop.html.gz, 20 real threads):
     1. commentText replaced by a selector that matches nothing -> no thread is hidden (the list really drives the read);
     2. commentText removed -> the built-in pair still hides exactly the matching threads (an older list keeps working);
     3. filters.json as shipped -> same result as 2.
   Usage: NODE_PATH=<jsdom> node tools/comment-text-config-test.js */
const fs = require('fs'), zlib = require('zlib'), path = require('path');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const SRC = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const SEL = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors;
const FX = path.join(root, 'tests/dom-regression/fixtures/watch-comments-desktop.html.gz');
const KW = ['rick'];
let bad = 0;
const t = (n, v, extra) => { console.log((v ? 'PASS ' : 'FAIL ') + n + (extra !== undefined ? ' (' + extra + ')' : '')); if (!v) bad++; };

async function load(selectors) {
  const html = zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom = new JSDOM(html, { url: 'https://www.youtube.com/watch?v=dQw4w9WgXcQ', runScripts: 'outside-only', pretendToBeVisual: true });
  const cfg = { filterComments: true, hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: KW, showKeywords: [], showOnChannels: true };
  dom.window.eval(SRC.replace('__YTF_SELECTORS__', JSON.stringify(selectors)).replace('__YTF_CONFIG__', JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise((r) => setTimeout(r, 600));
  dom.window.document.body.appendChild(dom.window.document.createElement('div'));
  await new Promise((r) => setTimeout(r, 1500));
  const d = dom.window.document;
  const threads = [...d.querySelectorAll('ytd-comment-thread-renderer')];
  const hidden = threads.filter((x) => x.classList.contains('ytf-keyword-hidden'));
  return { total: threads.length, hidden: hidden.length };
}

(async () => {
  const broken = Object.assign({}, SEL, { commentText: ['.ytf-no-such-element-here'] });
  const noKey = Object.assign({}, SEL); delete noKey.commentText;

  const a = await load(broken);
  t('20 real comment threads on the capture', a.total === 20, a.total);
  t('commentText that matches nothing hides nothing (the list drives the read)', a.hidden === 0, a.hidden);

  const b = await load(noKey);
  t('commentText absent: the built-in pair still hides the matching threads', b.hidden === 10, b.hidden);

  const c = await load(SEL);
  t('filters.json as shipped hides the same 10', c.hidden === 10, c.hidden);

  console.log(bad ? 'FAIL comment-text-config ' + bad : 'PASS comment-text-config');
  process.exit(bad ? 1 : 0);
})();
