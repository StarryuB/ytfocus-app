#!/usr/bin/env node
/* settings-untouched-drop-bilingual: Add + Back drops an untouched default-named topic. The
   default name is baked at creation ("New topic" under EN, "Chủ đề mới" under VI), so the drop
   must accept both languages' defaults; before this fix an untouched topic created under EN
   survived Add + Back once the app ran in VI (and vice versa). docs/UNTOUCHED_DROP_BILINGUAL.md. */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
let fails = 0;
const rows = [];
const row = (st, id, s) => { rows.push([st, id, s]); if (st === 'RED') fails++; };
function flat(rel) {
  let s = fs.readFileSync(path.join(root, rel), 'utf8');
  s = s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/[^\n]*/g, '');
  return s.replace(/\s+/g, '');
}
const topics = flat('app/src/main/java/com/ytfocus/app/inject/Topics.kt');
const settings = flat('app/src/main/java/com/ytfocus/app/data/Settings.kt');
const topicsUi = flat('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');

/* U1: the store comparison accepts both languages' defaults. */
const bilingual = topics.includes('(KeywordText.cleanName(t.name).isEmpty()||t.name==defaultName||t.name==altDefault)');
if (bilingual) row('GREEN', 'U1', 'the untouched test accepts either language\'s default name: blank, or the current default, or the other language\'s default (t.name == defaultName || t.name == altDefault)');
else row('RED', 'U1', 'the untouched test still reads only the current language\'s default (t.name == defaultName)');

/* U2: the pass-throughs carry both defaults. */
if (settings.includes('Topics.removeIfEmptyById(cur,id,defaultName,altDefault)') && settings.includes('removeTopicIfEmptyById(ctx:Context,id:String,defaultName:String,altDefault:String=defaultName)'))
  row('GREEN', 'U2', 'Settings carries both defaults through the store and the facade (altDefault defaults to defaultName, so single-language callers keep their meaning)');
else row('RED', 'U2', 'a Settings pass-through does not carry altDefault');

/* U3: the editor reads the other locale\'s default and passes both. */
if (topicsUi.includes('createConfigurationContext(cfg).getString(R.string.topic_new_name)') && topicsUi.includes('Settings.removeTopicIfEmptyById(ctx,tid,newName,altDefault)'))
  row('GREEN', 'U3', 'the topic editor builds the other language\'s default through a configuration context for the opposite locale and passes both defaults to the drop');
else row('RED', 'U3', 'the editor does not pass both defaults');

/* U4: behavior model, pinned to the condition the source holds. Scenarios:
   create under EN, switch to VI, Add + Back; and the reverse. A typed name, a keyword and a
   preset must never count as untouched. */
function untouched(t, def, alt) {
  const blank = t.name.trim().length === 0;
  return t.preset.length === 0 && t.keywords.length === 0 && t.channels.length === 0
    && (blank || t.name === def || (bilingual && t.name === alt));
}
const scen = [
  ['created under EN ("New topic"), app now in VI', { name: 'New topic', preset: '', keywords: [], channels: [] }, 'Chủ đề mới', 'New topic', true],
  ['created under VI ("Chủ đề mới"), app now in EN', { name: 'Chủ đề mới', preset: '', keywords: [], channels: [] }, 'New topic', 'Chủ đề mới', true],
  ['a typed name is kept', { name: 'Mine', preset: '', keywords: [], channels: [] }, 'Chủ đề mới', 'New topic', false],
  ['a default name with a keyword is kept', { name: 'New topic', preset: '', keywords: ['x'], channels: [] }, 'Chủ đề mới', 'New topic', false],
  ['a preset is kept', { name: 'New topic', preset: 'games', keywords: [], channels: [] }, 'Chủ đề mới', 'New topic', false],
];
let bad = [];
for (const [label, t, def, alt, expectDropped] of scen) {
  const dropped = untouched(t, def, alt);
  if (dropped !== expectDropped) bad.push(label);
  console.log('  model: ' + label + ' -> ' + (dropped ? 'dropped' : 'kept') + (dropped === expectDropped ? '' : ' (WRONG)'));
}
if (bad.length === 0) row('GREEN', 'U4', 'model of the pinned condition: an untouched default-named topic is dropped after a language switch in both directions, and a typed name, a keyword or a preset is always kept');
else row('RED', 'U4', 'model disagrees: ' + bad.join('; '));

for (const [st, id, s] of rows) console.log((st === 'RED' ? 'RED  ' : 'GREEN') + ' ' + id + '  ' + s);
console.log('note: the model is a stand-in pinned to the source; Kotlin is not compiled or run (gradle paused)');

if (process.argv.includes('--write')) {
  const out = process.argv[process.argv.indexOf('--write') + 1];
  const L = [];
  L.push('# Untouched topic drop, both languages');
  L.push('');
  L.push('Add opens the editor on a fresh topic named by the current language\'s default ("New topic"');
  L.push('under EN, "Chủ đề mới" under VI); leaving without touching anything drops it, so Add + Back');
  L.push('leaves no empty rows. The name is baked at creation, so before this fix the drop compared');
  L.push('against only the current language\'s default: an untouched topic created under EN survived');
  L.push('Add + Back once the app ran in VI, and vice versa.');
  L.push('');
  L.push('Fix: the drop accepts both languages\' defaults (removeIfEmpty takes the current default and');
  L.push('the other language\'s default; the editor reads the other one through a configuration');
  L.push('context for the opposite locale). No new strings, no storage change, no design change: a');
  L.push('typed name, any keyword or channel, and presets still never count as untouched.');
  L.push('');
  L.push('Check rows (tools/settings-untouched-drop-bilingual.js):');
  L.push('');
  for (const [st, id, s] of rows) L.push('- ' + st + ' ' + id + ': ' + s);
  L.push('');
  fs.writeFileSync(out, L.join('\n'));
  console.log('wrote ' + out);
}
console.log(fails ? fails + ' RED' : 'ALL GREEN');
process.exit(fails ? 1 : 0);
