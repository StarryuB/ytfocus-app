// Fuzz of the tail cut in Http1.streamHtmlInner.flushSafe. JS REPLICA (Kotlin not run): flushSafe's cut rule and EmbeddedJson.firstAssignment/rewriteVar
// (object form only). Invariant from the code comment: what streaming writes == what the buffered path writes.
// Oracle = the buffered result (rewrite of the whole body); rewrite here = every ytInitialData/PlayerResponse object has "lofi" upper-cased.
// Run: node tests/dom-regression/tail-cut-test.mjs [seed] [docs]
const seed0 = +(process.argv[2] || 1), DOCS = +(process.argv[3] || 4000);
let s = seed0 >>> 0; const rnd = () => ((s = (s * 1664525 + 1013904223) >>> 0) / 4294967296);
const ri = n => Math.floor(rnd() * n), pick = a => a[ri(a.length)];
const isId = c => /[A-Za-z0-9_$\u00C0-\u00FF]/.test(c);
const NAMES = ['ytInitialData', 'ytInitialPlayerResponse'];
function firstAssignment(h, name) {
  let from = 0;
  for (;;) {
    let i = h.indexOf(name, from);
    while (i >= 0 && ((i > 0 && isId(h[i - 1])) || (i + name.length < h.length && isId(h[i + name.length])))) i = h.indexOf(name, i + 1);
    if (i < 0) return -1;
    let e = -1; for (let k = i + name.length; k < Math.min(h.length, i + name.length + 9); k++) if (h[k] === '=') { e = k; break; }
    if (e >= 0) { let j = e + 1; while (j < h.length && /\s/.test(h[j])) j++; if (j >= h.length || h[j] === "'" || h[j] === '"' || h[j] === '{') return i; }
    from = i + name.length;
  }
}
function rewriteVar(h, name) {
  let cur = h, from = 0;
  for (;;) {
    let i = cur.indexOf(name, from);
    while (i >= 0 && ((i > 0 && isId(cur[i - 1])) || (i + name.length < cur.length && isId(cur[i + name.length])))) i = cur.indexOf(name, i + 1);
    if (i < 0) return cur;
    let e = -1; for (let k = i + name.length; k < Math.min(cur.length, i + name.length + 9); k++) if (cur[k] === '=') { e = k; break; }
    if (e < 0) { from = i + name.length; continue; }
    let j = e + 1; while (j < cur.length && /\s/.test(cur[j])) j++;
    if (j >= cur.length || cur[j] !== '{') { from = i + name.length; continue; }
    let d = 0, inS = false, esc = false, end = -1;
    for (let k = j; k < cur.length; k++) { const c = cur[k];
      if (inS) { if (esc) esc = false; else if (c === '\\') esc = true; else if (c === '"') inS = false; }
      else if (c === '"') inS = true; else if (c === '{') d++; else if (c === '}') { d--; if (d === 0) { end = k; break; } } }
    if (end < 0) return cur;
    const json = cur.slice(j, end + 1), rep = json.replace(/lofi/g, 'LOFI').replace(/</g, '\\u003c');
    cur = cur.slice(0, j) + rep + cur.slice(end + 1); from = j + rep.length;
  }
}
const rewrite = h => NAMES.reduce((a, n) => rewriteVar(a, n), h);   // buffered path: ytInitialData then PlayerResponse over the whole text
const lc = x => x.toLowerCase();
function stream(doc, chunks) {   // returns the bytes written; head part is "<head></head>" so the tail starts at "</head>"
  let out = '', tail = '', headDone = false, held = false;
  const flush = () => {
    if (held) return;
    if (!headDone) { if (!tail.length) return; const gt = tail.indexOf('>'); if (gt < 0) return; out += tail.slice(0, gt + 1); tail = tail.slice(gt + 1); headDone = true; }
    if (!tail.length) return;
    const str = tail, lastOpen = lc(str).lastIndexOf('<script'), e = lc(str).lastIndexOf('</script>');
    const lastEnd = e >= 0 ? e + 9 : 0;
    const cut = lastOpen > e ? lastOpen : lastEnd > 0 ? lastEnd : Math.max(0, str.lastIndexOf('<'));
    if (cut <= 0) return;
    const pre = str.slice(0, cut);
    const m1 = firstAssignment(pre, NAMES[0]), m2 = firstAssignment(pre, NAMES[1]);
    const m = m1 < 0 ? m2 : m2 < 0 ? m1 : Math.min(m1, m2);
    if (m >= 0) { const ss = lc(pre).lastIndexOf('<script', m); const k = ss > 0 ? ss : 0; held = true; if (k > 0) { out += tail.slice(0, k); tail = tail.slice(k); } }
    else { out += tail.slice(0, cut); tail = tail.slice(cut); }
  };
  let first = true;
  for (const c of chunks) { tail += c; if (/[<>]/.test(c) || first) flush(); first = false; }
  // end: the held tail goes through the processor. headDone: rewrite the rest; else the tail starts with the real </head ...> tag, kept as is.
  if (headDone) return out + rewrite(tail);
  const gt = tail.indexOf('>'); return out + (gt < 0 ? tail : tail.slice(0, gt + 1) + rewrite(tail.slice(gt + 1)));
}
const DATA = () => `ytInitialData = {"a":"lofi ${pick(['', '<script>', '</script>', '<!--', '\\"', '}'])}","b":{"c":[1,"lofi"]}}`;
const PR = () => `var ytInitialPlayerResponse = {"x":"lofi","y":"${pick(['', '<script', '</SCRIPT>'])}"};`;
const PIECES = [
  () => '<div>lofi text</div>', () => '<p>' + 'x'.repeat(ri(60)) + '</p>',
  () => '<script>var a="<script";</script>', () => '<script>var a="</script' + '>";</script>', () => '<script nonce="n">' + 'var q=1;'.repeat(ri(5)) + '</script>',
  () => '<!-- <script> -->', () => '<!-- </script> -->', () => '<![CDATA[ <script> ]]>', () => '<title><script></title>',
  () => '<textarea><script>' + DATA() + '</textarea>', () => '<div data-a="<script>" title=\'</script>\'></div>',
  () => '<script nonce="n">var ' + DATA() + ';</script>', () => '<script>' + PR() + '</script>', () => '<script>window.' + DATA() + ';var s="<script>";</script>',
  () => '<script >var ytInitialData = {"z":"lofi"};</script >', () => '<SCRIPT>var d = "<!--<script>"; ' + DATA() + '</SCRIPT>',
  () => '<style>.a::before{content:"<script>"}</style>', () => '<noscript><script>x</script></noscript>',
  () => '<script>var ytInitialData = null;</script>', () => '<script>var x = {"ytInitialData": 1};</script>',
];
let bad = 0, shown = 0;
for (let n = 0; n < DOCS; n++) {
  const body = Array.from({ length: 1 + ri(8) }, () => pick(PIECES)()).join(pick(['', '\n']));
  const doc = '</head><body>' + body + '</body></html>';
  const chunks = []; for (let p = 0; p < doc.length;) { const l = 1 + ri(pick([3, 12, 60, 500])); chunks.push(doc.slice(p, p + l)); p += l; }
  const got = stream(doc, chunks), want = (() => { const gt = doc.indexOf('>'); return doc.slice(0, gt + 1) + rewrite(doc.slice(gt + 1)); })();
  if (got !== want) { bad++; if (shown++ < 3) console.log('MISMATCH doc #' + n + '\n  doc : ' + JSON.stringify(doc).slice(0, 400) + '\n  want: ' + JSON.stringify(want).slice(0, 400) + '\n  got : ' + JSON.stringify(got).slice(0, 400)); }
}
if (DOCS < 1) { console.log('FAIL tail-cut: no documents generated'); process.exit(1); }
console.log(bad ? `FAIL tail-cut: ${bad} of ${DOCS} documents differ from the buffered result` : `PASS tail-cut: ${DOCS} documents, stream == buffered`);
process.exit(bad ? 1 : 0);
