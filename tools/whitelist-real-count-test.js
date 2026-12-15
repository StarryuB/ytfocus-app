/* Channel whitelist on the real /results cards (tools/fixtures/results-cards.json, 89 cards with their real titles and
   channel names), rendered as the real mobile card DOM and run through injection.js:
     N = cards judged, M = hidden by a keyword, K = hidden by the whitelist, and the two counters stay apart:
     every hidden card carries its own marker (data-ytf-kw="1" vs "whitelist"), so turning the whitelist off restores
     exactly the keyword hides and nothing else. A card whose channel cannot be named is never hidden by the whitelist.
   Usage: node tools/whitelist-real-count-test.js */
const fs = require('fs'), path = require('path'); const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors);
const { cards } = JSON.parse(fs.readFileSync(path.join(root, 'tools/fixtures/results-cards.json'), 'utf8'));
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
const html = '<body><ytm-section-list-renderer><ytm-item-section-renderer>' + cards.map((c, i) =>
  `<ytm-video-with-context-renderer class="item adaptive-feed-item" id="c${i}"><ytm-media-item><div class="media-item-details"><div class="media-item-info"><div class="media-item-metadata"><a href="/watch?v=x${i}"><h3 class="media-item-headline"><span role="text">${esc(c.title)}</span></h3><div><ytm-badge-and-byline-renderer><span class="ytmBadgeAndBylineRendererItemByline"><span>${esc(c.channel)}</span></span></ytm-badge-and-byline-renderer></div></a></div></div></div></ytm-media-item></ytm-video-with-context-renderer>`).join('') + '</ytm-item-section-renderer></ytm-section-list-renderer></body>';

async function run(cfg) {
  const dom = new JSDOM(html, { url: 'https://m.youtube.com/results?search_query=x', runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(src.replace('__YTF_SELECTORS__', () => sel).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ showOnChannels: true, hideShorts: false }, cfg))));
  await new Promise(r => setTimeout(r, 600));
  return cards.map((c, i) => {
    const el = dom.window.document.getElementById('c' + i);
    return { hidden: el.classList.contains('ytf-keyword-hidden'), mark: el.getAttribute('data-ytf-kw') || '' };
  });
}

const count = rows => rows.reduce((a, r) => { if (r.hidden) { if (r.mark === 'whitelist') a.k++; else if (r.mark === '1') a.m++; else a.other++; } return a; }, { m: 0, k: 0, other: 0 });

/* the whitelist the user would type: three real channel names from this feed, one with the " - Topic" suffix YouTube adds */
const ALLOWED = ['freeCodeCamp.org', 'Fireship', 'Kotlin by JetBrains - Topic'];
const norm = s => String(s || '').toLowerCase().replace(/\s+/g, ' ').trim();
/* both sides lose the suffix YouTube adds, the same rule the page applies */
const bare = s => norm(s).replace(/\s*-\s*topic$/, '').replace(/\s*vevo$/, '');
const allowed = new Set(ALLOWED.map(bare));
const KEYWORDS = ['minecraft', 'pasta'];

let fail = 0;
const chk = (m, ok) => { if (!ok) { fail++; console.log('FAIL ' + m); } else console.log('ok ' + m); };

(async () => {
  const base = count(await run({}));
  const kwOnly = count(await run({ keywords: KEYWORDS }));
  const wlOnly = count(await run({ whitelistOn: true, whitelist: ALLOWED }));
  const both = count(await run({ keywords: KEYWORDS, whitelistOn: true, whitelist: ALLOWED }));
  const bothOff = count(await run({ keywords: KEYWORDS, whitelistOn: false, whitelist: ALLOWED }));
  const N = cards.length;

  console.log(`N=${N} cards, M(keyword)=${kwOnly.m}, K(whitelist)=${wlOnly.k}, both: M=${both.m} K=${both.k}, whitelist off: M=${bothOff.m} K=${bothOff.k}`);

  chk('the baseline hides nothing: ' + base.m + '+' + base.k, base.m === 0 && base.k === 0 && base.other === 0);
  chk('keywords alone hide M=' + kwOnly.m + ', every one marked "1"', kwOnly.m > 0 && kwOnly.k === 0 && kwOnly.other === 0);
  chk('the whitelist alone hides K=' + wlOnly.k + ', every one marked "whitelist"', wlOnly.k > 0 && wlOnly.m === 0 && wlOnly.other === 0);
  chk('with both on the counters stay apart: M=' + both.m + ' K=' + both.k, both.m === kwOnly.m && both.k > 0 && both.other === 0);
  chk('turning the whitelist off restores exactly the keyword hides: M=' + bothOff.m + ' K=' + bothOff.k, bothOff.m === both.m && bothOff.k === 0);
  /* the whitelist hides every card it can name and nothing it cannot: K = cards whose channel is not on the list */
  const named = cards.filter(c => norm(c.channel) && !allowed.has(bare(c.channel))).length;
  chk('K matches the cards whose channel is not on the list (' + named + ')', Math.abs(wlOnly.k - named) <= 0);

  console.log('whitelist-real-count-test ' + (fail ? fail + ' FAILED' : 'ok'));
  process.exit(fail ? 1 : 0);
})();
