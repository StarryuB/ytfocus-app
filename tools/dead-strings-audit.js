#!/usr/bin/env node
/* dead-strings-audit: which string ids in values/strings.xml and values-vi/strings.xml are
   unreferenced (dead), missing in one language, or duplicate another id's text. Nothing is
   deleted; the audit only lists. The pin locks the known sets: any NEW dead, missing or
   duplicate id fails the check, so a string cannot quietly go dead. docs/DEAD_STRINGS_AUDIT.md. */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
let fails = 0;
const rows = [];
const row = (st, id, s) => { rows.push([st, id, s]); if (st === 'RED') fails++; };

function parseStrings(file) {
  const src = fs.readFileSync(file, 'utf8');
  const out = new Map();
  const re = /<(string|plurals)\s+name="([a-z_0-9]+)"[^>]*>([\s\S]*?)<\/\1>/g;
  let m;
  while ((m = re.exec(src))) {
    let text = m[3];
    if (m[1] === 'plurals') {
      const items = [...text.matchAll(/<item\s+quantity="([a-z]+)"[^>]*>([\s\S]*?)<\/item>/g)].map(i => i[2]);
      text = items.join(' | ');
    }
    out.set(m[2], { kind: m[1], text: text.trim() });
  }
  return out;
}

function walk(dir, ext, acc) { acc = acc || [];
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, ext, acc);
    else if (ext.some(x => e.name.endsWith(x))) acc.push(p);
  }
  return acc;
}

const en = parseStrings(path.join(root, 'app/src/main/res/values/strings.xml'));
const vi = parseStrings(path.join(root, 'app/src/main/res/values-vi/strings.xml'));

/* Reference corpus: Kotlin (main+test), node tools, docs, the manifest and any other res xml.
   An id counts as referenced when it appears as R.string.id, R.plurals.id, @string/id, or as a
   quoted/backticked pin ('id', "id", `id`). Bare prose never counts, so a generic word cannot
   keep its own string alive. Dynamic lookup does not exist in this app (no getIdentifier). */
const corpusFiles = [
  ...walk(path.join(root, 'app/src'), ['.kt']),
  ...walk(path.join(root, 'tools'), ['.js']).filter(f => !f.endsWith('dead-strings-audit.js')),
  ...walk(path.join(root, 'docs'), ['.md']).filter(f => !f.endsWith('DEAD_STRINGS_AUDIT.md')),
  path.join(root, 'app/src/main/AndroidManifest.xml'),
  ...walk(path.join(root, 'app/src/main/res'), ['.xml']).filter(f => !f.endsWith('strings.xml')),
];
const corpus = corpusFiles.filter(f => fs.existsSync(f)).map(f => fs.readFileSync(f, 'utf8')).join('\n');

function referenced(id) {
  return new RegExp('R\\.(string|plurals)\\.' + id + '\\b').test(corpus)
    || corpus.includes('@string/' + id)
    || new RegExp('["\'`]' + id + '["\'`]').test(corpus);
}
function referencedInKotlin(id) {
  const kt = corpusFiles.filter(f => f.endsWith('.kt') && f.includes('app/src/main')).map(f => fs.readFileSync(f, 'utf8')).join('\n');
  return new RegExp('R\\.(string|plurals)\\.' + id + '\\b').test(kt);
}

const dead = [], missingEn = [], missingVi = [], pinOnly = [];
for (const [id] of en) {
  if (!referenced(id)) dead.push(id);
  else if (!referencedInKotlin(id)) pinOnly.push(id);
}
for (const [id] of en) if (!vi.has(id)) missingVi.push(id);
for (const [id] of vi) if (!en.has(id)) missingEn.push(id);

function dupGroups(map) {
  const by = new Map();
  for (const [id, v] of map) {
    const k = v.text;
    if (!by.has(k)) by.set(k, []);
    by.get(k).push(id);
  }
  return [...by.values()].filter(g => g.length > 1);
}
const dupEn = dupGroups(en), dupVi = dupGroups(vi);

/* Known sets, recorded 2026-12-08. A string is never deleted without the user's decision, so
   these pin the current state; any NEW entry fails the row. */
const KNOWN_DEAD = [];
const KNOWN_PIN_ONLY = ["app_name"];
const KNOWN_MISSING_EN = [];
const KNOWN_MISSING_VI = [];
const KNOWN_DUP_EN = [["cert_title","setup_cert"],["always_on_on","topic_on"],["always_on_off","topic_off"],["retry_action","vpn_try_again"]];
const KNOWN_DUP_VI = [["setup_t3","start_filter"],["cert_title","setup_cert"],["cert_install","setup_t2"],["setup_start","topic_on"],["topic_edit_title","topics_title"],["retry_action","vpn_try_again"]];

const newDead = dead.filter(d => !KNOWN_DEAD.includes(d));
const goneDead = KNOWN_DEAD.filter(d => !dead.includes(d));
if (dead.length === 0) row('GREEN', 'D1', 'every string id in values/strings.xml is referenced from Kotlin, a doc or a tool pin; there is no dead string');
else if (newDead.length === 0 && goneDead.length === 0)
  row('GREEN', 'D1', dead.length + ' unreferenced string id(s), all recorded, none new: ' + dead.join(', ') + '. A string is never deleted without the user; the pin fails if another id goes dead');
else row('RED', 'D1', 'dead set changed: new=' + (newDead.join(',') || 'none') + ' now-referenced=' + (goneDead.join(',') || 'none'));

