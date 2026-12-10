// Fixture regression test: replays real captured YouTube DOM through the real
// injection.js and asserts the filter behaves per page type. No network.
// Run: node fixture-test.mjs   (needs fixtures/*.html.gz, npm i jsdom)
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import { JSDOM } from 'jsdom';

const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = process.argv[2] || HERE + '../../app/src/main/assets';
const injectionSrc = readFileSync(ASSETS + '/injection.js', 'utf8');

const PAGES = {
  search:           { url: 'https://m.youtube.com/results?search_query=lofi%20beats' },
  watch:            { url: 'https://m.youtube.com/watch?v=aqz-KE-bpKQ' },
  channel:          { url: 'https://m.youtube.com/@BlenderOfficial' },
  'channel-shorts': { url: 'https://m.youtube.com/@BlenderOfficial/shorts' },
  home:             { url: 'https://m.youtube.com/' },
  shorts:           { url: null }, // recorded in fixture-meta.json
  subscriptions:    { url: 'https://m.youtube.com/feed/subscriptions' },
};

let meta = {};
try { meta = JSON.parse(readFileSync(HERE + 'fixtures/fixture-meta.json', 'utf8')); } catch {}

function loadPage(name) {
  const f = HERE + 'fixtures/' + name + '.html.gz';
  if (!existsSync(f)) return null;
  let html = gunzipSync(readFileSync(f)).toString('utf8');
  html = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
  const url = (meta[name] && meta[name].url) || PAGES[name] && PAGES[name].url || 'https://m.youtube.com/';
  const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
  return dom;
}

function inject(dom, cfg) {
  const sel = JSON.stringify(JSON.parse(readFileSync(new URL('../../filters/filters.json', import.meta.url), 'utf8')).selectors);
  const src = injectionSrc.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify(cfg));
  dom.window.eval(src);
}

const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0, skip = 0;
function check(name, cond, detail) {
  if (cond) { pass++; console.log(' PASS', name); }
  else { fail++; console.log(' FAIL', name, detail || ''); }
}

