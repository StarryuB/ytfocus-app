'use strict';
/* External writes are declared (docs/STORAGE_WRITES.md), read from the code.
 *
 * Every write that leaves the app's private storage (MediaStore/Downloads, the cache directory, external
 * files) must appear in docs/STORAGE_WRITES.md, because those are the only files another app, a file
 * manager or the user can read. The regression this pins: commit 582b2ba added the settings backup, which
 * writes every keyword and topic to Downloads, and nothing forced the docs to say so.
 *
 * A new write path fails check 1 until it is added here, and adding it here fails check 3 until the docs
 * gain its row. That is the point: the decision is deliberate and lands in the same change.
 */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const APP = path.join(ROOT, 'app/src/main/java/com/ytfocus/app');
const DOC = 'docs/STORAGE_WRITES.md';
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/^\s*\/\/.*$/gm, '');
const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : e.name.endsWith('.kt') ? [path.join(d, e.name)] : []);

/* A write that leaves private storage: MediaStore, the cache directory, external files. */
const EXTERNAL = /(?:MediaStore\.|EXTERNAL_CONTENT_URI|Environment\.DIRECTORY_|getExternalFilesDir\(|externalCacheDir\(|\.cacheDir\b)/;

/* Where each declared writer puts its files. Adding a file here is a deliberate act; check 3 then demands
   the matching row in the docs. */
const DECLARED = {
  'ui/CaExport.kt': 'Downloads',
  'data/SettingsBackupIo.kt': 'Downloads',
  'inject/FilterList.kt': 'cacheDir',
};
/* The rows the docs must carry, by the destination each one starts with. */
const DOC_ROWS = ['`Downloads/YTFocus-CA-', '`Downloads/YTFocus-settings-', '`cacheDir/filters-undo/`'];
/* The writer symbol each of those rows must name. */
const WRITERS = ['`writeExport`', '`SettingsBackupIo.writeToDownloads`', '`FilterStore.copyTo`'];

function externalWriters(files) {
  return files.filter(([, src]) => EXTERNAL.test(strip(src))).map(([name]) => name).sort();
}

/* First cell of every table row that declares a Downloads or cacheDir destination. */
function declaredDestinations(doc) {
  return doc.split('\n')
    .filter(l => /^\| `(?:Downloads\/|cacheDir\/)/.test(l))
    .map(l => l.split('|')[1].trim());
}

function rowsCoverDocs(rows) {
  if (rows.length !== DOC_ROWS.length) throw new Error('rows: ' + rows.join(' | '));
  for (const p of DOC_ROWS) if (!rows.some(r => r.startsWith(p))) throw new Error('no row for ' + p);
}

let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };

const files = walk(APP).map(f => [path.relative(APP, f), fs.readFileSync(f, 'utf8')]);
const doc = fs.readFileSync(path.join(ROOT, DOC), 'utf8');
const found = externalWriters(files);

T('every file that writes outside private storage is declared in this check', () => {
  const extra = found.filter(f => !(f in DECLARED));
  assert.deepStrictEqual(extra, [], 'undeclared external write in: ' + extra.join(', ') + ' (add it to docs/STORAGE_WRITES.md, then to DECLARED here)');
});

T('no declared writer has gone away (a stale entry would let a real one slip in)', () => {
  const gone = Object.keys(DECLARED).filter(f => !found.includes(f));
  assert.deepStrictEqual(gone, [], 'declared but no longer writes outside private storage: ' + gone.join(', '));
});

T('the docs have one row per declared destination, and no extra Downloads or cacheDir row', () => {
  rowsCoverDocs(declaredDestinations(doc));
});

T('each row names the writer symbol that exists in the code', () => {
  for (const w of WRITERS) assert.ok(doc.includes(w), 'docs/STORAGE_WRITES.md does not name the writer ' + w);
  const code = files.map(([, s]) => s).join('\n');
  for (const sym of ['writeExport', 'writeToDownloads', 'copyTo']) {
    assert.ok(new RegExp('fun\\s+(?:<[^>]+>\\s+)?' + sym + '\\(').test(code), 'no function ' + sym + ' in the code');
  }
});

T('the settings backup row says the file holds keywords and topics', () => {
  const row = doc.split('\n').find(l => l.startsWith('| `Downloads/YTFocus-settings-<stamp>.json`'));
  assert.ok(row, 'no settings backup row');
  assert.ok(/every keyword and topic/.test(row), 'the settings backup row does not say it holds keywords and topics');
});

T('the CA export row names writeExport', () => {
  const row = doc.split('\n').find(l => l.startsWith('| `Downloads/YTFocus-CA-'));
  assert.ok(row, 'no CA export row');
  assert.ok(/writeExport/.test(row), 'the CA row does not name writeExport');
});

T('the README Privacy section says so while a writer puts files in Downloads', () => {
  /* The stale claim that started this: commit 582b2ba added a Downloads writer and the README still said
     the settings stay in private storage. The section must name Downloads whenever DECLARED has one. */
  const sec = (fs.readFileSync(path.join(ROOT, 'README.md'), 'utf8').split(/^## Privacy\s*$/m)[1] || '').split(/^## /m)[0];
  assert.ok(sec.length > 100, 'README has no Privacy section');
  if (Object.values(DECLARED).includes('Downloads')) {
    assert.ok(/Downloads/.test(sec), 'a writer writes to Downloads and the README Privacy section does not mention it');
  }
});

T('the detector can fail: a new external write and a missing doc row are both caught', () => {
  assert.deepStrictEqual(externalWriters([['data/New.kt', 'cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)']]), ['data/New.kt']);
  assert.deepStrictEqual(externalWriters([['a/A.kt', 'val d = File(ctx.cacheDir, "x")']]), ['a/A.kt']);
  assert.deepStrictEqual(externalWriters([['a/A.kt', 'val d = File(ctx.filesDir, "x")']]), [], 'filesDir is private storage and must not match');
  assert.deepStrictEqual(externalWriters([['a/A.kt', '/* MediaStore. */ val x = 1']]), [], 'a comment must not match');
  assert.throws(() => rowsCoverDocs(['`Downloads/YTFocus-CA-<hash>.pem`']));
  assert.ok(!/Downloads/.test('Your settings stay in private storage.'), 'a Privacy section without Downloads is caught');
  assert.throws(() => rowsCoverDocs([...DOC_ROWS, '`Downloads/YTFocus-extra.json`']));
});

if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
