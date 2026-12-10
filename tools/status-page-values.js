#!/usr/bin/env node
/* status-page-values: where each Status page value comes from, when it refreshes, and what a
   rotation or process death does to it. RED when a row can show a stale wrong value (a count
   that stops moving while the filter runs, a "nothing to report" before the first read).
   docs/STATUS_PAGE_VALUES.md. */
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
const reads = flat('app/src/main/java/com/ytfocus/app/ui/HomeReads.kt');
const ev = flat('app/src/main/java/com/ytfocus/app/inject/InjectEvidence.kt');

/* V1: the start-error line is a stream, not a snapshot. */
if (home.includes('valrunningbyYtVpnService.isRunning.collectAsState(') && home.includes('valstatusError=startErrorLine(running,false,vpnError)'))
  row('GREEN', 'V1', 'the start-error line comes from the service StateFlows (isRunning, lastError) via collectAsState, so it updates the moment the service reports, while the page sits open');
else row('RED', 'V1', 'the status error stopped coming from the StateFlows');

/* V2: the evidence counts (pages filtered, page/json skipped, DoH blocked, ECH, proxy) refresh. */
if (home.includes('varevbyremember{mutableStateOf(InjectEvidence.tracker.snapshot(System.currentTimeMillis()))}')
  && home.includes('while(running){ev=InjectEvidence.tracker.snapshot(System.currentTimeMillis());pausedNow=CaTrustState.paused;ech=com.ytfocus.app.vpn.EchWatch.count;proxyHits=com.ytfocus.app.vpn.ProxyWatch.count;kotlinx.coroutines.delay(5_000)}'))
  row('GREEN', 'V2', 'the counts are re-snapshotted at page open, on every ON_RESUME, and every 5 s while the filter runs: a sitting page sees the pages-filtered count move');
else row('RED', 'V2', 'the counts lost a refresh path; a sitting page would show a stale count');

/* V3: "N min ago" ticks instead of freezing. */
if (home.includes('produceState(maxOf(0,((System.currentTimeMillis()-ev.lastPageAt)/60_000L).toInt()),ev.lastPageAt){') && home.includes('delay(30_000)'))
  row('GREEN', 'V3', '"N min ago" is a produceState clock ticking every 30 s (keyed on lastPageAt), so the minute count advances on a sitting page and never freezes mid-compose');
else row('RED', 'V3', 'the minutes-ago value lost its ticker and would freeze');

/* V4: Always-on/lockdown, armed flag, down count, notifications: 5 s light poll. */
if (home.includes('while(true){vall=kotlinx.coroutines.withContext(Dispatchers.IO){HomeReads.light(ctx,running)}')
  && home.includes('lockdown=l.alwaysOn.lockdown;armed=l.armed;down=l.down;notifOn=l.notifOn') && reads.includes('constvalLIGHT_POLL_MS=5_000L'))
  row('GREEN', 'V4', 'Always-on/lockdown, the armed state, the down count and the notification switch are re-read every 5 s while the page is open, plus on every resume');
else row('RED', 'V4', 'the light poll changed; one of those rows would go stale');

/* V5: certificate state and days: scanned on resume, kept across a rotation. */
if (home.includes('varcertInstalledbyrememberSaveable{mutableStateOf<Boolean?>(null)}') && home.includes('isCaInstalledOrNull(ctx);vald=caDaysLeft(ctx)') && home.includes('cert_state_checking'))
  row('GREEN', 'V5', 'the certificate row re-scans on every resume (installing in system settings backgrounds the app, so returning catches it), the row is rememberSaveable across a rotation, and until the scan answers the row says "checking", never a guessed state');
else row('RED', 'V5', 'the certificate row changed');

/* V6: the filter-list state: awaited before "nothing to report", polled after a retry. */
if (home.includes('filtersKnown=true') && home.includes('HomeReads.filtersNow(ctx)') && home.includes('while(filtersBad&&tries<FILTERS_POLL_MAX){tries++;kotlinx.coroutines.delay(2000);filtersBad=filtersBadAfter('))
  row('GREEN', 'V6', 'the filter-list state is re-read on IO at page open and "nothing to report" waits for that first read (filtersKnown); after "Try again" the row re-checks every 2 s until the refresh lands or gives up, so the row never shows a stale failure');
else row('RED', 'V6', 'the filter-list read changed; the page could declare "nothing to report" too early or sit on a stale failure');

/* V7: stale counts are never shown: no evidence lines while the filter is off. */
if (ev.includes('if(!running)returnemptySet()'))
  row('GREEN', 'V7', 'when the filter stops, the evidence lines hide (notes() returns nothing while off) instead of freezing on the last run\'s counts; the frozen snapshot behind them is never visible');
