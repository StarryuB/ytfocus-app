'use strict';
/* Pins what docs/BOOT_STORAGE.md says: no Direct Boot component, no device protected storage, and every storage name the source opens is listed in the doc. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const APP = path.join(ROOT, 'app/src/main/java/com/ytfocus/app');
function walk(d, out) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) walk(p, out); else if (p.endsWith('.kt')) out.push(p); } return out; }
const stripComments = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
function check(manifest, sources, doc) {
  const errs = [];
  if (/directBootAware/.test(manifest)) errs.push('manifest has directBootAware');
  if (/LOCKED_BOOT_COMPLETED/.test(manifest)) errs.push('manifest has LOCKED_BOOT_COMPLETED');
  const all = sources.map(stripComments).join('\n');
  if (/createDeviceProtectedStorageContext|moveSharedPreferencesFrom|isDeviceProtectedStorage/.test(all)) errs.push('source uses device protected storage');
  const names = new Set(); let m;
  for (const src of sources.map(stripComments)) {
    const consts = {}; const cre = /const val (\w+)\s*=\s*"([^"]+)"/g; while ((m = cre.exec(src))) consts[m[1]] = m[2];
    const re = /getSharedPreferences\(\s*("([^"]+)"|(\w+))/g;
    while ((m = re.exec(src))) { const n = m[2] || consts[m[3]]; if (n) names.add(n); }
  }
  for (const n of ['ytf_watchdog', 'always_on', 'ytf_setup', 'ytfocus_lang']) if (!names.has(n)) errs.push('prefs name not found in source: ' + n);
  for (const n of names) if (!doc.includes('`' + n + '`')) errs.push('prefs not in doc: ' + n);
  for (const n of ['filesDir/ca', 'filesDir/filters', 'datastore/ytfocus_prefs.preferences_pb']) if (!doc.includes(n)) errs.push('doc misses ' + n);
  if (!/File\([^)]*filesDir,\s*"ca"\)/.test(all)) errs.push('ca dir not under filesDir');
  if (!/File\([^)]*filesDir,\s*"filters"\)/.test(all)) errs.push('filters dir not under filesDir');
  return errs;
}
const manifest = fs.readFileSync(path.join(ROOT, 'app/src/main/AndroidManifest.xml'), 'utf8');
const sources = walk(APP, []).map(f => fs.readFileSync(f, 'utf8'));
const doc = fs.readFileSync(path.join(ROOT, 'docs/BOOT_STORAGE.md'), 'utf8');
let failed = 0; const T = (n, f) => { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } };
T('real tree has no direct boot and documents all storage', () => assert.deepStrictEqual(check(manifest, sources, doc), []));
T('mutation: directBootAware is caught', () => assert.ok(check(manifest.replace('<service', '<service android:directBootAware="true"'), sources, doc).some(e => /directBootAware/.test(e))));
T('mutation: LOCKED_BOOT_COMPLETED is caught', () => assert.ok(check(manifest + ' LOCKED_BOOT_COMPLETED', sources, doc).some(e => /LOCKED_BOOT/.test(e))));
T('mutation: device protected storage is caught', () => assert.ok(check(manifest, sources.concat(['val c = ctx.createDeviceProtectedStorageContext()']), doc).length > 0));
T('mutation: an undocumented prefs file is caught', () => assert.ok(check(manifest, sources.concat(['ctx.getSharedPreferences("zz_new", 0)']), doc).some(e => /zz_new/.test(e))));
T('mutation: a doc without the CA path is caught', () => assert.ok(check(manifest, sources, doc.split('filesDir/ca').join('x')).length > 0));
console.log(failed ? 'FAIL ' + failed : 'ALL GREEN');
process.exit(failed ? 1 : 0);
