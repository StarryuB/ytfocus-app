'use strict';
/* Pins docs/BACKGROUND_LIMITS_MATRIX.md: the filter list fetch has no alarm, job or WorkManager behind it. It runs on a plain thread, started only from the three places the doc names. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..'), APP = path.join(ROOT, 'app/src/main/java/com/ytfocus/app');
function walk(d, out) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) walk(p, out); else if (p.endsWith('.kt')) out.push(p); } return out; }
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
const BG = /AlarmManager|ALARM_SERVICE|WorkManager|androidx\.work|JobScheduler|JobService|JobInfo|WorkRequest|ForegroundWorker|CoroutineWorker/;
function check(files, build) {
  const e = [];
  const fl = files['FilterList.kt'] || '';
  if (!fl) e.push('FilterList.kt not found');
  if (BG.test(fl)) e.push('FilterList.kt uses a background scheduling API');
  for (const [f, src] of Object.entries(files)) if (path.basename(f) !== 'Watchdog.kt' && BG.test(src)) e.push('background scheduling API outside Watchdog.kt: ' + path.basename(f));
  const callers = [];
  for (const [f, src] of Object.entries(files)) { if (path.basename(f) === 'FilterList.kt') continue; const n = (src.match(/Filters\.refresh\(/g) || []).length; for (let i = 0; i < n; i++) callers.push(path.basename(f)); }
  const want = ['HomeScreen.kt', 'MainActivity.kt', 'PageInjector.kt', 'YtVpnService.kt'];
  if (JSON.stringify(callers.sort()) !== JSON.stringify(want)) e.push('Filters.refresh callers changed: ' + callers.join(','));
  if (!/fun refresh\(force: Boolean = false, fetcher: FilterFetcher = HttpFilterFetcher\(\)\) \{[\s\S]*?Thread \{/.test(fl)) e.push('Filters.refresh does not start a plain Thread');
  if (/androidx\.work|work-runtime/.test(build)) e.push('a work library is a dependency');
  return e;
}
const files = {}; for (const f of walk(APP, [])) files[path.basename(f)] = strip(fs.readFileSync(f, 'utf8'));
let build = ''; for (const n of ['app/build.gradle.kts', 'app/build.gradle', 'gradle/libs.versions.toml']) { const p = path.join(ROOT, n); if (fs.existsSync(p)) build += fs.readFileSync(p, 'utf8') + '\n'; }
const mut = fn => { const c = Object.assign({}, files); fn(c); return c; };
let failed = 0; const T = (n, f) => { try { f(); } catch (x) { failed++; console.log('FAIL ' + n + ' - ' + x.message); } };
T('real tree', () => assert.deepStrictEqual(check(files, build), []));
T('mutation: an alarm in FilterList.kt is caught', () => assert.ok(check(mut(c => { c['FilterList.kt'] += '\nval a = ctx.getSystemService(Context.ALARM_SERVICE)'; }), build).length > 0));
T('mutation: a WorkManager anywhere is caught', () => assert.ok(check(mut(c => { c['Other.kt'] = 'WorkManager.getInstance(ctx)'; }), build).length > 0));
T('mutation: a JobScheduler anywhere is caught', () => assert.ok(check(mut(c => { c['Other.kt'] = 'val j: JobScheduler'; }), build).length > 0));
T('mutation: a new refresh caller is caught', () => assert.ok(check(mut(c => { c['Other.kt'] = 'Filters.refresh()'; }), build).length > 0));
T('mutation: a work dependency is caught', () => assert.ok(check(files, build + '\nimplementation("androidx.work:work-runtime:2.9.0")').length > 0));
T('mutation: refresh without a Thread is caught', () => assert.ok(check(mut(c => { const t = c['FilterList.kt'], i = t.indexOf('Thread {', t.indexOf('fun refresh(force')); c['FilterList.kt'] = t.slice(0, i) + 'run {' + t.slice(i + 8); }), build).length > 0));
console.log(failed ? 'FAIL ' + failed : 'ALL GREEN'); process.exit(failed ? 1 : 0);
