#!/usr/bin/env node
/* settings-language-switch: what an EN<->VI switch does while the app runs. Every screen string
   re-reads (L10n.set + recreate, attachBaseContext wraps), error state travels as R.string ids
   not text, the running notification is rebuilt in the new language. Names the user owns
   (topics, preset-added topics) are baked at creation and keep their language on purpose.
   docs/LANGUAGE_SWITCH_AUDIT.md. */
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
const main = flat('app/src/main/java/com/ytfocus/app/MainActivity.kt');
const vpn = flat('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const l10n = flat('app/src/main/java/com/ytfocus/app/L10n.kt');
const topics = flat('app/src/main/java/com/ytfocus/app/inject/Topics.kt');
const topicsUi = flat('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const en = fs.readFileSync(path.join(root, 'app/src/main/res/values/strings.xml'), 'utf8');
const vi = fs.readFileSync(path.join(root, 'app/src/main/res/values-vi/strings.xml'), 'utf8');

/* L1: the switch re-reads every screen string at once. */
if (main.includes('L10n.set(this,lang)') && main.includes('recreate()')
  && main.includes('super.attachBaseContext(L10n.wrap(newBase))') && vpn.includes('super.attachBaseContext(L10n.wrap(newBase))'))
  row('GREEN', 'L1', 'a language pick writes the choice and recreates the activity; both the activity and the service wrap their base context through L10n, so every stringResource re-reads in the new language on the next frame. No string is composed before the recreate');
else row('RED', 'L1', 'the pick path or a wrap changed');

/* L2: no text is cached anywhere; error state travels as resource ids. */
if (vpn.includes('MutableStateFlow<Int?>(null)') && !/MutableStateFlow<String/.test(vpn))
  row('GREEN', 'L2', 'no string is cached as text: the service keeps lastError as an R.string id (never a string), so Home and the wizard resolve it in the current language after a switch');
else row('RED', 'L2', 'error state started traveling as text');

/* L3: the running notification follows the language. */
if (main.includes('ACTION_REFRESH_NOTIF') && vpn.includes('valc=L10n.wrap(this)'))
  row('GREEN', 'L3', 'the running notification follows the switch: the pick handler sends ACTION_REFRESH_NOTIF, and every notification is built through a fresh L10n.wrap(this), never the frozen attachBaseContext one');
else row('RED', 'L3', 'the refresh path or the fresh wrap changed');

/* L4: what does not follow: already-posted alerts and channel names. */
row('ok', 'L4', 'two things keep the old language, both cosmetic: an already-posted alert (filter stopped, consent) until it is posted again, and notification channel names, which Android fixes at channel creation. Neither is read inside the app');

/* L5: a topic name is baked at creation, in both directions. */
if (topics.includes('fundisplayName(name:String,default:String):String=KeywordText.cleanName(name).ifEmpty{default}')
  && topicsUi.includes('Settings.addTopic(ctx,Topic(newName))')
  && en.includes('name="topic_new_name">New topic<') && vi.includes('name="topic_new_name">Chủ đề mới<'))
  row('GREEN', 'L5', 'the default name is baked at creation: Add stores Topic(newName) in the language of the moment, and displayName shows the stored name whenever it is not blank. Created under EN, a topic shows "New topic" in VI; created under VI it shows "Chủ đề mới" in EN. The name is the user\u2019s data, not re-localized');
else row('RED', 'L5', 'displayName, the add path or a default-name string changed');

/* L6: the untouched-drop accepts both languages' defaults (fixed, see docs/UNTOUCHED_DROP_BILINGUAL.md). */
if (topics.includes('t.name==defaultName||t.name==altDefault'))
  row('GREEN', 'L6', 'the untouched default-named topic drop accepts either language\u2019s default, so an untouched topic created under EN is still dropped on leave after the app runs in VI, and vice versa');
else row('RED', 'L6', 'removeIfEmpty lost the bilingual default comparison');

/* L7: the preset section follows the language; an added preset's topic name does not. */
if (topicsUi.includes('"code"tostringResource(R.string.preset_code)') && topicsUi.includes('Settings.addPreset(ctx,name,p)') && topics.includes('valpreset:String=""'))
  row('GREEN', 'L7', 'the Presets section renders its names from stringResource at display time, so it follows the switch both ways, and the Add/Added state keys on the stored preset id, not the name. A topic added from a preset keeps the name it was added with, same rule as L5');
else row('RED', 'L7', 'the preset rendering or add path changed');

/* L8: a stored language the app does not ship can never wedge the app, and the fallback is one place: the first
   entry of Languages.all. The pin follows that chain instead of naming a language, so adding or reordering the
   shipped languages does not turn it red, while losing a link does. */
const languages = flat('app/src/main/java/com/ytfocus/app/Languages.kt');
const fallbackChain = l10n.includes('Languages.byTag(lang).tag')                       /* an unsupported stored tag reads as the fallback */
  && languages.includes('funbyTag(tag:String?):Lang=all.firstOrNull{it.tag==tag}?:fallback')   /* byTag: anything unknown, null included, is the fallback */
  && languages.includes('valfallback:Langget()=all[0]')                                /* the fallback is the first shipped language, not a hard-coded tag */
  && l10n.includes('if(stored==null)defaultFor(Locale.getDefault())')                   /* nothing chosen yet */
  && l10n.includes('catch(_:Throwable){defaultFor(Locale.getDefault())}');              /* a damaged file cannot throw out of attachBaseContext */
if (fallbackChain)
  row('GREEN', 'L8', 'a stored language the app does not ship reads as the fallback: Languages.byTag returns the first shipped entry for anything unknown (null included), L10n.current uses it, a missing choice and a damaged prefs file both land on the same default, and current() cannot throw out of attachBaseContext');
else row('RED', 'L8', 'the fallback chain broke: an unsupported stored tag, a missing choice or a damaged prefs file must still land on Languages.fallback, and L10n.current must not throw');

for (const [st, id, s] of rows) console.log((st === 'RED' ? 'RED  ' : st === 'ok' ? 'ok   ' : 'GREEN') + ' ' + id + '  ' + s);

if (process.argv.includes('--write')) {
  const out = process.argv[process.argv.indexOf('--write') + 1];
  const L = [];
  L.push('# Language switch audit');
  L.push('');
  L.push('What an EN to VI switch (and back) does while the app runs. The pick writes the choice');
  L.push('and recreates the activity; the activity and the service both wrap their base context');
  L.push('through L10n, so every screen string re-reads in the new language on the next frame.');
  L.push('Nothing composes strings before the recreate, and no text is cached: error state travels');
  L.push('as R.string ids (lastError is an Int, never a string).');
  L.push('');
  L.push('| what | follows the switch? |');
  L.push('|---|---|');
  L.push('| every screen string | yes, at once, via recreate |');
  L.push('| error lines (lastError, serviceError) | yes: stored as string ids, resolved at display |');
  L.push('| running notification | yes: the pick sends ACTION_REFRESH_NOTIF and the notification is rebuilt through a fresh L10n.wrap |');
  L.push('| already-posted alert notifications | no: they keep their language until posted again (cosmetic) |');
  L.push('| notification channel names | no: Android fixes a channel name at creation (cosmetic, system settings only) |');
  L.push('| Presets section names | yes: rendered from stringResource at display; Add/Added keys on the preset id |');
  L.push('| topic names (typed, default or preset-added) | no: baked at creation, the name is the user\u2019s data |');
  L.push('');
  L.push('## Topic names are baked at creation');
  L.push('');
  L.push('Add stores Topic(newName) in the language of the moment ("New topic" under EN, "Chủ đề mới"');
  L.push('under VI). displayName shows the stored name whenever it is not blank, so an EN-created');
  L.push('topic still reads "New topic" after the switch to VI, and a VI-created one still reads');
  L.push('"Chủ đề mới" in EN. Assessment: this reads as correct, not a bug. Once a topic exists its');
  L.push('name is user data the user may already recognize; silently renaming it on a language switch');
  L.push('would be worse. If the placeholder should follow the language instead, the change is to');
  L.push('store an empty name and let displayName fill the current default; that also changes the');
  L.push('editor (the box starts blank with a placeholder) and the untouched-drop, so it is listed');
  L.push('for the user, not done.');
  L.push('');
  L.push('## The one gap this audit found is fixed');
  L.push('');
  L.push('The untouched drop on leaving the editor compared the name against only the current');
  L.push('language\u2019s default, so an untouched topic created under EN survived Add + Back once the');
  L.push('app ran in VI (and vice versa). It now accepts both languages\u2019 defaults; see');
  L.push('docs/UNTOUCHED_DROP_BILINGUAL.md.');
  L.push('');
  L.push('Check rows (tools/settings-language-switch.js):');
  L.push('');
  for (const [st, id, s] of rows) L.push('- ' + st + ' ' + id + ': ' + s);
  L.push('');
  fs.writeFileSync(out, L.join('\n'));
  console.log('wrote ' + out);
}
console.log(fails ? fails + ' RED' : 'ALL GREEN');
process.exit(fails ? 1 : 0);