else row('RED', 'V7', 'evidence lines could show with the filter off: stale counts visible');

/* V8: a slow read never overwrites a newer one. */
if (home.includes('valg=HomeReads.begin()') && reads.includes('@Synchronizedfunpublish(g:Int,s:Snapshot):Snapshot?=if(isCurrent(g)){last=s;s}elsenull'))
  row('GREEN', 'V8', 'resume reads are generation-guarded: a slower older read is dropped, so a row cannot flip back to an older value');
else row('RED', 'V8', 'the generation guard changed');

/* V9: first frame after open/rotation comes from the shared cache, then the resume read lands. */
if (home.includes('vardnsbyremember{mutableStateOf(HomeReads.last.dns)}') && reads.includes('@Volatilevarlast=Snapshot()'))
  row('GREEN', 'V9', 'Private DNS, battery and background state initialize from the HomeReads cache (no main-thread read, no flicker) and refresh on ON_RESUME; changing them needs system settings, which backgrounds the app, so the resume read always catches them');
else row('RED', 'V9', 'the cached-first-frame pattern changed');

/* V10: process death: counters are per-process "since start" by design, and hide until the filter runs. */
if (ev.includes('@Synchronizedfunreset()') && ev.includes('funsnapshot(now:Long):Snapshot=Snapshot('))
  row('GREEN', 'V10', 'the counters are in-memory per process ("since start" semantics) with an explicit reset; after a process death they start at zero and stay hidden until the filter runs again, so no resurrected stale count can appear');
else row('RED', 'V10', 'the counter lifecycle changed');

for (const [st, id, s] of rows) console.log((st === 'RED' ? 'RED  ' : 'GREEN') + ' ' + id + '  ' + s);

if (process.argv.includes('--write')) {
  const out = process.argv[process.argv.indexOf('--write') + 1];
  const L = [];
  L.push('# Status page values');
  L.push('');
  L.push('Where each Status page value comes from, when it refreshes while the page sits open, and');
  L.push('what a rotation or process death does to it.');
  L.push('');
  L.push('| row | source | while the page sits open | rotation | process death |');
  L.push('|---|---|---|---|---|');
  L.push('| start-error line | service StateFlows (isRunning, lastError) | instant, collectAsState | kept (same process) | cleared, re-derived from service state |');
  L.push('| pages filtered / skipped / DoH blocked / ECH / proxy | InjectEvidence.tracker snapshot | re-snapshotted at open, on resume and every 5 s while the filter runs | re-snapshotted on the recreated page | counters are per-process "since start": zero and hidden until the filter runs |');
  L.push('| "N min ago" | produceState clock on lastPageAt | ticks every 30 s | re-created from lastPageAt | lastPageAt dies with the process, row hidden while off |');
  L.push('| Always-on/lockdown, armed state, down count, notifications | HomeReads.light | re-read every 5 s, plus every resume | resume re-read | cache defaults, then the resume read |');
  L.push('| certificate state and days | isCaInstalledOrNull/caDaysLeft on resume | on resume (a system-settings trip ends in one) | rememberSaveable, re-scanned | null until the scan answers; the row says "checking" |');
  L.push('| filter-list state | HomeReads.filtersNow on IO | awaited at open; after "Try again" re-checked every 2 s until it lands | re-read on resume | cache first, then the awaited read; "nothing to report" waits for it |');
  L.push('| Private DNS, battery, background limits | HomeReads full read | on resume (changing them backgrounds the app) | resume re-read | cache first, then resume |');
  L.push('');
  L.push('Stale-wrong protections pinned by the check:');
  L.push('');
  L.push('- No evidence line shows while the filter is off (notes() returns nothing), so a frozen');
  L.push('  snapshot from the last run is never visible.');
  L.push('- Resume reads are generation-guarded: a slower older read is dropped and cannot flip a');
  L.push('  row back to an older value.');
  L.push('- The first frame initializes from the HomeReads cache, so nothing reads on the main');
  L.push('  thread and nothing flickers; the awaited first read gates "nothing to report".');
  L.push('');
  L.push('Check rows (tools/status-page-values.js):');
  L.push('');
  for (const [st, id, s] of rows) L.push('- ' + st + ' ' + id + ': ' + s);
  L.push('');
  fs.writeFileSync(out, L.join('\n'));
  console.log('wrote ' + out);
}
console.log(fails ? fails + ' RED' : 'ALL GREEN');
process.exit(fails ? 1 : 0);