const newPinOnly = pinOnly.filter(d => !KNOWN_PIN_ONLY.includes(d));
if (newPinOnly.length === 0)
  row(pinOnly.length ? 'ok' : 'GREEN', 'D2', pinOnly.length ? pinOnly.length + ' id(s) live only outside app Kotlin (manifest or a doc/tool pin), all recorded: ' + pinOnly.join(', ') : 'no id lives only in a pin');
else row('RED', 'D2', 'new pin-only id(s): ' + newPinOnly.join(','));

if (missingVi.length === 0 && missingEn.length === 0 && KNOWN_MISSING_EN.length === 0 && KNOWN_MISSING_VI.length === 0)
  row('GREEN', 'D3', 'EN and VI hold the same ' + en.size + ' string ids plus the same plurals; no id exists in only one language');
else {
  const nmE = missingEn.filter(d => !KNOWN_MISSING_EN.includes(d)), nmV = missingVi.filter(d => !KNOWN_MISSING_VI.includes(d));
  if (nmE.length === 0 && nmV.length === 0 && missingEn.length === KNOWN_MISSING_EN.length && missingVi.length === KNOWN_MISSING_VI.length)
    row('GREEN', 'D3', 'one-language ids are the recorded set: missing in EN: ' + (missingEn.join(',') || 'none') + '; missing in VI: ' + (missingVi.join(',') || 'none'));
  else row('RED', 'D3', 'language coverage changed: missing in EN: ' + (missingEn.join(',') || 'none') + '; missing in VI: ' + (missingVi.join(',') || 'none'));
}

function dupRow(id, groups, known, lang) {
  const flat = groups.map(g => g.slice().sort().join('='));
  const kflat = known.map(g => g.slice().sort().join('='));
  const nw = flat.filter(g => !kflat.includes(g));
  if (groups.length === 0 && known.length === 0) row('GREEN', id, lang + ': no two ids share the same text');
  else if (nw.length === 0) row('GREEN', id, lang + ': ' + groups.length + ' duplicate-text group(s), all recorded: ' + flat.map(g => g.replace(/=/g, ' = ')).join('; ') + '. Kept, not merged (a merge is the user\u2019s call)');
  else row('RED', id, lang + ': new duplicate-text group(s): ' + nw.join('; '));
}
dupRow('D4', dupEn, KNOWN_DUP_EN, 'EN');
dupRow('D5', dupVi, KNOWN_DUP_VI, 'VI');

const nPlur = [...en.values()].filter(v => v.kind === 'plurals').length;
console.log('dead-strings-audit: each language holds ' + (en.size - nPlur) + ' strings and ' + nPlur + ' plurals (' + en.size + ' entries)');
for (const [st, id, s] of rows) console.log((st === 'RED' ? 'RED  ' : st === 'ok' ? 'ok   ' : 'GREEN') + ' ' + id + '  ' + s);

if (process.argv.includes('--write')) {
  const out = process.argv[process.argv.indexOf('--write') + 1];
  const L = [];
  L.push('# Dead strings audit');
  L.push('');
  L.push('Which string ids are unreferenced, single-language or duplicate-text. Nothing here is');
  L.push('deleted or merged: removing a string is the user\u2019s decision. The check in');
  L.push('tools/dead-strings-audit.js fails the moment any NEW id joins one of these sets.');
  L.push('');
  L.push('Counts: each language holds ' + (en.size - nPlur) + ' strings and ' + nPlur + ' plurals (' + en.size + ' entries), the');
  L.push('same ids on both sides. No dynamic string lookup exists in the app (no getIdentifier), so');
  L.push('a grep over R.string/R.plurals, @string/ and quoted pins is the whole reference set.');
  L.push('');
  L.push('## Unreferenced (dead) ids');
  L.push('');
  if (dead.length === 0) L.push('None.');
  else {
    L.push('| id | EN text | VI text |');
    L.push('|---|---|---|');
    for (const d of dead) L.push('| ' + d + ' | ' + (en.get(d) || {}).text + ' | ' + ((vi.get(d) || {}).text || '(missing)') + ' |');
  }
  L.push('');
  L.push('## Referenced only outside app Kotlin');
  L.push('');
  L.push(pinOnly.length ? pinOnly.map(d => '`' + d + '`').join(', ') + '.' : 'None.');
  L.push('');
  L.push('## Present in only one language');
  L.push('');
  L.push('Missing in EN: ' + (missingEn.join(', ') || 'none') + '. Missing in VI: ' + (missingVi.join(', ') || 'none') + '.');
  L.push('');
  L.push('## Duplicate text');
  L.push('');
  L.push('| language | ids | shared text |');
  L.push('|---|---|---|');
  for (const g of dupEn) L.push('| EN | ' + g.join(' = ') + ' | ' + en.get(g[0]).text + ' |');
  for (const g of dupVi) L.push('| VI | ' + g.join(' = ') + ' | ' + vi.get(g[0]).text + ' |');
  if (!dupEn.length && !dupVi.length) L.push('| | none | |');
  L.push('');
  L.push('## Check rows');
  L.push('');
  for (const [st, id, s] of rows) L.push('- ' + st + ' ' + id + ': ' + s);
  L.push('');
  fs.writeFileSync(out, L.join('\n'));
  console.log('wrote ' + out);
}
console.log(fails ? fails + ' RED' : 'ALL GREEN');
process.exit(fails ? 1 : 0);
