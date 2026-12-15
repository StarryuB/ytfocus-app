/* The comments selector group must name every comment surface a real mobile watch page
 * renders (2026-12-15 corpus: comments-entry-point-teaser-view-model,
 * yt-comment-teaser-carousel-item-view-model, yt-comments-entry-point-message-view-model,
 * yt-comment-input-box-carousel-item-view-model), and the optional comment keyword filter
 * must still hide only real comment bodies: an entry point or the composer is never hidden
 * as if it were a comment, even when a keyword appears in its own text. */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const js = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const SEL = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors;
let ok = true; const t = (n, v) => { console.log((v ? 'PASS ' : 'FAIL ') + n); if (!v) ok = false; };
const g = SEL.comments || [];
const ENTRY = ['comments-entry-point-teaser-view-model', 'yt-comment-teaser-carousel-item-view-model', 'yt-comments-entry-point-message-view-model', 'yt-comment-input-box-carousel-item-view-model'];
/* the three thread names the app already shipped: no new thread name is invented here,
 * only the four entry-point names a real capture shows are added */
const THREADS = ['ytm-comment-thread-renderer', 'ytd-comment-thread-renderer', 'ytd-comment-view-model'];
t('group names every thread element seen in a real capture: ' + THREADS.filter(x => g.includes(x)).join(','), THREADS.every(x => g.includes(x)));
t('group names every comment entry point seen in a real capture: ' + ENTRY.filter(x => g.includes(x)).join(','), ENTRY.every(x => g.includes(x)));
/* a real capture that renders the teaser surfaces (corpus, 2026-12-15) */
const real = path.join(root, 'tests/dom-corpus/pages/watch/watch-watch-ad5e8bb6.html.gz');
if (fs.existsSync(real)) {
  const doc = new JSDOM(zlib.gunzipSync(fs.readFileSync(real)).toString()).window.document;
  const hit = doc.querySelectorAll(g.join(',')).length;
  t('real captured watch page: the group matches the teaser surfaces (' + hit + ' elements)', hit > 0);
} else t('real captured watch page fixture present (skipped: corpus not in this checkout)', true);
/* synthetic: all four entry points plus a matching and a non-matching real thread */
const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-watch>' +
  '<comments-entry-point-teaser-view-model id="ep">spamword 90%</comments-entry-point-teaser-view-model>' +
  '<yt-comment-teaser-carousel-item-view-model id="ct">spamword teaser</yt-comment-teaser-carousel-item-view-model>' +
  '<yt-comments-entry-point-message-view-model id="em">spamword message</yt-comments-entry-point-message-view-model>' +
  '<yt-comment-input-box-carousel-item-view-model id="ib">spamword add a comment</yt-comment-input-box-carousel-item-view-model>' +
  '<ytm-comment-thread-renderer id="th"><div id="content-text">this one says spamword</div></ytm-comment-thread-renderer>' +
  '<ytm-comment-thread-renderer id="ok"><div id="content-text">nothing to see</div></ytm-comment-thread-renderer>' +
  '</ytm-watch></body></html>', { url: 'https://m.youtube.com/watch?v=x', runScripts: 'outside-only' });
dom.window.eval(js.replace('__YTF_SELECTORS__', JSON.stringify(SEL)).replace('__YTF_CONFIG__', JSON.stringify({ filterComments: true, keywords: ['spamword'], hideChannels: [], showKeywords: [], showChannels: [] })));
setTimeout(() => {
  const d = dom.window.document;
  const hid = id => d.getElementById(id).classList.contains('ytf-keyword-hidden');
  t('comment body with the keyword is hidden', hid('th'));
  t('comment body without the keyword stays', !hid('ok'));
  for (const id of ['ep', 'ct', 'em', 'ib']) t('entry point / composer #' + id + ' is never hidden as a comment', !hid(id));
  console.log(ok ? 'PASS comments-group' : 'FAIL comments-group');
  process.exit(ok ? 0 : 1);
}, 400);
