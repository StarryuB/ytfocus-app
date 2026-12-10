// Cuts one Kotlin function out of a source text by brace matching, so a test can look inside "fun X" without guessing how many characters it spans.
// fnSlice(src, 'Toggle') -> the text from "fun Toggle(" to the closing brace of its body (or to the end of an expression body). Throws when the function is gone.
// Strings, char literals and comments are skipped while matching, so a brace or a quote inside them does not end the body early.
function skip(src, i) {                       // i is at a quote or a comment start: returns the index after it, or i when it is neither
  const c = src[i], d = src[i + 1];
  if (c === '/' && d === '/') { const e = src.indexOf('\n', i); return e < 0 ? src.length : e; }
  if (c === '/' && d === '*') { const e = src.indexOf('*/', i + 2); return e < 0 ? src.length : e + 2; }
  if (c === '"' && src.startsWith('"""', i)) { const e = src.indexOf('"""', i + 3); return e < 0 ? src.length : e + 3; }
  if (c === '"' || c === "'") { let j = i + 1; while (j < src.length && src[j] !== c && src[j] !== '\n') { if (src[j] === '\\') j++; j++; } return j + 1; }
  return i;
}
function match(src, i, open, close) {         // i is at `open`: index just after its matching `close`
  let depth = 0;
  for (let j = i; j < src.length;) {
    const s = skip(src, j); if (s !== j) { j = s; continue; }
    if (src[j] === open) depth++; else if (src[j] === close && --depth === 0) return j + 1;
    j++;
  }
  throw new Error('unbalanced ' + open + close + ' from ' + i);
}
function fnSlice(src, name) {
  const re = new RegExp('\\bfun\\s+(?:<[^>]*>\\s*)?(?:[\\w.]+(?:<[^>]*>)?\\.)?' + name + '\\s*\\(');
  const m = re.exec(src); if (!m) throw new Error('fun ' + name + ' not found (renamed? update the pin)');
  const p = m.index + m[0].length - 1, afterParams = match(src, p, '(', ')');
  for (let j = afterParams; j < src.length;) {
    const s = skip(src, j); if (s !== j) { j = s; continue; }
    if (src[j] === '{') return src.slice(m.index, match(src, j, '{', '}'));
    if (src[j] === '=') { const rest = src.slice(j), e = rest.search(/\n\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:(?:private|internal|public|override)\s+)*(?:fun|class|object|val|var)\b/); return src.slice(m.index, e < 0 ? src.length : j + e); }
    j++;
  }
  throw new Error('fun ' + name + ' has no body');
}
module.exports = { fnSlice };
