// JS side of tests/fixtures/settings-store-vectors.json: Config.toJson puts every stored toggle into CFG; a name that injection.js reads from CFG but that is not a stored key
// (or a list/other known field) would never be set by the app, i.e. a toggle that silently does nothing. Run: node tools/settings-store-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/settings-store-vectors.json'), 'utf8'));
/* the four keyword lists travel parsed (JsonFilter.packForPage) under their own names, "kwp" says so, and the channel
   whitelist travels as normalised names under its own name */
const known = new Set([...Object.keys(V.toggles), 'keywords', 'hideChannels', 'showKeywords', 'showChannels', 'kwp', 'whitelist']);
const used = new Set(); for (const m of src.matchAll(/\bCFG\.([A-Za-z0-9_]+)/g)) used.add(m[1]);
let fail = 0;
if (used.size === 0) { fail++; console.log('FAIL injection.js reads no CFG.* names (file empty or unreadable: the known-name check below passes vacuously)'); }
for (const u of used) if (!known.has(u)) { fail++; console.log('FAIL injection.js reads CFG.' + u + ' which Config never writes'); }
const unread = Object.keys(V.toggles).filter(k => !used.has(k));
console.log('toggles not read by injection.js (handled in CSS or JsonFilter): ' + unread.length + ' ' + unread.join(' '));
if (Object.keys(V.toggles).length !== 30) { fail++; console.log('FAIL toggle count ' + Object.keys(V.toggles).length); }
/* The generator's spec is hand-written, so it can fall behind Config: a field the app stores but the spec omits leaves
   that field's persistence untested, and a hand-edited fixture hides it (whitelistOn sat in the fixture and missing
   from the spec until 2026-12-17). The invariant: the spec names exactly the fields Config stores. */
const gen = fs.readFileSync(path.join(__dirname, 'gen-settings-store-vectors.py'), 'utf8');
const spec = new Set([...gen.matchAll(/(?:TRUE|FALSE) = "([^"]+)"/g)].flatMap(m => m[1].trim().split(/\s+/)));
const fc = fs.readFileSync(path.join(__dirname, '../app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'), 'utf8');
const i0 = fc.indexOf('TOGGLE_FIELDS = listOf(');
const fields = new Set([...fc.slice(i0, fc.indexOf('isIgnored', i0)).matchAll(/"(\w+)"/g)].map(m => m[1]));
const missing = [...fields].filter(f => !spec.has(f)), extra = [...spec].filter(f => !fields.has(f));
if (missing.length || extra.length) { fail++; console.log('FAIL the vectors generator names a different set of toggles than Config.TOGGLE_FIELDS: missing from the spec ' + (missing.join(',') || 'none') + ', not a stored field ' + (extra.join(',') || 'none')); }
console.log('settings-store-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + used.size + ' CFG names read, ' + Object.keys(V.toggles).length + ' toggles)');
process.exitCode = fail ? 1 : 0;
