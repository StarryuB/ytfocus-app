// Second fuzz of Http1.streamHtmlInner.flushSafe, BYTE level (Buffer), with the string-literal form (ytInitialData = '\x7b...') and TAIL_CAP.
// JS REPLICA (Kotlin not run) of: flushSafe cut rule on an ISO-8859-1 view, EmbeddedJson.firstAssignment/rewriteAt/rewriteLiteral, JsLiteral.decode/encode.
// Oracle = buffered path: rewrite over the whole body decoded as UTF-8. Streaming = prefix bytes written early + rewrite(UTF-8 of the held tail).
// Run: node tests/dom-regression/tail-literal-test.mjs [--unpatched] [seed] [docs]
const args = process.argv.slice(2); const PATCHED = !args.includes('--unpatched'); const nums = args.filter(a => /^\d+$/.test(a));
const seed0 = +(nums[0] || 1), DOCS = +(nums[1] || 4000);
let s = seed0 >>> 0; const rnd = () => ((s = (s * 1664525 + 1013904223) >>> 0) / 4294967296);
const ri = n => Math.floor(rnd() * n), pick = a => a[ri(a.length)];
const isId = c => /[\p{L}\p{Nd}_$]/u.test(c);                  // Kotlin Char.isLetterOrDigit / '_' / '$'
const NAMES = ['ytInitialData', 'ytInitialPlayerResponse'];
// patched: the stream's pre-check looks at the ISO-8859-1 view; a byte >= 0x80 next to the name never counts as an identifier char there
const isIdPre = PATCHED ? (c => c.charCodeAt(0) < 128 && isId(c)) : isId;
const hexd = '0123456789abcdef';
function decode(t) {
  if (t.indexOf('\\') < 0) return t; let o = '', i = 0;
  while (i < t.length) { const c = t[i]; if (c !== '\\') { o += c; i++; continue; } if (i + 1 >= t.length) return null; const e = t[i + 1]; i += 2;
    if (e === 'x') { const h = t.slice(i, i + 2); if (!/^[0-9a-fA-F]{2}$/.test(h)) return null; o += String.fromCharCode(parseInt(h, 16)); i += 2; }
    else if (e === 'u') { const h = t.slice(i, i + 4); if (!/^[0-9a-fA-F]{4}$/.test(h)) return null; o += String.fromCharCode(parseInt(h, 16)); i += 4; }
    else if (e === 'n') o += '\n'; else if (e === '0') o += '\0'; else if (/[1-9]/.test(e)) return null; else o += e; }
  return o;
}
function encode(t) { let o = ''; for (const c of t) { const v = c.charCodeAt(0); if (/[A-Za-z0-9 ]/.test(c)) o += c; else if (v < 0x80) o += '\\x' + hexd[v >> 4] + hexd[v & 15]; else o += '\\u' + v.toString(16).padStart(4, '0'); } return o; }
const eqAfter = (h, from, gap) => { for (let k = from; k < Math.min(h.length, from + gap + 1); k++) if (h[k] === '=') return k; return -1; };
function wholeIdent(h, name, idx, idf) { return !((idx > 0 && idf(h[idx - 1])) || (idx + name.length < h.length && idf(h[idx + name.length]))); }
function firstAssignment(h, name, idf) {
  let from = 0;
  for (;;) { let i = h.indexOf(name, from); while (i >= 0 && !wholeIdent(h, name, i, idf)) i = h.indexOf(name, i + 1); if (i < 0) return -1;
    const e = eqAfter(h, i + name.length, 8);
    if (e >= 0) { let j = e + 1; while (j < h.length && /\s/.test(h[j])) j++; if (j >= h.length || h[j] === "'" || h[j] === '"' || h[j] === '{') return i; }
    from = i + name.length; }
}
const fn = j => j.replace(/lofi/g, 'LOFI');
function rewriteVar(h, name) {
  let cur = h, from = 0;
  for (;;) {
    let i = cur.indexOf(name, from); while (i >= 0 && !wholeIdent(cur, name, i, isId)) i = cur.indexOf(name, i + 1); if (i < 0) return cur;
    const eq = eqAfter(cur, i + name.length, 8); if (eq < 0) { from = i + name.length; continue; }
    let j = eq + 1; while (j < cur.length && /\s/.test(cur[j])) j++;
    if (j >= cur.length) { from = i + name.length; continue; }
    if (cur[j] === "'" || cur[j] === '"') {
      const q = cur[j]; let k = j + 1, bad = false;
      while (k < cur.length) { const c = cur[k]; if (c === '\\') { k += 2; continue; } if (c === q) break; if (c === '\n' || c === '\r') { bad = true; break; } k++; }
      if (bad || k >= cur.length) { from = i + name.length; continue; }
      const dec = decode(cur.slice(j + 1, k)); if (dec === null || !dec.startsWith('{')) { from = i + name.length; continue; }
      const out = fn(dec); if (out === dec) { from = k + 1; continue; }
      const enc = encode(out); cur = cur.slice(0, j + 1) + enc + cur.slice(k); from = j + 1 + enc.length + 1; continue;
    }
    if (cur[j] !== '{') { from = i + name.length; continue; }
    let d = 0, inS = false, esc = false, end = -1;
    for (let k = j; k < cur.length; k++) { const c = cur[k]; if (inS) { if (esc) esc = false; else if (c === '\\') esc = true; else if (c === '"') inS = false; } else if (c === '"') inS = true; else if (c === '{') d++; else if (c === '}') { d--; if (d === 0) { end = k; break; } } }
    if (end < 0) return cur;
    const json = cur.slice(j, end + 1), rep = fn(json).replace(/</g, '\\u003c'); cur = cur.slice(0, j) + rep + cur.slice(end + 1); from = j + rep.length;
  }
}
const rewrite = h => NAMES.reduce((a, n) => rewriteVar(a, n), h);
const lc = x => x.toLowerCase();
function stream(docBuf, chunkSizes, cap) {
  const outParts = []; let tail = Buffer.alloc(0), headDone = false, held = false, pass = false;
  const emit = b => outParts.push(b);
  const flush = () => {
    if (held || pass) return;
    if (!headDone) { if (!tail.length) return; const gt = tail.indexOf(0x3e); if (gt < 0) return; emit(tail.subarray(0, gt + 1)); tail = tail.subarray(gt + 1); headDone = true; }
    if (!tail.length) return;
    const str = tail.toString('latin1'), L = lc(str), lastOpen = L.lastIndexOf('<script'), e = L.lastIndexOf('</script>'), lastEnd = e >= 0 ? e + 9 : 0;
    const cut = lastOpen > e ? lastOpen : lastEnd > 0 ? lastEnd : Math.max(0, str.lastIndexOf('<')); if (cut <= 0) return;
    const pre = str.slice(0, cut);
    const m1 = firstAssignment(pre, NAMES[0], isIdPre), m2 = firstAssignment(pre, NAMES[1], isIdPre), m = m1 < 0 ? m2 : m2 < 0 ? m1 : Math.min(m1, m2);
    if (m >= 0) { const ss = lc(pre).lastIndexOf('<script', m), k = ss > 0 ? ss : 0; held = true; if (k > 0) { emit(tail.subarray(0, k)); tail = tail.subarray(k); } }
    else { emit(tail.subarray(0, cut)); tail = tail.subarray(cut); }
  };
  let p = 0, first = true, capHit = false;
  for (const sz of chunkSizes) {
    if (p >= docBuf.length) break; const c = docBuf.subarray(p, p + sz); p += sz;
    if (pass) { emit(c); continue; }
    if (tail.length + c.length > cap) { emit(tail); tail = Buffer.alloc(0); pass = true; capHit = true; emit(c); continue; }
    tail = Buffer.concat([tail, c]); if (first || c.includes(0x3c) || c.includes(0x3e)) flush(); first = false;
  }
  if (!pass) {
    const gt = headDone ? -1 : tail.indexOf(0x3e);
    const body = headDone ? tail : tail.subarray(gt + 1);
    let restOut; try { restOut = Buffer.from(rewrite(new TextDecoder('utf-8', { fatal: true }).decode(body)), 'utf8'); } catch { restOut = body; }
    emit(headDone ? restOut : Buffer.concat([tail.subarray(0, gt + 1), restOut]));
  }
  return { out: Buffer.concat(outParts), capHit };
}
const ESC = () => pick(["\\x22", "\\u0022", "\\x7b", "\\\\'", "\\'", '\\x3c/script\\x3e', '\\x3cscript\\x3e']);
const LIT = () => `ytInitialData = '\\x7b\\x22a\\x22:\\x22lofi ${ESC()}\\x22,\\x22b\\x22:[1,\\x22lofi\\x22]\\x7d'`;
const LITD = () => `var ytInitialPlayerResponse = "\\u007b\\u0022x\\u0022:\\u0022lofi\\u0022\\u007d"`;
const OBJ = () => `ytInitialData = {"a":"lofi ${pick(['', '<script>', '</script>', 'é', 'ạ'])}","b":{"c":[1,"lofi"]}}`;
const PIECES = [
  () => '<div>nh\u1EA1c lofi \u00e9\u00e8</div>', () => '<p>' + 'x\u00e9'.repeat(ri(40)) + '</p>',
  () => '<script>var a="<script";</script>', () => '<script nonce="n">var ' + OBJ() + ';</script>', () => '<script nonce="n">var ' + LIT() + ';</script>',
  () => '<script>' + LITD() + ';</script>', () => '<script>window.' + LIT() + ';var s="<script>";</script>', () => '<!-- <script> -->',
  () => '<textarea><script>' + LIT() + '</textarea>', () => '<script>var ytInitialData = JSON.parse(\'\\x7b\\x22a\\x22:\\x22lofi\\x22\\x7d\');</script>',
  () => '<script>var ' + OBJ() + '</script>', () => '<script>x</script>',
  // identifier edge cases: a multi-byte character next to the name
  () => '<script>var ytInitialData\u00A0= {"n":"lofi"};</script>',            // NBSP after the name: Latin-1 sees byte C2 (a letter)
  () => '<script>var \u2AAAytInitialData = {"n":"lofi"};</script>',           // symbol before the name: last UTF-8 byte AA is a Latin-1 letter
  () => '<script>var \u00e9ytInitialData = {"n":"lofi"};</script>',          // a real letter before the name: not an assignment in either view
];
let bad = 0, shown = 0, capDocs = 0;
for (let n = 0; n < DOCS; n++) {
  const body = Array.from({ length: 1 + ri(8) }, () => pick(PIECES)()).join(pick(['', '\n']));
  const doc = Buffer.from('</head><body>' + body + '</body></html>', 'utf8');
  const sizes = []; for (let t = 0; t < doc.length;) { const l = 1 + ri(pick([2, 7, 30, 400])); sizes.push(l); t += l; }
  const useCap = rnd() < 0.2, cap = useCap ? 40 + ri(600) : 1 << 30;
  const { out, capHit } = stream(doc, sizes, cap);
  const text = doc.toString('utf8'), gt = text.indexOf('>');
  const want = Buffer.from(text.slice(0, gt + 1) + rewrite(text.slice(gt + 1)), 'utf8');
  if (capHit) capDocs++;
  const ok = out.equals(want) || (capHit && out.equals(doc));   // cap hit: the tail goes out unrewritten (a counted skip), bytes must still be the page
  if (!ok) { bad++; if (shown++ < 3) console.log('MISMATCH doc #' + n + (capHit ? ' (cap hit)' : '') + '\n  doc : ' + JSON.stringify(text).slice(0, 300) + '\n  want: ' + JSON.stringify(want.toString('utf8')).slice(0, 300) + '\n  got : ' + JSON.stringify(out.toString('utf8')).slice(0, 300)); }
}
console.log(bad ? `tail-literal${PATCHED ? ' (patched)' : ''}: ${bad} of ${DOCS} documents differ (cap hit in ${capDocs})` : `tail-literal${PATCHED ? ' (patched)' : ''}: ${DOCS} documents, stream == buffered (cap hit in ${capDocs})`);
process.exit(bad ? 1 : 0);
