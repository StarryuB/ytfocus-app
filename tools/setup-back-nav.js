#!/usr/bin/env node
/* setup-back-nav: where Back goes from every screen, and what a completed setup does to it.
   One screen state, no stack: MainActivity holds `screen`, the system BackHandler is disabled
   on "home" and "setup" (Back exits the app there) and everywhere else asks NavBack.target.
   The setup wizard shows no back arrow (PageScaffold without back) and its step is derived
   from system state, so there is no step stack to walk back. docs/SETUP_BACK_NAV.md. */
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
const navBack = flat('app/src/main/java/com/ytfocus/app/NavBack.kt');
const notif = flat('app/src/main/java/com/ytfocus/app/vpn/NotifTargets.kt');
const setup = flat('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
const page = flat('app/src/main/java/com/ytfocus/app/ui/Page.kt');
const flow = flat('app/src/main/java/com/ytfocus/app/ui/SetupFlow.kt');

/* B1: system Back exits the app on Home and on every setup step (the handler is off for both). */
/* NavBack.target gained a topicsFrom argument (the topic editor returns to the list it came from): the handler is the same one. */
if (main.includes('BackHandler(enabled=screen!="home"&&screen!="setup"){screen=NavBack.target(screen,certFrom'))
  row('GREEN', 'B1', 'system Back exits the app on Home and on every setup step: the one BackHandler is disabled exactly when screen is "home" or "setup"; every other screen asks NavBack.target');
else row('RED', 'B1', 'the MainActivity BackHandler line changed or is gone');

/* B2: every other screen's Back target. */
const navOk = navBack.includes('"topic"->"topics"')
  && navBack.includes('"cert"->if(certFrom=="status")"status"else"home"')
  && navBack.includes('else->"home"')
  && !navBack.includes('->"setup"');
if (navOk) row('GREEN', 'B2', 'page Back targets: Topic editor -> Topics, Cert -> the page that opened it (Status or Home), Settings/Blocks/Topics/Keywords/Status -> Home; "setup" is never a Back target');
else row('RED', 'B2', 'NavBack.target changed, or "setup" became a Back target (Back from Home could land in a finished wizard)');

/* B3: the wizard shows no back arrow and installs no BackHandler of its own. */
/* 2026-12-19: the wizard now passes a trailing slot (the step count in the header), so the call is
   PageScaffold(title, trailing = {...}) - still without a back, which is the thing this row guards. */
/* the wizard's own call: the title first, then named arguments (the header slot and, since the dm1.5 fix, the text
   that slot draws so PageScaffold can measure it). What this row guards is that no `back` is among them. */
const _i = setup.indexOf('PageScaffold(stringResource(titleRes)');
const _tail = _i >= 0 ? setup.slice(_i + 'PageScaffold(stringResource(titleRes)'.length) : '';
const _end = _tail.indexOf('){');
const _args = _end >= 0 ? _tail.slice(0, _end) : _tail;
const bare = _i >= 0 && !/(^|,)back=/.test(_args);
if (bare && !setup.includes('BackHandler'))
  row('GREEN', 'B3', 'the wizard has no back arrow on any step (PageScaffold is called without a back; it passes only the title and the header trailing slot) and no BackHandler of its own, so Back on step 2 or 3 leaves the app, it does not walk to an earlier step');
else row('RED', 'B3', 'the wizard gained a back affordance, or lost the bare PageScaffold call');

/* B4: there is no step stack: the step is derived from system state each recomposition. */
if (flow.includes('funstepFor(') && setup.includes('valstep=SetupFlow.stepFor('))
  row('GREEN', 'B4', 'the wizard step is derived from system state (stepFor(notif, cert, running, battery, skips)), not walked: reopening the app mid-setup resumes at the first unmet step; skip flags are one-way for the session');
else row('RED', 'B4', 'the step stopped being derived from system state');

/* B5: a finished setup is unreachable. */
/* finish now also flips setupState (so the gate closes without a restart) before it goes Home; the destination is the same. */
const fin = /"setup"->SetupScreen\(finish=\{[^}]*screen="home"/.test(main);
const gate = notif.includes('=when{!setupDone->SETUP');
if (fin && gate)
  row('GREEN', 'B5', 'a completed setup can never come back: finish goes straight to Home, and the start-screen gate returns "setup" only while setupDone is false; combined with B2, no Back press lands in a finished wizard');
else row('RED', 'B5', 'the finish path or the setupDone gate changed');

/* B6: Back targets survive a rotation. */
if (main.includes('varscreenbyrememberSaveable{mutableStateOf(NotifTargets.screenFor(') && main.includes('varcertFrombyrememberSaveable{mutableStateOf("home")}'))
  row('GREEN', 'B6', 'screen and certFrom are rememberSaveable, so a rotation keeps the page and its Back target (Cert still returns to Status or Home after a recreate)');
else row('RED', 'B6', 'screen or certFrom stopped being saveable');

/* B7: the UI back arrow and the system Back press share one path. */
if (page.includes('if(back!=null)BackHandler(onBack=back)') && main.includes('"settings"->SettingsScreen(back={screen="home"}'))
  row('GREEN', 'B7', 'the back arrow and the system Back press are the same callback (PageScaffold installs BackHandler(onBack = back)): Settings goes Home by either, no divergence between arrow and gesture');
else row('RED', 'B7', 'the arrow and the system Back press diverged');

for (const [st, id, s] of rows) console.log((st === 'RED' ? 'RED  ' : 'GREEN') + ' ' + id + '  ' + s);

if (process.argv.includes('--write')) {
  const out = process.argv[process.argv.indexOf('--write') + 1];
  const L = [];
  L.push('# Back navigation audit');
  L.push('');
  L.push('One screen state, no back stack: MainActivity holds the current screen name, the system');
  L.push('BackHandler is disabled on Home and on the setup wizard, and every other screen asks');
  L.push('NavBack.target where Back goes. The UI back arrow and the system Back press run the same');
  L.push('callback (PageScaffold installs BackHandler(onBack = back)), so they can never disagree.');
  L.push('');
  L.push('| screen | UI back arrow | system Back |');
  L.push('|---|---|---|');
  L.push('| Home | (no arrow) | exits the app |');
  L.push('| Setup, any step 1-4 and done | (no arrow) | exits the app |');
  L.push('| Settings (language) | Home | Home |');
  L.push('| Blocks, Topics, Keywords, Status | Home | Home |');
  L.push('| Topic editor | Topics | Topics |');
  L.push('| Certificate | the page that opened it (Home or Status) | same |');
  L.push('');
  L.push('Setup specifics:');
  L.push('');
  L.push('- The wizard is not a stack. The step is derived from system state');
  L.push('  (stepFor(notifications, certificate, filter running, battery, skip flags)), so there is');
  L.push('  no "back to step 1" to go to: Back on step 2 or 3 leaves the app, and reopening resumes');
  L.push('  at the first unmet step. Skip flags are one-way for the session.');
  L.push('- A completed setup can never come back: finish goes straight to Home, the start-screen');
  L.push('  gate (NotifTargets.screenFor) returns "setup" only while setupDone is false, and');
  L.push('  NavBack never returns "setup", so no Back press from Home lands in a finished wizard.');
  L.push('- screen and certFrom are rememberSaveable: a rotation keeps the page and its Back target.');
  L.push('');
  L.push('Check rows (tools/setup-back-nav.js):');
  L.push('');
  for (const [st, id, s] of rows) L.push('- ' + st + ' ' + id + ': ' + s);
  L.push('');
  fs.writeFileSync(out, L.join('\n'));
  console.log('wrote ' + out);
}
console.log(fails ? fails + ' RED' : 'ALL GREEN');
process.exit(fails ? 1 : 0);
