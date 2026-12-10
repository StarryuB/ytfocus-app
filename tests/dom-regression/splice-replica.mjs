// Line-by-line JS PORT of PageInjector.{splice,doctypeEnd,headClose,scriptEnd,tagEnd,rawTextTag} and Http1.utf8Rewritable (z3 81a946b6).
// Indices are UTF-16 code units, like Kotlin String. Keep this file in step with the Kotlin; splice-vectors-gen.mjs turns it into
// tests/fixtures/splice-vectors.json, which SpliceVectorsTest.kt reads.
// Kotlin Char.isWhitespace = Character.isWhitespace || Character.isSpaceChar (NBSP counts, U+FEFF does not).
const WS = /[\u0009-\u000D\u001C-\u001F\u0020\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000]/;
const isWs = c => c !== undefined && WS.test(c);
const isAl = c => c !== undefined && ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'));
const sw = (h, p, i) => h.startsWith(p, i);
const swi = (h, p, i) => i >= 0 && h.substr(i, p.length).toLowerCase() === p.toLowerCase();   // Kotlin startsWith(prefix, i, ignoreCase): ASCII prefixes only here
export function tagEnd(h, i) {
  let k = i + 1;
  while (k < h.length) {
    const c = h[k];
    if (c === '>') return k;
    if (c === '"' || c === "'") {
      let p = k - 1; while (p > i && isWs(h[p])) p--;
      if (h[p] === '=') { const e = h.indexOf(c, k + 1); if (e < 0) return -1; k = e + 1; continue; }
    }
    k++;
  }
  return -1;
}
export function rawTextTag(h, i) {
  for (const t of ['script', 'style', 'textarea', 'title', 'xmp', 'iframe', 'noembed', 'noframes']) {
    if (swi(h, '<' + t, i)) { const c = h[i + 1 + t.length]; if (c === '>' || c === '/' || (c !== undefined && isWs(c))) return t; }
  }
  return null;
}
export function scriptEnd(h, from) {
  let st = 0, j = from;
  const delim = c => c === undefined || c === '>' || c === '/' || isWs(c);
  while (j < h.length) {
    const c = h[j];
    if (c !== '<' && c !== '-') { j++; continue; }
    if (st === 0 && sw(h, '<!--', j)) { j += 4; while (j < h.length && h[j] === '-') j++; st = h[j] === '>' ? 0 : 1; continue; }
    if (st !== 0 && sw(h, '-->', j)) { st = 0; j += 3; continue; }
    if (swi(h, '</script', j) && delim(h[j + 8])) { if (st === 2) { st = 1; j += 8; continue; } return j; }
    if (st === 1 && swi(h, '<script', j) && delim(h[j + 7])) { st = 2; j += 7; continue; }
    j++;
  }
  return -1;
}
// elements the parser keeps inside <head> ("in head" insertion mode); any other start tag (custom elements included) closes the head implicitly
const HEAD_OK = new Set(['html', 'head', 'base', 'basefont', 'bgsound', 'link', 'meta', 'title', 'noscript', 'noframes', 'style', 'script', 'template']);
const nameAt = (h, k) => { let e = k; while (e < h.length && /[A-Za-z0-9:_-]/.test(h[e])) e++; return h.slice(k, e).toLowerCase(); };
export function headClose(h) {
  let i = 0;
  let st = 0;          // 0: before <head>; 1: inside an explicit <head>; -1: not sure (fail open: old behaviour, the real </head>)
  let cand = -1;       // first element that closed the head implicitly: used only when a real </head> follows (else the old fallback)
  let supp = null, depth = 0;   // inside <noscript> (raw text with scripting on) or <template>: no implicit-close detection there
  for (;;) {
    i = h.indexOf('<', i); if (i < 0) return -1;
    if (sw(h, '<!--', i)) {
      if (sw(h, '<!-->', i)) { i += 5; continue; }
      if (sw(h, '<!--->', i)) { i += 6; continue; }
      const a = h.indexOf('-->', i + 4), b = h.indexOf('--!>', i + 4);
      const e = a < 0 ? b : b < 0 ? a : Math.min(a, b);
      if (e < 0) return -1; i = e + (e === b ? 4 : 3); continue;
    }
    if (swi(h, '</head', i)) { const c = h[i + 6]; if (c === '>' || c === undefined || isWs(c)) return cand >= 0 ? cand : i; }
    const n1 = h[i + 1];
    const n2 = h[i + 2];
    if (n1 === '!' || n1 === '?' || (n1 === '/' && n2 !== undefined && n2 !== '>' && !isAl(n2))) {
      const g = h.indexOf('>', i + 2); if (g < 0) return -1; i = g + 1; continue;
    }
    if (n1 === '/' && isAl(n2)) {
      if (supp !== null && nameAt(h, i + 2) === supp && --depth === 0) supp = null;
      const g = h.indexOf('>', i + 2); if (g < 0) return -1;
      if (st === 1 && /["']/.test(h.slice(i, g))) st = -1;   // the parser reads quoted attribute values in end tags, this scan stops at the first ">": not sure where the head ends, so stop looking for an implicit close
      i = g + 1; continue;
    }
    if (!isAl(n1)) { i++; continue; }
    const nm = nameAt(h, i + 1);
    if (supp !== null) { if (nm === supp) depth++; }
    else if (st === 0) { if (nm === 'head') st = 1; else if (nm !== 'html') st = -1; }
    else if (st === 1) {
      if (!HEAD_OK.has(nm)) { cand = i; st = -1; }   // the parser closed the head right here: the payload goes before this element (if a real </head> follows)
      else if (nm === 'noscript' || nm === 'template') { supp = nm; depth = 1; }
    }
    const gt = tagEnd(h, i); if (gt < 0) return -1;
    const raw = rawTextTag(h, i);
    if (raw !== null) {
      const e = raw === 'script' ? scriptEnd(h, gt + 1) : h.toLowerCase().indexOf('</' + raw, gt);   // Kotlin indexOf(.., ignoreCase = true)
      if (e < 0) return -1; i = e + 2 + raw.length; continue;
    }
    i = gt + 1;
  }
}
export function doctypeEnd(h) {
  let i = 0;
  while (i < h.length) {
    const c = h[i];
    if (c === '\uFEFF' || c === ' ' || c === '\t' || c === '\n' || c === '\r' || c === '\u000C') { i++; continue; }
    if (sw(h, '<!--', i)) { const e = h.indexOf('-->', i + 4); if (e < 0) return -1; i = e + 3; continue; }
    break;
  }
  if (!swi(h, '<!doctype', i)) return -1;
  const g = h.indexOf('>', i); return g < 0 ? -1 : g + 1;
}
export function splice(h, payload) {
  const i = headClose(h);
  if (i >= 0) return h.slice(0, i) + payload + h.slice(i);
  const e = doctypeEnd(h);
  if (e < 0) return h.startsWith('\uFEFF') ? '\uFEFF' + payload + h.slice(1) : payload + h;
  return h.slice(0, e) + payload + h.slice(e);
}
// Http1.utf8Rewritable(ctype, body: bytes)
const U8 = new Set(['utf-8', 'utf8', 'us-ascii', 'ascii']);
export function utf8Rewritable(ctype, body) {
  const m0 = /charset\s*=\s*"?([^\s";,]+)/i.exec(ctype);
  const cs = m0 ? m0[1].toLowerCase() : null;
  if (cs !== null && !U8.has(cs)) return false;
  if (cs === null) {
    const head = Buffer.from(body.subarray(0, 2048)).toString('latin1');
    const m = /<meta\b[^>]*?charset\s*=\s*["']?\s*([^\s"';>/]+)/i.exec(head);
    if (m && !U8.has(m[1].toLowerCase())) return false;
  }
  if (body.length >= 2 && ((body[0] === 0xFF && body[1] === 0xFE) || (body[0] === 0xFE && body[1] === 0xFF))) return false;
  try { new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(body); return true; } catch { return false; }
}
