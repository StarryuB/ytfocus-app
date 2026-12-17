// A lockup's byline row can put the channel name in a link while the row's metadata-text span holds the live
// viewer count. search-mixcards-desktop: the Mix card "lofi house radio" shows <a href="/channel/UCSJ4...">Lofi Girl</a>
// and then <span class="...MetadataText">498 watching</span>. The app read the span, STATS_CH dropped it as a stat
// line, and the card ended up with NO channel: hiding the channel "Lofi Girl" (or a keyword in that name) left the
// card visible. Real-cards seeds 1..6, 2026-12-17: "MISS not hidden" on that card.
//
// A channel NAME can also look like a stat line or a kind label ("Mix", "Album", "1.2K"). Those keep their name: with
// no channel the card cannot match a whitelist, so it is hidden for the wrong reason.
//
// Also pinned here so a later change cannot swing back: a stat line ("498 watching") and a kind label ("Playlist",
// which is what a playlist lockup's byline link to /@3blue1brown reads) are not channel names, and a /watch or
// /playlist link in the row never names the channel.
//
// Usage: NODE_PATH=<jsdom> node tools/mixcard-channel-test.js      (INJ=<path> to test another injection.js)
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors);
const FX = path.join(root, 'tests/dom-regression/fixtures');
const wait = ms => new Promise(r => setTimeout(r, ms));

function cards(fixture, titleRe) {
  let h = fs.readFileSync(path.join(FX, fixture)); if (fixture.endsWith('.gz')) h = zlib.gunzipSync(h);
  const d = new JSDOM(h.toString('utf8')).window.document;
  const out = [];
  for (const el of d.querySelectorAll('yt-lockup-view-model, ytd-video-renderer, ytm-video-with-context-renderer')) {
    if (el.parentElement && el.parentElement.closest('yt-lockup-view-model, ytd-video-renderer')) continue;
    const t = el.querySelector('h3'); if (!t) continue;
    if (!titleRe.test((t.textContent || '').trim())) continue;
    out.push(el.outerHTML);
  }
  return out;
}

const MIX = cards('search-mixcards-desktop.html.gz', /^lofi house radio 🌅/i)[0];
const PL = cards('dom-lockup-3b1b-playlists.html.gz', /^Explainers$/i)[0];
if (!MIX || !PL) { console.log('FAIL mixcard-channel-test: fixture cards not found'); process.exit(1) }

// synthetic lockups, same markup shape as the real ones
const card = (title, rowHtml) => '<yt-lockup-view-model class="ytLockupViewModelHost"><div class="ytLockupViewModelMetadata">' +
  '<yt-lockup-metadata-view-model class="ytLockupMetadataViewModelHost">' +
  '<h3 class="ytLockupMetadataViewModelHeadingReset"><a class="ytLockupMetadataViewModelTitle" href="/watch?v=x">' + title + '</a></h3>' +
  '<div class="ytLockupMetadataViewModelMetadata"><yt-content-metadata-view-model class="ytContentMetadataViewModelHost">' +
  '<div class="ytContentMetadataViewModelMetadataRow"><span class="ytAttributedStringHost ytContentMetadataViewModelMetadataText ytContentMetadataViewModelMetadataTextLastPart">' + rowHtml + '</span></div>' +
  '</yt-content-metadata-view-model></div></yt-lockup-metadata-view-model></div></yt-lockup-view-model>';
const CH_MIX = card('some other video', '<a class="ytAttributedStringLink" href="/@mix">Mix</a>');
const CH_NUM = card('yet another video', '<a class="ytAttributedStringLink" href="/channel/UCabcdefghijklmnopqrstuv">1.2K</a>');
const CH_C = card('a third video', '1.2K views <a class="ytAttributedStringLink" href="/c/MyChannel">My Channel</a>');
const CH_U = card('a fourth video', '498 watching <a class="ytAttributedStringLink" href="/user/oldchannel">Old Channel</a>');
const RD_ROW = card('mix card with a watch link', '<a class="ytAttributedStringLink" href="/watch?v=abc&amp;list=RDxyz">Watching now</a>');

async function run(cfg, htmls) {
  const errs = [], vc = new VirtualConsole();
  vc.on('jsdomError', e => errs.push(String(e.message || e).split('\n')[0]));
  const dom = new JSDOM('<!doctype html><body><div id="hostA"></div><div id="hostB"></div></body>',
    { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: vc });
  const w = dom.window, d = w.document, A = d.getElementById('hostA');
  const els = htmls.map(h => { const t = d.createElement('div'); t.innerHTML = h; const el = t.firstElementChild; A.appendChild(el); return el });
  try { w.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify(cfg))) } catch (e) { errs.push('eval ' + e.message) }
  await wait(120);
  const hid = els.map(el => el.classList.contains('ytf-keyword-hidden'));
  w.close(); return { hid, errs };
}

