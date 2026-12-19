/* jsdom: the accent rule of 2026-12-17, on the real injection.js. A keyword that carries an accent of its own is
   compared exactly ("má" matches "MÁ" and "má", not "ma/mà/mả/mã/mạ"); a keyword written without accents matches every
   accent variant ("cuop" matches "cướp"); "d" matches "đ" but "đ" does not match "d". At least six cases per rule,
   negative cases included: a false hide is the mistake the owner sees.
   Usage: NODE_PATH=<jsdom> node tools/vi-kw-accent-test.js */
const fs = require('fs'), path = require('path'); const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors;
const NFD = s => s.normalize('NFD');
const CFG = o => Object.assign({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: [], hideChannels: [], showKeywords: [], showChannels: [], showOnChannels: true }, o);
const card = (id, t) => `<ytd-video-renderer id="${id}"><a id="video-title">${t}</a></ytd-video-renderer>`;

let fails = 0, rows = 0;
const R = [];
const add = (rule, kw, title, exp) => R.push([rule, kw, title, exp]);
/* 1. an accented keyword is exact: the same tone matches, another tone does not */
add('accented keyword is exact', 'má', 'MÁ', 1); add('accented keyword is exact', 'má', 'má', 1);
add('accented keyword is exact', 'má', 'Phim màu lửa', 0); add('accented keyword is exact', 'má', 'Ma ám', 0);
add('accented keyword is exact', 'má', 'mà', 0); add('accented keyword is exact', 'má', 'mả', 0);
add('accented keyword is exact', 'má', 'mã', 0); add('accented keyword is exact', 'má', 'mạ', 0);
/* 2. an unaccented keyword still matches every accent variant (how the owner types) */
add('unaccented keyword folds', 'ma', 'Má', 1); add('unaccented keyword folds', 'ma', 'MÀ', 1);
add('unaccented keyword folds', 'cuop', 'CƯỚP', 1); add('unaccented keyword folds', 'cuop', 'cuop', 1);
add('unaccented keyword folds', 'cuop', 'Cướp biển', 1); add('unaccented keyword folds', 'cuop', 'cốp', 0);
add('unaccented keyword folds', 'nhac', 'Nhạc trẻ', 1); add('unaccented keyword folds', 'nhac', 'NHA\u0323C', 1);
/* 3. d-stroke: an accented keyword with đ needs đ, a plain d keyword matches both */
add('d-stroke', 'đá', 'đá', 1); add('d-stroke', 'đá', 'ĐÁ', 1); add('d-stroke', 'đá', 'da', 0);
add('d-stroke', 'đá', 'dá', 0); add('d-stroke', 'da', 'đá', 1); add('d-stroke', 'da', 'ĐÁ', 1);
add('d-stroke', 'đ', 'đ', 1); add('d-stroke', 'đ', 'd', 0); add('d-stroke', 'd', 'đ', 1);
/* 4. Unicode form and case never matter */
add('form and case', 'nhạc', NFD('Nhạc trẻ'), 1); add('form and case', NFD('nhạc'), 'Nhạc', 1);
add('form and case', 'nhạc', 'NHẠC', 1); add('form and case', 'nhạc', 'nhac', 0);
add('form and case', 'ĐẠI HỌC', NFD('đại học'), 1); add('form and case', 'đại học', 'Đại Học Bách Khoa', 1);
/* 5. the three modes keep the rule */
add('modes', '=cướp', 'Cướp biển', 1); add('modes', '=cướp', 'CướpBien', 0); add('modes', '=cướp', 'Cuop bien', 0);
add('modes', '^đá', 'Đá bóng', 1); add('modes', '^đá', 'Bóng đá', 0); add('modes', '^đá', 'Da bong', 0);
/* 6. an exclusion follows its own accents */
add('exclusion', 'phim !hoạt hình', 'Phim hoạt hình', 0); add('exclusion', 'phim !hoạt hình', 'Phim hoat hinh', 1);
add('exclusion', 'phim !hoat hinh', 'Phim hoạt hình', 0); add('exclusion', 'phim !hoạt hình', 'Phim hành động', 1);
/* 7. an accented keyword inside a mixed-script or emoji title still needs its own accents */
add('mixed title', 'cướp', 'Cướp biển 海盗', 1); add('mixed title', 'cướp', 'Cuop bien 海盗', 0);
add('mixed title', 'cướp 🔥', 'CƯỚP 🔥', 1); add('mixed title', 'cướp 🔥', 'CUOP 🔥', 0);
/* 8. a channel list stays folded whatever accents it carries */
const CH = [['Nhạc Thiếu Nhi', 'nhac thieu nhi', 1], ['Nhạc Thiếu Nhi', 'Nhạc Thiếu Nhi', 1], ['Nhạc Thiếu Nhi', 'Nhạc Thiếu Nhi 2', 1], ['Nhạc Thiếu Nhi', 'Nhạc Thiếu', 0]];

