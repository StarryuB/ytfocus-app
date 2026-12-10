// utf8Rewritable ignores <meta charset> (it looks at the Content-Type header and the bytes only). JS REPLICA of the guard (Kotlin not run).
// Oracle: jsdom decodes the rewritten bytes the way a browser does, from the meta tag. A rewrite is SAFE when the keyword in the injected config
// reads back as the same string as in UTF-8, or when the relay would not rewrite the page at all.
// Run: JSDOM_PATH=... node tests/dom-regression/meta-charset-test.mjs [--unpatched]
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const PATCHED = !process.argv.includes('--unpatched');   // default: replica of the CURRENT Http1.utf8Rewritable meta check (489e8709); --unpatched shows the old behaviour

// replica of Http1.metaCharsetOk(body): first 2048 bytes as Latin-1, first <meta ...charset=X...>; no meta = ok
function metaCharsetOk(buf) {
  const head = buf.subarray(0, 2048).toString('latin1');
  const m = /<meta\b[^>]*?charset\s*=\s*["']?\s*([^\s"';>\/]+)/i.exec(head);
  if (!m) return true;
  const cs = m[1].toLowerCase();
  return cs === 'utf-8' || cs === 'utf8' || cs === 'us-ascii' || cs === 'ascii';
}
const kw = 'nhạc<đẹp';
const cfgText = JSON.stringify(kw).replace(/</g, '\\u003c');
const pages = {
  'meta charset utf-8': '<meta charset="utf-8">',
  'meta charset UTF8 unquoted': '<meta charset=UTF8>',
  /* no meta and no header: the browser guesses (jsdom: windows-1252, Chrome: detector); not asserted */
  'meta charset gbk': '<meta charset="gbk">',
  'meta charset shift_jis': '<meta charset=shift_jis>',
  'meta charset big5': "<meta charset='big5'>",
  'meta charset euc-kr': '<meta charset="euc-kr">',
  'meta charset windows-1252': '<meta charset="windows-1252">',
  'http-equiv iso-8859-1': '<meta http-equiv="Content-Type" content="text/html; charset=iso-8859-1">',
};
let bad = 0;
for (const [name, meta] of Object.entries(pages)) {
  const orig = Buffer.from(`<!doctype html><html><head>${meta}</head><body><p>nhạc</p></body></html>`, 'utf8');
  const rewrite = !PATCHED || metaCharsetOk(orig);
  let safe = true;
  if (rewrite) {
    const out = Buffer.from(`<!doctype html><html><head>${meta}<script>window.kw=${cfgText}</script></head><body><p>nhạc</p></body></html>`, 'utf8');
    safe = new JSDOM(out, { runScripts: 'dangerously' }).window.kw === kw;
  }
  if (!safe) bad++;
  console.log((safe ? 'PASS ' : 'FAIL ') + name + (safe ? (rewrite ? '' : '  (not rewritten)') : '  keyword changed by the browser decoding of the rewritten page'));
}
console.log(bad ? `meta-charset: ${bad} FAIL` : 'meta-charset: all pass');
process.exit(bad ? 1 : 0);
