// The bundled Inter is a subset (tools/release/subset-font.py), not the full 876 KB Inter variable
// font. Subsetting is only safe while three things hold, so this check pins all three:
//   1. every character the app's own text uses still has a glyph in the font (a new string with a
//      character the subset dropped would render in the system fallback font),
//   2. the wght axis still covers the weights Theme.kt instantiates (400, 500, 600, 700),
//   3. GSUB still carries tnum: Theme.kt sets fontFeatureSettings = "tnum", so the tabular-figure
//      feature has to survive the subset.
// It also pins a size ceiling, so a full Inter cannot quietly come back.
// Run: node tools/font-coverage-test.js
const fs = require('fs');
const path = require('path');

const ROOT = path.join(__dirname, '..');
const FONT = path.join(ROOT, 'app/src/main/res/font/inter_variable.ttf');
const CEILING = 260000;
const WEIGHTS = [400, 500, 600, 700];

let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

function walk(dir, out, ext) {
  if (!fs.existsSync(dir)) return out;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out, ext);
    else if (ext.test(e.name)) out.push(p);
  }
  return out;
}

function tables(buf) {
  const t = {};
  const n = buf.readUInt16BE(4);
  for (let i = 0; i < n; i++) {
    const o = 12 + 16 * i;
    t[buf.toString('latin1', o, o + 4)] = { off: buf.readUInt32BE(o + 8), len: buf.readUInt32BE(o + 12) };
  }
  return t;
}

// returns a function cp -> glyph id (0 = no glyph)
function cmapLookup(buf, cmapOff) {
  const n = buf.readUInt16BE(cmapOff + 2);
  let best = null;
  for (let i = 0; i < n; i++) {
    const o = cmapOff + 4 + 8 * i;
    const pid = buf.readUInt16BE(o), eid = buf.readUInt16BE(o + 2), sub = cmapOff + buf.readUInt32BE(o + 4);
    const fmt = buf.readUInt16BE(sub);
    if (fmt === 12) best = { sub, fmt, rank: pid === 3 && eid === 10 ? 3 : 2 };
    else if (fmt === 4 && (!best || best.fmt !== 12)) best = { sub, fmt, rank: pid === 3 && eid === 1 ? 1 : 0 };
  }
  if (!best) return () => 0;
  const s = best.sub;
  if (best.fmt === 12) {
    const groups = buf.readUInt32BE(s + 12);
    return cp => {
      for (let i = 0; i < groups; i++) {
        const g = s + 16 + 12 * i;
        const a = buf.readUInt32BE(g), b = buf.readUInt32BE(g + 4), c = buf.readUInt32BE(g + 8);
        if (cp >= a && cp <= b) return c + (cp - a);
      }
      return 0;
    };
  }
  const seg = buf.readUInt16BE(s + 6) / 2;
  const ends = s + 14, starts = ends + 2 * seg + 2, deltas = starts + 2 * seg, ros = deltas + 2 * seg;
  return cp => {
    for (let i = 0; i < seg; i++) {
      const end = buf.readUInt16BE(ends + 2 * i);
      if (cp > end) continue;
      const start = buf.readUInt16BE(starts + 2 * i);
      if (cp < start) return 0;
      const delta = buf.readInt16BE(deltas + 2 * i);
      const ro = buf.readUInt16BE(ros + 2 * i);
      if (ro === 0) return (cp + delta) & 0xffff;
      const g = buf.readUInt16BE(ros + 2 * i + ro + 2 * (cp - start));
      return g === 0 ? 0 : (g + delta) & 0xffff;
    }
    return 0;
  };
}

ok(fs.existsSync(FONT), 'app/src/main/res/font/inter_variable.ttf exists');
if (!fs.existsSync(FONT)) { console.log('FAILED ' + bad); process.exit(1); }
const buf = fs.readFileSync(FONT);
const t = tables(buf);
ok(!!t.cmap && !!t.glyf, 'font has cmap and glyf tables');
ok(buf.length <= CEILING, 'font is ' + buf.length + ' bytes, ceiling ' + CEILING + ' (a full Inter is ~876 KB)');

// 1. glyph coverage for the app's own text
const files = [];
walk(path.join(ROOT, 'app/src/main/res'), files, /\.xml$/);
walk(path.join(ROOT, 'app/src/main/java'), files, /\.kt$/);
// assets/ holds injected JavaScript and JSON, not text Compose renders, so it is out of scope.
const used = new Map();
for (const f of files) {
  let s = '';
  try { s = fs.readFileSync(f, 'utf8'); } catch (e) { continue; }
  for (const ch of s) {
    const cp = ch.codePointAt(0);
    if (cp > 0x20) used.set(cp, used.has(cp) ? used.get(cp) : path.relative(ROOT, f));
  }
}
const glyph = cmapLookup(buf, t.cmap.off);
const missing = [...used.entries()].filter(([cp]) => !glyph(cp));
ok(files.length > 50, 'scanned ' + files.length + ' source files for characters');
ok(missing.length === 0, 'every character the app uses has a glyph (' + used.size + ' characters)' +
  (missing.length ? '; missing: ' + missing.slice(0, 12).map(([cp, f]) => 'U+' + cp.toString(16).toUpperCase() + ' in ' + f).join(', ') : ''));

// 2. wght axis still covers the weights Theme.kt instantiates
let axis = null;
if (t.fvar) {
  const o = t.fvar.off;
  const axesOff = o + buf.readUInt16BE(o + 4);
  const count = buf.readUInt16BE(o + 8), size = buf.readUInt16BE(o + 10);
  for (let i = 0; i < count; i++) {
    const a = axesOff + i * size;
    if (buf.toString('latin1', a, a + 4) === 'wght') {
      axis = { min: buf.readInt32BE(a + 4) / 65536, max: buf.readInt32BE(a + 12) / 65536 };
    }
  }
}
ok(!!axis, 'font keeps a wght variation axis');
ok(!!axis && axis.min <= WEIGHTS[0] && axis.max >= WEIGHTS[WEIGHTS.length - 1],
  'wght axis covers ' + WEIGHTS.join('/') + ' (axis is ' + (axis ? axis.min + '-' + axis.max : 'absent') + ')');

// 3. tnum survived the subset
ok(!!t.GSUB && buf.toString('latin1', t.GSUB.off, t.GSUB.off + t.GSUB.len).includes('tnum'),
  'GSUB still carries tnum (Theme.kt asks for tabular figures)');

console.log(bad ? 'FAILED ' + bad : 'ALL GREEN');
process.exit(bad ? 1 : 0);