/* 9. U+FE0E / U+FE0F are presentation, not part of the letter: an exact keyword drops them on both sides, so a
   keyword typed without the selector matches a title that carries it, and the other way round. */
add('variation selector', '=Đồng❤', 'Đồng❤️', 1);
add('variation selector', '=Đồng❤️', 'Đồng❤', 1);
add('variation selector', '=Đồng❤︎', 'Đồng❤️', 1);
add('variation selector', '=Đồng❤', 'Đồng', 0);
add('variation selector', '=Đồng❤️', 'Đồng hoa', 0);
add('variation selector', 'Đồng❤', 'Đồng❤️ mọi người', 1);
/* 10. "!" is the exclusion operator only when what follows it holds a letter or a digit. A bang with punctuation
   alone after it stays part of the PHRASE (a keyword that IS a title still matches that title); a bang with nothing
   after it is dropped, as before. */
add('bang rule', '=a !nba !^', 'a song', 0); add('bang rule', '=a !nba', 'a song', 1);
add('bang rule', '=a !nba', 'a song nba', 0); add('bang rule', 'phim !!', 'Phim hay', 0);
add('bang rule', 'The Vlog That You Guys Waited For !!', 'The Vlog That You Guys Waited For !!', 1);
add('bang rule', '=a !nba !', 'a song', 1);
add('bang rule', 'phim !½', 'Phim hay', 1); add('bang rule', 'phim !½', 'Phim ½ tập', 0);
add('bang rule', 'phim !①', 'Phim hay', 1); add('bang rule', 'phim !①', 'Phim ① tập', 0);
/* 11. i and y are different letters: an accented keyword needs its own letter. The rule is on main already; the rows
   are here so a later change cannot loosen it. */
add('i and y', '=kỹ', 'kỹ năng', 1); add('i and y', '=kỹ', 'kĩ năng', 0);
add('i and y', '=kĩ', 'kỹ năng', 0); add('i and y', 'kỹ', 'kĩ năng', 0);
add('i and y', 'ky', 'kỹ năng', 1); add('i and y', 'ki', 'kĩ năng', 1);
(async () => {
  const ok = (c, m) => { rows++; if (!c) { fails++; console.log('FAIL ' + m); } };
  /* one page per keyword, every title its own card */
  const byKw = new Map();
  for (const [rule, kw, title, exp] of R) { if (!byKw.has(kw)) byKw.set(kw, []); byKw.get(kw).push([rule, title, exp]); }
  for (const [kw, list] of byKw) {
    const dom = new JSDOM('<body>' + list.map((x, i) => card('c' + i, x[1])).join('') + '</body>',
      { url: 'https://www.youtube.com/results?search_query=x', runScripts: 'outside-only', pretendToBeVisual: true });
    dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(sel)).replace('__YTF_CONFIG__', JSON.stringify(CFG({ keywords: [kw] }))));
    await new Promise(r => setTimeout(r, 200));
    list.forEach(([rule, title, exp], i) => {
      const h = dom.window.document.getElementById('c' + i).classList.contains('ytf-keyword-hidden') ? 1 : 0;
      ok(h === exp, '[' + rule + '] kw=' + JSON.stringify(kw) + ' title=' + JSON.stringify(title) + ' hidden=' + h + ' expected=' + exp);
    });
    dom.window.close();
  }
  for (const [name, ch, exp] of CH) {
    const dom = new JSDOM('<body>' + card('c', 'Một tiêu đề khác') .replace('<a id="video-title">Một tiêu đề khác</a>', '<a id="video-title">Một tiêu đề khác</a><a id="channel-name">' + ch + '</a>') + '</body>',
      { url: 'https://www.youtube.com/results?search_query=x', runScripts: 'outside-only', pretendToBeVisual: true });
    dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(sel)).replace('__YTF_CONFIG__', JSON.stringify(CFG({ hideChannels: [name] }))));
    await new Promise(r => setTimeout(r, 200));
    const h = dom.window.document.getElementById('c').classList.contains('ytf-keyword-hidden') ? 1 : 0;
    ok(h === exp, '[channel] list=' + JSON.stringify(name) + ' channel=' + JSON.stringify(ch) + ' hidden=' + h + ' expected=' + exp);
    dom.window.close();
  }
  console.log((fails ? 'FAIL ' : 'PASS ') + 'vi-kw-accent ' + (rows - fails) + '/' + rows);
  process.exit(fails ? 1 : 0);
})();
