/* jsdom: Vietnamese keyword matching, the whole path a Vietnamese user takes. Real injection.js.
   Sections: A the case list (case, tone, d-stroke, NFD, emoji, spaces, mark-only keyword), B cross-form matrix over
   common Vietnamese words, C Show-only keywords, D the canonical lines packForPage hands the page (already normalised,
   the page must not normalise them again), E channel names (whole word), F a blocked search query.
   Rows: [keyword line, title, expectHidden(1=hidden)]. Usage: NODE_PATH=<jsdom> node tools/vi-kw-1-1-test.js */
const fs = require('fs'), path = require('path'); const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors;
const NFD = s => s.normalize('NFD');
const CFG = o => Object.assign({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: [], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true }, o);
const card = (id, title, chan) => `<ytd-video-renderer id="${id}"><a id="video-title">${title}</a>` + (chan ? `<a id="channel-name">${chan}</a>` : '') + '</ytd-video-renderer>';

let fails = 0, rows = 0;
const ok = (c, m) => { rows++; if (!c) { fails++; console.log('FAIL ' + m); } };
/* one page per config: every title gets its own card */
async function group(cfg, titles, url) {
  const html = '<body>' + titles.map((t, i) => card('c' + i, Array.isArray(t) ? t[0] : t, Array.isArray(t) ? t[1] : null)).join('') + '</body>';
  const dom = new JSDOM(html, { url: url || 'https://www.youtube.com/results?search_query=x', runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(sel)).replace('__YTF_CONFIG__', JSON.stringify(cfg)));
  await new Promise(r => setTimeout(r, 200));
  const out = titles.map((_, i) => dom.window.document.getElementById('c' + i).classList.contains('ytf-keyword-hidden') ? 1 : 0);
  dom.window.close();
  return out;
}
(async () => {
  /* A. the case list */
  const A = [
    /* re-pinned 2026-12-17 for the owner's rule: an accented keyword matches its own accents only, so "cướp" no longer
   matches the unaccented "cươp" or "cướp" without its tone; the case-only rows keep matching */
    ['cướp', 'CƯỚP', 1], ['cướp', 'cươp', 0], ['Cướp', 'cướp', 1], [NFD('cướp'), 'Cướp', 1], [NFD('cướp'), NFD('CƯỚP'), 1],
    ['đá bóng', 'ĐÁ BÓNG', 1], ['đá bóng', 'da bong', 0], ['cướp 🔥', 'CƯỚP 🔥', 1], ['🔥', 'Video 🔥 hot', 1],
    ['đá     bóng', 'Đá bóng', 1], ['  đá bóng  ', 'Đá bóng', 1], ['\u0301', 'Cướp biển', 0], ['\u0301\u0300', 'abc', 0],
    ['cướp', 'Nhạc trẻ remix', 0], ['=cướp', 'Cướp biển', 1], ['=cướp', 'CướpBienTV', 0], ['^đá', 'ĐÁ BÓNG', 1], ['^đá', 'Bóng đá', 0],
    ['phim !hoạt hình', 'Phim hoạt hình', 0], ['phim !hoạt hình', 'Phim hành động', 1], ['đ', 'Đại học', 1],
  ];
  for (const [kw, title, exp] of A) {
    const h = (await group(CFG({ keywords: [kw] }), [title]))[0];
    ok(h === exp, 'A kw=' + JSON.stringify(kw) + ' title=' + JSON.stringify(title) + ' hidden=' + h + ' expected=' + exp);
  }
  /* B. every Vietnamese word in every form a phone, a Mac or a title can produce */
  const W = ['cướp', 'nhạc', 'đá bóng', 'tiếng Việt', 'học', 'đồ chơi', 'đường', 'mưa', 'ướt', 'Đà Nẵng', 'bóng đá', 'trẻ em'];
  for (const w of W) {
    const titles = [w + ' hay nhất', (w + ' hay nhất').toUpperCase(), NFD(w + ' hay nhất'), w + ' hay nhất 中文', w + ' hay nhất ⚽'];
    const hs = await group(CFG({ keywords: [w] }), titles);
    titles.forEach((t, i) => ok(hs[i] === 1, 'B accented kw=' + JSON.stringify(w) + ' title=' + JSON.stringify(t) + ' hidden=' + hs[i]));
    const plain = w.normalize('NFD').replace(/\p{M}+/gu, '').replace(/[đĐ]/g, 'd');
    const hs2 = await group(CFG({ keywords: [plain] }), titles);
    titles.forEach((t, i) => ok(hs2[i] === 1, 'B plain kw=' + JSON.stringify(plain) + ' title=' + JSON.stringify(t) + ' hidden=' + hs2[i]));
    const hs3 = await group(CFG({ keywords: [w.toUpperCase()] }), titles);
    titles.forEach((t, i) => ok(hs3[i] === 1, 'B upper kw=' + JSON.stringify(w.toUpperCase()) + ' title=' + JSON.stringify(t) + ' hidden=' + hs3[i]));
  }
  /* C. Show-only: a video stays only when it matches */
  {
    const hs = await group(CFG({ showKeywords: ['cướp'] }), ['CƯỚP', 'Cướp biển', 'cuop', NFD('Cướp'), 'Nhạc trẻ']);
    /* row 2 is the unaccented "cuop": the accented show keyword does not match it (rule of 2026-12-17), so that card
       is hidden like row 4 */
    [1, 1, 0, 1, 0].forEach((exp, i) => ok(hs[i] === (exp ? 0 : 1), 'C show kw=cướp row ' + i + ' hidden=' + hs[i]));
  }
  /* D. canonical lines: what JsonFilter.packForPage emits (checked against the compiled Kotlin), the page must not re-normalise */
  {
    const hs = await group(CFG({ kwp: 1, keywords: ['cuop', '=da bong', '^tieng', 'nhac !remix', 'cuop 🔥'] }),
      ['CƯỚP', 'ĐÁ BÓNG', 'Tiếng Việt', 'Nhạc remix', 'Nhạc hay', 'Cướp 🔥', 'CƯỚP 中文']);
    [1, 1, 1, 0, 1, 1, 1].forEach((exp, i) => ok(hs[i] === exp, 'D canonical row ' + i + ' hidden=' + hs[i] + ' expected=' + exp));
  }
  /* E. channel names: whole word, accents folded */
  {
    const hs = await group(CFG({ kwp: 1, hideChannels: ['=cuop', '=nhac'] }),
      [['Một tiêu đề', 'Cướp Biển Official'], ['Một tiêu đề', 'CƯỚP BIỂN'], ['Một tiêu đề', 'Nhạc Trẻ TV'], ['Một tiêu đề', 'CuopBienTV']]);
    [1, 1, 1, 0].forEach((exp, i) => ok(hs[i] === exp, 'E channel row ' + i + ' hidden=' + hs[i] + ' expected=' + exp));
  }
  /* F. a search query holding a blocked word hides the whole result set (mweb markup: the container gets the class) */
  {
    const mk = t => '<ytm-video-with-context-renderer><h3>' + t + '</h3></ytm-video-with-context-renderer>';
    for (const [kw, q, exp] of [['cướp', 'cướp biển', 1], ['cướp', 'CƯỚP', 1], ['nhạc', NFD('nhạc'), 1], ['đá bóng', 'ĐÁ BÓNG', 1], ['cướp', 'phim hay', 0]]) {
      const dom = new JSDOM('<body><ytm-app><ytm-search><ytm-section-list-renderer id="box">' + mk('meo 1') + mk('meo 2') + '</ytm-section-list-renderer></ytm-search></ytm-app></body>',
        { url: 'https://m.youtube.com/results?search_query=' + encodeURIComponent(q), runScripts: 'outside-only', pretendToBeVisual: true });
      dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(sel)).replace('__YTF_CONFIG__', JSON.stringify(CFG({ kwp: 1, keywords: [kw.normalize('NFKD').replace(/\p{M}+/gu, '').replace(/[đĐ]/g, 'd').toLowerCase()] }))));
      await new Promise(r => setTimeout(r, 400));
      const h = dom.window.document.getElementById('box').classList.contains('ytf-keyword-hidden') ? 1 : 0;
      dom.window.close();
      ok(h === exp, 'F search q=' + JSON.stringify(q) + ' kw=' + JSON.stringify(kw) + ' hidden=' + h + ' expected=' + exp);
    }
  }
  console.log((fails ? 'FAIL ' : 'PASS ') + 'vi-kw-1-1 ' + (rows - fails) + '/' + rows);
  process.exit(fails ? 1 : 0);
})();
