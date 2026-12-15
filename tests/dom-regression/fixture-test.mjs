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

  // ---- shorts: a blocked Short is skipped, never shown ----
  // 47d31d3e (2026-12-11) removed the "Video unavailable" fallback on purpose: the Shorts feed has no end state, so that page
  // was the app's own invention. The reel hides the player, presses Next in the same beat, and when nothing arrives it undoes
  // its hiding and leaves the page exactly as YouTube has it. The two checks that used to expect the unavailable page and the
  // skipping class at 800 ms were written before that change (e88d9a04, 2026-12-06) and were never updated with it.
  {
    const dom = loadPage('shorts');
    if (!dom) { fail++; console.log(' FAIL shorts (fixture missing)'); } else {
      const w = dom.window;
      const link = w.document.querySelector("yt-reel-channel-bar-view-model a[href^='/@'], ytm-reel-player-overlay-renderer a[href^='/@'], ytm-crawler-description a[href^='/@']");
      check('shorts: fixture has channel link', !!link, link ? '' : 'no link');
      const ch = link ? link.getAttribute('href').replace(/^\/@/, '') : 'CartesianCaramel';
      const nextBtn = [...w.document.querySelectorAll('button[aria-label]')].find(b => /^next video$/i.test(b.getAttribute('aria-label') || ''));
      const seen = { clicks: 0, classAtClick: '', titles: [] };
      if (nextBtn) nextBtn.addEventListener('click', () => { seen.clicks++; seen.classAtClick = w.document.documentElement.className; });
      const title0 = w.document.title;
      const overlay = () => !!w.document.querySelector('#ytf-unavailable') || w.document.documentElement.classList.contains('ytf-blocked');
      inject(dom, { keywords: ['=' + ch], hideChannels: [], showKeywords: [], showOnChannels: true });
      await sleep(800);
      seen.titles.push(w.document.title);
      const hidAt800 = w.document.documentElement.classList.contains('ytf-skipping');
      await sleep(1400);
      seen.titles.push(w.document.title);
      const hidAfter = w.document.documentElement.classList.contains('ytf-skipping');
      const appPage = seen.titles.some(t => /unavailable|khả dụng/i.test(t)) || overlay();
      if (nextBtn) {
        check('shorts: blocked Short presses reel next exactly once', seen.clicks === 1, 'clicks=' + seen.clicks);
        check('shorts: the player is already hidden when Next is pressed (same beat)', /ytf-skipping/.test(seen.classAtClick), 'class at click=' + JSON.stringify(seen.classAtClick));
      } else {
        check('shorts: no Next button -> no click, page left alone', seen.clicks === 0, 'clicks=' + seen.clicks);
        check('shorts: no Next button -> the player is hidden while it waits for one', hidAt800, 'skipping at 800 ms=' + hidAt800);
      }
      check('shorts: no app-made unavailable page at any point', !appPage, 'titles=' + JSON.stringify(seen.titles));
      check('shorts: after giving up, our hiding is off again', !hidAfter, 'skipping after=' + hidAfter);
      check('shorts: the title is still the one YouTube served', w.document.title === title0, 'was ' + JSON.stringify(title0) + ', now ' + JSON.stringify(w.document.title));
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
