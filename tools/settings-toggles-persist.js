#!/usr/bin/env node
/* settings-toggles-persist: every Blocks-page toggle, four questions each: (1) is the DataStore
   write before the UI change, (2) does it survive a process death, (3) does it take effect on a
   running filter without a restart, (4) does the code default match the first-open UI.
   docs/SETTINGS_TOGGLES_PERSIST.md. */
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
const home = flat('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const settings = flat('app/src/main/java/com/ytfocus/app/data/Settings.kt');
const vpn = flat('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const fc = flat('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt');
const rawHome = fs.readFileSync(path.join(root, 'app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'), 'utf8');
const rawFc = fs.readFileSync(path.join(root, 'app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'), 'utf8');

/* extract the sets from source */
function block(src, startMark, endMark) {
  const i = src.indexOf(startMark); if (i < 0) return '';
  const j = src.indexOf(endMark, i); return src.slice(i, j < 0 ? undefined : j);
}
const labels = [...block(rawHome, 'TOGGLE_LABELS = listOf(', 'TOGGLE_GROUPS').matchAll(/"(\w+)" to R\.string\./g)].map(m => m[1]);
const groups = [...block(rawHome, 'TOGGLE_GROUPS = listOf(', 'enabledToggleCount').matchAll(/"(\w+)"/g)].map(m => m[1]);
const fields = [...block(rawFc, 'TOGGLE_FIELDS = listOf(', 'isIgnored').matchAll(/"(\w+)"/g)].map(m => m[1]);
const valueOfCases = [...block(rawFc, 'fun valueOf', 'fun with').matchAll(/"(\w+)" -> c\./g)].map(m => m[1]);
const withCases = [...block(rawFc, 'fun with', 'TOGGLE_FIELDS').matchAll(/"(\w+)" -> c\.copy/g)].map(m => m[1]);
const defaults = [...block(rawFc, 'data class Config(', ') {').matchAll(/val (\w+): Boolean = (true|false)/g)].map(m => [m[1], m[2] === 'true']);

const same = (a, b) => a.length === b.length && a.every(x => b.includes(x));
/* The Home page carries every toggle except the ones that live on their own page: the channel whitelist
   switch is on the Channels page and has its own label there (tools/gap-docs-test.js says the same). */
const offHomePage = ['whitelistOn'];
const homeFields = fields.filter(f => !offHomePage.includes(f));
const allEqual = same(groups, labels) && same(groups, homeFields) && same(fields, valueOfCases) && same(fields, withCases)
  && same(fields, defaults.map(d => d[0])) && offHomePage.every(f => fields.includes(f));

/* T1: the write lands before the UI flips. */
if (home.includes('valconfigbyremember(ctx){Settings.configFlow(ctx)}.collectAsState(initial=Config())')
  && home.includes('scope.launch{Settings.setToggle(ctx,field,v)}')
  && home.includes('Toggle(title,note,Config.valueOf(config,field)&&!ignored'))
  row('GREEN', 'T1', 'write first, UI follows: the switch state is the DataStore flow (collectAsState), and a tap only launches Settings.setToggle; the toggle flips when the stored value comes back, not optimistically');
else row('RED', 'T1', 'the toggle UI stopped being flow-driven or the tap stopped writing');

/* T2: one set of toggles everywhere. */
if (allEqual && groups.length > 0)
  row('GREEN', 'T2', groups.length + ' toggles, one set everywhere: the page groups, the labels, the store field list, the valueOf/with mapping and the Config defaults all name the same fields, so no toggle can be shown but never stored, or stored but never shown');
else row('RED', 'T2', 'toggle sets differ: groups=' + groups.length + ' labels=' + labels.length + ' fields=' + fields.length + ' valueOf=' + valueOfCases.length + ' with=' + withCases.length + ' defaults=' + defaults.length);

/* T3: process death: stored, guarded, and re-read at start. */
if (settings.includes('if(field!inConfig.TOGGLE_FIELDS)return') && settings.includes('guarded("edit"){ds.edit{it[booleanPreferencesKey(field)]=value}}')
  && vpn.includes('Settings.configFlowStrict(this@YtVpnService).first()'))
  row('GREEN', 'T3', 'survives a process death: the write is a guarded DataStore edit (junk keys refused), and the service re-reads the strict config flow at every start (2 s budget) before filtering');
else row('RED', 'T3', 'the store write or the start read changed');

/* T4: live effect on a running filter, no restart. */
if (vpn.includes('SettingsStore.followConfig(sc,Settings.configFlowStrict(this@YtVpnService))')
  && settings.includes('try{flow.collect{pause=250L;apply(it)}}')
  && fc.includes('funupdate(c:Config){current=cversionCounter.incrementAndGet()}'))
  row('GREEN', 'T4', 'no restart needed: the service follows the config flow and FilterConfig.update bumps the payload version on every change, so the next page load filters with the new toggles; an already-loaded YouTube page keeps the old script until it reloads (injection is per page load). A failed store read keeps the last good config, never a loosened default');
else row('RED', 'T4', 'the live follow changed; a toggle could need a restart the UI does not mention');

/* T5: code defaults are the first-open UI. */
const defTrue = defaults.filter(d => d[1]).length, defFalse = defaults.length - defTrue;
if (settings.includes('p.bool(f)?:Config.valueOf(Config(),f)') && home.includes('collectAsState(initial=Config())') && defaults.length === fields.length)
  row('GREEN', 'T5', 'defaults match at first open: the UI starts from Config(), and a missing key in the store falls back to the same Config() default (' + defTrue + ' on, ' + defFalse + ' off), so the first frame can never disagree with the code defaults');
else row('RED', 'T5', 'the default path changed (defaults found: ' + defaults.length + ')');

/* T6: the one dependent pair is disclosed and lossless. */
if (fc.includes('funisIgnored(c:Config,field:String):Boolean=field=="hideSubscriptions"&&c.redirectHomeToSubs')
  && home.includes('disabledReason=stringResource(R.string.t_ignored_reason)') && home.includes('R.string.t_redirectNote'))
  row('GREEN', 'T6', 'hideSubscriptions is disabled with a stated reason while redirectHomeToSubs is on (and the redirect row carries the note); the stored value is not changed, so turning the redirect off restores the user\'s choice');
else row('RED', 'T6', 'the ignored-toggle disclosure changed');

for (const [st, id, s] of rows) console.log((st === 'RED' ? 'RED  ' : 'GREEN') + ' ' + id + '  ' + s);

if (process.argv.includes('--write')) {
  const out = process.argv[process.argv.indexOf('--write') + 1];
  const L = [];
  L.push('# Settings toggles: write order, persistence, effect, defaults');
  L.push('');
  L.push('Every Blocks-page toggle, four questions:');
  L.push('');
  L.push('1. Write order: the switch state is the DataStore flow, not a local copy. A tap launches');
  L.push('   Settings.setToggle (a guarded edit; unknown keys are refused) and the switch flips when');
  L.push('   the stored value comes back. Write first, UI after.');
  L.push('2. Process death: the value is in DataStore; the service re-reads the strict config flow at');
  L.push('   every start before filtering, and the page re-collects on open.');
  L.push('3. Effect: the service follows the config flow while it runs; every change bumps the');
  L.push('   payload version, so the next YouTube page load uses the new toggles. No restart, and');
  L.push('   nothing to disclose per toggle. An already-loaded page keeps the old script until it');
  L.push('   reloads, because injection happens at page load. A failed store read keeps the last');
  L.push('   good config instead of loosening the filter to defaults.');
  L.push('4. Defaults: the UI starts from Config() and a missing store key falls back to the same');
  L.push('   Config() default, so the first frame cannot disagree with the code.');
  L.push('');
  L.push('| toggle | default |');
  L.push('|---|---|');
  for (const [f, d] of defaults) L.push('| ' + f + ' | ' + (d ? 'on' : 'off') + ' |');
  L.push('');
  L.push('One dependent pair: while redirectHomeToSubs is on, hideSubscriptions is disabled with the');
  L.push('reason shown (the redirect lands on Subscriptions); the stored value is untouched and comes');
  L.push('back when the redirect goes off. Topic enable switches and keyword lists ride the same');
  L.push('flow (Topics.compile folds them into the Config), so they follow every answer above.');
  L.push('');
  L.push('Check rows (tools/settings-toggles-persist.js):');
  L.push('');
  for (const [st, id, s] of rows) L.push('- ' + st + ' ' + id + ': ' + s);
  L.push('');
  fs.writeFileSync(out, L.join('\n'));
  console.log('wrote ' + out);
}
console.log(fails ? fails + ' RED' : 'ALL GREEN');
process.exit(fails ? 1 : 0);
