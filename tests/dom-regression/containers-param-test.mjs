// lane/containers-home: every CONTAINERS tag goes through the same scanCard (TITLE_SEL, then link fallback), so the home / subs / history
// feeds (no signed-in dump available) are judged exactly like the real search/watch/channel DOM. This test proves it per tag with two card shapes
// built from real structure: (a) title in h3 with link (ytm-video-with-context, compact-video, rich-item), (b) only a link with aria-label/title
// and no heading (shorts/lockup variants). Run: node containers-param-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SEL = JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors;
const SELJ = JSON.stringify(SEL);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
/* renderers the JSON filter already knows (JsonFilter VIDEO_KEYS: reelItemRenderer, videoCardRenderer, movieRenderer, gridVideoRenderer) plus the watch autoplay card.
   Their ytm-* tag names follow the renderer name; NOT seen in any real DOM capture we have (unverified), so this is a defensive DOM fallback. */
const EXTRA = ['ytm-reel-item-renderer', 'ytm-video-card-renderer', 'ytm-compact-movie-renderer', 'ytm-grid-video-renderer', 'ytm-compact-autoplay-renderer'];
const TAGS = SEL.containers.filter(t => t.startsWith('ytm-') || t.startsWith('yt-')).concat(EXTRA);
const shapeA = (tag, i, title) => `<${tag} id="c${i}"><a href="/watch?v=v${i}"><h3 class="media-item-headline"><span>${title}</span></h3></a></${tag}>`;
const shapeB = (tag, i, title) => `<${tag} id="d${i}"><a href="/watch?v=w${i}" aria-label="${title} by Chan 12K views 1 day ago 10 minutes"><img alt=""></a></${tag}>`;
async function go(path, hideShorts) {
  let body = '';
  TAGS.forEach((t, i) => { body += shapeA(t, i, 'French cooking show') + shapeB(t, i, 'ASMR rain sounds') + shapeA(t, 100 + i, 'Piano lesson') + shapeB(t, 100 + i, 'Piano lesson two'); });
  const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-browse><div id="feed">' + body + '</div></ytm-browse></ytm-app></body></html>', { url: 'https://m.youtube.com' + path, runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['french', 'asmr'], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: !!hideShorts })));
  await sleep(700);
  return d;
}
const hid = el => el && el.classList.contains('ytf-keyword-hidden');
for (const path of ['/', '/feed/subscriptions', '/feed/history']) {
  const d = await go(path);
  const bad = [];
  TAGS.forEach((t, i) => {
    const a = d.getElementById('c' + i), b = d.getElementById('d' + i), p = d.getElementById('c' + (100 + i)), q = d.getElementById('d' + (100 + i));
    if (!hid(a)) bad.push(t + ' A-title-not-hidden');
    if (!hid(b)) bad.push(t + ' B-link-only-not-hidden');
    if (hid(p) || hid(q)) bad.push(t + ' non-matching-hidden');
  });
  check(`P ${path}: all ${TAGS.length} container tags hide matching titles (heading shape + link-only shape), keep others`, bad.length === 0, bad.join('; '));
}
console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