async function run() {
  // ---- search: title keyword hides cards; channel keyword hides cards ----
  {
    const dom = loadPage('search');
    if (!dom) { fail++; console.log(' FAIL search (fixture missing)'); } else {
      const w = dom.window;
      inject(dom, { keywords: ['lofi'], hideChannels: [], showKeywords: [], showChannels: [] });
      await sleep(600);
      const cards = [...w.document.querySelectorAll('ytm-video-with-context-renderer')];
      check('search: fixture has cards', cards.length > 5, 'cards=' + cards.length);
      const hidden = cards.filter(c => c.classList.contains('ytf-keyword-hidden'));
      check('search: title-kw "lofi" hides most cards', hidden.length >= cards.length * 0.5, hidden.length + '/' + cards.length);

      const dom2 = loadPage('search');
      const w2 = dom2.window;
      inject(dom2, { keywords: [], hideChannels: ['Lofi Girl'], showKeywords: [], showChannels: [] });
      await sleep(600);
      const cards2 = [...w2.document.querySelectorAll('ytm-video-with-context-renderer')];
      const hidden2 = cards2.filter(c => c.classList.contains('ytf-keyword-hidden'));
      check('search: channel-kw "Lofi Girl" hides its cards (channel extraction works)', hidden2.length >= 1, hidden2.length + '/' + cards2.length);
      const visible2 = cards2.filter(c => !c.classList.contains('ytf-keyword-hidden'));
      check('search: channel-kw does not hide everything', visible2.length >= 1, visible2.length + ' visible');
    }
  }

  // ---- watch: channel keyword shows "Video unavailable" ----
  {
    const dom = loadPage('watch');
    if (!dom) { fail++; console.log(' FAIL watch (fixture missing)'); } else {
      const w = dom.window;
      // selector-level: the fixed extraction must find the channel name
      const extracted = w.document.querySelector('yt-channel-bar-header-view-model');
      const aria = extracted ? (extracted.getAttribute('aria-label') || '') : '';
      check('watch: yt-channel-bar-header-view-model aria-label carries channel', /blender/i.test(aria), 'aria=' + JSON.stringify(aria.slice(0, 60)));
      inject(dom, { keywords: ['=blender'], hideChannels: [], showKeywords: [], showChannels: [] });
      await sleep(800);
      check('watch: kw "=blender" replaces page with unavailable', /unavailable|khả dụng/i.test(w.document.title), 'title=' + JSON.stringify(w.document.title));
    }
  }

  // ---- shorts: blocked Short is skipped via reel next (unavailable page only when it cannot move) ----
  {
    const dom = loadPage('shorts');
    if (!dom) { fail++; console.log(' FAIL shorts (fixture missing)'); } else {
      const w = dom.window;
      const link = w.document.querySelector("yt-reel-channel-bar-view-model a[href^='/@'], ytm-reel-player-overlay-renderer a[href^='/@'], ytm-crawler-description a[href^='/@']");
      check('shorts: fixture has channel link', !!link, link ? '' : 'no link');
      const ch = link ? link.getAttribute('href').replace(/^\/@/, '') : 'CartesianCaramel';
      const nextBtn = [...w.document.querySelectorAll('button[aria-label]')].find(b => /^next video$/i.test(b.getAttribute('aria-label') || ''));
      let nextClicks = 0;
      if (nextBtn) nextBtn.addEventListener('click', () => { nextClicks++; });
      inject(dom, { keywords: ['=' + ch], hideChannels: [], showKeywords: [], showOnChannels: true });
      await sleep(800);
      if (nextBtn) {
        // new behaviour: blocked Short is skipped (player hidden, reel next pressed), no unavailable page yet
        check('shorts: channel-kw "=' + ch + '" presses reel next once', nextClicks === 1, 'clicks=' + nextClicks);
        check('shorts: player hidden while skipping', w.document.documentElement.classList.contains('ytf-skipping'), 'class=' + w.document.documentElement.className.slice(0, 60));
        check('shorts: no unavailable page while next exists', !/unavailable|khả dụng/i.test(w.document.title), 'title=' + JSON.stringify(w.document.title));
        // path did not change (fixture next does nothing) and no history: falls back to the unavailable page after ~1s
        await sleep(900);
        check('shorts: next did not move and no history -> unavailable page', /unavailable|khả dụng/i.test(w.document.title), 'title=' + JSON.stringify(w.document.title));
      } else {
        check('shorts: channel-kw "=' + ch + '" replaces page with unavailable (no next button)', /unavailable|khả dụng/i.test(w.document.title), 'title=' + JSON.stringify(w.document.title));
      }
    }
  }

  // ---- channel-shorts: hideShorts hides lockups ----
  {
    const dom = loadPage('channel-shorts');
    if (!dom) { fail++; console.log(' FAIL channel-shorts (fixture missing)'); } else {
      const w = dom.window;
      inject(dom, { hideShorts: true, keywords: [], hideChannels: [], showKeywords: [], showChannels: [] });
      await sleep(600);
      const locks = [...w.document.querySelectorAll('ytm-shorts-lockup-view-model')];
      const hidden = locks.filter(c => c.classList.contains('ytf-keyword-hidden'));
      check('channel-shorts: fixture has lockups', locks.length > 5, 'lockups=' + locks.length);
      check('channel-shorts: hideShorts hides all lockups', locks.length > 0 && hidden.length === locks.length, hidden.length + '/' + locks.length);
    }
  }

  // ---- home: page-type attribute + toggle class wiring ----
  {
    const dom = loadPage('home');
    if (!dom) { fail++; console.log(' FAIL home (fixture missing)'); } else {
      const w = dom.window;
      inject(dom, { hideHome: true, keywords: [], hideChannels: [], showKeywords: [], showChannels: [] });
      await sleep(400);
      const root = w.document.documentElement;
      check('home: html gets ytf-hide-home class', root.classList.contains('ytf-hide-home'));
      check('home: html gets data-ytf-page=home', root.getAttribute('data-ytf-page') === 'home', root.getAttribute('data-ytf-page'));
    }
  }

  console.log(`\nfixture tests: ${pass} pass, ${fail} fail, ${skip} skip`);
  console.log(`ran ${pass + fail} cases`);
  if (pass + fail === 0) { console.log('FAIL no cases'); process.exit(1); }
  process.exit(fail > 0 ? 1 : 0);
}

run().catch(e => { console.error('FATAL', e); process.exit(2); });
