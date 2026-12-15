// JS side of tests/fixtures/settings-store-vectors.json: Config.toJson puts every stored toggle into CFG; a name that injection.js reads from CFG but that is not a stored key
// (or a list/other known field) would never be set by the app, i.e. a toggle that silently does nothing. Run: node tools/settings-store-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/settings-store-vectors.json'), 'utf8'));
/* the four lists also travel parsed (JsonFilter.packForPage), so the page reads <list>Parsed next to the raw list */
const known = new Set([...Object.keys(V.toggles), 'keywords', 'hideChannels', 'showKeywords', 'showChannels',
  'keywordsParsed', 'hideChannelsParsed', 'showKeywordsParsed', 'showChannelsParsed']);
const used = new Set(); for (const m of src.matchAll(/\bCFG\.([A-Za-z0-9_]+)/g)) used.add(m[1]);
let fail = 0;
if (used.size === 0) { fail++; console.log('FAIL injection.js reads no CFG.* names (file empty or unreadable: the known-name check below passes vacuously)'); }
for (const u of used) if (!known.has(u)) { fail++; console.log('FAIL injection.js reads CFG.' + u + ' which Config never writes'); }
const unread = Object.keys(V.toggles).filter(k => !used.has(k));
console.log('toggles not read by injection.js (handled in CSS or JsonFilter): ' + unread.length + ' ' + unread.join(' '));
if (Object.keys(V.toggles).length !== 29) { fail++; console.log('FAIL toggle count ' + Object.keys(V.toggles).length); }
console.log('settings-store-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + used.size + ' CFG names read, ' + Object.keys(V.toggles).length + ' toggles)');
process.exitCode = fail ? 1 : 0;