const base = { keywords: [], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true, hideShorts: false, hidePlaylist: false };
const fail = [];
const check = (cond, what) => { if (!cond) fail.push(what) };
(async () => {
  // 1. the byline link names the channel: hiding it hides the Mix card
  let r = await run(Object.assign({}, base, { hideChannels: ['lofi girl'] }), [MIX, PL]);
  check(r.errs.length === 0, 'page error with hideChannels [lofi girl]: ' + (r.errs[0] || ''));
  check(r.hid[0] === true, 'Mix card not hidden by hideChannels ["lofi girl"] (its byline link reads "Lofi Girl")');
  check(r.hid[1] === false, 'playlist card hidden by hideChannels ["lofi girl"] (its byline link is /@3blue1brown)');

  // 2. a keyword on the channel name reaches the Mix card
  r = await run(Object.assign({}, base, { keywords: ['lofi girl'] }), [MIX, PL]);
  check(r.hid[0] === true, 'Mix card not hidden by keyword "lofi girl"');

  // 3. a stat line is not a channel name: keyword "watching" leaves the card alone
  r = await run(Object.assign({}, base, { keywords: ['watching'] }), [MIX, PL]);
  check(r.hid[0] === false, 'Mix card hidden by keyword "watching" (that is the viewer count, not the channel)');

  // 4. a kind label is not a channel name: hideChannels ["playlist"] leaves the playlist lockup alone
  r = await run(Object.assign({}, base, { hideChannels: ['playlist'] }), [PL, MIX]);
  check(r.hid[0] === false, 'playlist lockup hidden by hideChannels ["playlist"] (the byline reads "Playlist", a label)');

  // 5. the plain hidePlaylist switch still hides that lockup
  r = await run(Object.assign({}, base, { hidePlaylist: true }), [PL]);
  check(r.hid[0] === true, 'playlist lockup not hidden by hidePlaylist');

  // 6. a channel literally named "Mix" keeps its name: hide, keyword and whitelist all work
  r = await run(Object.assign({}, base, { hideChannels: ['mix'] }), [CH_MIX]);
  check(r.hid[0] === true, 'a channel named "Mix" lost its name: hideChannels ["mix"] did not hide it');
  r = await run(Object.assign({}, base, { keywords: ['mix'] }), [CH_MIX]);
  check(r.hid[0] === true, 'a channel named "Mix" lost its name: keyword "mix" did not hide it');
  r = await run(Object.assign({}, base, { showChannels: ['mix'] }), [CH_MIX]);
  check(r.hid[0] === false, 'a card of the channel "Mix" was hidden although the whitelist names it (no channel = no whitelist match)');

  // 7. a channel literally named "1.2K" keeps its name
  r = await run(Object.assign({}, base, { hideChannels: ['1.2k'] }), [CH_NUM]);
  check(r.hid[0] === true, 'a channel named "1.2K" lost its name: hideChannels ["1.2k"] did not hide it');
  r = await run(Object.assign({}, base, { keywords: ['1.2k'] }), [CH_NUM]);
  check(r.hid[0] === true, 'a channel named "1.2K" lost its name: keyword "1.2k" did not hide it');
  r = await run(Object.assign({}, base, { showChannels: ['1.2k'] }), [CH_NUM]);
  check(r.hid[0] === false, 'a card of the channel "1.2K" was hidden although the whitelist names it');

  // 8. /c/ and /user/ byline links name the channel too (onChannelPage accepts all four prefixes)
  r = await run(Object.assign({}, base, { hideChannels: ['my channel'] }), [CH_C]);
  check(r.hid[0] === true, 'a byline link to /c/MyChannel was not read as the channel');
  r = await run(Object.assign({}, base, { hideChannels: ['1.2k views'] }), [CH_C]);
  check(r.hid[0] === false, 'the stat text of a /c/ row was taken as the channel name');
  r = await run(Object.assign({}, base, { hideChannels: ['old channel'] }), [CH_U]);
  check(r.hid[0] === true, 'a byline link to /user/oldchannel was not read as the channel');

  // 9. a /watch?list=RD link in the row never names the channel
  r = await run(Object.assign({}, base, { hideChannels: ['watching now'] }), [RD_ROW]);
  check(r.hid[0] === false, 'the text of a /watch?list=RD link was taken as the channel name');

  if (fail.length) { console.log('FAIL mixcard-channel-test:\n  ' + fail.join('\n  ')); process.exit(1) }
  console.log('PASS mixcard-channel-test (' + 16 + ' cases)');
})();
