// Mutation test for the strict quote check: every quote that is exactly an app string (values-vi or injection.js for VI docs, values for EN docs)
// is damaged one way at a time in a temp copy of the repo; the checker must go red each time. Baseline must be green.
// CHECKER=tools/vi-doc-quotes.py node tools/strings-quotes-test.js runs the same matrix on the older check (to see what it does not catch).
// Speed: one checker run costs ~0.25 s (it parses both strings.xml files and builds a matcher for every string) and the matrix is ~160 runs,
// so one after another it took 200-250 s under load. Each damaged copy now gets its own tree and SQ_JOBS (default 4) run at once: same matrix,
// same rows, same output. The baseline and the restore check still run on the untouched tree.
const fs = require('fs'), path = require('path'), cp = require('child_process'), os = require('os');
const R = path.join(__dirname, '..'), CHECKER = process.env.CHECKER || 'tools/strings-quotes.py';
const JOBS = Math.max(1, Number(process.env.SQ_JOBS || 4));
const T = fs.mkdtempSync(path.join(os.tmpdir(), 'sq-'));
const cpf = p => { fs.mkdirSync(path.dirname(path.join(T, p)), { recursive: true }); fs.copyFileSync(path.join(R, p), path.join(T, p)); };
['docs/GUIDE.md', 'docs/GUIDE.vi.md', 'app/src/main/res/values/strings.xml', 'app/src/main/res/values-vi/strings.xml', 'app/src/main/assets/injection.js', CHECKER].forEach(cpf); cpf('tools/strings-quotes.py');
fs.readdirSync(path.join(R, 'docs')).filter(f => f.endsWith('.md')).forEach(f => cpf('docs/' + f));
const rd = p => fs.readFileSync(path.join(T, p), 'utf8');
const checkerArgs = CHECKER.includes('vi-doc-quotes') ? ['--wrong'] : [];
const red = dir => cp.spawnSync('python3', [CHECKER].concat(checkerArgs), { cwd: dir }).status !== 0;
/* the same run, off the event loop, so several copies can be checked at once */
const redAsync = dir => new Promise(res => {
  const p = cp.spawn('python3', [CHECKER].concat(checkerArgs), { cwd: dir, stdio: 'ignore' });
  p.on('close', code => res(code !== 0));
  p.on('error', e => { console.log('FAIL cannot run the checker: ' + e.message); process.exit(1); });
});
const un = s => s.replace(/&apos;|\\'/g, "'").replace(/\\"|&quot;/g, '"').replace(/\\n/g, ' ').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>');
function strings(v) { const x = rd(`app/src/main/res/${v}/strings.xml`), o = new Set(); for (const m of x.matchAll(/<(string|item)[^>]*>([^<]*)<\/\1>/g)) o.add(un(m[2])); return o; }
function inj(vi) { const o = new Set(); for (const m of rd('app/src/main/assets/injection.js').matchAll(/vi \? '((?:[^'\\]|\\.)*)' : (?:'((?:[^'\\]|\\.)*)'|"([^"]*)")/g)) o.add(vi ? m[1] : (m[2] || m[3])); return o; }
const SETS = { vi: new Set([...strings('values-vi'), ...inj(true)]), en: new Set([...strings('values'), ...inj(false)]) };
const FILES = { vi: ['docs/GUIDE.vi.md', 'docs/RELEASE_NOTES_1.0.vi.md', 'docs/RELEASE_NOTES_1.39.vi.md', 'docs/KNOWN_LIMITS.vi.md', 'docs/RC_CHECKLIST.vi.md'],
                en: ['docs/GUIDE.md', 'docs/RELEASE_NOTES_1.0.md', 'docs/RELEASE_NOTES_1.39.md', 'docs/KNOWN_LIMITS.md', 'docs/RC_CHECKLIST.md'] };
function cands(lang) { const o = []; for (const f of FILES[lang]) rd(f).split('\n').forEach((l, i) => { const l2 = l.replace(/`[^`]*`/g, '');
  for (const m of l2.matchAll(/“([^”]+)”|"([^"\n]+)"/g)) { const q = m[1] || m[2]; if (q.length >= 8 && SETS[lang].has(q) && !o.some(c => c.f === f && c.q === q)) o.push({ f, n: i, q, curly: !!m[1] }); } }); return o; }
const nfd = s => s.normalize('NFD');
const MUT = { 'drop accent': q => { const d = [...q].findIndex(c => nfd(c)[0] !== c); return d < 0 ? null : q.slice(0, d) + nfd(q[d])[0] + q.slice(d + 1); },
  'case of first letter': q => q[0].toUpperCase() === q[0] ? q[0].toLowerCase() + q.slice(1) : q[0].toUpperCase() + q.slice(1),
  'extra period': q => q + '.', 'extra letter': q => q + 's', 'drop last word': q => q.split(' ').length >= 3 ? q.slice(0, q.lastIndexOf(' ')) : null,
  'double space': q => q.includes(' ') ? q.replace(' ', '  ') : null, 'no-break space': q => q.includes(' ') ? q.replace(' ', '\u00a0') : null,
  'decomposed accents (NFD)': q => nfd(q) !== q ? nfd(q) : null, 'swap two words': q => { const w = q.split(' '); return w.length > 1 && w[0] !== w[1] ? [w[1], w[0]].concat(w.slice(2)).join(' ') : null; },
  'wrong letter': q => q.slice(0, 2) + (q[2] === 'x' ? 'y' : 'x') + q.slice(3) };
const STYLE = { 'single curly quotes ‘…’': q => '‘' + q + '’', 'guillemets «…»': q => '«' + q + '»', 'closing quote missing': q => q,
  'mixed marks “…"': q => '“' + q + '"', 'mixed marks "…”': q => '"' + q + '”', 'ASCII single quotes \'…\'': q => "'" + q + "'",
  'low-high marks „…“': q => '„' + q + '“', 'backticks `…`': q => '`' + q + '`' };

let fail = 0;

async function main() {
  if (red(T)) { console.log('FAIL baseline is not green'); process.exit(1); }
  /* one row per mutation kind, in the order the matrix walks it; one job per damaged copy */
  const rows = new Map(), jobs = [];
  const rowFor = (lang, name) => { const k = lang + '\u0000' + name; if (!rows.has(k)) rows.set(k, { lang, name, n: 0, caught: 0 }); return rows.get(k); };
  for (const lang of ['vi', 'en']) { const C = cands(lang).slice(0, 5);
    const tryMut = (name, fn, wrap) => { const r = rowFor(lang, name);
      for (const c of C) { const lines = rd(c.f).split('\n'), l = lines[c.n]; const m = fn(c.q); if (m === null || (!wrap && m === c.q)) continue;
        const o1 = c.curly ? '“' + c.q + '”' : '"' + c.q + '"'; if (!l.includes(o1)) continue;
        let nl; if (wrap) nl = l.replace(o1, name.startsWith('closing') ? o1.slice(0, -1) : m); else nl = l.replace(o1, o1[0] + m + o1[o1.length - 1]);
        lines[c.n] = nl; r.n++; jobs.push({ row: r, file: c.f, content: lines.join('\n') }); } };
    Object.entries(MUT).forEach(([k, f]) => tryMut(k, f, false)); Object.entries(STYLE).forEach(([k, f]) => tryMut(k, f, true)); }
  // app paths "Home > A > B": every step after Home is an app string; damage one step at a time
  const STEPS = { vi: ['docs/GUIDE.vi.md', ' > ', ['Cài chứng chỉ', 'Chứng chỉ', 'Chủ đề', 'Ẩn thành phần trang', 'Chặn theo từ khóa', 'Đặt lại danh sách lọc', 'Trạng thái']],
                  en: ['docs/GUIDE.md', ' > ', ['Install certificate', 'Certificate', 'Topics', 'Hide page elements', 'Block by keyword', 'Reset filter list', 'Status']] };
  const BM = { 'path step case': x => x[0].toLowerCase() + x.slice(1), 'path step wrong letter': x => x.slice(0, 1) + 'x' + x.slice(2), 'path step extra letter': x => x + 's',
               'path step drop accent': x => { const d = [...x].findIndex(c => nfd(c)[0] !== c); return d < 0 ? null : x.slice(0, d) + nfd(x[d])[0] + x.slice(d + 1); }, 'path step wrong name': x => 'Cài đặt' };
  for (const lang of ['vi', 'en']) { const [f, , steps] = STEPS[lang]; const orig = rd(f);
    for (const [name, fn] of Object.entries(BM)) { const r = rowFor(lang, name);
      for (const st of steps) { const m = fn(st); if (m === null || m === st) continue;
        const H = lang === 'vi' ? 'Màn hình chính > ' : 'Home > '; const lines = orig.split('\n'); let hit = -1, at = -1;
        lines.forEach((l, i) => { if (hit < 0) { const h = l.indexOf(H); if (h >= 0) { const k = l.indexOf(' > ' + st, h); if (k >= 0) { hit = i; at = k; } } } });
        if (hit < 0) continue; const l = lines[hit]; lines[hit] = l.slice(0, at) + ' > ' + m + l.slice(at + 3 + st.length);
        r.n++; jobs.push({ row: r, file: f, content: lines.join('\n') }); } } }
  /* one working tree per worker, reused: the damaged file is written, checked, then copied back from the pristine tree */
  const work = () => { const d = fs.mkdtempSync(path.join(os.tmpdir(), 'sqw-')); fs.cpSync(T, d, { recursive: true }); return d; };
  let next = 0;
  const worker = async () => { const d = work();
    try { while (next < jobs.length) { const j = jobs[next++];
      fs.writeFileSync(path.join(d, j.file), j.content);
      if (await redAsync(d)) j.row.caught++;
      fs.copyFileSync(path.join(T, j.file), path.join(d, j.file)); } }
    finally { fs.rmSync(d, { recursive: true, force: true }); } };
  await Promise.all(Array.from({ length: Math.min(JOBS, jobs.length) }, worker));
  for (const r of rows.values()) { const bad = r.n && r.caught < r.n; console.log((bad ? 'FAIL ' : 'ok   ') + r.lang + ' ' + r.name + ': damaged ' + r.n + ', caught ' + r.caught); if (bad) fail++; }
  if (red(T)) { console.log('FAIL files not restored'); fail++; }
  console.log(fail ? 'RED ' + fail : 'ALL GREEN'); process.exit(fail ? 1 : 0);
}
main();
